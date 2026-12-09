# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Verify module direction, migration parity, and repository resource boundaries."""
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
API = ROOT / "develop/api/idict"
manifest = json.loads((ROOT / "document/reference/p0-baseline.json").read_text(encoding="utf-8"))
namespace = {"p": "http://maven.apache.org/POM/4.0.0"}
modules = manifest["modules"]
for module, expected in modules.items():
    tree = ET.parse(API / module / "pom.xml")
    actual = []
    for dependency in tree.findall("./p:dependencies/p:dependency", namespace):
        group = dependency.findtext("p:groupId", namespaces=namespace)
        artifact = dependency.findtext("p:artifactId", namespaces=namespace)
        if group == "com.ifielsc":
            actual.append(artifact)
    assert set(actual) == set(expected), f"Invalid dependency direction: {module}: {actual}"
    for source in (API / module / "src").rglob("*.java"):
        text = source.read_text(encoding="utf-8")
        assert "SPDX-License-Identifier: MIT" in text, f"Missing header: {source}"
        assert not re.search(r"^import [^;]*\*;", text, re.M), f"Wildcard import: {source}"
        if module in ("idict-common", "idict-contract", "idict-spi"):
            assert not re.search(r"^import (org.apache.ibatis|org.mybatis|cn.dev33|org.sqlite)", text, re.M)
vendors = ["sqlite", "mysql", "oracle", "sqlserver", "postgresql"]
models = []
for vendor in vendors:
    folder = API / "idict-starter/src/main/resources/db/release" / vendor
    assert sorted(p.name for p in folder.glob("*.sql")) == [
        "V1__platform_baseline.sql", "V2__business_update_text.sql"
    ], f"Release migration versions differ: {vendor}"
    sql = (folder / "V1__platform_baseline.sql").read_text(encoding="utf-8")
    tables = set(re.findall(r"CREATE TABLE (ifd_[a-z_]+)", sql))
    models.append(tables)
    assert len(tables) == 31
    assert not re.search(r"^(ALTER|DROP|UPDATE|DELETE)\b", sql, re.M)
    assert "INSERT INTO ifd_user(" not in sql and "password_hash" in sql
    assert all(name in sql for name in ("account_mode", "visible_to_users", "field_pair_set", "actor_name", "target_name", "ifd_instance_guard"))
    assert all(name not in sql for name in ("ifd_sample_mapping", "default_target_schema", "connection_mode", "extensions"))
    assert "VALUES('export',1)" in sql
assert all(model == models[0] for model in models)
for source in list(API.glob("*/src/main/**/*.java")) + list(API.glob("*/src/main/**/*.yml")):
    text = source.read_text(encoding="utf-8")
    assert not re.search(r"clearBeforeSync|fullSync|ZoneOffset.UTC|Instant.now\(", text), source
assert not (ROOT / "runtime").exists(), "Runtime resources must remain outside source"
print("PASS: nine-module DAG, frozen five-vendor V1 baseline plus V2 parity, MIT headers and runtime boundaries")
