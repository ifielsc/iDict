# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Keep release-facing product identities aligned; historical baselines stay immutable."""
from pathlib import Path
import json
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools'))
from idict_version import product_version

version = product_version(ROOT)
ns = {'m': 'http://maven.apache.org/POM/4.0.0'}
for path in (ROOT / 'develop/api/idict').glob('*/pom.xml'):
    parent = ET.parse(path).getroot().find('m:parent', ns)
    assert parent.findtext('m:version', namespaces=ns) == version, path
for dependency in ET.parse(ROOT / 'develop/api/idict/pom.xml').getroot().findall('m:dependencyManagement/m:dependencies/m:dependency', ns):
    if dependency.findtext('m:groupId', namespaces=ns) == 'com.ifielsc':
        assert dependency.findtext('m:version', namespaces=ns) == version
assert json.loads((ROOT / 'develop/web/idict/package.json').read_text())['version'] == version
for relative in ('native/support/manage.ps1', 'native/support/service.ps1', 'native/support/common.sh', 'docker/Dockerfile', 'docker/entrypoint.sh'):
    text = (ROOT / 'develop/deployment' / relative).read_text(encoding='utf-8-sig')
    assert set(re.findall(r'idict-starter-([0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9.-]+)?)\.jar', text)) == {version}, relative
assert ('idict:' + version + '}') in (ROOT / 'develop/deployment/docker/compose.yaml').read_text()
for locale in ('zh-CN', 'en'):
    for name in ('guide/README.md', 'deployment/README.md', 'releases.md'):
        assert version in (ROOT / 'document' / locale / name).read_text(encoding='utf-8'), name
assert json.loads((ROOT / f'document/reference/dependencies-{version}.json').read_text())['version'] == version
print('Product version consistency passed: ' + version)
