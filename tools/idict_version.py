# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Read the product version from the maintained Maven reactor, without running Maven."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET


def product_version(root: Path) -> str:
    value = ET.parse(root / 'develop/api/idict/pom.xml').getroot().findtext('{http://maven.apache.org/POM/4.0.0}version')
    if not value or not re.fullmatch(r'[0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9.-]+)?', value):
        raise ValueError('Invalid product version in the root POM')
    return value
