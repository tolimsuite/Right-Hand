import assert from 'node:assert/strict';
import {
  DEFERRED_PREVIEW_PROMPT,
  hasDeferredImagePrompt,
  withInjectedPreviewPrompt,
  withoutInjectedPreviewPrompt
} from '../src/views/right-hand/aimanage/modelParameterPreviewRules.ts';

const fields = [{ name: 'prompt' }];
assert.equal(hasDeferredImagePrompt('image', fields), true);
assert.equal(hasDeferredImagePrompt('video', fields), false);
assert.equal(hasDeferredImagePrompt('image', []), false);

const placeholderPreview = { negative_prompt: '不要水印' };
const injectPlaceholder = hasDeferredImagePrompt('image', fields) && placeholderPreview.prompt == null;
assert.equal(injectPlaceholder, true);
const injected = withInjectedPreviewPrompt(placeholderPreview, injectPlaceholder);
assert.equal(injected.prompt, DEFERRED_PREVIEW_PROMPT);
assert.equal(placeholderPreview.prompt, undefined);
const cleaned = withoutInjectedPreviewPrompt({ ...injected, size: '1024x1024' }, injectPlaceholder);
assert.deepEqual(cleaned, { negative_prompt: '不要水印', size: '1024x1024' });
assert.equal('prompt' in cleaned, false);

for (const userPrompt of ['用户自定义提示词', '']) {
  const userPreview = { prompt: userPrompt, negative_prompt: '不要文字' };
  const injectUser = hasDeferredImagePrompt('image', fields) && userPreview.prompt == null;
  assert.equal(injectUser, false);
  assert.equal(withInjectedPreviewPrompt(userPreview, injectUser), userPreview);
  const preserved = withoutInjectedPreviewPrompt({ ...userPreview, size: '1k' }, injectUser);
  assert.equal(preserved.prompt, userPrompt);
  assert.equal(preserved.negative_prompt, '不要文字');
  assert.equal(preserved.size, '1k');
}

console.log('model preview prompt tests passed: placeholderRemoved=1 userPromptPreserved=2 deferredGuards=3');