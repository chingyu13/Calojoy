const { test, after } = require('node:test')
const assert = require('node:assert/strict')
const { mkdtempSync, rmSync } = require('node:fs')
const { tmpdir } = require('node:os')
const { join, resolve } = require('node:path')
const { execFileSync } = require('node:child_process')
const output = mkdtempSync(join(tmpdir(), 'calojoy-avatar-'))
execFileSync(process.execPath, [resolve('node_modules/typescript/bin/tsc'), 'src/components/avatarRewards.ts', '--module', 'commonjs', '--target', 'ES2022', '--moduleResolution', 'node', '--skipLibCheck', '--strict', '--outDir', output])
const a = require(join(output, 'avatarRewards.js'))
const { EXPRESSIONS } = require(join(output, 'creatureEngine.js'))
after(() => rmSync(output, { recursive: true, force: true }))

test('each option unlocks at the level the rewards list promises', () => {
  assert.equal(a.moodLevel({ kind: 'preset', expression: 'calm' }), 1)
  assert.equal(a.moodLevel({ kind: 'preset', expression: 'proud' }), 3)
  assert.equal(a.moodLevel({ kind: 'preset', expression: 'sleepy' }), 4)
  assert.equal(a.moodLevel({ kind: 'custom', dials: [] }), 4)
  assert.equal(a.paintLevel('yellow'), 1)
  assert.equal(a.paintLevel('coral'), 2)
  assert.equal(a.paintLevel('purple'), 4)
  assert.equal(a.paintLevel('#123abc'), 5)
  assert.equal(a.paintLevel('rainbow'), 6)
  assert.equal(a.lookLevel({ x: 0, y: 0 }), 1)
  assert.equal(a.lookLevel({ x: 0.25, y: 0 }), 5)
  // Level 1 keeps yellow; level 2 has three colours
  assert.equal(Object.values(a.TONE_LEVEL).filter(level => level <= 2).length, 3)
})

test('rewards between two levels list only what was newly unlocked', () => {
  assert.deepEqual(a.rewardsBetween(1, 3).map(r => r.level), [2, 3])
  assert.deepEqual(a.rewardsBetween(6, 9), [])
  assert.equal(a.nextReward(4).level, 5)
  assert.equal(a.nextReward(6), null)
})

test('a creator face survives the 8-character round trip', () => {
  const dials = a.dialsFromFace(EXPRESSIONS.excited)
  const text = a.encodeDials(dials)
  assert.match(text, /^[0-9a-z]{8}$/)
  assert.deepEqual(a.decodeDials(text), dials)
  assert.equal(a.decodeDials('short'), null)
  assert.equal(a.decodeDials('ABCDEFGH'), null)
  const face = a.faceFromDials(a.decodeDials('zzzzzzzz'))
  for (const dial of a.DIALS) assert.equal(face[dial.key], dial.max)
})

test('a pick can be saved only when every part is unlocked at the level', () => {
  const pick = { mood: { kind: 'custom', dials: [1, 2, 3, 4, 5, 6, 7, 8] }, tone: '#a1b2c3', look: { x: 0.5, y: 0 } }
  assert.equal(a.levelNeeded(pick, 5), 0)
  assert.equal(a.levelNeeded(pick, 4), 5)
  assert.equal(a.levelNeeded({ ...pick, tone: 'rainbow' }, 5), 6)
  assert.equal(a.levelNeeded({ mood: { kind: 'preset', expression: 'calm' }, tone: 'yellow', look: { x: 0, y: 0 } }, 1), 0)
})
