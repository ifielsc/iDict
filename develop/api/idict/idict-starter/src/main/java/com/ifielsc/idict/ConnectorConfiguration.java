// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import com.ifielsc.idict.connector.catalog.JdbcSourceConnector;
import com.ifielsc.idict.connector.catalog.MySqlMetadataReader;
import com.ifielsc.idict.connector.catalog.OracleMetadataReader;
import com.ifielsc.idict.connector.catalog.PostgresMetadataReader;
import com.ifielsc.idict.connector.catalog.SqlServerMetadataReader;
import com.ifielsc.idict.spi.SourceConnector;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConnectorConfiguration {
    @Bean
    com.ifielsc.idict.spi.ColumnTypeFormatter columnTypeFormatter() {
        return new com.ifielsc.idict.connector.catalog.SourceTypeFormatter();
    }

    @Bean
    com.ifielsc.idict.spi.DdlExporter ddlExporter(
            com.ifielsc.idict.spi.query.ReadQueryPlanner planner) {
        return new com.ifielsc.idict.connector.ddl.StandardDdlExporter(planner);
    }

    @Bean(destroyMethod = "close")
    com.ifielsc.idict.connector.query.SqlReadPlanner readQueryPlanner() {
        return new com.ifielsc.idict.connector.query.SqlReadPlanner();
    }

    @Bean(destroyMethod = "close")
    com.ifielsc.idict.connector.query.JdbcReadQueryExecutor readQueryExecutor() {
        return new com.ifielsc.idict.connector.query.JdbcReadQueryExecutor();
    }

    @Bean
    SourceConnector mysqlConnector() {
        return new JdbcSourceConnector(new MySqlMetadataReader());
    }

    @Bean
    SourceConnector postgresConnector() {
        return new JdbcSourceConnector(new PostgresMetadataReader());
    }

    @Bean
    SourceConnector oracleConnector() {
        return new JdbcSourceConnector(new OracleMetadataReader());
    }

    @Bean
    SourceConnector sqlServerConnector() {
        return new JdbcSourceConnector(new SqlServerMetadataReader());
    }
}
