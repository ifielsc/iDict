// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
import { describe, expect, it } from 'vitest'
import {
  categoryAncestors,
  categoryTotal,
  selectTemplate,
  matchesField,
  fieldType,
  uniqueIndexFields,
  portalParams,
} from '../../src/modules/catalog/model/portal'
import type {
  Category,
  Column,
  Note,
  ObjectSummary,
  ObjectDetail,
  Index,
} from '../../src/modules/catalog/model/contracts'

describe('portal navigation and reading', () => {
  it('counts direct objects and descendants once, without merging Other into roots', () => {
    const nodes: Category[] = [
      { id: null, parentId: null, name: null, sortOrder: 0, revision: null, objectCount: 3 },
      { id: '1', parentId: null, name: 'Parent', sortOrder: 0, revision: '1', objectCount: 2 },
      { id: '2', parentId: '1', name: 'Child', sortOrder: 0, revision: '1', objectCount: 4 },
      { id: '3', parentId: '2', name: 'Leaf', sortOrder: 0, revision: '1', objectCount: 5 },
    ]
    expect(categoryAncestors(nodes, '2')).toEqual(['1', '2'])
    expect(categoryTotal(nodes, '1')).toBe(11)
    expect(categoryTotal(nodes, '2')).toBe(9)
    expect(categoryTotal(nodes, '3')).toBe(5)
    expect(categoryTotal(nodes, null)).toBe(3)
    nodes[1].parentId = '2'
    expect(categoryAncestors(nodes, '2')).toEqual(['1', '2'])
  })
  it('requests descendants for the result list while directory branches stay direct', () => {
    expect(portalParams({ sourceId: '8', categoryId: '3' }).has('includeDescendants')).toBe(false)
    expect(
      portalParams({ sourceId: '8', categoryId: '3', includeDescendants: true }).get(
        'includeDescendants',
      ),
    ).toBe('true')
    const other = portalParams({ sourceId: '8', categoryId: 'other', includeDescendants: true })
    expect(other.get('uncategorized')).toBe('true')
    expect(other.has('categoryId')).toBe(false)
    expect(other.has('includeDescendants')).toBe(false)
  })
  it('quotes names as identifiers in the explicit query draft for each source dialect', () => {
    const object = { catalog: 'db`name', schema: 's]"x', objectName: 'order`"]' } as ObjectSummary
    expect(selectTemplate(object, 'MYSQL')).toBe('SELECT *\nFROM `db``name`.`order``"]`')
    expect(selectTemplate(object, 'SQLSERVER')).toBe('SELECT *\nFROM [s]]"x].[order`"]]]')
    expect(selectTemplate(object, 'POSTGRESQL')).toBe('SELECT *\nFROM "s]""x"."order`""]"')
    expect(selectTemplate(object, 'ORACLE')).toBe(selectTemplate(object, 'POSTGRESQL'))
  })
  it('summarizes unique key groups without primary keys, names, sort directions or included columns', () => {
    const index = (name: string, fields: string[], uniqueFlag = true): Index => ({
      name,
      uniqueFlag,
      method: null,
      predicate: null,
      properties: {},
      columns: fields.map((columnName, i) => ({
        ordinal: i + 1,
        columnName,
        expression: null,
        direction: 'DESC',
        includedFlag: false,
      })),
    })
    const composite = index('uk_customer', ['customer_id', 'external_no'])
    composite.columns.push({
      ordinal: 3,
      columnName: 'amount',
      expression: null,
      direction: null,
      includedFlag: true,
    })
    const expression = index('uk_function', ['email'])
    expression.columns[0].expression = 'lower(email)'
    const structure = {
      constraints: [{ kind: 'PRIMARY_KEY', columns: [{ ordinal: 1, columnName: 'id' }] }],
      indexes: [
        index('generated_pk_name', ['id']),
        index('uk_order', ['order_no']),
        composite,
        index('same_fields_other_name', ['customer_id', 'external_no']),
        index('ordinary', ['created_at'], false),
        expression,
      ],
    } as ObjectDetail['structure']
    expect(uniqueIndexFields(structure)).toBe('order_no; customer_id, external_no')
    expect(uniqueIndexFields({ ...structure, indexes: [index('anything', ['id'])] })).toBe('')
    expect(uniqueIndexFields({ ...structure, indexes: [] })).toBe('')
  })
  it('highlights effective field remarks without using superseded source comments', () => {
    const note = { fieldLabel: '结算币种', fieldRemark: 'JPY;EUR', sourceComment: 'USD' } as Note
    expect(matchesField('currency_code', note, 'currency')).toBe(true)
    expect(matchesField('currency_code', note, '币种')).toBe(true)
    expect(matchesField('currency_code', note, ' eur ')).toBe(true)
    expect(matchesField('currency_code', note, 'USD')).toBe(false)
    expect(matchesField('currency_code', note, '')).toBe(false)
    expect(fieldType({ rawType: 'decimal', precision: 18, scale: 4 } as Column)).toBe(
      'decimal(18,4)',
    )
    expect(fieldType({ rawType: 'varchar(100)', length: 100 } as Column)).toBe('varchar(100)')
  })
})
