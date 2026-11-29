// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ifielsc.idict.core.knowledge.CommentParser;

import org.junit.jupiter.api.Test;

class CommentParserTest {
    @Test
    void separatorsSplitOnlyOnceAndPreserveTheRemainder() {
        var p = CommentParser.parse(" 币种，USD;CNY;CAD,其他 ", "SPLIT", "，|,");
        assertThat(p.fieldLabel()).isEqualTo("币种");
        assertThat(p.fieldRemark()).isEqualTo("USD;CNY;CAD,其他");
        assertThat(p.status()).isEqualTo("MATCHED");
        assertThat(CommentParser.parse("A,B，C", "SPLIT", "，|,").fieldRemark()).isEqualTo("B，C");
    }

    @Test
    void emptyAndUnmatchedNeverLoseText() {
        assertThat(CommentParser.parse(null, "SPLIT", "，").status()).isEqualTo("EMPTY");
        assertThat(CommentParser.parse("币种", "SPLIT", "，").fieldLabel()).isEqualTo("币种");
        assertThat(CommentParser.parse("币种，USD", "NONE", "").fieldLabel()).isEqualTo("币种，USD");
        assertThat(CommentParser.parse("，备注", "SPLIT", "，").fieldLabel()).isEmpty();
        assertThat(CommentParser.parse("名称，", "SPLIT", "，").fieldRemark()).isEmpty();
    }

    @Test
    void bracketsExtractOnlyUnambiguousCompletePairs() {
        var p = CommentParser.parse("币种（USD;CNY;CAD）", "BRACKET", "(),（）,[]");
        assertThat(p.fieldLabel()).isEqualTo("币种");
        assertThat(p.fieldRemark()).isEqualTo("USD;CNY;CAD");
        for (String raw :
                java.util.List.of("名称(备注)尾文", "名称((备注))", "名称(备注", "名称)备注(", "名称(一)(二)")) {
            var fallback = CommentParser.parse(raw, "BRACKET", "()");
            assertThat(fallback.fieldLabel()).isEqualTo(raw);
            assertThat(fallback.fieldRemark()).isEmpty();
            assertThat(fallback.status()).isEqualTo("AMBIGUOUS");
        }
    }

    @Test
    void invalidRulesAreRejectedInsteadOfDiscardingContent() {
        assertThatThrownBy(() -> CommentParser.validate("OTHER", "，")).hasMessage("BAD_REQUEST");
        assertThatThrownBy(() -> CommentParser.validate("SPLIT", "，|")).hasMessage("BAD_REQUEST");
        assertThatThrownBy(() -> CommentParser.validate("BRACKET", "(")).hasMessage("BAD_REQUEST");
        assertThatThrownBy(() -> CommentParser.validate("NONE", "，")).hasMessage("BAD_REQUEST");
    }
}
