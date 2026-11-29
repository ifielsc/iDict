-- Copyright (c) 2026 ifielsc
-- SPDX-License-Identifier: MIT
-- Synthetic objects only; execute as the fixture owner in the registered isolated database.
CREATE SCHEMA idict_fixture;
CREATE TYPE idict_fixture.mood AS ENUM ('ready','held');
CREATE TABLE idict_fixture.parent (tenant_id integer NOT NULL, id integer NOT NULL, display_name varchar(80), PRIMARY KEY(tenant_id,id));
COMMENT ON TABLE idict_fixture.parent IS '合成客户表';
COMMENT ON COLUMN idict_fixture.parent.display_name IS '显示名称';
CREATE TABLE idict_fixture.orders (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, tenant_id integer NOT NULL, parent_id integer NOT NULL, amount numeric(15,3) DEFAULT 0 CHECK(amount>=0), note text, status idict_fixture.mood, CONSTRAINT fk_orders_parent FOREIGN KEY(tenant_id,parent_id) REFERENCES idict_fixture.parent(tenant_id,id));
CREATE INDEX idx_orders_note ON idict_fixture.orders ((lower(note))) INCLUDE(amount) WHERE note IS NOT NULL;
CREATE TABLE idict_fixture."Quoted表" ("UserID" integer, "描述" text, dimensions integer[]);
CREATE VIEW idict_fixture.order_view AS SELECT id,amount,note FROM idict_fixture.orders;
CREATE FUNCTION idict_fixture.calculate(v integer) RETURNS integer LANGUAGE sql IMMUTABLE AS 'SELECT v+1';
CREATE FUNCTION idict_fixture.calculate(v text) RETURNS text LANGUAGE sql IMMUTABLE AS 'SELECT v || ''!''';
CREATE PROCEDURE idict_fixture.adjust(INOUT v integer) LANGUAGE plpgsql AS 'BEGIN v:=v+1; END';
CREATE FUNCTION idict_fixture.trigger_body() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RETURN NEW; END';
CREATE TRIGGER audit_row BEFORE INSERT ON idict_fixture.orders FOR EACH ROW EXECUTE FUNCTION idict_fixture.trigger_body();
CREATE TRIGGER audit_row BEFORE INSERT ON idict_fixture.parent FOR EACH ROW EXECUTE FUNCTION idict_fixture.trigger_body();
GRANT USAGE ON SCHEMA idict_fixture TO idict_reader;
GRANT SELECT ON ALL TABLES IN SCHEMA idict_fixture TO idict_reader;
ALTER DEFAULT PRIVILEGES IN SCHEMA idict_fixture GRANT SELECT ON TABLES TO idict_reader;

