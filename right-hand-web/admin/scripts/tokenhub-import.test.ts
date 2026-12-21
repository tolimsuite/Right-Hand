import assert from 'node:assert/strict';
import {
  buildTokenHubModelPayload,
  tokenHubGenerateMode,
  tokenHubModelCode,
  tokenHubModelType,
  tokenHubRouteLabel
} from '../src/views/aid/aimanage/tokenhubImport.ts';

const textRoute = {
  routeKey: 'tencent:deepseek-v4.1-flash',
  modelName: 'deepseek-v4.1-flash',
  displayName: 'DeepSeek-V4.1-Flash  ',
  harnessProduct: 'tokenhub.text',
  capabilityDefinitions: [
    { code: 'chat', generateMode: 'chat', enabled: true, defaultCapability: true }
  ]
};
assert.equal(tokenHubModelType(textRoute), 'text');
assert.equal(tokenHubRouteLabel(textRoute), 'DeepSeek-V4.1-Flash');
assert.equal(tokenHubModelCode(textRoute.routeKey), 'tokenhub-tencent-deepseek-v4.1-flash');
assert.equal(tokenHubGenerateMode(textRoute), 'text');
const payload = buildTokenHubModelPayload(textRoute, 12);
assert.ok(payload);
assert.deepEqual(payload, {
  providerId: 12,
  modelCode: 'tokenhub-tencent-deepseek-v4.1-flash',
  realModelCode: 'deepseek-v4.1-flash',
  modelName: 'DeepSeek-V4.1-Flash',
  modelType: 'text',
  generateMode: 'text',
  heartRouteKey: 'tencent:deepseek-v4.1-flash',
  invocationMode: 'HEART',
  priority: 10,
  status: '0',
  billingMode: 'FIXED',
  billingMultiplier: 1,
  isFree: true,
  remark: '由 Heart TokenHub 路由导入：tencent:deepseek-v4.1-flash'
});

assert.equal(tokenHubModelType({ harnessProduct: 'tokenhub.3d' }), undefined);
assert.equal(buildTokenHubModelPayload({ routeKey: 'tencent:embedding', harnessProduct: 'tokenhub.embedding' }, 1), null);
assert.equal(buildTokenHubModelPayload(textRoute, 0), null);
assert.equal(tokenHubModelType({ harnessProduct: 'tokenhub.image' }), 'image');
assert.equal(tokenHubModelType({ harnessProduct: 'tokenhub.video' }), 'video');
assert.equal(tokenHubModelType({ harnessProduct: 'tokenhub.audio' }), 'audio');
assert.equal(tokenHubModelCode('tencent:Vendor/Model Name'), 'tokenhub-tencent-vendor-model-name');
assert.equal(tokenHubGenerateMode({ capabilityDefinitions: [{ generateMode: 'text_to_video', defaultCapability: true }] }), 'text_to_video');
assert.equal(tokenHubGenerateMode({ capabilityDefinitions: [{ generateMode: 'unused', enabled: false }, { generateMode: 'fallback', enabled: true }] }), 'fallback');
assert.equal(tokenHubGenerateMode({ harnessProduct: 'tokenhub.image', capabilityDefinitions: { nodeType: 'ARRAY' } }), 'text_to_image');
assert.equal(tokenHubGenerateMode({ harnessProduct: 'tokenhub.video' }), 'text_to_video');
assert.equal(tokenHubGenerateMode({ harnessProduct: 'tokenhub.audio' }), 'audio');

console.log('tokenhub import tests passed');
