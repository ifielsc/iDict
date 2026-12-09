// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.ddl;

import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.DdlExporter;
import com.ifielsc.idict.spi.MetadataSnapshot;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Converts auxiliary names to a deterministic target namespace without changing object identity.
 */
final class DdlNames {
    private DdlNames() {}

    static List<DdlExporter.Input> converted(List<DdlExporter.Input> inputs, DatabaseType target) {
        // Reserve object names as PostgreSQL indexes and tables share a namespace. Conservatively
        // avoid them for the other targets too; table/view collisions are still rejected
        // downstream.
        var used = new HashSet<String>();
        inputs.forEach(i -> used.add(fold(target, i.object().identity().objectName())));
        var result = new ArrayList<DdlExporter.Input>();
        for (var input :
                inputs.stream().sorted(Comparator.comparing(DdlNames::identity)).toList()) {
            var object = input.object();
            String table = object.identity().objectName();
            var constraints = new ArrayList<MetadataSnapshot.Constraint>();
            var keyNames = new HashMap<String, String>();
            int ordinal = 0;
            for (var c : object.constraints()) {
                String prefix =
                        switch (c.kind()) {
                            case "PRIMARY_KEY" -> "pk";
                            case "UNIQUE" -> "uk";
                            case "FOREIGN_KEY" -> "fk";
                            case "CHECK" -> "ck";
                            default -> "constraint";
                        };
                String base =
                        prefix
                                + "_"
                                + table
                                + (c.kind().equals("PRIMARY_KEY")
                                                || c.name() == null
                                                || c.name().isBlank()
                                        ? ""
                                        : "_" + c.name());
                String name =
                        allocate(
                                target,
                                base,
                                identity(input)
                                        + "|constraint|"
                                        + c.kind()
                                        + "|"
                                        + c.name()
                                        + "|"
                                        + ordinal++,
                                used);
                constraints.add(
                        new MetadataSnapshot.Constraint(
                                name,
                                c.kind(),
                                c.expression(),
                                c.reference(),
                                c.updateRule(),
                                c.deleteRule(),
                                c.columns()));
                if (Set.of("PRIMARY_KEY", "UNIQUE").contains(c.kind()) && c.name() != null)
                    keyNames.put(c.name(), name);
            }
            var indexes = new ArrayList<MetadataSnapshot.Index>();
            ordinal = 0;
            for (var index : object.indexes()) {
                String name = keyNames.get(index.name());
                if (name == null)
                    name =
                            allocate(
                                    target,
                                    "idx_"
                                            + table
                                            + "_"
                                            + (index.name() == null ? "index" : index.name()),
                                    identity(input) + "|index|" + index.name() + "|" + ordinal,
                                    used);
                indexes.add(
                        new MetadataSnapshot.Index(
                                name,
                                index.uniqueFlag(),
                                index.method(),
                                index.predicate(),
                                index.properties(),
                                index.columns()));
                ordinal++;
            }
            result.add(
                    new DdlExporter.Input(
                            input.key(),
                            input.sourceType(),
                            new MetadataSnapshot.DbObject(
                                    object.identity(),
                                    object.comment(),
                                    object.definition(),
                                    object.definitionStatus(),
                                    object.properties(),
                                    object.columns(),
                                    constraints,
                                    indexes,
                                    object.parameters(),
                                    object.dependencies()),
                            input.oracleCharacterMode()));
        }
        return List.copyOf(result);
    }

    private static String identity(DdlExporter.Input input) {
        var id = input.object().identity();
        return input.sourceType()
                + "|"
                + id.catalog()
                + "|"
                + id.schema()
                + "|"
                + id.objectType()
                + "|"
                + id.objectName();
    }

    private static String allocate(
            DatabaseType target, String base, String identity, Set<String> used) {
        String safe = base.replaceAll("[^\\p{L}\\p{N}_]", "_");
        if (fits(target, safe) && used.add(fold(target, safe))) return safe;
        for (int attempt = 0; ; attempt++) {
            String suffix = "_" + hash(identity + "|" + attempt);
            String prefix = safe;
            while (!fits(target, prefix + suffix))
                prefix = prefix.substring(0, prefix.offsetByCodePoints(prefix.length(), -1));
            String name = prefix + suffix;
            if (used.add(fold(target, name))) return name;
        }
    }

    private static boolean fits(DatabaseType target, String value) {
        return switch (target) {
            case ORACLE -> value.getBytes(StandardCharsets.UTF_8).length <= 30;
            case POSTGRESQL -> value.getBytes(StandardCharsets.UTF_8).length <= 63;
            case MYSQL -> value.length() <= 64;
            case SQLSERVER -> value.length() <= 128;
        };
    }

    private static String fold(DatabaseType target, String value) {
        return target == DatabaseType.MYSQL || target == DatabaseType.SQLSERVER
                ? value.toLowerCase(Locale.ROOT)
                : value;
    }

    private static String hash(String text) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(text.getBytes(StandardCharsets.UTF_8)))
                    .substring(0, 10);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
