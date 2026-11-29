// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

final class PdfExportNames {
    private PdfExportNames() {}

    static String safe(String value) {
        String name =
                Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFC)
                        .replaceAll("[\\p{Cntrl}<>:\"/\\\\|?*]", "_")
                        .strip()
                        .replaceAll("[. ]+$", "");
        if (name.isBlank()) name = "DataSource";
        if (name.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?")) name = "_" + name;
        return name;
    }

    static String label(String value, Set<String> used) {
        String result = value;
        for (int i = 2; !used.add(safe(result).toLowerCase(Locale.ROOT)); i++)
            result = value + " (" + i + ")";
        return result;
    }

    static String file(String prefix, String suffix, String extension, Set<String> used) {
        String stem = safe(prefix), ending = "_" + suffix;
        for (int i = 1; ; i++) {
            String tail = ending + (i == 1 ? "" : " (" + i + ")") + extension;
            String name = truncate(stem, 180 - tail.getBytes(StandardCharsets.UTF_8).length) + tail;
            if (used.add(name.toLowerCase(Locale.ROOT))) return name;
        }
    }

    private static String truncate(String text, int budget) {
        var out = new StringBuilder();
        int length = 0;
        for (int codePoint : text.codePoints().toArray()) {
            String token = new String(Character.toChars(codePoint));
            int bytes = token.getBytes(StandardCharsets.UTF_8).length;
            if (length + bytes > budget) break;
            out.append(token);
            length += bytes;
        }
        return out.toString().replaceAll("[. ]+$", "");
    }
}
