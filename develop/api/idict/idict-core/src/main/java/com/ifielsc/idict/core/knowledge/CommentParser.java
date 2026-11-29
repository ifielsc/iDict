// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.knowledge;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;
import com.ifielsc.idict.contract.knowledge.ParsedComment;

import java.util.ArrayList;
import java.util.List;

/** Source-comment interpretation; never changes raw metadata or manually edited values. */
public final class CommentParser {
    public static final String DEFAULT_TYPE = "NONE";
    public static final String DEFAULT_RULE = "";

    private CommentParser() {}

    public static void validate(String type, String rule) {
        if (type == null
                || !List.of("NONE", "SPLIT", "BRACKET").contains(type)
                || rule == null
                || rule.length() > 500
                || rule.indexOf(0) >= 0) throw new BusinessException(ErrorCode.BAD_REQUEST);
        if (type.equals("NONE")) {
            if (!rule.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST);
            return;
        }
        var parts = rules(type, rule);
        if (parts.isEmpty()
                || parts.size() > 16
                || parts.stream().distinct().count() != parts.size())
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        for (String part : parts) {
            if (part.isBlank()
                    || part.length() > 16
                    || part.chars().anyMatch(Character::isISOControl)
                    || type.equals("BRACKET")
                            && (part.length() != 2 || part.charAt(0) == part.charAt(1)))
                throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
    }

    private static List<String> rules(String type, String rule) {
        var result = new ArrayList<String>();
        for (String part : rule.split(type.equals("BRACKET") ? "," : "\\|", -1))
            result.add(part.trim());
        return result;
    }

    public static ParsedComment parse(String raw, String type, String rule) {
        validate(type, rule);
        String text = raw == null ? "" : raw.strip();
        if (text.isEmpty()) return new ParsedComment("", "", "EMPTY");
        if (type.equals("NONE")) return new ParsedComment(text, "", "UNSPLIT");
        var parts = rules(type, rule);
        if (type.equals("SPLIT")) {
            int at = -1;
            String used = "";
            for (String separator : parts) {
                int found = text.indexOf(separator);
                if (found >= 0 && (at < 0 || found < at)) {
                    at = found;
                    used = separator;
                }
            }
            return at < 0
                    ? new ParsedComment(text, "", "UNMATCHED")
                    : new ParsedComment(
                            text.substring(0, at).strip(),
                            text.substring(at + used.length()).strip(),
                            "MATCHED");
        }
        // Only one complete, non-nested pair with no trailing prose is unambiguous.
        int opening = -1, closing = -1;
        char expected = 0;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            for (String pair : parts) {
                if (current == pair.charAt(0)) {
                    if (opening >= 0) return new ParsedComment(text, "", "AMBIGUOUS");
                    opening = i;
                    expected = pair.charAt(1);
                } else if (current == pair.charAt(1)) {
                    if (opening < 0 || closing >= 0 || current != expected)
                        return new ParsedComment(text, "", "AMBIGUOUS");
                    closing = i;
                }
            }
        }
        if (opening < 0 && closing < 0) return new ParsedComment(text, "", "UNMATCHED");
        if (opening < 0 || closing < opening || !text.substring(closing + 1).isBlank())
            return new ParsedComment(text, "", "AMBIGUOUS");
        return new ParsedComment(
                text.substring(0, opening).strip(),
                text.substring(opening + 1, closing).strip(),
                "MATCHED");
    }
}
