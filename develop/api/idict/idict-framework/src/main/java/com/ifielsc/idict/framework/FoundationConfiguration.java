// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.framework;

import com.zaxxer.hikari.HikariDataSource;

import org.apache.ibatis.mapping.DatabaseIdProvider;
import org.flywaydb.core.Flyway;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.util.Map;

@Configuration
@MapperScan("com.ifielsc.idict.infra.mapper")
public class FoundationConfiguration {
    private static final Map<String, String> VENDORS =
            Map.of(
                    "SQLite",
                    "sqlite",
                    "MySQL",
                    "mysql",
                    "Oracle",
                    "oracle",
                    "Microsoft SQL Server",
                    "sqlserver",
                    "PostgreSQL",
                    "postgresql");

    @Bean
    Clock systemClock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    DatabaseIdProvider databaseIdProvider() {
        return dataSource -> {
            try (var connection = dataSource.getConnection()) {
                String vendor = VENDORS.get(connection.getMetaData().getDatabaseProductName());
                if (vendor == null)
                    throw new java.sql.SQLException("Unsupported platform database");
                return vendor;
            }
        };
    }

    @Bean
    @org.springframework.boot.context.properties.ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(
            DataSourceProperties properties, @Value("${idict.platform-db}") String vendor) {
        HikariDataSource dataSource =
                properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
        if (vendor.equals("sqlite")) dataSource.setConnectionInitSql("PRAGMA foreign_keys=ON");
        // Platform text uses NVARCHAR2/NCLOB even when the Oracle database charset is legacy.
        if (vendor.equals("oracle")) dataSource.addDataSourceProperty("defaultNChar", "true");
        return dataSource;
    }

    @Bean
    FlywayMigrationStrategy guardedMigration(
            @Value("${idict.platform-db}") String vendor,
            SingleInstance instance,
            DataSourceProperties properties) {
        return flyway -> {
            try (var connection = flyway.getConfiguration().getDataSource().getConnection()) {
                if (!vendor.equals(VENDORS.get(connection.getMetaData().getDatabaseProductName())))
                    throw new IllegalStateException(
                            "Platform vendor does not match the configured JDBC connection");
            } catch (java.sql.SQLException ex) {
                throw new IllegalStateException("Platform connection is unavailable", ex);
            }
            var physical =
                    new DriverManagerDataSource(
                            properties.determineUrl(),
                            properties.determineUsername(),
                            properties.determinePassword());
            instance.acquirePlatform(physical, vendor, true);
            if (!vendor.equals("sqlite")) {
                // Server database migrations may use separate history connections. A one-slot
                // business
                // pool must not deadlock startup; migration connections are short-lived and
                // unpooled.
                var migrations =
                        new DriverManagerDataSource(
                                properties.determineUrl(),
                                properties.determineUsername(),
                                properties.determinePassword());
                ReleaseMigrations.migrate(
                        Flyway.configure()
                                .configuration(flyway.getConfiguration())
                                .dataSource(migrations)
                                .load());
            } else ReleaseMigrations.migrate(flyway);
            // A fresh installation has no guard row until V1. Flyway serializes installation;
            // ownership must be acquired before bootstrap, recovery or any business work.
            instance.acquirePlatform(physical, vendor, false);
            instance.check();
        };
    }
}
