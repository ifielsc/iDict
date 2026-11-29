// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ifielsc.idict.connector.catalog.CatalogSql;
import com.ifielsc.idict.connector.catalog.OracleMetadataReader;
import com.ifielsc.idict.connector.catalog.SqlServerMetadataReader;
import com.ifielsc.idict.spi.ReadScope;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/** Mapping contracts use synthetic catalog rows; these are not real-server compatibility tests. */
class CatalogAdapterContractTest {
    private final ReadScope scope = new ReadScope("fixture", "Owner中文", 100, 1000, 100000, 5);

    @Test
    void oraclePreservesOwnerCasePackageSignaturesAndStableSequences() throws Exception {
        List<String> queries = new ArrayList<>();
        Connection connection =
                connection(
                        19,
                        sql -> {
                            queries.add(sql);
                            if (sql.contains("session_roles") || sql.contains("dba_users"))
                                return rows(row("count", "1"));
                            if (sql.contains("FROM dba_objects"))
                                return rows(
                                        row("name", "seq", "kind", "SEQUENCE", "status", "VALID"),
                                        row("name", "Book", "kind", "TABLE", "status", "VALID"));
                            if (sql.contains("FROM dba_sequences"))
                                return rows(
                                        row(
                                                "min_value",
                                                "1",
                                                "max_value",
                                                "99999",
                                                "increment_by",
                                                "1",
                                                "cycle_flag",
                                                "N",
                                                "order_flag",
                                                "N",
                                                "cache_size",
                                                "20"));
                            if (sql.contains("FROM dba_tab_comments"))
                                return rows(row("comments", "中文备注"));
                            if (sql.contains("FROM dba_tab_columns"))
                                return rows(
                                        row(
                                                "name",
                                                "CreatedAt",
                                                "ordinal",
                                                "1",
                                                "raw_type",
                                                "DATE",
                                                "length",
                                                "7",
                                                "nullable",
                                                "N",
                                                "identity_column",
                                                "NO",
                                                "comment",
                                                "本地时间"),
                                        row(
                                                "name",
                                                "Amount",
                                                "ordinal",
                                                "2",
                                                "raw_type",
                                                "NUMBER",
                                                "precision",
                                                "15",
                                                "scale",
                                                "3",
                                                "nullable",
                                                "Y"));
                            if (sql.contains("FROM dba_constraints")
                                    || sql.contains("FROM dba_indexes")
                                    || sql.contains("FROM dba_dependencies")) return rows();
                            if (sql.contains("FROM dba_procedures"))
                                return rows(
                                        row(
                                                "package_name",
                                                "UTIL",
                                                "name",
                                                "CALC",
                                                "subprogram_id",
                                                "1"));
                            if (sql.contains("FROM dba_arguments"))
                                return rows(
                                        row("ordinal", "0", "raw_type", "NUMBER", "mode", "OUT"),
                                        row(
                                                "ordinal",
                                                "1",
                                                "name",
                                                "P",
                                                "raw_type",
                                                "OBJECT",
                                                "type_owner",
                                                "Owner中文",
                                                "type_name",
                                                "MY_TYPE",
                                                "mode",
                                                "IN/OUT"));
                            if (sql.contains("DBMS_METADATA.GET_DDL('PACKAGE'"))
                                return rows(
                                        row(
                                                "ddl",
                                                "CREATE PACKAGE UTIL AS FUNCTION CALC(P IN OUT"
                                                        + " MY_TYPE) RETURN NUMBER; END;"));
                            throw new AssertionError("Unmodelled catalog query: " + sql);
                        });
        var snapshot = new OracleMetadataReader().read(connection, scope);
        var table =
                snapshot.objects().stream()
                        .filter(o -> o.identity().objectType().equals("TABLE"))
                        .findFirst()
                        .orElseThrow();
        assertThat(table.identity().schema()).isEqualTo("Owner中文");
        assertThat(table.comment()).isEqualTo("中文备注");
        assertThat(table.columns().getFirst().normalizedType()).isEqualTo("DATETIME");
        assertThat(table.columns().get(1).scale()).isEqualTo(3);
        var function =
                snapshot.objects().stream()
                        .filter(o -> o.identity().objectType().equals("FUNCTION"))
                        .findFirst()
                        .orElseThrow();
        assertThat(function.identity().objectName()).isEqualTo("UTIL.CALC");
        assertThat(function.identity().routineSignature()).isEqualTo("INOUT:Owner中文.MY_TYPE");
        assertThat(function.parameters().getFirst().mode()).isEqualTo("RETURN");
        assertThat(
                        snapshot.objects().stream()
                                .filter(o -> o.identity().objectType().equals("SEQUENCE"))
                                .findFirst()
                                .orElseThrow()
                                .properties())
                .doesNotContainKey("last_number");
        assertThat(
                        queries.stream()
                                .filter(q -> q.contains("dba_sequences"))
                                .findFirst()
                                .orElseThrow())
                .doesNotContain("last_number");
    }

    @Test
    void sqlServerPreservesUnicodeLengthCompositeForeignKeysAndIncludedColumns() throws Exception {
        Connection connection =
                connection(
                        16,
                        sql -> {
                            if (sql.equals("SELECT DB_NAME()")) return rows(row("db", "fixture"));
                            if (sql.contains("HAS_PERMS_BY_NAME")
                                    || sql.contains("COUNT(*) FROM sys.schemas"))
                                return rows(row("n", "1"));
                            if (sql.contains("FROM sys.database_permissions"))
                                return rows(row("n", "0"));
                            if (sql.contains("FROM sys.objects o"))
                                return rows(
                                        row(
                                                "id", "10", "name", "订单", "kind", "U", "comment",
                                                "说明"));
                            if (sql.contains("FROM sys.columns c JOIN sys.types"))
                                return rows(
                                        row(
                                                "name",
                                                "备注",
                                                "ordinal",
                                                "1",
                                                "raw_type",
                                                "nvarchar",
                                                "length",
                                                "80",
                                                "precision",
                                                "0",
                                                "scale",
                                                "0",
                                                "nullable",
                                                "1",
                                                "is_user_defined",
                                                "0"),
                                        row(
                                                "name",
                                                "version",
                                                "ordinal",
                                                "2",
                                                "raw_type",
                                                "timestamp",
                                                "length",
                                                "8",
                                                "nullable",
                                                "0",
                                                "is_user_defined",
                                                "0"));
                            if (sql.contains("FROM sys.check_constraints")
                                    || sql.contains("FROM sys.key_constraints")
                                    || sql.contains("FROM sys.sql_expression_dependencies")
                                    || sql.contains("FROM sys.sequences")) return rows();
                            if (sql.contains("FROM sys.foreign_keys"))
                                return rows(
                                        row(
                                                "id",
                                                "20",
                                                "name",
                                                "fk_pair",
                                                "ref_schema",
                                                "Parent",
                                                "ref_name",
                                                "Accounts",
                                                "update_rule",
                                                "NO_ACTION",
                                                "delete_rule",
                                                "CASCADE"));
                            if (sql.contains("FROM sys.foreign_key_columns"))
                                return rows(
                                        row(
                                                "ordinal",
                                                "1",
                                                "column_name",
                                                "tenant",
                                                "referenced_column_name",
                                                "tenant_id"),
                                        row(
                                                "ordinal",
                                                "2",
                                                "column_name",
                                                "account",
                                                "referenced_column_name",
                                                "id"));
                            if (sql.contains("FROM sys.indexes"))
                                return rows(
                                        row(
                                                "id",
                                                "2",
                                                "name",
                                                "idx_note",
                                                "unique_flag",
                                                "0",
                                                "method",
                                                "NONCLUSTERED",
                                                "predicate",
                                                "[备注] IS NOT NULL",
                                                "is_disabled",
                                                "0"));
                            if (sql.contains("FROM sys.index_columns"))
                                return rows(
                                        row(
                                                "ordinal",
                                                "1",
                                                "column_name",
                                                "备注",
                                                "is_descending_key",
                                                "1",
                                                "is_included_column",
                                                "0"),
                                        row(
                                                "ordinal",
                                                "2",
                                                "column_name",
                                                "version",
                                                "is_descending_key",
                                                "0",
                                                "is_included_column",
                                                "1"));
                            throw new AssertionError("Unmodelled catalog query: " + sql);
                        });
        var table = new SqlServerMetadataReader().read(connection, scope).objects().getFirst();
        assertThat(table.columns().getFirst().length()).isEqualTo(40);
        assertThat(table.columns().get(1).normalizedType()).isEqualTo("BINARY");
        assertThat(table.constraints().getFirst().columns())
                .extracting(c -> c.referencedColumnName())
                .containsExactly("tenant_id", "id");
        assertThat(table.constraints().getFirst().reference().schema()).isEqualTo("Parent");
        assertThat(table.indexes().getFirst().columns().getFirst().direction()).isEqualTo("DESC");
        assertThat(table.indexes().getFirst().columns().get(1).includedFlag()).isTrue();
    }

    @Test
    void insufficientVisibilityAndEncryptedDefinitionsFailClosed() throws Exception {
        assertThatThrownBy(
                        () ->
                                new OracleMetadataReader()
                                        .read(connection(19, q -> rows(row("n", "0"))), scope))
                .hasMessage("SOURCE_PERMISSION_DENIED");
        assertThatThrownBy(
                        () ->
                                new SqlServerMetadataReader()
                                        .read(
                                                connection(
                                                        16,
                                                        q ->
                                                                q.equals("SELECT DB_NAME()")
                                                                        ? rows(row("n", "fixture"))
                                                                        : rows(row("n", "0"))),
                                                scope))
                .hasMessage("SOURCE_PERMISSION_DENIED");
        Connection encrypted =
                connection(
                        16,
                        q -> {
                            if (q.equals("SELECT DB_NAME()")) return rows(row("n", "fixture"));
                            if (q.contains("sys.database_permissions")) return rows(row("n", "0"));
                            if (q.contains("FROM sys.objects o"))
                                return rows(row("id", "1", "name", "secret_proc", "kind", "P"));
                            return rows(row("n", "1"));
                        });
        assertThatThrownBy(() -> new SqlServerMetadataReader().read(encrypted, scope))
                .hasMessage("SOURCE_PERMISSION_DENIED");
    }

    @Test
    void largeDefinitionStreamsAndRowBudgetsFailWithoutTruncation() throws Exception {
        Connection connection =
                connection(19, q -> rows(row("ddl", "x".repeat(10000))), java.sql.Types.CLOB);
        CatalogSql sql =
                new CatalogSql(connection, new ReadScope("fixture", "owner", 10, 10, 1000, 5));
        assertThatThrownBy(() -> sql.query("SELECT ddl FROM fixture"))
                .hasMessage("SOURCE_LIMIT_EXCEEDED");
        assertThatThrownBy(() -> sql.query("DELETE FROM fixture"))
                .isInstanceOf(IllegalArgumentException.class);
        CatalogSql bounded =
                new CatalogSql(
                        connection(19, q -> rows(row("n", "1"), row("n", "2"))),
                        new ReadScope("fixture", "owner", 10, 1, 1000, 5));
        assertThatThrownBy(() -> bounded.query("SELECT n FROM fixture"))
                .hasMessage("SOURCE_LIMIT_EXCEEDED");
    }

    private static Map<String, String> row(String... values) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put(values[i], values[i + 1]);
        return result;
    }

    @SafeVarargs
    private static List<Map<String, String>> rows(Map<String, String>... values) {
        return List.of(values);
    }

    private static Connection connection(
            int version, Function<String, List<Map<String, String>>> data) throws Exception {
        return connection(version, data, java.sql.Types.VARCHAR);
    }

    private static Connection connection(
            int version, Function<String, List<Map<String, String>>> data, int columnType)
            throws Exception {
        Connection connection = mock(Connection.class);
        DatabaseMetaData database = mock(DatabaseMetaData.class);
        when(connection.getMetaData()).thenReturn(database);
        when(database.getDatabaseMajorVersion()).thenReturn(version);
        when(connection.prepareStatement(anyString()))
                .thenAnswer(
                        call -> {
                            String sql = call.getArgument(0);
                            assertThat(sql).startsWith("SELECT ");
                            PreparedStatement statement = mock(PreparedStatement.class);
                            when(statement.executeQuery())
                                    .thenAnswer(
                                            execute -> {
                                                var rows = data.apply(sql);
                                                List<String> keys =
                                                        rows.isEmpty()
                                                                ? List.of()
                                                                : new ArrayList<>(
                                                                        rows.getFirst().keySet());
                                                // Include nullable keys that appear in later
                                                // synthetic rows, just like JDBC metadata.
                                                for (var row : rows)
                                                    for (String key : row.keySet())
                                                        if (!keys.contains(key)) keys.add(key);
                                                ResultSet result = mock(ResultSet.class);
                                                ResultSetMetaData meta =
                                                        mock(ResultSetMetaData.class);
                                                AtomicInteger index = new AtomicInteger(-1);
                                                when(result.getMetaData()).thenReturn(meta);
                                                when(meta.getColumnCount()).thenReturn(keys.size());
                                                when(meta.getColumnLabel(anyInt()))
                                                        .thenAnswer(
                                                                c ->
                                                                        keys.get(
                                                                                (int)
                                                                                                c
                                                                                                        .getArgument(
                                                                                                                0)
                                                                                        - 1));
                                                when(meta.getColumnType(anyInt()))
                                                        .thenReturn(columnType);
                                                when(result.next())
                                                        .thenAnswer(
                                                                c ->
                                                                        index.incrementAndGet()
                                                                                < rows.size());
                                                when(result.getString(anyInt()))
                                                        .thenAnswer(
                                                                c ->
                                                                        rows.get(index.get())
                                                                                .get(
                                                                                        keys.get(
                                                                                                (int)
                                                                                                                c
                                                                                                                        .getArgument(
                                                                                                                                0)
                                                                                                        - 1)));
                                                when(result.getCharacterStream(anyInt()))
                                                        .thenAnswer(
                                                                c -> {
                                                                    String value =
                                                                            rows.get(index.get())
                                                                                    .get(
                                                                                            keys
                                                                                                    .get(
                                                                                                            (int)
                                                                                                                            c
                                                                                                                                    .getArgument(
                                                                                                                                            0)
                                                                                                                    - 1));
                                                                    return value == null
                                                                            ? null
                                                                            : new java.io
                                                                                    .StringReader(
                                                                                    value);
                                                                });
                                                return result;
                                            });
                            return statement;
                        });
        return connection;
    }
}
