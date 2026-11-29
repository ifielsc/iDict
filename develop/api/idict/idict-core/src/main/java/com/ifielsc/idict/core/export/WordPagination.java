// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.core.support.OperationalSettings;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

/** Persist real DOCX page-reference results before an export becomes downloadable. */
@Component
public class WordPagination {
    private static final Logger LOG = LoggerFactory.getLogger(WordPagination.class);
    private static final String WORD =
            "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final Pattern REFERENCE =
            Pattern.compile("\\s*PAGEREF\\s+(object_\\d+)\\s.*", Pattern.DOTALL);
    private final java.time.Duration timeout;
    private final Path root;
    private final String executable;
    private final Semaphore slot = new Semaphore(1, true);
    private final Set<Process> processes = ConcurrentHashMap.newKeySet();
    private final Set<Path> pendingCleanup = ConcurrentHashMap.newKeySet();
    private volatile boolean stopping;

    public WordPagination(
            @Value("${idict.runtime-directory}") String runtime,
            @Value("${idict.export.word-engine:}") String executable,
            OperationalSettings settings) {
        this.timeout = settings.export().wordTimeout();
        this.root = Path.of(runtime).toAbsolutePath().normalize().resolve("word-pagination");
        this.executable = executable;
    }

    public byte[] finish(byte[] template) {
        Path job = null;
        Process process = null;
        boolean acquired = false;
        String stage = "INPUT";
        Integer exitCode = null;
        boolean outputPresent = false;
        try {
            var expected = references(template, false);
            if (expected.isEmpty()) return template; // Single-object documents have no contents.
            if (executable.isBlank()
                    || !Path.of(executable).isAbsolute()
                    || !Files.isRegularFile(Path.of(executable))) {
                LOG.warn("Word pagination unavailable: configure idict.export.word-engine");
                throw new BusinessException(ErrorCode.WORD_ENGINE_UNAVAILABLE);
            }
            acquired = slot.tryAcquire(180, TimeUnit.SECONDS);
            if (!acquired || stopping) throw new IOException("Word pagination unavailable");
            checkedRoot();
            Files.createDirectories(root);
            checkedRoot();
            job = createJob();
            Path input = job.resolve("dictionary.docx");
            Path output = Files.createDirectory(job.resolve("output"));
            Files.write(input, template);
            stage = "PROCESS_START";
            process =
                    new ProcessBuilder(
                                    executable,
                                    "-env:UserInstallation=" + job.resolve("p").toUri(),
                                    "--headless",
                                    "--norestore",
                                    "--nodefault",
                                    "--nologo",
                                    "--convert-to",
                                    "docx:Office Open XML Text",
                                    "--outdir",
                                    output.toString(),
                                    input.toString())
                            .directory(job.toFile())
                            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                            .redirectError(ProcessBuilder.Redirect.DISCARD)
                            .start();
            processes.add(process);
            stage = "PROCESS_WAIT";
            if (stopping || !process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS))
                throw new IOException("Word pagination did not complete");
            exitCode = process.exitValue();
            if (exitCode != 0) throw new IOException("Word pagination process failed");
            stage = "OUTPUT_VALIDATE";
            Path result = output.resolve("dictionary.docx");
            outputPresent = Files.isRegularFile(result, LinkOption.NOFOLLOW_LINKS);
            if (!outputPresent || Files.size(result) > ExportFiles.MAX_BYTES)
                throw new IOException("Word pagination output invalid");
            stage = "PAGE_REFERENCES";
            byte[] bytes = Files.readAllBytes(result);
            if (!references(bytes, true).equals(expected))
                throw new IOException("Word page references changed");
            return bytes;
        } catch (BusinessException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.EXPORT_INTERRUPTED);
        } catch (Exception e) {
            LOG.warn(
                    "Word pagination failed stage={} exitCode={} outputPresent={} failure={}",
                    stage,
                    exitCode,
                    outputPresent,
                    SafeDiagnostics.describe(e));
            throw new BusinessException(ErrorCode.EXPORT_FAILED);
        } finally {
            if (process != null) {
                terminate(process);
                processes.remove(process);
            }
            if (job != null) cleanup(job);
            if (acquired) slot.release();
        }
    }

    private Path createJob() throws IOException {
        // Windows office profiles add deep extension paths; keep our private prefix short.
        // Atomic creation and bounded collision retries never reuse another job's files.
        for (int attempt = 0; attempt < 5; attempt++) {
            Path job =
                    root.resolve(
                            "job-"
                                    + UUID.randomUUID()
                                            .toString()
                                            .replace("-", "")
                                            .substring(0, 12));
            try {
                return Files.createDirectory(job);
            } catch (FileAlreadyExistsException ignored) {
                // A collision is not permission to overwrite the existing directory.
            }
        }
        throw new IOException("Word pagination directory unavailable");
    }

    private void checkedRoot() throws IOException {
        for (Path p = root; p != null; p = p.getParent())
            if (Files.isSymbolicLink(p)
                    || Files.exists(p, LinkOption.NOFOLLOW_LINKS)
                            && !p.toRealPath().equals(p.toAbsolutePath().normalize()))
                throw new IOException("Unsafe pagination runtime");
    }

    private static List<String> references(byte[] bytes, boolean requirePages) throws Exception {
        byte[] document = null;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry())
                if (entry.getName().equals("word/document.xml")) {
                    document = zip.readNBytes(ExportFiles.MAX_BYTES + 1);
                    break;
                }
        }
        if (document == null || document.length > ExportFiles.MAX_BYTES)
            throw new IOException("Missing Word document");
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        var xml = factory.newDocumentBuilder().parse(new ByteArrayInputStream(document));
        var bookmarks = new HashSet<String>();
        var starts = xml.getElementsByTagNameNS(WORD, "bookmarkStart");
        for (int i = 0; i < starts.getLength(); i++)
            bookmarks.add(((Element) starts.item(i)).getAttributeNS(WORD, "name"));
        var references = new ArrayList<String>();
        var paragraphs = xml.getElementsByTagNameNS(WORD, "p");
        for (int i = 0; i < paragraphs.getLength(); i++) {
            var paragraph = (Element) paragraphs.item(i);
            String instruction = "";
            String cached = "";
            var simple = paragraph.getElementsByTagNameNS(WORD, "fldSimple");
            if (simple.getLength() > 0) {
                var field = (Element) simple.item(0);
                instruction = field.getAttributeNS(WORD, "instr");
                cached = field.getTextContent().strip();
            } else {
                var instructions = paragraph.getElementsByTagNameNS(WORD, "instrText");
                for (int j = 0; j < instructions.getLength(); j++)
                    instruction += instructions.item(j).getTextContent();
                var text = paragraph.getElementsByTagNameNS(WORD, "t");
                if (text.getLength() > 0) cached = text.item(text.getLength() - 1).getTextContent();
            }
            var match = REFERENCE.matcher(instruction);
            if (!match.matches()) continue;
            String anchor = match.group(1);
            if (!bookmarks.contains(anchor)
                    || requirePages
                            && (!cached.matches("[1-9][0-9]{0,5}") || Integer.parseInt(cached) < 3))
                throw new IOException("Unresolved Word page reference");
            references.add(anchor);
        }
        return List.copyOf(references);
    }

    private static void terminate(Process process) {
        if (!process.isAlive()) return;
        var children = process.descendants().toList();
        children.reversed().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
        try {
            process.waitFor(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Called only during task recovery, before workers can create another job directory. */
    public void cleanupInterrupted() {
        try {
            checkedRoot();
            if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return;
            try (var jobs = Files.list(root)) {
                for (var job : jobs.toList())
                    if (job.getFileName().toString().matches("job-[a-zA-Z0-9-]+")
                            && Files.isDirectory(job, LinkOption.NOFOLLOW_LINKS)) cleanup(job);
            }
        } catch (IOException e) {
            LOG.warn(
                    "Word temporary inventory unavailable failure={}", SafeDiagnostics.describe(e));
        }
    }

    public void retryTemporaryCleanup() {
        for (var job : pendingCleanup) cleanup(job);
    }

    private void cleanup(Path job) {
        try {
            checkedRoot();
            if (!job.getParent().equals(root)) throw new IOException("Unexpected job directory");
            if (!Files.exists(job, LinkOption.NOFOLLOW_LINKS)) {
                pendingCleanup.remove(job);
                return;
            }
            Files.walkFileTree(
                    job,
                    new SimpleFileVisitor<Path>() {
                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attributes)
                                throws IOException {
                            Files.delete(file);
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult postVisitDirectory(
                                Path directory, IOException failure) throws IOException {
                            if (failure != null) throw failure;
                            Files.delete(directory);
                            return FileVisitResult.CONTINUE;
                        }
                    });
            pendingCleanup.remove(job);
        } catch (IOException e) {
            pendingCleanup.add(job);
            LOG.warn("Word pagination temporary cleanup failed ({})", SafeDiagnostics.describe(e));
        }
    }

    @PreDestroy
    public void close() {
        stopping = true;
        processes.forEach(WordPagination::terminate);
    }
}
