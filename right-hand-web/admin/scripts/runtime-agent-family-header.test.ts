import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const oldHeader = ['X', 'Aid', 'Runtime-Agent-Family'].join('-');
const newHeader = ['X', 'RightHand', 'Runtime-Agent-Family'].join('-');
const checks = [
  ['src/api/right-hand/assistantRuntimeAgent.ts', 'ASSISTANT_LOOP'],
  ['src/api/right-hand/runtimeAgent.ts', 'ASSISTANT_LOOP'],
  ['src/api/right-hand/legacyRuntimePlanAgent.ts', 'LEGACY_PLAN'],
  ['src/api/right-hand/skill.ts', 'LEGACY_PLAN'],
  ['src/views/right-hand/runtimeAgent/TryRunModal.tsx', 'LEGACY_PLAN'],
  ['doc/Agent流式协议编辑.md', 'ASSISTANT_LOOP']
];

for (const [relativePath, family] of checks) {
  const source = readFileSync(new URL('../' + relativePath, import.meta.url), 'utf8');
  assert.equal(source.includes(oldHeader), false, relativePath + ' still contains the old header');
  const expected = relativePath.endsWith('.md')
    ? newHeader + ': ' + family
    : "'" + newHeader + "': '" + family + "'";
  assert.equal(source.includes(expected), true, relativePath + ' lacks the exact new header/family');
}

console.log('runtime agent family header checks passed');
