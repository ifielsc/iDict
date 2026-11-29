// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

import java.io.IOException;

final class ExportBrand {
    private ExportBrand() {}

    static byte[] mark() throws IOException {
        try (var input = ExportBrand.class.getResourceAsStream("/brand/idict-mark-print.png")) {
            if (input == null) throw new IOException("Bundled export brand mark is missing");
            return input.readAllBytes();
        }
    }
}
