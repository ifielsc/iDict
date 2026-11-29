// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.support;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Startup capability inventory contains states only, never deployment paths or credentials. */
@Component
public class OperationalCapabilities implements ApplicationRunner {
    private final String runtime;
    private final String word;

    public OperationalCapabilities(
            @Value("${idict.runtime-directory}") String runtime,
            @Value("${idict.export.word-engine:}") String word) {
        this.runtime = runtime;
        this.word = word;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        var log = LoggerFactory.getLogger(OperationalCapabilities.class);
        for (var entry :
                Map.of(
                                "mysql",
                                "com.mysql.cj.jdbc.Driver",
                                "postgresql",
                                "org.postgresql.Driver",
                                "oracle",
                                "oracle.jdbc.OracleDriver",
                                "sqlserver",
                                "com.microsoft.sqlserver.jdbc.SQLServerDriver")
                        .entrySet()) {
            boolean available;
            try {
                Class.forName(entry.getValue(), false, getClass().getClassLoader());
                available = true;
            } catch (ClassNotFoundException | LinkageError e) {
                available = false;
            }
            log.info("Source driver capability vendor={} available={}", entry.getKey(), available);
        }
        boolean engine;
        try {
            engine =
                    !word.isBlank()
                            && Path.of(word).isAbsolute()
                            && Files.isRegularFile(Path.of(word))
                            && Files.isExecutable(Path.of(word));
        } catch (RuntimeException e) {
            engine = false;
        }
        log.info(
                "Runtime capabilities writable={} wordEngineAvailable={}",
                Files.isWritable(Path.of(runtime)),
                engine);
    }
}
