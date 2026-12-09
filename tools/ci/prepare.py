# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Prepare cached CI tools and Central mirror settings outside the checkout."""
import argparse
import hashlib
import json
from pathlib import Path
import urllib.request

ROOT = Path(__file__).resolve().parents[2]
ARTIFACT = 'com/google/googlejavaformat/google-java-format/1.24.0/google-java-format-1.24.0-all-deps.jar'
FORMATTER_SHA256 = '812f805f58112460edf01bf202a8e61d0fd1f35c0d4fabd54220640776ec57a1'
MIRROR = 'https://maven-central.storage-download.googleapis.com/maven2/'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--runtime', type=Path, default=ROOT.parent / 'runtime/ci-tools')
    parser.add_argument('--formatter', type=Path, default=Path.home() / '.m2/repository' / ARTIFACT)
    args = parser.parse_args()
    runtime, formatter = args.runtime.resolve(), args.formatter.resolve()
    if runtime.is_relative_to(ROOT) or formatter.is_relative_to(ROOT):
        raise ValueError('CI tool state must stay outside the checkout')
    runtime.mkdir(parents=True, exist_ok=False)
    (runtime / 'resources.md').write_text(
        'CI-owned public Maven settings and pinned formatter download; no credentials.\n'
        'Formatter cache: ' + str(formatter) + '\n', encoding='utf-8')
    if formatter.is_file():
        data = formatter.read_bytes()
    else:
        with urllib.request.urlopen(MIRROR + ARTIFACT, timeout=90) as response:
            data = response.read(20 * 1024 * 1024)
    if hashlib.sha256(data).hexdigest() != FORMATTER_SHA256:
        raise ValueError('Formatter SHA-256 mismatch; do not use the downloaded or cached file')
    if not formatter.exists():
        formatter.parent.mkdir(parents=True, exist_ok=True)
        formatter.write_bytes(data)
    settings = runtime / 'settings.xml'
    settings.write_text('''<settings xmlns="http://maven.apache.org/SETTINGS/1.2.0">
  <mirrors><mirror><id>ci-central-cache</id><name>GCS Maven Central mirror</name>
    <url>''' + MIRROR + '''</url><mirrorOf>central</mirrorOf>
  </mirror></mirrors>
  <profiles><profile><id>ci-checksums</id>
    <repositories><repository><id>central</id><url>https://repo.maven.apache.org/maven2</url>
      <releases><checksumPolicy>fail</checksumPolicy></releases><snapshots><enabled>false</enabled></snapshots>
    </repository></repositories>
    <pluginRepositories><pluginRepository><id>central</id><url>https://repo.maven.apache.org/maven2</url>
      <releases><checksumPolicy>fail</checksumPolicy></releases><snapshots><enabled>false</enabled></snapshots>
    </pluginRepository></pluginRepositories>
  </profile></profiles><activeProfiles><activeProfile>ci-checksums</activeProfile></activeProfiles>
</settings>
''', encoding='utf-8')
    (runtime / 'tools.json').write_text(json.dumps({
        'java_formatter': str(formatter), 'maven_settings': str(settings)
    }), encoding='utf-8')
    print('Pinned formatter verified; CI Central cache settings prepared.')


if __name__ == '__main__':
    main()
