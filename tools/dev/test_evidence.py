# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
import json
import os
from pathlib import Path
import tempfile
import unittest
from evidence import summarize


class EvidenceTest(unittest.TestCase):
    def test_empty_or_skipped_runs_never_inherit_platforms_or_pairs(self):
        with tempfile.TemporaryDirectory(dir=os.environ["IDICT_TEST_ROOT"]) as folder:
            root = Path(folder)
            self.assertEqual(summarize(root)["result"], "NOT_RUN")
            (root / "java/module").mkdir(parents=True)
            (root / "java/ddl").mkdir()
            (root / "java/module/TEST-fixture.xml").write_text(
                '<testsuite><testcase classname="x.NativeDdlMatrixTest" name="pair"><skipped/></testcase></testsuite>')
            (root / "java/ddl/stale.json").write_text(json.dumps({"source": "MYSQL", "target": "ORACLE", "status": "PASS"}))
            self.assertEqual(summarize(root)["ddl_real_pairs"], 0)
            self.assertEqual(summarize(root)["real_platforms_tested"], [])

    def test_only_actual_successes_count_and_failures_remain_visible(self):
        with tempfile.TemporaryDirectory(dir=os.environ["IDICT_TEST_ROOT"]) as folder:
            root = Path(folder)
            (root / "java/module").mkdir(parents=True)
            (root / "java/ddl").mkdir()
            (root / "java/module/TEST-fixture.xml").write_text('''<testsuite>
              <testcase classname="x.FoundationIntegrationTest" name="foundation"/>
              <testcase classname="x.NativeDdlMatrixTest" name="pair"/>
              <testcase classname="x.NativeOracleIntegrationTest" name="platformAndReadOnlySourceUseOracle11gAcrossCorePaths"><failure/></testcase>
              </testsuite>''')
            for name, status in [("supported", "PASS"), ("unsupported", "UNSUPPORTED")]:
                (root / f"java/ddl/{name}.json").write_text(json.dumps({"source": "MYSQL", "target": name, "status": status}))
            evidence = summarize(root)
            self.assertEqual(evidence["result"], "FAIL")
            self.assertEqual(evidence["java_failed"], 1)
            self.assertEqual(evidence["real_platforms_tested"], ["sqlite"])
            self.assertEqual(evidence["ddl_real_pairs"], 1)


if __name__ == "__main__":
    unittest.main()
