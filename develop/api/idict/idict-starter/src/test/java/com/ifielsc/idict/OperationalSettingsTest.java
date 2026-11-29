// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ifielsc.idict.common.SafeDiagnostics;
import com.ifielsc.idict.core.support.OperationalSettings;
import com.ifielsc.idict.spi.CollectionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;

class OperationalSettingsTest {
    static OperationalSettings bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("idict", Bindable.of(OperationalSettings.class));
    }

    static OperationalSettings defaults() {
        return bind(Map.of());
    }

    @Test
    void defaultsRequireNoAdditionalDeploymentSettings() {
        var s = defaults();
        assertThat(s.source().connectTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(s.source().readTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(s.metadata().collectionTimeout()).isEqualTo(Duration.ofMinutes(3));
        assertThat(s.export().retention()).isEqualTo(Duration.ofHours(24));
        assertThat(s.export().wordTimeout()).isEqualTo(Duration.ofMinutes(3));
        assertThat(s.differences().retention()).isEqualTo(Duration.ofDays(30));
    }

    @Test
    void optionalBudgetsBindIndependentlyAndPreserveOtherIdictSettings() {
        var s =
                bind(
                        Map.of(
                                "idict.source.connect-timeout",
                                "1500ms",
                                "idict.source.read-timeout",
                                "2m",
                                "idict.metadata.collection-timeout",
                                "10m",
                                "idict.export.retention",
                                "48h",
                                "idict.export.word-timeout",
                                "5m",
                                "idict.differences.retention",
                                "7d",
                                "idict.export.word-engine",
                                "external-reference",
                                "idict.platform-db",
                                "sqlite"));
        assertThat(s.source().connectTimeout()).isEqualTo(Duration.ofMillis(1500));
        assertThat(s.source().readTimeout()).isEqualTo(Duration.ofMinutes(2));
        assertThat(s.metadata().collectionTimeout()).isEqualTo(Duration.ofMinutes(10));
        assertThat(s.export().retention()).isEqualTo(Duration.ofDays(2));
        assertThat(s.export().wordTimeout()).isEqualTo(Duration.ofMinutes(5));
        assertThat(s.differences().retention()).isEqualTo(Duration.ofDays(7));
    }

    @ParameterizedTest
    @CsvSource({
        "source.connect-timeout,0s",
        "source.connect-timeout,61s",
        "source.read-timeout,-1s",
        "source.read-timeout,301s",
        "metadata.collection-timeout,29s",
        "metadata.collection-timeout,31m",
        "export.retention,59m",
        "export.retention,31d",
        "export.word-timeout,29s",
        "export.word-timeout,16m",
        "differences.retention,23h",
        "differences.retention,366d",
        "source.connect-timeout,5elephants"
    })
    void invalidValuesFailAtBinding(String key, String value) {
        assertThatThrownBy(() -> bind(Map.of("idict." + key, value)))
                .isInstanceOf(org.springframework.boot.context.properties.bind.BindException.class);
    }

    @Test
    void diagnosticsKeepMachineCodesWithoutDriverContent() {
        var original =
                new SQLException(
                        "password=secret SELECT * FROM private WHERE value='sample'", "42000", 904);
        var sanitized = new CollectionException("SOURCE_PERMISSION_DENIED", original);
        assertThat(SafeDiagnostics.describe(sanitized))
                .contains("sqlState=42000", "vendorCode=904")
                .doesNotContain("secret", "SELECT", "sample");
        assertThat(sanitized.getCause().getMessage()).isEqualTo("Source operation failed");
        assertThat(SafeDiagnostics.describe(new SQLException("secret", "bad\nstate", 7)))
                .contains("sqlState=unknown")
                .doesNotContain("bad\nstate");
    }
}
