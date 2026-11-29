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
formatter = Path.home() / '.m2/repository/com/google/googlejavaformat/google-java-format/1.24.0/google-java-format-1.24.0-all-deps.jar'
assert formatter.is_file()
office = shutil.which('libreoffice')
assert office, 'Install LibreOffice Writer for the Word tests'
(runtime / 'config/toolchain.json').write_text(json.dumps({'java_formatter': str(formatter), 'word_engine': office}), encoding='utf-8')
sys.exit(subprocess.call([sys.executable, 'tools/dev/check.py', '--env', 'ci', '--run', 'verify-001', '--milestone', 'CI'], cwd=root))
