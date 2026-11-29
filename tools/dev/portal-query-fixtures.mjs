// Copyright (c) 2026 ifielsc; SPDX-License-Identifier: MIT
import { writeFileSync } from 'node:fs'
import { selectTemplate } from '../../develop/web/idict/src/modules/catalog/model/portal.ts'

// Exercise the actual frontend generator; the Java gate consumes these drafts without rewriting.
const rows = []
for (const dialect of ['MYSQL', 'POSTGRESQL', 'ORACLE', 'SQLSERVER']) {
  for (const object of [
    { catalog: 'db', schema: 'public', objectName: 'orders' },
    { catalog: 'db`x', schema: 's]"x', objectName: 'order`"]' },
  ]) {
    if (dialect === 'MYSQL') object.schema = object.catalog
    rows.push([dialect, ...[object.catalog, object.schema, object.objectName, selectTemplate(object, dialect)]
      .map((value) => Buffer.from(value, 'utf8').toString('base64'))].join('\t'))
  }
}
writeFileSync(process.argv[2], rows.join('\n') + '\n')
console.log(`Generated ${rows.length} real portal SQL drafts for the planner contract`)
