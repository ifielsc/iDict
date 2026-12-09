# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Run the existing gate with CI-owned resources outside the checkout."""
import json
from pathlib import Path
import shutil
import subprocess
import sys

root = Path(__file__).resolve().parents[2]
runtime = root.parent / 'runtime' / 'ci'
runtime.mkdir(parents=True, exist_ok=False)
(runtime / 'resources.md').write_text('CI-only synthetic SQLite, temporary exports and reports; no external source credentials.\n', encoding='utf-8')
(runtime / 'config').mkdir()
tooling = json.loads((root.parent / 'runtime/ci-tools/tools.json').read_text(encoding='utf-8'))
assert Path(tooling['java_formatter']).is_file()
assert Path(tooling['maven_settings']).is_file()
office = shutil.which('libreoffice')
assert office, 'Install LibreOffice Writer for the Word tests'
(runtime / 'config/toolchain.json').write_text(json.dumps({**tooling, 'word_engine': office}), encoding='utf-8')
result = subprocess.call([sys.executable, 'tools/dev/check.py', '--env', 'ci', '--run', 'verify-001', '--milestone', 'CI'], cwd=root)
if result:
    reports = runtime / 'runs/verify-001/reports'
    gate = reports / 'gate.json'
    if gate.is_file():
        failed = json.loads(gate.read_text(encoding='utf-8'))['failed_check']
        log = (reports / (failed + '.log')).resolve()
        if log.is_relative_to(reports.resolve()) and log.is_file():
            print('\n'.join(log.read_text(encoding='utf-8', errors='replace').splitlines()[-100:]), flush=True)
sys.exit(result)
