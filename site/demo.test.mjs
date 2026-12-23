import test from 'node:test'
import assert from 'node:assert/strict'
import { plan, nextService, formatTime, replacementPlan } from './demo.mjs'

test('selects an earlier transfer with stable source IDs', () => {
  const route = plan(0, 2, 540)
  assert.equal(route.arrival, 575)
  assert.deepEqual(route.legs.map(t => t.id), ['DEMO-101', 'DEMO-102'])
})
test('cancellation changes both planning and next service', () => {
  const cancelled = new Set(['DEMO-102', 'DEMO-101'])
  const route = plan(0, 2, 540, cancelled)
  assert.equal(route.arrival, 585)
  assert.deepEqual(route.legs.map(t => t.id), ['DEMO-103'])
  assert.equal(nextService(0, 540, cancelled).id, 'DEMO-103')
})
test('handles empty, invalid and same-stop queries', () => {
  assert.equal(plan(0, 2, 700), null)
  assert.equal(nextService(0, 700), null)
  for (const value of [NaN, -1, 1440, 1.5]) assert.equal(plan(0, 2, value), null)
  assert.equal(plan(3, 2, 540), null)
  assert.deepEqual(plan(1, 1, 540), { arrival: 540, legs: [] })
  assert.equal(formatTime(575), '09:35')
})

test('all displayed labels have translations in each language', async () => {
  const { readFile } = await import('node:fs/promises')
  const { translations } = await import('./demo.mjs')
  const html = await readFile(new URL('./index.html', import.meta.url), 'utf8')
  const keys = [...html.matchAll(/data-i18n(?:-aria|-alt)?="([^"]+)"/g)].map(match => match[1])
  for (const [language, labels] of Object.entries(translations)) {
    for (const key of keys) assert.ok(labels[key], language + ': ' + key)
    assert.deepEqual(Object.keys(labels).sort(), Object.keys(translations.en).sort())
  }
})

test('showcase links and labels use the published version', async () => {
  const { publishedVersion } = await import('./version.mjs')
  const { translations } = await import('./demo.mjs')
  const { readFile } = await import('node:fs/promises')
  const versions = JSON.parse(await readFile(new URL('../project-versions.json', import.meta.url), 'utf8'))
  const html = await readFile(new URL('./index.html', import.meta.url), 'utf8')
  assert.equal(publishedVersion, versions.published)
  assert.ok(html.includes('/releases/tag/v' + publishedVersion))
  assert.ok(html.includes('/tree/v' + publishedVersion + '/docs/guides/'))
  for (const labels of Object.values(translations)) {
    assert.ok(labels.badge.includes('v' + publishedVersion))
    assert.ok(labels.release.includes('v' + publishedVersion))
  }
})

test('replacement uses the cancelled booking origin and a different trip', () => {
  assert.equal(replacementPlan(), null)
  const route = replacementPlan(new Set(['DEMO-102']))
  assert.deepEqual(route.legs.map(t => t.id), ['DEMO-106'])
  assert.equal(route.legs[0].from, 1)
  assert.equal(route.legs[0].to, 2)
  assert.equal(replacementPlan(new Set(['DEMO-102', 'DEMO-106'])), null)
})
