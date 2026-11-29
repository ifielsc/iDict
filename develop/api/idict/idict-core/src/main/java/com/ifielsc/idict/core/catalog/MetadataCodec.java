// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.core.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;

@Component
public final class MetadataCodec {
    private final ObjectMapper json;

    public MetadataCodec(ObjectMapper json) {
        this.json = json.copy().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    }

    public String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid metadata model", ex);
        }
    }

    public <T> T read(String text, Class<T> type) {
        if (text == null) return null;
        try {
            return json.readValue(text, type);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid persisted metadata", ex);
        }
    }

    public String identity(long sourceId, ObjectIdentity id) {
        return write(
                Arrays.asList(
                        Long.toString(sourceId),
                        id.catalog(),
                        id.schema(),
                        id.objectType(),
                        id.objectName(),
                        id.routineSignature()));
    }

    public String key(long sourceId, ObjectIdentity id) {
        return hash(identity(sourceId, id));
    }

    public String columnKey(String resourceKey, String name) {
        return hash(write(Arrays.asList(resourceKey, name)));
    }

    public String fingerprint(MetadataSnapshot.DbObject value) {
        return hash(write(value));
    }

    public String hash(String text) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @SuppressWarnings("unchecked")
    public java.util.Map<String, String> properties(String text) {
        return read(text, java.util.LinkedHashMap.class);
    }
}
