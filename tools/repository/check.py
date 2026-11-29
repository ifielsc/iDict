# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Check reviewed source boundaries without reading external runtime resources."""
from pathlib import Path
import re
import subprocess

root = Path(__file__).resolve().parents[2]
names = subprocess.check_output(['git', 'ls-files', '--cached', '--others', '--exclude-standard', '-z'], cwd=root).decode().split('\0')
errors = []
for name in sorted(set(filter(None, names))):
    path = root / name
    parts = Path(name).parts
    if any(part in ('runtime', 'website', 'secrets', 'node_modules', 'target', 'dist', '.venv') for part in parts):
        errors.append(name + ': runtime/build directory')
    if path.suffix.lower() in ('.db', '.sqlite', '.sqlite3', '.pem', '.key', '.pfx', '.jar', '.zip', '.tar', '.log'):
        errors.append(name + ': runtime/binary archive')
    if not path.is_file() or path.is_symlink():
        errors.append(name + ': missing file or symlink')
        continue
    if path.stat().st_size > 25 * 1024 * 1024:
        errors.append(name + ': oversized source asset')
    if path.suffix.lower() in ('.png', '.webp', '.ttf', '.woff', '.woff2'):
        continue
    text = path.read_text(encoding='utf-8-sig')
    if re.search(r'(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----)', text):
        errors.append(name + ': credential signature')
    if re.search(r'[A-Z]:[/\\](?:Users|Program Files|iFielsc|iFeel|Java|ProgramData)[/\\]', text) and not name.endswith('deployment/README.md'):
        errors.append(name + ': environment-specific path')
assert not errors, '\n'.join(errors)
print(f'Repository boundaries passed: {len(set(filter(None, names)))} files; signature scan is not a general credential detector.')
