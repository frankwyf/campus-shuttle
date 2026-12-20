import test from 'node:test'
import assert from 'node:assert/strict'
import { plan } from './demo.mjs'
test('selects an earlier transfer', () => {
  const route = plan(0, 2, 540)
  assert.equal(route.arrival, 575)
  assert.equal(route.legs.length, 2)
})
test('returns no route after the timetable', () => assert.equal(plan(0, 2, 700), null))
