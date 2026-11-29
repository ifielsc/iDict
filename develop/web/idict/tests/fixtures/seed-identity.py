# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Seed one synthetic metadata row only in an explicitly registered isolated identity environment."""
from pathlib import Path
import datetime
import hashlib
import json
import sqlite3
import sys

database = Path(sys.argv[1]).resolve()
environment = database.parent.parent
assert database.name == 'platform.db' and database.parent.name == 'data'
assert (environment / 'resources.md').is_file() and (environment / 'environment.json').is_file()
assert 'permission-optimization-' in environment.name
source = int(sys.argv[2])
with sqlite3.connect(database) as connection:
    row = connection.execute('SELECT d.enabled,c.host,c.port FROM ifd_datasource d JOIN ifd_connection c ON c.source_id=d.id WHERE d.id=?', (source,)).fetchone()
    assert row == (0, '127.0.0.1', 9), 'Only disabled synthetic sources may be seeded'
    object_id = connection.execute('SELECT COALESCE(MAX(id),0)+100000 FROM ifd_meta_object').fetchone()[0]
    schema = hashlib.sha256(b'["identity_fixture","public"]').hexdigest()
    key = hashlib.sha256(f'identity-preview-{source}'.encode()).hexdigest()
    connection.execute('INSERT INTO ifd_meta_object (id,source_id,resource_key,identity_json,catalog_name,schema_name,object_type,object_name,definition_status,structure_hash,properties_json,updated_at,schema_key) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)',
                       (object_id, source, key, '{}', 'identity_fixture', 'public', 'TABLE', 'preview_table', 'UNAVAILABLE', key, '{}', datetime.datetime.now().isoformat(sep=' ', timespec='seconds'), schema))
print(json.dumps({'objectId':str(object_id)}))
