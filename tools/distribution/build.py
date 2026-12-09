# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Assemble an already verified JAR; never build from or include runtime data."""
import argparse
import sys
import hashlib
import io
import json
import os
from pathlib import Path
import re
import shutil
import tarfile
import zipfile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from idict_version import product_version
VERSION = product_version(ROOT)


def sha256(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


parser = argparse.ArgumentParser()
parser.add_argument('--jar', type=Path, required=True)
parser.add_argument('--output', type=Path, required=True)
parser.add_argument('--winsw', type=Path)
parser.add_argument('--winsw-license', type=Path)
parser.add_argument('--source-commit', required=True, help='Full immutable source commit for document links and manifests')
parser.add_argument('--image', type=Path, help='Verified Linux/amd64 image archive to include in Docker installers')
args = parser.parse_args()
assert re.fullmatch(r'[0-9a-f]{40}', args.source_commit), 'Use the full source commit'
output = args.output.resolve()
assert not output.is_relative_to(ROOT), 'Distribution output must be outside source'
output.mkdir(parents=True, exist_ok=False)
with zipfile.ZipFile(args.jar) as jar:
    assert 'BOOT-INF/classes/static/index.html' in jar.namelist(), 'Frontend was not staged'
    with zipfile.ZipFile(io.BytesIO(jar.read(f'BOOT-INF/lib/idict-core-{VERSION}.jar'))) as core:
        assert 'fonts/NotoSansSC-Regular.ttf' in core.namelist()
native = output / f'idict-{VERSION}-native'
shutil.copytree(ROOT / 'develop/deployment/native', native)
shutil.copy2(args.jar, native / f'idict-starter-{VERSION}.jar')
licenses = native / 'licenses'
licenses.mkdir()
for name in ('LICENSE', 'THIRD_PARTY_NOTICES.md'):
    shutil.copy2(ROOT / name, licenses / name)
shutil.copytree(ROOT / 'licenses', licenses / 'upstream')
shutil.copy2(ROOT / f'document/reference/dependencies-{VERSION}.json', licenses / 'dependencies.json')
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
document_records = []
public_documents = {'deployment': 'deployment/README.md', 'guide': 'guide/README.md', 'ddl-types': 'guide/ddl-types.md', 'releases': 'releases.md'}
for language in ('zh-CN', 'en'):
    docs = native / 'docs' / language
    docs.mkdir(parents=True)
    for section, relative_source in public_documents.items():
        source = ROOT / 'document' / language / relative_source
        def document_link(match):
            label, target = match.groups()
            if target.startswith(('https://', 'http://', '#', 'mailto:')):
                return match.group(0)
            resolved = (source.parent / target.split('#')[0]).resolve()
            for other in ('zh-CN', 'en'):
                for name, other_source in public_documents.items():
                    if resolved == (ROOT / 'document' / other / other_source).resolve():
                        relative = Path(os.path.relpath(native / 'docs' / other / (name + '.md'), docs)).as_posix()
                        if '#' in target: relative += '#' + target.split('#', 1)[1]
                        return '[' + label + '](' + relative + ')'
            assert resolved.is_relative_to(ROOT) and resolved.is_file(), 'Invalid document reference'
            fragment = '#' + target.split('#', 1)[1] if '#' in target else ''
            return '[' + label + '](https://github.com/ifielsc/iDict/blob/' + args.source_commit + '/' + resolved.relative_to(ROOT).as_posix() + fragment + ')'
        destination = docs / (section + '.md')
        destination.write_text(re.sub(r'\[([^\]]+)\]\(([^)]+)\)', document_link, source.read_text(encoding='utf-8')), encoding='utf-8', newline='\n')
        document_records.append({'source': source.relative_to(ROOT).as_posix(), 'sourceSha256': hashlib.sha256(source.read_bytes()).hexdigest(), 'path': destination.relative_to(native).as_posix(), 'sha256': hashlib.sha256(destination.read_bytes()).hexdigest(), 'transformation': 'relative Markdown links only'})
(native / 'README.txt').write_text(f'iDict {VERSION}\nJava 21 required. Read docs/en/deployment.md before running idict.cmd or idict.sh.\n需要 Java 21。启动前请阅读 docs/zh-CN/deployment.md，使用 idict.cmd 或 idict.sh。\nKeep IDICT_HOME outside this installation directory / 数据目录必须在安装目录外。\n', encoding='utf-8')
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
docker = output / f'idict-{VERSION}-docker'
shutil.copytree(ROOT / 'develop/deployment/docker', docker)
shutil.copy2(args.jar, docker / f'idict-starter-{VERSION}.jar')
shutil.copy2(native / 'config/application.yml', docker / 'application.example.yml')
shutil.copytree(licenses, docker / 'licenses')
shutil.copytree(native / 'docs', docker / 'docs')
shutil.copy2(native / 'README.txt', docker / 'README.txt')
(docker / 'README.txt').write_text(f'iDict {VERSION} — Docker Linux/amd64\nRead docs/en/deployment.md / 请阅读 docs/zh-CN/deployment.md。\nLoad images/idict-{VERSION}-linux-amd64.tar, set IDICT_TIMEZONE in .env, then run ./configure.sh and docker compose up -d.\n先导入离线镜像，设置 .env 中的时区，执行配置脚本，再启动 Compose。\n', encoding='utf-8')
if args.image:
    assert args.image.is_file()
    (docker / 'images').mkdir()
    shutil.copy2(args.image, docker / f'images/idict-{VERSION}-linux-amd64.tar')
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
    package_files = []
    for path in sorted(folder.rglob('*')):
        if path.is_file():
            package_files.append({'path': path.relative_to(folder).as_posix(), 'bytes': path.stat().st_size, 'sha256': sha256(path), 'executable': path.suffix in ('.sh', '.exe')})
    (folder / 'MANIFEST.json').write_text(json.dumps({'format': 1, 'product': 'iDict', 'version': f'{VERSION}', 'sourceCommit': args.source_commit, 'applicationSha256': hashlib.sha256(args.jar.read_bytes()).hexdigest(), 'documents': document_records, 'files': package_files}, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    archive = output / (folder.name + '.zip')
    with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as zip_file:
        for path in sorted(folder.rglob('*')):
            if path.is_file():
                info = zipfile.ZipInfo(path.relative_to(output).as_posix())
                info.create_system = 3
                info.external_attr = (0o100755 if path.suffix in ('.sh', '.exe') else 0o100644) << 16
                info.compress_type = zipfile.ZIP_DEFLATED
                with path.open('rb') as src, zip_file.open(info, 'w', force_zip64=True) as dst:
                    shutil.copyfileobj(src, dst)
    with tarfile.open(output / (folder.name + '.tar.gz'), 'w:gz') as tar:
        for path in [folder, *sorted(folder.rglob('*'))]:
            info = tar.gettarinfo(str(path), path.relative_to(output).as_posix())
            info.uid = info.gid = 0
            info.uname = info.gname = ''
            info.mtime = 0
            info.mode = 0o755 if path.is_dir() or path.suffix in ('.sh', '.exe') else 0o644
            if path.is_file():
                with path.open('rb') as stream: tar.addfile(info, stream)
            else: tar.addfile(info)
(output / 'SHA256SUMS.txt').write_text(''.join(f'{sha256(path)}  {path.name}\n' for path in sorted(output.iterdir()) if path.name.endswith(('.zip', '.tar.gz'))), encoding='ascii', newline='\n')
print(json.dumps({'output': str(output), 'files': len(manifest)}))
