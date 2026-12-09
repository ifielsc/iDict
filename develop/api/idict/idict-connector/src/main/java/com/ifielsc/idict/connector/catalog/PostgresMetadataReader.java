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
import java.util.Set;

public final class PostgresMetadataReader implements MetadataReader {
    @Override
    public DatabaseType type() {
        return DatabaseType.POSTGRESQL;
    }

    @Override
    public MetadataSnapshot read(Connection connection, ReadScope scope) throws SQLException {
        if (connection.getMetaData().getDatabaseMajorVersion() < 12)
            throw new CollectionException("SOURCE_UNSUPPORTED");
        CatalogSql sql = new CatalogSql(connection, scope);
        String catalog = sql.scalar("SELECT current_database()");
        sql.require(catalog.equals(scope.catalog()));
        sql.require(
                "1"
                        .equals(
                                sql.scalar(
                                        "SELECT count(*) FROM pg_catalog.pg_namespace WHERE"
                                            + " nspname=? AND has_schema_privilege(oid,'USAGE')",
                                        scope.schema())));
        List<CatalogModels.ObjectBuilder> result = new ArrayList<>();
        var relations =
                sql.query(
                        "SELECT c.oid::text AS id,c.relname AS name,c.relkind::text AS"
                                + " kind,obj_description(c.oid,'pg_class') AS comment FROM"
                                + " pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON"
                                + " n.oid=c.relnamespace WHERE n.nspname=? AND c.relkind IN"
                                + " ('r','p','v','m','S','f') ORDER BY c.relname",
                        scope.schema());
        for (var r : relations) {
            String kind =
                    switch (r.s("kind")) {
                        case "v" -> "VIEW";
                        case "m" -> "MATERIALIZED_VIEW";
                        case "S" -> "SEQUENCE";
                        default -> "TABLE";
                    };
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(catalog, scope.schema(), kind, r.s("name"), null));
            result.add(object);
            object.comment = r.s("comment");
            object.properties.put("relationKind", r.s("kind"));
            long oid = r.number("id");
            if (kind.equals("VIEW") || kind.equals("MATERIALIZED_VIEW"))
                object.definition(
                        sql.scalar("SELECT pg_catalog.pg_get_viewdef(?::oid,false)", oid));
            if (kind.equals("SEQUENCE")) {
                for (var s :
                        sql.query(
                                "SELECT format_type(seqtypid,NULL) AS"
                                    + " data_type,seqstart,seqincrement,seqmax,seqmin,seqcache,seqcycle"
                                    + " FROM pg_catalog.pg_sequence WHERE seqrelid=?::oid",
                                oid)) object.properties.putAll(s.properties());
                var p = object.properties;
                object.definition(
                        "CREATE SEQUENCE "
                                + quoted(scope.schema())
                                + "."
                                + quoted(r.s("name"))
                                + " AS "
                                + p.get("data_type")
                                + " INCREMENT BY "
                                + p.get("seqincrement")
                                + " MINVALUE "
                                + p.get("seqmin")
                                + " MAXVALUE "
                                + p.get("seqmax")
                                + " START WITH "
                                + p.get("seqstart")
                                + " CACHE "
                                + p.get("seqcache")
                                + (Set.of("true", "t").contains(p.get("seqcycle"))
                                        ? " CYCLE"
                                        : " NO CYCLE")
                                + ";");
                object.properties.put("definitionOrigin", "GENERATED");
                continue;
            }
            for (var c :
                    sql.query(
                            "SELECT a.attname AS name,a.attnum AS"
                                + " ordinal,format_type(a.atttypid,a.atttypmod) AS raw_type,"
                                + " (t.typtype<>'b' OR t.typnamespace<>'pg_catalog'::regnamespace)"
                                + " AS is_user_defined,CASE WHEN t.typname IN ('varchar','bpchar')"
                                + " AND a.atttypmod>=4 THEN a.atttypmod-4 END AS length,CASE WHEN"
                                + " t.typname='numeric' AND a.atttypmod>=4 THEN"
                                + " ((a.atttypmod-4)>>16)&65535 END AS precision,CASE WHEN"
                                + " t.typname='numeric' AND a.atttypmod>=4 THEN"
                                + " (((a.atttypmod-4)&2047)#1024)-1024 END AS scale,NOT"
                                + " a.attnotnull AS nullable,pg_get_expr(d.adbin,d.adrelid) AS"
                                + " default_expr,a.attidentity::text AS"
                                + " identity_expr,a.attgenerated::text AS"
                                + " generated,col_description(a.attrelid,a.attnum) AS comment FROM"
                                + " pg_catalog.pg_attribute a JOIN pg_catalog.pg_type t ON"
                                + " t.oid=a.atttypid LEFT JOIN pg_catalog.pg_attrdef d ON"
                                + " d.adrelid=a.attrelid AND d.adnum=a.attnum WHERE"
                                + " a.attrelid=?::oid AND a.attnum>0 AND NOT a.attisdropped ORDER"
                                + " BY a.attnum",
                            oid))
                object.columns.add(
                        new MetadataSnapshot.Column(
                                c.s("name"),
                                c.n("ordinal"),
                                c.s("raw_type"),
                                normalized(c.s("raw_type")),
                                c.number("length"),
                                c.integer("precision"),
                                c.integer("scale"),
                                c.yes("nullable"),
                                c.s("default_expr"),
                                c.s("identity_expr"),
                                c.s("comment"),
                                columnProperties(sql, oid, c)));
            for (var c :
                    sql.query(
                            "SELECT c.oid::text AS id,c.conname AS name,c.contype::text AS"
                                + " kind,pg_get_constraintdef(c.oid,false) AS expression,n.nspname"
                                + " AS ref_schema,r.relname AS ref_name,c.confupdtype::text AS"
                                + " update_rule,c.confdeltype::text AS delete_rule FROM"
                                + " pg_catalog.pg_constraint c LEFT JOIN pg_catalog.pg_class r ON"
                                + " r.oid=c.confrelid LEFT JOIN pg_catalog.pg_namespace n ON"
                                + " n.oid=r.relnamespace WHERE c.conrelid=?::oid ORDER BY"
                                + " c.conname",
                            oid)) {
                List<MetadataSnapshot.ConstraintColumn> columns = new ArrayList<>();
                for (var col :
                        sql.query(
                                "SELECT k.ordinality AS ordinal,a.attname AS column_name,ra.attname"
                                    + " AS referenced_column_name FROM pg_catalog.pg_constraint c"
                                    + " CROSS JOIN LATERAL unnest(c.conkey) WITH ORDINALITY"
                                    + " k(attnum,ordinality) LEFT JOIN pg_catalog.pg_attribute a ON"
                                    + " a.attrelid=c.conrelid AND a.attnum=k.attnum LEFT JOIN"
                                    + " pg_catalog.pg_attribute ra ON ra.attrelid=c.confrelid AND"
                                    + " ra.attnum=c.confkey[k.ordinality] WHERE c.oid=?::oid ORDER"
                                    + " BY k.ordinality",
                                c.number("id")))
                    columns.add(
                            new MetadataSnapshot.ConstraintColumn(
                                    col.n("ordinal"),
                                    col.s("column_name"),
                                    col.s("referenced_column_name")));
                String constraintKind =
                        switch (c.s("kind")) {
                            case "p" -> "PRIMARY_KEY";
                            case "u" -> "UNIQUE";
                            case "f" -> "FOREIGN_KEY";
                            case "c" -> "CHECK";
                            case "n" -> "NOT_NULL";
                            case "x" -> "EXCLUSION";
                            default -> "OTHER";
                        };
                object.constraints.add(
                        new MetadataSnapshot.Constraint(
                                c.s("name"),
                                constraintKind,
                                c.s("expression"),
                                c.s("ref_name") == null
                                        ? null
                                        : new ObjectIdentity(
                                                catalog,
                                                c.s("ref_schema"),
                                                "TABLE",
                                                c.s("ref_name"),
                                                null),
                                action(c.s("update_rule")),
                                action(c.s("delete_rule")),
                                columns));
            }
            for (var idx :
                    sql.query(
                            "SELECT i.indexrelid::text AS id,c.relname AS name,i.indisunique AS"
                                + " unique_flag,am.amname AS"
                                + " method,pg_get_expr(i.indpred,i.indrelid) AS"
                                + " predicate,i.indnkeyatts AS key_count,i.indnatts AS"
                                + " total_count,i.indisvalid AS valid,pg_get_indexdef(i.indexrelid)"
                                + " AS definition, EXISTS (SELECT 1 FROM pg_catalog.pg_constraint k"
                                + " WHERE k.conindid=i.indexrelid AND k.contype IN ('p','u','x'))"
                                + " AS constraint_owned FROM pg_catalog.pg_index i JOIN"
                                + " pg_catalog.pg_class c ON c.oid=i.indexrelid JOIN"
                                + " pg_catalog.pg_am am ON am.oid=c.relam WHERE i.indrelid=?::oid"
                                + " ORDER BY c.relname",
                            oid)) {
                List<MetadataSnapshot.IndexColumn> columns = new ArrayList<>();
                for (var col :
                        sql.query(
                                "SELECT s.n AS ordinal,a.attname AS"
                                    + " column_name,pg_get_indexdef(i.indexrelid,s.n,false) AS"
                                    + " expression,CASE WHEN (i.indoption[s.n-1]&1)=1 THEN 'DESC'"
                                    + " ELSE 'ASC' END AS direction FROM pg_catalog.pg_index i"
                                    + " CROSS JOIN LATERAL generate_series(1,i.indnatts) s(n) LEFT"
                                    + " JOIN pg_catalog.pg_attribute a ON a.attrelid=i.indrelid AND"
                                    + " a.attnum=i.indkey[s.n-1] WHERE i.indexrelid=?::oid ORDER BY"
                                    + " s.n",
                                idx.number("id")))
                    columns.add(
                            new MetadataSnapshot.IndexColumn(
                                    col.n("ordinal"),
                                    col.s("column_name"),
                                    col.s("expression"),
                                    col.s("direction"),
                                    col.n("ordinal") > idx.n("key_count")));
                object.indexes.add(
                        new MetadataSnapshot.Index(
                                idx.s("name"),
                                idx.yes("unique_flag"),
                                idx.s("method"),
                                idx.s("predicate"),
                                Map.of(
                                        "valid",
                                        idx.s("valid"),
                                        "definition",
                                        idx.s("definition"),
                                        "constraintOwned",
                                        Boolean.toString(idx.yes("constraint_owned"))),
                                columns));
            }
            for (var dep :
                    sql.query(
                            "SELECT DISTINCT n.nspname AS schema_name,c.relname AS object_name FROM"
                                + " pg_catalog.pg_depend d JOIN pg_catalog.pg_rewrite r ON"
                                + " r.oid=d.objid JOIN pg_catalog.pg_class c ON c.oid=d.refobjid"
                                + " JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace WHERE"
                                + " r.ev_class=?::oid AND d.refclassid='pg_class'::regclass AND"
                                + " c.oid<>r.ev_class ORDER BY n.nspname,c.relname",
                            oid))
                object.dependencies.add(
                        new MetadataSnapshot.Dependency(
                                catalog + "." + dep.s("schema_name") + "." + dep.s("object_name"),
                                "REFERENCE"));
        }
        for (var r :
                sql.query(
                        "SELECT p.oid::text AS id,p.proname AS name,p.prokind::text AS"
                                + " kind,pg_get_function_identity_arguments(p.oid) AS"
                                + " signature,pg_get_functiondef(p.oid) AS"
                                + " definition,obj_description(p.oid,'pg_proc') AS"
                                + " comment,pg_get_function_arguments(p.oid) AS arguments FROM"
                                + " pg_catalog.pg_proc p JOIN pg_catalog.pg_namespace n ON"
                                + " n.oid=p.pronamespace WHERE n.nspname=? AND p.prokind IN"
                                + " ('f','p','w') ORDER BY"
                                + " p.proname,pg_get_function_identity_arguments(p.oid)",
                        scope.schema())) {
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(
                                    catalog,
                                    scope.schema(),
                                    r.s("kind").equals("p") ? "PROCEDURE" : "FUNCTION",
                                    r.s("name"),
                                    r.s("signature")));
            object.comment = r.s("comment");
            object.definition(r.s("definition"));
            object.properties.put("arguments", r.s("arguments"));
            for (var p :
                    sql.query(
                            "SELECT s.n AS ordinal,COALESCE(p.proargnames[s.n],'') AS"
                                + " name,COALESCE(p.proargmodes[s.n]::text,'i') AS"
                                + " mode,format_type((COALESCE(p.proallargtypes,p.proargtypes::oid[]))[s.n-1+array_lower(COALESCE(p.proallargtypes,p.proargtypes::oid[]),1)],NULL)"
                                + " AS raw_type FROM pg_catalog.pg_proc p CROSS JOIN LATERAL"
                                + " generate_series(1,cardinality(COALESCE(p.proallargtypes,p.proargtypes::oid[])))"
                                + " s(n) WHERE p.oid=?::oid ORDER BY s.n",
                            r.number("id")))
                object.parameters.add(
                        new MetadataSnapshot.Parameter(
                                p.n("ordinal"),
                                p.s("name"),
                                switch (p.s("mode")) {
                                    case "o" -> "OUT";
                                    case "b" -> "INOUT";
                                    case "v" -> "VARIADIC";
                                    case "t" -> "TABLE";
                                    default -> "IN";
                                },
                                p.s("raw_type"),
                                null));
            if (!r.s("kind").equals("p"))
                object.parameters.add(
                        new MetadataSnapshot.Parameter(
                                0,
                                null,
                                "RETURN",
                                sql.scalar("SELECT pg_get_function_result(?::oid)", r.number("id")),
                                null));
            result.add(object);
        }
        for (var r :
                sql.query(
                        "SELECT t.tgname AS name,c.relname AS"
                            + " table_name,pg_get_triggerdef(t.oid,false) AS"
                            + " definition,t.tgenabled::text AS enabled FROM pg_catalog.pg_trigger"
                            + " t JOIN pg_catalog.pg_class c ON c.oid=t.tgrelid JOIN"
                            + " pg_catalog.pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname=?"
                            + " AND NOT t.tgisinternal ORDER BY c.relname,t.tgname",
                        scope.schema())) {
            var object =
                    new CatalogModels.ObjectBuilder(
                            new ObjectIdentity(
                                    catalog,
                                    scope.schema(),
                                    "TRIGGER",
                                    r.s("name"),
                                    r.s("table_name")));
            object.definition(r.s("definition"));
            object.properties.put("table", r.s("table_name"));
            object.properties.put("enabled", r.s("enabled"));
            result.add(object);
        }
        if (result.size() > scope.maxObjects())
            throw new CollectionException("SOURCE_LIMIT_EXCEEDED");
        result.forEach(o -> TableDefinitions.generate(type(), o));
        return CatalogModels.snapshot(result);
    }

    private static String quoted(String name) {
        return com.ifielsc.idict.connector.IdentifierQuoter.quote(DatabaseType.POSTGRESQL, name);
    }

    private Map<String, String> columnProperties(CatalogSql sql, long oid, CatalogSql.Row column)
            throws SQLException {
        var result = new java.util.LinkedHashMap<String, String>();
        result.put("generated", column.s("generated"));
        if (column.yes("is_user_defined")) result.put("is_user_defined", "true");
        if ("money".equals(column.s("raw_type"))) {
            for (var row : sql.query("SELECT scale(0::money::numeric) AS money_scale"))
                result.put("money_scale", row.s("money_scale"));
        }
        for (var c :
                sql.query(
                        "SELECT CASE WHEN a.attcollation<>t.typcollation THEN"
                            + " quote_ident(n.nspname)||'.'||quote_ident(c.collname) END AS"
                            + " collation FROM pg_catalog.pg_attribute a JOIN pg_catalog.pg_type t"
                            + " ON t.oid=a.atttypid LEFT JOIN pg_catalog.pg_collation c ON"
                            + " c.oid=a.attcollation LEFT JOIN pg_catalog.pg_namespace n ON"
                            + " n.oid=c.collnamespace WHERE a.attrelid=?::oid AND a.attname=?",
                        oid,
                        column.s("name")))
            if (c.s("collation") != null) result.put("collation", c.s("collation"));
        if (!column.s("identity_expr").isEmpty()) {
            for (var seq :
                    sql.query(
                            "SELECT"
                                + " s.seqstart,s.seqincrement,s.seqmin,s.seqmax,s.seqcache,s.seqcycle"
                                + " FROM pg_catalog.pg_sequence s JOIN pg_catalog.pg_depend d ON"
                                + " d.objid=s.seqrelid AND d.classid='pg_class'::regclass WHERE"
                                + " d.refobjid=?::oid AND d.refobjsubid=? AND d.deptype='i'",
                            oid,
                            column.n("ordinal")))
                result.put(
                        "identityOptions",
                        "START WITH "
                                + seq.s("seqstart")
                                + " INCREMENT BY "
                                + seq.s("seqincrement")
                                + " MINVALUE "
                                + seq.s("seqmin")
                                + " MAXVALUE "
                                + seq.s("seqmax")
                                + " CACHE "
                                + seq.s("seqcache")
                                + (seq.yes("seqcycle") ? " CYCLE" : " NO CYCLE"));
        }
        return result;
    }

    private String action(String value) {
        return switch (value) {
            case "a" -> "NO_ACTION";
            case "r" -> "RESTRICT";
            case "c" -> "CASCADE";
            case "n" -> "SET_NULL";
            case "d" -> "SET_DEFAULT";
            default -> null;
        };
    }
}
