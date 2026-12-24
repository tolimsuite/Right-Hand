import { describe, expect, it } from 'vitest'
import { studioInputMaterialAspectRatio, studioPreviewAspectRatio } from './studioPreviewAspectRatio'
import { rememberStudioMediaAspectRatio } from './studioMediaAspectRatioCache'

describe('studioPreviewAspectRatio', () => {
  it.each(['16:9','9:16','1:1','4:3','3:4','3:2','2:3','21:9'])('projects schema ratio %s', (aspect_ratio) => {
    const ratio = studioPreviewAspectRatio({ generationOptions: { modelParameters: { aspect_ratio } } })
    const [w,h] = aspect_ratio.split(':').map(Number); expect(ratio).toBeCloseTo(w/h)
  })
  it('projects ratio and nested settings, without model-code special cases', () => {
    expect(studioPreviewAspectRatio({ generationOptions: { modelParameters: { ratio: '9:16' } } })).toBeCloseTo(9/16)
    expect(studioPreviewAspectRatio({ generationOptions: { modelParameters: { settings: { aspect_ratio: '4:3' } } } })).toBeCloseTo(4/3)
    expect(studioPreviewAspectRatio({ generationOptions: { modelParameters: { settings: { ratio: '3:2' } } } })).toBeCloseTo(3/2)
  })
  it('uses custom size when no explicit ratio exists', () => {
    expect(studioPreviewAspectRatio({ generationOptions: { modelParameters: { size: '1024x768' } } })).toBeCloseTo(4/3)
    expect(studioPreviewAspectRatio({ generationOptions: { modelParameters: { settings: { size: '720×1280' } } } })).toBeCloseTo(9/16)
  })
  it('never falls back to legacy aspectRatio for explicit auto or adaptive', () => {
    expect(studioPreviewAspectRatio({ generationOptions: { modelParameters: { aspect_ratio: 'auto' } } })).toBeNull()
    expect(studioPreviewAspectRatio({ generationOptions: { aspectRatio: '9:16', modelParameters: { aspect_ratio: 'auto' } } })).toBeNull()
    expect(studioPreviewAspectRatio({ generationOptions: { aspectRatio: '9:16', modelParameters: { aspect_ratio: 'adaptive' } } })).toBeNull()
    expect(studioPreviewAspectRatio({ generationOptions: { aspectRatio: '21:9', modelParameters: { settings: { aspect_ratio: 'AUTO' } } } })).toBeNull()
    expect(studioPreviewAspectRatio({ generationOptions: { aspectRatio: '21:9', modelParameters: { aspect_ratio: 'unknown-mode' } } })).toBeNull()
  })
  it('keeps legacy compatibility only for nodes without any new schema ratio', () => {
    expect(studioPreviewAspectRatio({ generationOptions: { aspectRatio: '21:9' } })).toBeCloseTo(21/9)
    expect(studioPreviewAspectRatio({ generationOptions: { aspectRatio: '9:16', modelParameters: { seed: 7 } } })).toBeCloseTo(9/16)
  })
  it('uses real persisted media for auto and prioritizes intrinsic/persisted media over parameter inference', () => {
    expect(studioPreviewAspectRatio({ mediaAspectRatio: 3/4, generationOptions: { modelParameters: { aspect_ratio: 'auto' } } })).toBeCloseTo(3/4)
    expect(studioPreviewAspectRatio({ mediaAspectRatio: 3/4, generationOptions: { modelParameters: { aspect_ratio: '16:9' } } })).toBeCloseTo(3/4)
    expect(studioPreviewAspectRatio({ mediaAspectRatio: 3/4 }, { intrinsicAspectRatio: 2 })).toBeCloseTo(2)
    expect(studioPreviewAspectRatio({}, { intrinsicAspectRatio: 2, inputAspectRatio: 3 })).toBeCloseTo(2)
  })
  it('follows a real input material when the schema has no independent ratio, including auto nodes', () => {
    const ref = { mediaKind: 'image', inputRole: 'first_frame', previewUrl: 'https://files.test/input.png', mediaAspectRatio: 3/4 }
    expect(studioInputMaterialAspectRatio({ composerRefs: [ref] })).toBeCloseTo(3/4)
    // legacy option must not override the actual input material ratio
    expect(studioPreviewAspectRatio({ generationOptions: { aspectRatio: '16:9' }, composerRefs: [ref] })).toBeCloseTo(3/4)
    // explicit independent ratio still wins over the input
    expect(studioPreviewAspectRatio({ generationOptions: { modelParameters: { aspect_ratio: '16:9' } }, composerRefs: [ref] })).toBeCloseTo(16/9)
    // auto means model decides: input is a display follow only, never legacy
    expect(studioPreviewAspectRatio({ generationOptions: { aspectRatio: '16:9', modelParameters: { aspect_ratio: 'adaptive' } }, composerRefs: [ref] })).toBeCloseTo(3/4)
    // first frame is preferred; audio/text references never drive visual ratio
    expect(studioPreviewAspectRatio({ composerRefs: [
      { mediaKind: 'audio', mediaAspectRatio: 9 },
      { mediaKind: 'image', previewUrl: 'https://files.test/other.png', mediaAspectRatio: 1 },
      ref,
    ] })).toBeCloseTo(3/4)
  })
  it('uses decoded real media cache for input refs/start frames lacking persisted dimensions', () => {
    rememberStudioMediaAspectRatio('https://files.test/decoded-input.png', 400, 300)
    expect(studioPreviewAspectRatio({ composerRefs: [{ mediaKind: 'image', previewUrl: 'https://files.test/decoded-input.png' }] })).toBeCloseTo(4/3)
    expect(studioPreviewAspectRatio({ generationOptions: { startFrameUrl: 'https://files.test/decoded-input.png', aspectRatio: '9:16' } })).toBeCloseTo(4/3)
  })
  it('handles explicit input ratio option and invalid media ratios safely', () => {
    expect(studioPreviewAspectRatio({ generationOptions: { modelParameters: { aspect_ratio: 'auto' } } }, { inputAspectRatio: 2/3 })).toBeCloseTo(2/3)
    expect(studioPreviewAspectRatio({ mediaAspectRatio: -1, generationOptions: { modelParameters: { aspect_ratio: 'auto' } } }, { intrinsicAspectRatio: NaN })).toBeNull()
  })
})
