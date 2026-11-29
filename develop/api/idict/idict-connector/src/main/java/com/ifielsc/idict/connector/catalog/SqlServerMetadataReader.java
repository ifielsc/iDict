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
import java.util.List;
import java.util.Map;

public final class SqlServerMetadataReader implements MetadataReader {
    @Override
    public DatabaseType type() {
        return DatabaseType.SQLSERVER;
    }

    @Override
    public MetadataSnapshot read(Connection connection, ReadScope scope) throws SQLException {
        if (connection.getMetaData().getDatabaseMajorVersion() < 13)
            throw new CollectionException("SOURCE_UNSUPPORTED");
        CatalogSql sql = new CatalogSql(connection, scope);
        String database = sql.scalar("SELECT DB_NAME()");
        sql.require(database.equals(scope.catalog()));
        sql.require(
                "1"
                        .equals(
                                sql.scalar(
                                        "SELECT HAS_PERMS_BY_NAME(DB_NAME(),'DATABASE','VIEW"
                                                + " DEFINITION')")));
        sql.require(
                "1"
                        .equals(
                                sql.scalar(
                                        "SELECT COUNT(*) FROM sys.schemas WHERE name=?",
                                        scope.schema())));
        // Explicit DENY can hide individual objects despite the database-wide grant.
        sql.require(
                "0"
                        .equals(
                                sql.scalar(
                                        "SELECT COUNT(*) FROM sys.database_permissions p JOIN"
                                                + " sys.database_principals r ON"
                                                + " r.principal_id=p.grantee_principal_id WHERE"
                                                + " p.state='D' AND p.permission_name IN ('VIEW"
                                                + " DEFINITION','CONTROL') AND"
                                                + " (r.principal_id=USER_ID() OR r.name='public' OR"
                                                + " IS_MEMBER(r.name)=1)")));
        List<CatalogModels.ObjectBuilder> result = new ArrayList<>();
        for (var r :
                sql.query(
                        "SELECT o.object_id AS id,o.name,o.type AS"
                            + " kind,CONVERT(nvarchar(max),ep.value) AS comment,m.definition FROM"
                            + " sys.objects o JOIN sys.schemas s ON s.schema_id=o.schema_id LEFT"
                            + " JOIN sys.sql_modules m ON m.object_id=o.object_id LEFT JOIN"
                            + " sys.extended_properties ep ON ep.class=1 AND"
                            + " ep.major_id=o.object_id AND ep.minor_id=0 AND"
                            + " ep.name='MS_Description' WHERE s.name=? AND o.is_ms_shipped=0 AND"
                            + " o.type IN ('U','V','TR','P','FN','IF','TF','FS','FT','PC','TA')"
                            + " ORDER BY o.type,o.name",
                        scope.schema())) {
            String type = r.s("kind").trim();
            String kind =
                    switch (type) {
                        case "U" -> "TABLE";
                        case "V" -> "VIEW";
                        case "TR", "TA" -> "TRIGGER";
                        case "P", "PC" -> "PROCEDURE";
                        default -> "FUNCTION";
                    };
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(database, scope.schema(), kind, r.s("name"), null));
            object.comment = r.s("comment");
            object.properties.put("nativeType", type);
            long oid = r.number("id");
            if (!kind.equals("TABLE")) object.definition(r.s("definition"));
            if (kind.equals("TABLE") || kind.equals("VIEW")) {
                for (var c :
                        sql.query(
                                "SELECT c.name,c.column_id AS ordinal,ty.name AS"
                                    + " raw_type,c.max_length AS length,c.precision AS"
                                    + " precision,c.scale AS scale,c.is_nullable AS"
                                    + " nullable,dc.definition AS default_expr,cc.definition AS"
                                    + " computed_expr,CONVERT(nvarchar(100),ic.seed_value) AS"
                                    + " seed_value,CONVERT(nvarchar(100),ic.increment_value) AS"
                                    + " increment_value,CONVERT(nvarchar(max),ep.value) AS"
                                    + " comment,c.collation_name,SCHEMA_NAME(ty.schema_id) AS"
                                    + " type_schema,ty.is_user_defined FROM sys.columns c JOIN"
                                    + " sys.types ty ON ty.user_type_id=c.user_type_id LEFT JOIN"
                                    + " sys.default_constraints dc ON"
                                    + " dc.object_id=c.default_object_id LEFT JOIN"
                                    + " sys.computed_columns cc ON cc.object_id=c.object_id AND"
                                    + " cc.column_id=c.column_id LEFT JOIN sys.identity_columns ic"
                                    + " ON ic.object_id=c.object_id AND ic.column_id=c.column_id"
                                    + " LEFT JOIN sys.extended_properties ep ON ep.class=1 AND"
                                    + " ep.major_id=c.object_id AND ep.minor_id=c.column_id AND"
                                    + " ep.name='MS_Description' WHERE c.object_id=? ORDER BY"
                                    + " c.column_id",
                                oid)) {
                    String raw = c.s("raw_type");
                    Map<String, String> props = new java.util.LinkedHashMap<>();
                    for (String key :
                            List.of(
                                    "computed_expr",
                                    "collation_name",
                                    "type_schema",
                                    "is_user_defined"))
                        if (c.s(key) != null) props.put(key, c.s(key));
                    String normal =
                            List.of("timestamp", "rowversion").contains(raw)
                                    ? "BINARY"
                                    : c.yes("is_user_defined") ? "UNKNOWN" : normalized(raw);
                    Long length = c.number("length");
                    if (length != null
                            && length >= 0
                            && (raw.equals("nvarchar") || raw.equals("nchar"))) length /= 2;
                    object.columns.add(
                            new MetadataSnapshot.Column(
                                    c.s("name"),
                                    c.n("ordinal"),
                                    raw,
                                    normal,
                                    length,
                                    c.integer("precision"),
                                    c.integer("scale"),
                                    c.yes("nullable"),
                                    c.s("default_expr"),
                                    c.s("seed_value") == null
                                            ? null
                                            : c.s("seed_value") + "," + c.s("increment_value"),
                                    c.s("comment"),
                                    props));
                }
                for (var c :
                        sql.query(
                                "SELECT name,definition FROM sys.check_constraints WHERE"
                                        + " parent_object_id=? ORDER BY name",
                                oid))
                    object.constraints.add(
                            new MetadataSnapshot.Constraint(
                                    c.s("name"),
                                    "CHECK",
                                    c.s("definition"),
                                    null,
                                    null,
                                    null,
                                    List.of()));
                for (var c :
                        sql.query(
                                "SELECT object_id AS id,name,type,unique_index_id FROM"
                                    + " sys.key_constraints WHERE parent_object_id=? ORDER BY name",
                                oid)) {
                    List<MetadataSnapshot.ConstraintColumn> columns = new ArrayList<>();
                    for (var col :
                            sql.query(
                                    "SELECT i.key_ordinal AS ordinal,c.name AS column_name FROM"
                                            + " sys.index_columns i JOIN sys.columns c ON"
                                            + " c.object_id=i.object_id AND c.column_id=i.column_id"
                                            + " WHERE i.object_id=? AND i.index_id=? AND"
                                            + " i.key_ordinal>0 ORDER BY i.key_ordinal",
                                    oid,
                                    c.n("unique_index_id")))
                        columns.add(
                                new MetadataSnapshot.ConstraintColumn(
                                        col.n("ordinal"), col.s("column_name"), null));
                    object.constraints.add(
                            new MetadataSnapshot.Constraint(
                                    c.s("name"),
                                    c.s("type").trim().equals("PK") ? "PRIMARY_KEY" : "UNIQUE",
                                    null,
                                    null,
                                    null,
                                    null,
                                    columns));
                }
                for (var c :
                        sql.query(
                                "SELECT f.object_id AS id,f.name,f.update_referential_action_desc"
                                    + " AS update_rule,f.delete_referential_action_desc AS"
                                    + " delete_rule,s.name AS ref_schema,r.name AS ref_name FROM"
                                    + " sys.foreign_keys f JOIN sys.objects r ON"
                                    + " r.object_id=f.referenced_object_id JOIN sys.schemas s ON"
                                    + " s.schema_id=r.schema_id WHERE f.parent_object_id=? ORDER BY"
                                    + " f.name",
                                oid)) {
                    List<MetadataSnapshot.ConstraintColumn> columns = new ArrayList<>();
                    for (var col :
                            sql.query(
                                    "SELECT f.constraint_column_id AS ordinal,c.name AS"
                                        + " column_name,r.name AS referenced_column_name FROM"
                                        + " sys.foreign_key_columns f JOIN sys.columns c ON"
                                        + " c.object_id=f.parent_object_id AND"
                                        + " c.column_id=f.parent_column_id JOIN sys.columns r ON"
                                        + " r.object_id=f.referenced_object_id AND"
                                        + " r.column_id=f.referenced_column_id WHERE"
                                        + " f.constraint_object_id=? ORDER BY"
                                        + " f.constraint_column_id",
                                    c.number("id")))
                        columns.add(
                                new MetadataSnapshot.ConstraintColumn(
                                        col.n("ordinal"),
                                        col.s("column_name"),
                                        col.s("referenced_column_name")));
                    object.constraints.add(
                            new MetadataSnapshot.Constraint(
                                    c.s("name"),
                                    "FOREIGN_KEY",
                                    null,
                                    new ObjectIdentity(
                                            database,
                                            c.s("ref_schema"),
                                            "TABLE",
                                            c.s("ref_name"),
                                            null),
                                    c.s("update_rule"),
                                    c.s("delete_rule"),
                                    columns));
                }
                for (var idx :
                        sql.query(
                                "SELECT index_id AS id,name,is_unique AS unique_flag,type_desc AS"
                                        + " method,filter_definition AS predicate,is_disabled FROM"
                                        + " sys.indexes WHERE object_id=? AND index_id>0 AND"
                                        + " is_hypothetical=0 ORDER BY name",
                                oid)) {
                    List<MetadataSnapshot.IndexColumn> columns = new ArrayList<>();
                    for (var col :
                            sql.query(
                                    "SELECT i.index_column_id AS ordinal,c.name AS"
                                        + " column_name,i.is_descending_key,i.is_included_column"
                                        + " FROM sys.index_columns i LEFT JOIN sys.columns c ON"
                                        + " c.object_id=i.object_id AND c.column_id=i.column_id"
                                        + " WHERE i.object_id=? AND i.index_id=? ORDER BY CASE WHEN"
                                        + " i.key_ordinal>0 THEN i.key_ordinal ELSE 32767"
                                        + " END,i.index_column_id",
                                    oid,
                                    idx.n("id")))
                        columns.add(
                                new MetadataSnapshot.IndexColumn(
                                        columns.size() + 1,
                                        col.s("column_name"),
                                        null,
                                        col.yes("is_descending_key") ? "DESC" : "ASC",
                                        col.yes("is_included_column")));
                    object.indexes.add(
                            new MetadataSnapshot.Index(
                                    idx.s("name"),
                                    idx.yes("unique_flag"),
                                    idx.s("method"),
                                    idx.s("predicate"),
                                    Map.of("disabled", idx.s("is_disabled")),
                                    columns));
                }
            } else if (kind.equals("FUNCTION") || kind.equals("PROCEDURE")) {
                for (var p :
                        sql.query(
                                "SELECT p.parameter_id AS ordinal,p.name,p.is_output,ty.name AS"
                                    + " raw_type,p.max_length,p.precision,p.scale,CONVERT(nvarchar(max),p.default_value)"
                                    + " AS default_expr FROM sys.parameters p JOIN sys.types ty ON"
                                    + " ty.user_type_id=p.user_type_id WHERE p.object_id=? ORDER BY"
                                    + " p.parameter_id",
                                oid))
                    object.parameters.add(
                            new MetadataSnapshot.Parameter(
                                    p.n("ordinal"),
                                    p.s("name"),
                                    p.n("ordinal") == 0
                                            ? "RETURN"
                                            : p.yes("is_output") ? "INOUT" : "IN",
                                    p.s("raw_type")
                                            + " [length="
                                            + p.s("max_length")
                                            + ",precision="
                                            + p.s("precision")
                                            + ",scale="
                                            + p.s("scale")
                                            + "]",
                                    p.s("default_expr")));
            }
            for (var dep :
                    sql.query(
                            "SELECT DISTINCT"
                                + " referenced_server_name,referenced_database_name,referenced_schema_name,referenced_entity_name,is_ambiguous"
                                + " FROM sys.sql_expression_dependencies WHERE referencing_id=?"
                                + " ORDER BY"
                                + " referenced_server_name,referenced_database_name,referenced_schema_name,referenced_entity_name",
                            oid))
                object.dependencies.add(
                        new MetadataSnapshot.Dependency(
                                String.join(
                                        ".",
                                        dep.s("referenced_server_name") == null
                                                ? ""
                                                : dep.s("referenced_server_name"),
                                        dep.s("referenced_database_name") == null
                                                ? database
                                                : dep.s("referenced_database_name"),
                                        dep.s("referenced_schema_name") == null
                                                ? "?"
                                                : dep.s("referenced_schema_name"),
                                        dep.s("referenced_entity_name") == null
                                                ? "?"
                                                : dep.s("referenced_entity_name")),
                                dep.yes("is_ambiguous") ? "UNKNOWN" : "REFERENCE"));
            result.add(object);
        }
        for (var s :
                sql.query(
                        "SELECT q.name,ty.name AS data_type,CONVERT(nvarchar(100),q.start_value) AS"
                            + " start_value,CONVERT(nvarchar(100),q.increment) AS"
                            + " increment_value,CONVERT(nvarchar(100),q.minimum_value) AS"
                            + " minimum_value,CONVERT(nvarchar(100),q.maximum_value) AS"
                            + " maximum_value,q.is_cycling,q.is_cached,q.cache_size FROM"
                            + " sys.sequences q JOIN sys.schemas s ON s.schema_id=q.schema_id JOIN"
                            + " sys.types ty ON ty.user_type_id=q.user_type_id WHERE s.name=? ORDER"
                            + " BY q.name",
                        scope.schema())) {
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(
                                    database, scope.schema(), "SEQUENCE", s.s("name"), null));
            object.properties.putAll(s.properties());
            result.add(object);
        }
        if (result.size() > scope.maxObjects())
            throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
        result.forEach(o -> TableDefinitions.generate(type(), o));
        return CatalogModels.snapshot(result);
    }
}
