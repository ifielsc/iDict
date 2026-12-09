// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import static com.ifielsc.idict.connector.catalog.CatalogModels.normalized;

import com.ifielsc.idict.spi.CollectionException;
import com.ifielsc.idict.spi.DatabaseType;
import com.ifielsc.idict.spi.MetadataReader;
import com.ifielsc.idict.spi.MetadataSnapshot;
import com.ifielsc.idict.spi.ObjectIdentity;
import com.ifielsc.idict.spi.ReadScope;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class OracleMetadataReader implements MetadataReader {
    @Override
    public DatabaseType type() {
        return DatabaseType.ORACLE;
    }

    @Override
    public MetadataSnapshot read(Connection connection, ReadScope scope) throws SQLException {
        int major = connection.getMetaData().getDatabaseMajorVersion();
        if (major < 11) throw new CollectionException("SOURCE_UNSUPPORTED");
        CatalogSql sql = new CatalogSql(connection, scope);
        String schema = scope.schema();
        sql.require(
                "1"
                        .equals(
                                sql.scalar(
                                        "SELECT COUNT(*) FROM session_roles WHERE"
                                                + " role='SELECT_CATALOG_ROLE'")));
        sql.require(
                "1".equals(sql.scalar("SELECT COUNT(*) FROM dba_users WHERE username=?", schema)));
        List<CatalogModels.ObjectBuilder> result = new ArrayList<>();
        for (var r :
                sql.query(
                        "SELECT object_name AS name,object_type AS kind,status FROM dba_objects o"
                            + " WHERE owner=? AND subobject_name IS NULL AND object_type IN"
                            + " ('TABLE','VIEW','MATERIALIZED"
                            + " VIEW','TRIGGER','FUNCTION','PROCEDURE','SEQUENCE','PACKAGE','PACKAGE"
                            + " BODY','TYPE') AND NOT (object_type='TABLE' AND EXISTS (SELECT 1"
                            + " FROM dba_mviews m WHERE m.owner=o.owner AND"
                            + " m.mview_name=o.object_name)) ORDER BY object_type,object_name",
                        schema)) {
            String kind = r.s("kind").replace(' ', '_'), name = r.s("name");
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(scope.catalog(), schema, kind, name, null));
            object.properties.put("status", r.s("status"));
            if (List.of("TABLE", "VIEW", "MATERIALIZED_VIEW").contains(kind)) {
                var comments =
                        sql.query(
                                "SELECT comments FROM dba_tab_comments WHERE owner=? AND"
                                        + " table_name=?",
                                schema,
                                name);
                if (!comments.isEmpty()) object.comment = comments.getFirst().s("comments");
                if (!kind.equals("TABLE"))
                    object.definition(
                            sql.scalar(
                                    "SELECT DBMS_METADATA.GET_DDL(?,?,?) FROM dual",
                                    kind,
                                    name,
                                    schema));
                columns(sql, object, schema, name, major >= 12);
                constraints(sql, object, scope.catalog(), schema, name);
                indexes(sql, object, schema, name);
            } else if (kind.equals("SEQUENCE")) {
                // LAST_NUMBER and GET_DDL's current START WITH change when a sequence is used.
                var sequence =
                        sql.query(
                                "SELECT"
                                    + " min_value,max_value,increment_by,cycle_flag,order_flag,cache_size"
                                    + " FROM dba_sequences WHERE sequence_owner=? AND"
                                    + " sequence_name=?",
                                schema,
                                name);
                sql.require(sequence.size() == 1);
                object.properties.putAll(sequence.getFirst().properties());
            } else {
                object.definition(
                        sql.scalar(
                                "SELECT DBMS_METADATA.GET_DDL(?,?,?) FROM dual",
                                kind,
                                name,
                                schema));
                if (kind.equals("FUNCTION") || kind.equals("PROCEDURE"))
                    parameters(sql, object, schema, name, null, null);
            }
            for (var dep :
                    sql.query(
                            "SELECT"
                                + " referenced_owner,referenced_name,referenced_type,referenced_link_name,dependency_type"
                                + " FROM dba_dependencies WHERE owner=? AND name=? AND type=? ORDER"
                                + " BY referenced_owner,referenced_name,referenced_type",
                            schema,
                            name,
                            r.s("kind")))
                object.dependencies.add(
                        new MetadataSnapshot.Dependency(
                                dep.s("referenced_owner")
                                        + "."
                                        + dep.s("referenced_name")
                                        + " ["
                                        + dep.s("referenced_type")
                                        + "]"
                                        + (dep.s("referenced_link_name") == null
                                                ? ""
                                                : "@" + dep.s("referenced_link_name")),
                                dep.s("dependency_type")));
            result.add(object);
        }
        for (var r :
                sql.query(
                        "SELECT object_name AS package_name,procedure_name AS name,subprogram_id"
                            + " FROM dba_procedures WHERE owner=? AND procedure_name IS NOT NULL"
                            + " ORDER BY object_name,procedure_name,subprogram_id",
                        schema)) {
            var params =
                    readParameters(
                            sql, schema, r.s("name"), r.s("package_name"), r.n("subprogram_id"));
            boolean function = params.stream().anyMatch(p -> p.ordinal() == 0);
            String signature =
                    params.stream()
                            .filter(p -> p.ordinal() > 0)
                            .map(p -> p.mode() + ":" + p.rawType())
                            .collect(Collectors.joining(","));
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(
                                    scope.catalog(),
                                    schema,
                                    function ? "FUNCTION" : "PROCEDURE",
                                    r.s("package_name") + "." + r.s("name"),
                                    signature));
            object.properties.put("package", r.s("package_name"));
            object.parameters.addAll(params);
            // Preserve the package specification as the authoritative declaration; do not invent a
            // standalone body.
            object.definition(
                    sql.scalar(
                            "SELECT DBMS_METADATA.GET_DDL('PACKAGE',?,?) FROM dual",
                            r.s("package_name"),
                            schema));
            object.dependencies.add(
                    new MetadataSnapshot.Dependency(schema + "." + r.s("package_name"), "PACKAGE"));
            result.add(object);
        }
        if (result.size() > scope.maxObjects())
            throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
        result.forEach(o -> TableDefinitions.generate(type(), o));
        return CatalogModels.snapshot(result);
    }

    private void columns(
            CatalogSql sql,
            CatalogModels.ObjectBuilder object,
            String schema,
            String name,
            boolean identityColumns)
            throws SQLException {
        for (var c :
                sql.query(
                        "SELECT c.column_name AS name,c.column_id AS ordinal,c.data_type AS"
                                + " raw_type,c.data_type_owner AS type_owner,c.data_length AS"
                                + " \"length\",c.data_precision AS \"precision\",c.data_scale AS"
                                + " \"scale\",c.nullable,c.data_default AS default_expr,"
                                // 11g has virtual columns but no identity-column catalog
                                // attributes.
                                + (identityColumns
                                        ? "c.identity_column"
                                        : "'NO' AS identity_column")
                                + ",vc.virtual_column,c.char_used,c.char_length,cc.comments AS"
                                + " \"comment\" FROM dba_tab_columns c JOIN dba_tab_cols vc ON"
                                + " vc.owner=c.owner AND vc.table_name=c.table_name AND"
                                + " vc.column_name=c.column_name LEFT JOIN dba_col_comments cc ON"
                                + " cc.owner=c.owner AND cc.table_name=c.table_name AND"
                                + " cc.column_name=c.column_name WHERE c.owner=? AND c.table_name=?"
                                + " ORDER BY c.column_id",
                        schema,
                        name)) {
            Map<String, String> props = new LinkedHashMap<>();
            if (c.s("type_owner") != null && !c.s("type_owner").isBlank())
                props.put("is_user_defined", "true");
            for (String key : List.of("virtual_column", "char_used", "char_length"))
                if (c.s(key) != null) props.put(key, c.s(key));
            String identity = c.s("identity_column");
            if ("YES".equals(identity)) {
                var rows =
                        sql.query(
                                "SELECT generation_type,identity_options FROM dba_tab_identity_cols"
                                        + " WHERE owner=? AND table_name=? AND column_name=?",
                                schema,
                                name,
                                c.s("name"));
                if (!rows.isEmpty()) {
                    identity = rows.getFirst().s("generation_type");
                    props.putAll(rows.getFirst().properties());
                }
            }
            object.columns.add(
                    new MetadataSnapshot.Column(
                            c.s("name"),
                            c.n("ordinal"),
                            c.s("raw_type"),
                            c.s("raw_type").equals("DATE")
                                    ? "DATETIME"
                                    : normalized(c.s("raw_type")),
                            c.number("length"),
                            c.integer("precision"),
                            c.integer("scale"),
                            c.yes("nullable"),
                            c.s("default_expr"),
                            identity,
                            c.s("comment"),
                            props));
        }
    }

    private void constraints(
            CatalogSql sql,
            CatalogModels.ObjectBuilder object,
            String catalog,
            String schema,
            String name)
            throws SQLException {
        for (var c :
                sql.query(
                        "SELECT c.constraint_name AS name,c.constraint_type AS"
                            + " kind,c.search_condition AS"
                            + " expression,c.r_owner,c.r_constraint_name,c.delete_rule,r.table_name"
                            + " AS ref_table FROM dba_constraints c LEFT JOIN dba_constraints r ON"
                            + " r.owner=c.r_owner AND r.constraint_name=c.r_constraint_name WHERE"
                            + " c.owner=? AND c.table_name=? AND c.constraint_type IN"
                            + " ('P','U','R','C') ORDER BY c.constraint_name",
                        schema,
                        name)) {
            List<MetadataSnapshot.ConstraintColumn> columns = new ArrayList<>();
            for (var col :
                    sql.query(
                            "SELECT c.position AS ordinal,c.column_name,r.column_name AS"
                                + " referenced_column_name FROM dba_cons_columns c LEFT JOIN"
                                + " dba_cons_columns r ON r.owner=? AND r.constraint_name=? AND"
                                + " r.position=c.position WHERE c.owner=? AND c.constraint_name=?"
                                + " ORDER BY c.position",
                            c.s("r_owner"),
                            c.s("r_constraint_name"),
                            schema,
                            c.s("name")))
                columns.add(
                        new MetadataSnapshot.ConstraintColumn(
                                col.n("ordinal"),
                                col.s("column_name"),
                                col.s("referenced_column_name")));
            String kind =
                    switch (c.s("kind")) {
                        case "P" -> "PRIMARY_KEY";
                        case "U" -> "UNIQUE";
                        case "R" -> "FOREIGN_KEY";
                        default -> "CHECK";
                    };
            object.constraints.add(
                    new MetadataSnapshot.Constraint(
                            c.s("name"),
                            kind,
                            c.s("expression"),
                            c.s("ref_table") == null
                                    ? null
                                    : new ObjectIdentity(
                                            catalog,
                                            c.s("r_owner"),
                                            "TABLE",
                                            c.s("ref_table"),
                                            null),
                            null,
                            c.s("delete_rule"),
                            columns));
        }
    }

    private void indexes(
            CatalogSql sql, CatalogModels.ObjectBuilder object, String schema, String name)
            throws SQLException {
        // LOB storage indexes are created by Oracle with their column, not standalone user indexes.
        for (var idx :
                sql.query(
                        "SELECT owner,index_name AS name,index_type AS"
                                + " method,uniqueness,status,visibility FROM dba_indexes WHERE"
                                + " table_owner=? AND table_name=? AND index_type<>'LOB' ORDER BY"
                                + " owner,index_name",
                        schema,
                        name)) {
            List<MetadataSnapshot.IndexColumn> columns = new ArrayList<>();
            for (var col :
                    sql.query(
                            "SELECT c.column_position AS ordinal,c.column_name,e.column_expression"
                                + " AS expression,c.descend AS direction FROM dba_ind_columns c"
                                + " LEFT JOIN dba_ind_expressions e ON e.index_owner=c.index_owner"
                                + " AND e.index_name=c.index_name AND"
                                + " e.column_position=c.column_position WHERE c.index_owner=? AND"
                                + " c.index_name=? ORDER BY c.column_position",
                            idx.s("owner"),
                            idx.s("name")))
                columns.add(
                        new MetadataSnapshot.IndexColumn(
                                col.n("ordinal"),
                                col.s("column_name"),
                                col.s("expression"),
                                col.s("direction"),
                                false));
            object.indexes.add(
                    new MetadataSnapshot.Index(
                            idx.s("name"),
                            "UNIQUE".equals(idx.s("uniqueness")),
                            idx.s("method"),
                            null,
                            Map.of("status", idx.s("status"), "visibility", idx.s("visibility")),
                            columns));
        }
    }

    private void parameters(
            CatalogSql sql,
            CatalogModels.ObjectBuilder object,
            String schema,
            String name,
            String pkg,
            Integer sub)
            throws SQLException {
        object.parameters.addAll(readParameters(sql, schema, name, pkg, sub));
    }

    private List<MetadataSnapshot.Parameter> readParameters(
            CatalogSql sql, String schema, String name, String pkg, Integer sub)
            throws SQLException {
        String query =
                "SELECT position AS ordinal,argument_name AS name,in_out AS \"mode\",data_type AS"
                        + " raw_type,type_owner,type_name,type_subname,defaulted,default_value AS"
                        + " default_expr FROM dba_arguments WHERE owner=? AND object_name=? AND"
                        + " data_level=0";
        Object[] args;
        if (pkg == null) {
            query += " AND package_name IS NULL";
            args = new Object[] {schema, name};
        } else {
            query += " AND package_name=? AND subprogram_id=?";
            args = new Object[] {schema, name, pkg, sub};
        }
        List<MetadataSnapshot.Parameter> result = new ArrayList<>();
        for (var p : sql.query(query + " ORDER BY sequence", args)) {
            String type = p.s("raw_type");
            if (p.s("type_name") != null)
                type =
                        p.s("type_owner")
                                + "."
                                + p.s("type_name")
                                + (p.s("type_subname") == null ? "" : "." + p.s("type_subname"));
            result.add(
                    new MetadataSnapshot.Parameter(
                            p.n("ordinal"),
                            p.s("name"),
                            p.n("ordinal") == 0 ? "RETURN" : p.s("mode").replace("/", ""),
                            type,
                            p.s("default_expr")));
        }
        return result;
    }
}
