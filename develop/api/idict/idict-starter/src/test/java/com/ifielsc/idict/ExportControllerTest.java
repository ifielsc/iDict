// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ifielsc.idict.api.export.ExportController;
import com.ifielsc.idict.api.security.Sessions;
import com.ifielsc.idict.core.export.ExportService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

class ExportControllerTest {
    @ParameterizedTest
    @ValueSource(strings = {"xlsx", "pdf", "docx", "sql"})
    void everyCurrentFormatEncodesSpecialAndUnicodeNames(String extension) {
        var service = mock(ExportService.class);
        var sessions = mock(Sessions.class);
        var request = new MockHttpServletRequest();
        when(sessions.actor(request)).thenReturn(1L);
        String filename = "校园公共资源 空间%20#&." + extension;
        when(service.download(1L, 2L))
                .thenReturn(
                        new ExportService.Download(
                                new byte[] {1}, filename, "application/octet-stream"));
        var response = new ExportController(service, sessions).download("2", request);
        String header = response.getHeaders().getFirst("Content-Disposition");
        assertThat(header)
                .contains("filename=\"idict-export." + extension + "\"", "filename*=UTF-8''");
        assertThat(header.chars().allMatch(c -> c < 128)).isTrue();
        assertThat(
                        java.net.URLDecoder.decode(
                                header.substring(header.indexOf("UTF-8''") + 7),
                                java.nio.charset.StandardCharsets.UTF_8))
                .isEqualTo(filename);
    }

    @Test
    void sqlDownloadPreservesUnicodeFilenameWithAsciiFallback() {
        var service = mock(ExportService.class);
        var sessions = mock(Sessions.class);
        var request = new MockHttpServletRequest();
        when(sessions.actor(request)).thenReturn(1L);
        String filename = "合成库_订单_DDL_20261124.sql";
        when(service.download(1L, 2L))
                .thenReturn(
                        new ExportService.Download(
                                new byte[] {45, 45}, filename, "application/sql; charset=UTF-8"));
        var response = new ExportController(service, sessions).download("2", request);
        assertThat(response.getHeaders().getContentType().toString())
                .isEqualTo("application/sql;charset=UTF-8");
        String disposition = response.getHeaders().getFirst("Content-Disposition");
        assertThat(disposition).contains("filename=\"idict-export.sql\"", "filename*=UTF-8''");
        assertThat(
                        java.net.URLDecoder.decode(
                                disposition.substring(disposition.indexOf("UTF-8''") + 7),
                                java.nio.charset.StandardCharsets.UTF_8))
                .isEqualTo(filename);
        assertThat(response.getBody()).containsExactly((byte) 45, (byte) 45);
    }
}
