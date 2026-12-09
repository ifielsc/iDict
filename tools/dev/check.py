# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Repeatable engineering gate. Runtime configuration and reports stay outside the source tree."""
import argparse
import gzip
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import zipfile
from evidence import summarize

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from idict_version import product_version
VERSION = product_version(ROOT)
API = ROOT / "develop/api/idict"
WEB = ROOT / "develop/web/idict"
parser = argparse.ArgumentParser()
parser.add_argument("--env", required=True)
parser.add_argument("--run", default="verify-001")
parser.add_argument("--milestone", default="P5", help="Label for this verification report")
parser.add_argument("--format", action="store_true", help="Apply Java formatting instead of only checking")
parser.add_argument("--source-fixtures", action="store_true", help="Test registered MySQL/PostgreSQL and isolated Redis fixtures in this environment")
parser.add_argument("--ddl-fixtures", action="store_true", help="Test sixteen DDL pairs on registered four-engine synthetic resources (requires --source-fixtures)")
args = parser.parse_args()
if args.ddl_fixtures and not args.source_fixtures:
    parser.error("--ddl-fixtures requires --source-fixtures")
for value in (args.env, args.run):
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]*", value):
        parser.error("Environment and run IDs must start with a letter/digit and contain letters, digits, dots, hyphens or underscores")
runtime = ROOT.parent / "runtime" / args.env
if not (runtime / "resources.md").is_file():
    parser.error("Register or initialize the environment before running checks")
reports = runtime / "runs" / args.run / "reports"
temporary = runtime / "runs" / args.run / "temp"
if reports.exists() and any(reports.iterdir()):
    parser.error("Use a fresh run ID; previous reports must not be mixed with this execution")
reports.mkdir(parents=True, exist_ok=True)
temporary.mkdir(parents=True, exist_ok=True)
tools_file = runtime / "config/toolchain.json"
tools = json.loads(tools_file.read_text(encoding="utf-8")) if tools_file.exists() else {}

def command(name, fallback):
    return tools.get(name) or os.environ.get("IDICT_" + name.upper()) or shutil.which(fallback) or fallback

def run(label, command, cwd=ROOT):
    print(label, flush=True)
    with (reports / (label + ".log")).open("w", encoding="utf-8") as log:
        result = subprocess.run([str(value) for value in command], cwd=cwd, stdout=log, stderr=subprocess.STDOUT, encoding="utf-8")
    if result.returncode:
        (reports / "gate.json").write_text(json.dumps({"milestone": args.milestone, "result": "FAIL", "failed_check": label}, indent=2) + "\n", encoding="utf-8")
        print(f"FAILED: {label}. See {reports / (label + '.log')}", file=sys.stderr)
        raise SystemExit(result.returncode)

run("documents", [sys.executable, ROOT / "tools/docs/check.py"])
run("structure", [sys.executable, ROOT / "tools/dev/structure.py"])
run("version", [sys.executable, ROOT / "tools/version/check.py"])
formatter = tools.get("java_formatter") or os.environ.get("IDICT_JAVA_FORMATTER")
if not formatter or not Path(formatter).is_file():
    parser.error("Configure java_formatter in external config/toolchain.json (google-java-format 1.24.0 all-deps)")
java_files = sorted(str(path) for path in API.glob("*/src/**/*.java"))
for offset in range(0, len(java_files), 35):
    run(f"java-format-{offset // 35 + 1:02}", [command("java", "java"), "-jar", formatter, "--aosp",
        *(["--replace"] if args.format else ["--dry-run", "--set-exit-if-changed"]), *java_files[offset:offset + 35]])
pnpm = command("pnpm", "pnpm")
run("web-install", [pnpm, "install", "--frozen-lockfile"], WEB)
run("web-check", [pnpm, "check"], WEB)
query_drafts = temporary / "portal-query-drafts.tsv"
run("portal-query-contract", [command("node", "node"), ROOT / "tools/dev/portal-query-fixtures.mjs", query_drafts])
# Only generated static resources are replaced; source resources are never modified.
static = (API / "idict-starter/target/classes/static").resolve()
expected = (API / "idict-starter/target").resolve()
if not static.is_relative_to(expected):
    raise RuntimeError("Invalid generated resource target")
if static.exists():
    shutil.rmtree(static)
shutil.copytree(WEB / "dist", static)
maven = [command("maven", "mvn")]
if tools.get("maven_settings"):
    maven.extend(["-s", tools["maven_settings"]])
run("java-verify", [*maven, "-B", "-ntp", f"-Didict.testRoot={temporary.as_posix()}",
                   f"-Didict.portalQueryDrafts={query_drafts.as_posix()}",
                   *([f"-Didict.fixtureRoot={runtime.as_posix()}"] if args.source_fixtures else []),
                   *([f"-Didict.ddlRoot={runtime.as_posix()}"] if args.ddl_fixtures else []),
                   *([f"-Didict.test.word-engine={tools['word_engine']}"] if tools.get("word_engine") else []),
                   f"-Didict.reportRoot={(reports / 'java').as_posix()}", "verify"], API)
artifact = API / f"idict-starter/target/idict-starter-{VERSION}.jar"
with zipfile.ZipFile(artifact) as archive:
    entries = archive.namelist()
    if "BOOT-INF/classes/static/index.html" not in entries:
        raise RuntimeError("Packaged frontend is missing")
    libraries = sorted(name.rsplit("/", 1)[-1] for name in entries if name.startswith("BOOT-INF/lib/") and name.endswith(".jar"))
(reports / "runtime-libraries.json").write_text(json.dumps(libraries, indent=2) + "\n", encoding="utf-8")
# Entry budget covers the entire initial JS, excluding lazy routes. Raw gzip is reproducible.
scripts = list((WEB / "dist/assets").glob("index-*.js"))
initial_gzip = sum(len(gzip.compress(path.read_bytes(), mtime=0)) for path in scripts)
if initial_gzip > 250_000:
    raise RuntimeError(f"Initial JS exceeds 250 kB gzip budget: {initial_gzip}")
summary = {**summarize(reports), "milestone": args.milestone,
           "initial_js_gzip_bytes": initial_gzip, "artifact": str(artifact),
           "browser": "NOT_RUN: separate browser report required"}
if summary["result"] != "PASS":
    raise RuntimeError("Executed Java evidence is missing or contains failures")
(reports / "gate.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
print(f"{args.milestone} gate passed. Reports: {reports}")

