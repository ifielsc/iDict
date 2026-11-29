// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.SourceConnection;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public final class JdbcConnections {
    private JdbcConnections() {}

    private static String seconds(java.time.Duration value) {
        return Long.toString((value.toMillis() + 999) / 1000);
    }

    public static Connection open(SourceConnection config) throws SQLException {
        String driver =
                switch (config.type()) {
                    case MYSQL -> "com.mysql.cj.jdbc.Driver";
                    case POSTGRESQL -> "org.postgresql.Driver";
                    case SQLSERVER -> "com.microsoft.sqlserver.jdbc.SQLServerDriver";
                    case ORACLE -> "oracle.jdbc.OracleDriver";
                };
        try {
            Class.forName(driver);
        } catch (ClassNotFoundException ex) {
            throw new CollectionException("SOURCE_DRIVER_MISSING");
        }
        Properties properties = new Properties();
        properties.setProperty("user", config.username());
        properties.setProperty("password", config.password());
        String host = config.host().contains(":") ? "[" + config.host() + "]" : config.host();
        String url;
        switch (config.type()) {
            case MYSQL -> {
                url = "jdbc:mysql://" + host + ":" + config.port() + "/" + config.database();
                properties.setProperty("sslMode", config.tls() ? "VERIFY_IDENTITY" : "DISABLED");
                properties.setProperty("allowLoadLocalInfile", "false");
                properties.setProperty("allowMultiQueries", "false");
                properties.setProperty(
                        "connectTimeout", Long.toString(config.connectTimeout().toMillis()));
                properties.setProperty(
                        "socketTimeout", Long.toString(config.readTimeout().toMillis()));
                properties.setProperty("allowPublicKeyRetrieval", "false");
            }
            case POSTGRESQL -> {
                url = "jdbc:postgresql://" + host + ":" + config.port() + "/" + config.database();
                properties.setProperty("sslmode", config.tls() ? "verify-full" : "disable");
                properties.setProperty("connectTimeout", seconds(config.connectTimeout()));
                properties.setProperty("socketTimeout", seconds(config.readTimeout()));
                properties.setProperty("readOnlyMode", "always");
            }
            case SQLSERVER -> {
                url = "jdbc:sqlserver://" + host + ":" + config.port();
                properties.setProperty("databaseName", config.database());
                properties.setProperty("encrypt", Boolean.toString(config.tls()));
                properties.setProperty("trustServerCertificate", "false");
                properties.setProperty("loginTimeout", seconds(config.connectTimeout()));
                properties.setProperty(
                        "socketTimeout", Long.toString(config.readTimeout().toMillis()));
            }
            case ORACLE -> {
                url =
                        "jdbc:oracle:thin:@"
                                + (config.tls() ? "tcps" : "tcp")
                                + "://"
                                + host
                                + ":"
                                + config.port()
                                + "/"
                                + config.database();
                properties.setProperty(
                        "oracle.net.CONNECT_TIMEOUT",
                        Long.toString(config.connectTimeout().toMillis()));
                properties.setProperty(
                        "oracle.jdbc.ReadTimeout", Long.toString(config.readTimeout().toMillis()));
                properties.setProperty("oracle.net.ssl_server_dn_match", "true");
            }
            default -> throw new CollectionException("SOURCE_UNSUPPORTED");
        }
        Connection connection = DriverManager.getConnection(url, properties);
        try {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            return connection;
        } catch (Exception ex) {
            connection.close();
            throw ex;
        }
    }
}
