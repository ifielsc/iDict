// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.infra.security;

import com.ifielsc.idict.common.BusinessException;
import com.ifielsc.idict.common.ErrorCode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

@Component
public final class CredentialCipher {
    private final Path path;

    public CredentialCipher(@Value("${idict.runtime-directory}") String directory) {
        path = Path.of(directory, "secrets", "connection.key");
    }

    private SecretKeySpec key() {
        try {
            byte[] bytes = HexFormat.of().parseHex(Files.readString(path).trim());
            if (bytes.length != 32) throw new IllegalArgumentException();
            return new SecretKeySpec(bytes, "AES");
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.CREDENTIAL_KEY_UNAVAILABLE);
        }
    }

    public String encrypt(long sourceId, String value) {
        if (value == null) return null;
        try {
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            cipher.updateAAD(("idict:METADATA:" + sourceId).getBytes(StandardCharsets.UTF_8));
            return "v1."
                    + Base64.getEncoder().encodeToString(iv)
                    + "."
                    + Base64.getEncoder()
                            .encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.CREDENTIAL_KEY_UNAVAILABLE);
        }
    }

    public String decrypt(long sourceId, String value) {
        if (value == null) return "";
        try {
            String[] parts = value.split("\\.", -1);
            if (parts.length != 3 || !parts[0].equals("v1")) throw new IllegalArgumentException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    key(),
                    new GCMParameterSpec(128, Base64.getDecoder().decode(parts[1])));
            cipher.updateAAD(("idict:METADATA:" + sourceId).getBytes(StandardCharsets.UTF_8));
            return new String(
                    cipher.doFinal(Base64.getDecoder().decode(parts[2])), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.CREDENTIAL_KEY_UNAVAILABLE);
        }
    }
}
