# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Assemble an already verified JAR; never build from or include runtime data."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import shutil
import zipfile

ROOT = Path(__file__).resolve().parents[2]
parser = argparse.ArgumentParser()
parser.add_argument('--jar', type=Path, required=True)
parser.add_argument('--output', type=Path, required=True)
parser.add_argument('--winsw', type=Path)
parser.add_argument('--winsw-license', type=Path)
args = parser.parse_args()
output = args.output.resolve()
assert not output.is_relative_to(ROOT), 'Distribution output must be outside source'
output.mkdir(parents=True, exist_ok=False)
with zipfile.ZipFile(args.jar) as jar:
    assert 'BOOT-INF/classes/static/index.html' in jar.namelist(), 'Frontend was not staged'
    with zipfile.ZipFile(io.BytesIO(jar.read('BOOT-INF/lib/idict-core-1.0.0.jar'))) as core:
        assert 'fonts/NotoSansSC-Regular.ttf' in core.namelist()
native = output / 'idict-1.0.0-native'
shutil.copytree(ROOT / 'develop/deployment/native', native)
shutil.copy2(args.jar, native / 'idict-starter-1.0.0.jar')
licenses = native / 'licenses'
licenses.mkdir()
for name in ('LICENSE', 'THIRD_PARTY_NOTICES.md'):
    shutil.copy2(ROOT / name, licenses / name)
shutil.copytree(ROOT / 'licenses', licenses / 'upstream')
shutil.copy2(ROOT / 'document/reference/dependencies-1.0.0.json', licenses / 'dependencies.json')
with zipfile.ZipFile(args.jar) as jar:
    (licenses / 'frontend.txt').write_bytes(jar.read('BOOT-INF/classes/static/third-party-licenses.txt'))
    for name in jar.namelist():
        if not name.startswith('BOOT-INF/lib/') or not name.endswith('.jar'):
            continue
        with zipfile.ZipFile(io.BytesIO(jar.read(name))) as library:
            for entry in library.namelist():
                leaf = entry.rsplit('/', 1)[-1].upper()
                if not entry.endswith('.class') and any(part in leaf for part in ('LICENSE', 'NOTICE', 'COPYING')):
                    folder = licenses / 'java' / Path(name).stem
                    folder.mkdir(parents=True, exist_ok=True)
                    (folder / entry.replace('/', '__').replace('\\', '__')).write_bytes(library.read(entry))
shutil.copy2(ROOT / 'develop/api/idict/idict-core/src/main/resources/fonts/OFL.txt', licenses / 'NotoSansSC-OFL.txt')
for language in ('zh-CN', 'en'):
    docs = native / 'docs' / language
    docs.mkdir(parents=True)
    for section in ('deployment', 'guide'):
        source = ROOT / 'document' / language / section / 'README.md'
        def document_link(match):
            label, target = match.groups()
            if target.startswith(('https://', 'http://', '#', 'mailto:')):
                return match.group(0)
            resolved = (source.parent / target.split('#')[0]).resolve()
            for other in ('zh-CN', 'en'):
                for name in ('deployment', 'guide'):
                    if resolved == (ROOT / 'document' / other / name / 'README.md').resolve():
                        relative = Path(os.path.relpath(native / 'docs' / other / (name + '.md'), docs)).as_posix()
                        return '[' + label + '](' + relative + ')'
            return label
        (docs / (section + '.md')).write_text(re.sub(r'\[([^\]]+)\]\(([^)]+)\)', document_link, source.read_text(encoding='utf-8')), encoding='utf-8')
(native / 'README.txt').write_text('iDict 1.0.0\nJava 21 required. Read docs/en/deployment.md before running idict.cmd or idict.sh.\n需要 Java 21。启动前请阅读 docs/zh-CN/deployment.md，使用 idict.cmd 或 idict.sh。\nKeep IDICT_HOME outside this installation directory / 数据目录必须在安装目录外。\n', encoding='utf-8')
if args.winsw:
    assert args.winsw_license and args.winsw_license.is_file()
    assert hashlib.sha256(args.winsw.read_bytes()).hexdigest() == '923111c7142b3dc783a3c722b19b8a21bcb78222d7a136ac33f0ca8a29f4cb66'
    shutil.copy2(args.winsw, native / 'support/winsw.exe')
    shutil.copy2(args.winsw_license, licenses / 'WinSW-LICENSE.txt')
for path in native.rglob('*.ps1'):
    # Windows PowerShell 5.1 needs a BOM to decode Chinese diagnostics correctly.
    path.write_text(path.read_text(encoding='utf-8-sig'), encoding='utf-8-sig', newline='\r\n')
for path in native.rglob('*.sh'):
    path.write_text(path.read_text(encoding='utf-8'), encoding='utf-8', newline='\n')
    path.chmod(0o755)
docker = output / 'idict-1.0.0-docker'
shutil.copytree(ROOT / 'develop/deployment/docker', docker)
shutil.copy2(args.jar, docker / 'idict-starter-1.0.0.jar')
shutil.copy2(native / 'config/application.yml', docker / 'application.example.yml')
shutil.copytree(licenses, docker / 'licenses')
shutil.copytree(native / 'docs', docker / 'docs')
font_root = ROOT / 'develop/api/idict/idict-core/src/main/resources/fonts'
if not font_root.is_dir():
    font_root = next((ROOT / 'develop/api/idict').glob('*/src/main/resources/fonts'))
shutil.copytree(font_root, docker / 'fonts')
for path in docker.rglob('*.sh'):
    path.write_text(path.read_text(encoding='utf-8'), encoding='utf-8', newline='\n')
    path.chmod(0o755)
manifest = []
for path in sorted(output.rglob('*')):
    if path.is_file():
        manifest.append({'path': path.relative_to(output).as_posix(), 'bytes': path.stat().st_size, 'sha256': hashlib.sha256(path.read_bytes()).hexdigest()})
(output / 'manifest.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
for folder in (native, docker):
    archive = output / (folder.name + '.zip')
    with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as zip_file:
        for path in sorted(folder.rglob('*')):
            if path.is_file():
                zip_file.write(path, path.relative_to(output))
(output / 'SHA256SUMS').write_text(''.join(f'{hashlib.sha256(path.read_bytes()).hexdigest()}  {path.name}\n' for path in sorted(output.glob('*.zip'))), encoding='ascii')
print(json.dumps({'output': str(output), 'files': len(manifest)}))
