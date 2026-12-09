# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Verify installer manifests, archive parity, scripts and document provenance."""
import argparse
import sys
import hashlib
import json
from pathlib import Path
import re
import tarfile
import zipfile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from idict_version import product_version
VERSION = product_version(ROOT)


def digest(stream):
    return hashlib.file_digest(stream, 'sha256').hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--root', required=True, type=Path)
    parser.add_argument('--source-commit', required=True)
    parser.add_argument('--require-image', action='store_true')
    args = parser.parse_args()
    assert re.fullmatch(r'[0-9a-f]{40}', args.source_commit)
    checks = []
    for kind in ('native', 'docker'):
        name = f'idict-{VERSION}-' + kind
        with zipfile.ZipFile(args.root / (name + '.zip')) as archive:
            entries = {p.filename[len(name) + 1:]: p for p in archive.infolist()}
            assert all(p.filename.startswith(name + '/') and '..' not in Path(p.filename).parts for p in entries.values())
            manifest = json.loads(archive.read(name + '/MANIFEST.json'))
            assert manifest['version'] == f'{VERSION}' and manifest['sourceCommit'] == args.source_commit
            expected = {row['path']: row for row in manifest['files']}
            assert set(entries) == set(expected) | {'MANIFEST.json'}
            hashes = {}
            for path, entry in entries.items():
                with archive.open(entry) as stream: hashes[path] = digest(stream)
                if path != 'MANIFEST.json':
                    row = expected[path]
                    assert hashes[path] == row['sha256'] and entry.file_size == row['bytes'], path
                if path.endswith('.sh'):
                    assert (entry.external_attr >> 16) & 0o111 and b'\r' not in archive.read(entry), path
                if path.endswith('.ps1'):
                    assert archive.read(entry).startswith(b'\xef\xbb\xbf'), path
            assert hashes[f'idict-starter-{VERSION}.jar'] == manifest['applicationSha256']
            for doc in manifest['documents']:
                with (ROOT / doc['source']).open('rb') as stream: assert digest(stream) == doc['sourceSha256']
                assert hashes[doc['path']] == doc['sha256']
            if kind == 'native': assert 'support/winsw.exe' in hashes and 'licenses/WinSW-LICENSE.txt' in hashes
            if args.require_image and kind == 'docker': assert f'images/idict-{VERSION}-linux-amd64.tar' in hashes
        with tarfile.open(args.root / (name + '.tar.gz'), 'r:gz') as archive:
            actual = {}
            for entry in archive:
                assert entry.name == name or entry.name.startswith(name + '/')
                assert '..' not in Path(entry.name).parts and not entry.issym() and not entry.islnk()
                if not entry.isfile(): continue
                path = entry.name[len(name) + 1:]
                with archive.extractfile(entry) as stream: actual[path] = digest(stream)
                if path.endswith('.sh'): assert entry.mode & 0o111, path
            assert actual == hashes, 'ZIP/tar.gz payload mismatch: ' + kind
        checks.append({'package': kind, 'files': len(hashes), 'zipTarParity': True, 'documents': len(manifest['documents'])})
    for line in (args.root / 'SHA256SUMS.txt').read_text().splitlines():
        expected, name = line.split('  ', 1)
        assert Path(name).name == name
        with (args.root / name).open('rb') as stream: assert digest(stream) == expected, name
    print(json.dumps({'status': 'PASS', 'version': f'{VERSION}', 'checks': checks}, indent=2))


if __name__ == '__main__':
    main()
