// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict.connector.catalog;

import static com.ifielsc.idict.connector.catalog.CatalogModels.normalized;

import com.ifielsc.idict.connector.IdentifierQuoter;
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
import java.util.Locale;
import java.util.Map;

public final class MySqlMetadataReader implements MetadataReader {
    @Override
    public DatabaseType type() {
        return DatabaseType.MYSQL;
    }

    @Override
    public MetadataSnapshot read(Connection connection, ReadScope scope) throws SQLException {
        if (connection.getMetaData().getDatabaseMajorVersion() < 8)
            throw new CollectionException("SOURCE_UNSUPPORTED");
        CatalogSql sql = new CatalogSql(connection, scope);
        String schema = scope.schema();
        sql.require(schema.equals(scope.catalog()));
        sql.require(
                "1"
                        .equals(
                                sql.scalar(
                                        "SELECT count(*) FROM information_schema.schemata WHERE"
                                                + " schema_name=?",
                                        schema)));
        // Require direct schema-wide visibility. Object-only or inherited-role grants cannot prove
        // completeness.
        String quoted =
                IdentifierQuoter.quote(DatabaseType.MYSQL, schema).toUpperCase(Locale.ROOT) + ".*";
        boolean select = false, view = false, trigger = false, routine = false;
        for (var row : sql.query("SHOW GRANTS")) {
            String grant = row.properties().values().iterator().next().toUpperCase(Locale.ROOT);
            int on = grant.indexOf(" ON ");
            int to = grant.indexOf(" TO ");
            if (on < 0 || to < 0) continue;
            String target = grant.substring(on + 4, to);
            String privileges = grant.substring(6, on);
            boolean global = target.equals("*.*");
            boolean relevant = global || target.equals(quoted);
            if (relevant) {
                boolean all = privileges.contains("ALL PRIVILEGES");
                select |= all || List.of(privileges.split(", ")).contains("SELECT");
                view |= all || privileges.contains("SHOW VIEW");
                trigger |= all || privileges.contains("TRIGGER");
            }
            if (global)
                routine |=
                        privileges.contains("SHOW_ROUTINE")
                                || privileges.contains("ALL PRIVILEGES")
                                || List.of(privileges.split(", ")).contains("SELECT");
        }
        sql.require(select && view && trigger && routine);
        List<CatalogModels.ObjectBuilder> result = new ArrayList<>();
        for (var table :
                sql.query(
                        "SELECT table_name AS name,table_type AS kind,table_comment AS"
                            + " comment,engine,table_collation FROM information_schema.tables WHERE"
                            + " table_schema=? AND table_type IN ('BASE TABLE','VIEW') ORDER BY"
                            + " table_name",
                        schema)) {
            String name = table.s("name");
            boolean isView = table.s("kind").equals("VIEW");
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(
                                    schema, schema, isView ? "VIEW" : "TABLE", name, null));
            object.comment = table.s("comment");
            if (!isView) {
                var ddl =
                        sql.query(
                                "SHOW CREATE TABLE "
                                        + IdentifierQuoter.quote(type(), schema)
                                        + "."
                                        + IdentifierQuoter.quote(type(), name));
                sql.require(ddl.size() == 1);
                object.definition(
                        TableDefinitions.stableMysqlDefinition(ddl.getFirst().s("create table")));
                object.properties.put("definitionOrigin", "SOURCE");
                object.properties.put("definitionCounterOmitted", "true");
                if (table.s("engine") != null) object.properties.put("engine", table.s("engine"));
                if (table.s("table_collation") != null)
                    object.properties.put("collation", table.s("table_collation"));
            } else
                object.definition(
                        sql.scalar(
                                "SELECT view_definition FROM information_schema.views WHERE"
                                        + " table_schema=? AND table_name=?",
                                schema,
                                name));
            for (var c :
                    sql.query(
                            "SELECT column_name AS name,ordinal_position AS ordinal,column_type AS"
                                + " raw_type,character_maximum_length AS length,numeric_precision"
                                + " AS precision_value,numeric_scale AS scale,is_nullable AS"
                                + " nullable,column_default AS default_expr,extra AS"
                                + " identity_expr,column_comment AS"
                                + " comment,generation_expression,character_set_name,collation_name,datetime_precision"
                                + " FROM information_schema.columns WHERE table_schema=? AND"
                                + " table_name=? ORDER BY ordinal_position",
                            schema,
                            name)) {
                Map<String, String> properties = new java.util.LinkedHashMap<>();
                for (String key :
                        List.of(
                                "generation_expression",
                                "character_set_name",
                                "collation_name",
                                "datetime_precision"))
                    if (c.s(key) != null) properties.put(key, c.s(key));
                object.columns.add(
                        new MetadataSnapshot.Column(
                                c.s("name"),
                                c.n("ordinal"),
                                c.s("raw_type"),
                                normalized(c.s("raw_type")),
                                c.number("length"),
                                c.integer("precision_value"),
                                c.integer("scale"),
                                c.yes("nullable"),
                                c.s("default_expr"),
                                c.s("identity_expr"),
                                c.s("comment"),
                                properties));
            }
            for (var c :
                    sql.query(
                            "SELECT t.constraint_name AS name,t.constraint_type AS"
                                + " kind,ch.check_clause AS expression,r.update_rule,r.delete_rule"
                                + " FROM information_schema.table_constraints t LEFT JOIN"
                                + " information_schema.check_constraints ch ON"
                                + " ch.constraint_schema=t.constraint_schema AND"
                                + " ch.constraint_name=t.constraint_name AND"
                                + " t.constraint_type='CHECK' LEFT JOIN"
                                + " information_schema.referential_constraints r ON"
                                + " r.constraint_schema=t.constraint_schema AND"
                                + " r.constraint_name=t.constraint_name AND"
                                + " r.table_name=t.table_name WHERE t.table_schema=? AND"
                                + " t.table_name=? ORDER BY t.constraint_name",
                            schema,
                            name)) {
                List<MetadataSnapshot.ConstraintColumn> columns = new ArrayList<>();
                ObjectIdentity reference = null;
                for (var col :
                        sql.query(
                                "SELECT ordinal_position AS"
                                    + " ordinal,column_name,referenced_table_schema,referenced_table_name,referenced_column_name"
                                    + " FROM information_schema.key_column_usage WHERE"
                                    + " table_schema=? AND table_name=? AND constraint_name=? ORDER"
                                    + " BY ordinal_position",
                                schema,
                                name,
                                c.s("name"))) {
                    columns.add(
                            new MetadataSnapshot.ConstraintColumn(
                                    col.n("ordinal"),
                                    col.s("column_name"),
                                    col.s("referenced_column_name")));
                    if (col.s("referenced_table_name") != null)
                        reference =
                                new ObjectIdentity(
                                        col.s("referenced_table_schema"),
                                        col.s("referenced_table_schema"),
                                        "TABLE",
                                        col.s("referenced_table_name"),
                                        null);
                }
                object.constraints.add(
                        new MetadataSnapshot.Constraint(
                                c.s("name"),
                                c.s("kind").replace(' ', '_'),
                                c.s("expression"),
                                reference,
                                c.s("update_rule"),
                                c.s("delete_rule"),
                                columns));
            }
            Map<String, List<CatalogSql.Row>> indexes = new java.util.TreeMap<>();
            for (var idx :
                    sql.query(
                            "SELECT index_name AS name,non_unique,index_type,seq_in_index AS"
                                + " ordinal,column_name,expression,collation,is_visible,sub_part"
                                + " FROM information_schema.statistics WHERE table_schema=? AND"
                                + " table_name=? ORDER BY index_name,seq_in_index",
                            schema,
                            name))
                indexes.computeIfAbsent(idx.s("name"), k -> new ArrayList<>()).add(idx);
            for (var entry : indexes.entrySet()) {
                var first = entry.getValue().getFirst();
                List<MetadataSnapshot.IndexColumn> columns = new ArrayList<>();
                Map<String, String> properties = new java.util.LinkedHashMap<>();
                properties.put("visible", first.s("is_visible"));
                for (var idx : entry.getValue()) {
                    columns.add(
                            new MetadataSnapshot.IndexColumn(
                                    idx.n("ordinal"),
                                    idx.s("column_name"),
                                    idx.s("expression"),
                                    "D".equals(idx.s("collation")) ? "DESC" : "ASC",
                                    false));
                    if (idx.s("sub_part") != null)
                        properties.put("prefixLength." + idx.n("ordinal"), idx.s("sub_part"));
                }
                object.indexes.add(
                        new MetadataSnapshot.Index(
                                entry.getKey(),
                                !first.yes("non_unique"),
                                first.s("index_type"),
                                null,
                                properties,
                                columns));
            }
            // MySQL does not expose a complete portable dependency catalog for stored bodies.
            if (isView)
                object.dependencies.add(new MetadataSnapshot.Dependency("UNKNOWN", "UNKNOWN"));
            result.add(object);
        }
        for (var r :
                sql.query(
                        "SELECT routine_name AS name,routine_type AS kind,routine_definition AS"
                            + " definition,routine_comment AS"
                            + " comment,specific_name,sql_data_access,security_type,dtd_identifier"
                            + " AS return_type FROM information_schema.routines WHERE"
                            + " routine_schema=? ORDER BY routine_type,routine_name",
                        schema)) {
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(schema, schema, r.s("kind"), r.s("name"), null));
            object.comment = r.s("comment");
            object.definition(r.s("definition"));
            object.properties.put("sqlDataAccess", r.s("sql_data_access"));
            object.properties.put("securityType", r.s("security_type"));
            for (var p :
                    sql.query(
                            "SELECT ordinal_position AS ordinal,parameter_name AS"
                                    + " name,parameter_mode AS mode,dtd_identifier AS raw_type FROM"
                                    + " information_schema.parameters WHERE specific_schema=? AND"
                                    + " specific_name=? ORDER BY ordinal_position",
                            schema,
                            r.s("specific_name")))
                object.parameters.add(
                        new MetadataSnapshot.Parameter(
                                p.n("ordinal"),
                                p.s("name"),
                                p.n("ordinal") == 0 ? "RETURN" : p.s("mode"),
                                p.s("raw_type"),
                                null));
            object.dependencies.add(new MetadataSnapshot.Dependency("UNKNOWN", "UNKNOWN"));
            result.add(object);
        }
        for (var r :
                sql.query(
                        "SELECT trigger_name AS name,event_object_table AS"
                            + " table_name,action_statement AS"
                            + " definition,action_timing,event_manipulation,action_orientation,action_condition,action_order"
                            + " FROM information_schema.triggers WHERE trigger_schema=? ORDER BY"
                            + " trigger_name",
                        schema)) {
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(schema, schema, "TRIGGER", r.s("name"), null));
            object.definition(r.s("definition"));
            for (String key :
                    List.of(
                            "table_name",
                            "action_timing",
                            "event_manipulation",
                            "action_orientation",
                            "action_condition",
                            "action_order"))
                if (r.s(key) != null) object.properties.put(key, r.s(key));
            object.dependencies.add(
                    new MetadataSnapshot.Dependency(
                            schema + "." + r.s("table_name"), "TRIGGER_TABLE"));
            result.add(object);
        }
        if (result.size() > scope.maxObjects())
            throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
        return CatalogModels.snapshot(result);
    }
}
