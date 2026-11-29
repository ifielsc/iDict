// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.export;

final class ExportStyle {
    static final String BLUE = "3264DC",
            INK = "26344B",
            PALE = "EDF3FF",
            BORDER = "DCE3ED",
            STRIPE = "F7F9FC",
            MUTED = "52627A";
    static final int PAGE_WIDTH = 11906, PAGE_HEIGHT = 16838, MARGIN = 1000;
    static final int CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN;

    private ExportStyle() {}

    static int[] widths(ExportRenderer.TableKind kind) {
        return switch (kind) {
            case FIELDS -> new int[] {2179, 1684, 1585, 990, 3468};
            case METADATA -> new int[] {1585, 3368, 1585, 3368};
            case SAMPLES -> new int[] {594, 2179, 1585, 5548};
        };
    }
}
