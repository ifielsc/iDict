# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Summarize this run's executed evidence; switches are never evidence of success."""
import json
from pathlib import Path
import xml.etree.ElementTree as ET


def summarize(reports):
    reports = Path(reports)
    cases = []
    for path in sorted((reports / "java").glob("*/TEST-*.xml")):
        for case in ET.parse(path).getroot().iter("testcase"):
            outcome = "FAIL" if case.find("failure") is not None or case.find("error") is not None else (
                "SKIP" if case.find("skipped") is not None else "PASS")
            cases.append({"class": case.get("classname", ""), "name": case.get("name", ""), "result": outcome})

    def passed(class_name, method=None):
        return any(c["class"].rsplit(".", 1)[-1] == class_name and c["result"] == "PASS"
                   and (method is None or c["name"] == method) for c in cases)

    platforms = []
    if passed("FoundationIntegrationTest"):
        platforms.append("sqlite")
    oracle_core = passed("NativeOracleIntegrationTest", "platformAndReadOnlySourceUseOracle11gAcrossCorePaths")
    if oracle_core:
        platforms.append("oracle")
    source_methods = {"mysql": "mysqlReadsDefinitionsKeysAndOrderedPrefixIndexes",
                      "postgresql": "postgresReadsCompositeKeysOverloadsExpressionsAndCase"}
    sources = [vendor for vendor, method in source_methods.items() if passed("NativeMetadataTest", method)]
    if oracle_core:
        sources.append("oracle")

    pairs = []
    matrix_cases = [c for c in cases if c["class"].endswith(".NativeDdlMatrixTest")]
    # Pair files are emitted only after target creation and semantic checks. A stale/unsupported
    # JSON file cannot supply success without a completely passing executed matrix suite.
    matrix_pass = matrix_cases and all(c["result"] == "PASS" for c in matrix_cases)
    if matrix_pass:
        for path in sorted((reports / "java/ddl").glob("*.json")):
            data = json.loads(path.read_text(encoding="utf-8"))
            if data.get("status") == "PASS" and data.get("source") and data.get("target"):
                pairs.append({k: data.get(k) for k in ("source", "target", "sourceVersion", "targetVersion", "status")})
    unique = {(p["source"], p["target"]): p for p in pairs}
    failures = sum(c["result"] == "FAIL" for c in cases)
    return {
        "java_tests": sum(c["result"] == "PASS" for c in cases),
        "java_skipped": sum(c["result"] == "SKIP" for c in cases),
        "java_failed": failures,
        "result": "FAIL" if failures else "PASS" if any(c["result"] == "PASS" for c in cases) else "NOT_RUN",
        "real_platforms_tested": platforms,
        "platform_scope": "Executed test paths only; this is not the P6 platform/source matrix",
        "real_sources_tested": sources,
        "ddl_real_pairs": len(unique),
        "ddl_pair_evidence": list(unique.values()),
        "ddl_scope": "Declared conversion subset only; skipped/unsupported conversions are not successful pairs",
        "unexecuted": "NOT_RUN",
    }
