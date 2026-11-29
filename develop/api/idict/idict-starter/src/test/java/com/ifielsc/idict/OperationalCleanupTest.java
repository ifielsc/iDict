// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.core.export.ExportFiles;
import com.ifielsc.idict.core.export.WordPagination;
import com.ifielsc.idict.core.sync.DifferenceLogs;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

class OperationalCleanupTest {
    @Test
    void recoveryRemovesOnlyRecognizedTemporaryArtifacts() throws Exception {
        var root = MetadataIntegrationTest.runtime();
        var files = new ExportFiles(root.toString());
        String key = "a".repeat(32);
        files.write(key, new byte[] {1, 2, 3});
        var pending = root.resolve("exports/pending-" + "b".repeat(32));
        Files.writeString(pending, "temporary");
        var unknown = root.resolve("exports/operator-file.txt");
        Files.writeString(unknown, "preserve");
        files.cleanupInterrupted();
        assertThat(pending).doesNotExist();
        assertThat(files.read(key)).containsExactly(1, 2, 3);
        assertThat(unknown).exists();
        var job = Files.createDirectories(root.resolve("word-pagination/job-123"));
        Files.writeString(job.resolve("partial.docx"), "temporary");
        var retained = Files.createDirectories(root.resolve("word-pagination/operator-notes"));
        var word = new WordPagination(root.toString(), "", OperationalSettingsTest.defaults());
        word.cleanupInterrupted();
        assertThat(job).doesNotExist();
        assertThat(retained).exists();
    }

    @Test
    void configuredDifferenceRetentionDoesNotTouchOtherResources() throws Exception {
        var root = MetadataIntegrationTest.runtime();
        var settings = OperationalSettingsTest.bind(Map.of("idict.differences.retention", "2d"));
        var logs = new DifferenceLogs(root.toString(), new ObjectMapper(), settings);
        logs.write(1, 1, List.of());
        var old = root.resolve("differences/1/1.json");
        Files.setLastModifiedTime(old, FileTime.from(Instant.now().minus(3, ChronoUnit.DAYS)));
        var other = root.resolve("differences/1/preserve.txt");
        Files.writeString(other, "operator data");
        Files.setLastModifiedTime(other, FileTime.from(Instant.now().minus(5, ChronoUnit.DAYS)));
        logs.write(1, 2, List.of());
        assertThat(old).doesNotExist();
        assertThat(root.resolve("differences/1/2.json")).exists();
        assertThat(other).exists();
    }
}
