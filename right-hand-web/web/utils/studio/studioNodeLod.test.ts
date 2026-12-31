import { describe, expect, it } from 'vitest'
import type { StudioCanvasNode, StudioNodeData } from '@/types/studio'
import { createStudioNode } from '@/utils/studio/studioGraph'
import {
  isStudioEmptyAspectNode,
  rememberStudioMediaAspectRatio,
  studioMediaNodeDimensions,
  studioNodeDimensions
} from './studioNodeLod'

function visualNode(kind: 'image' | 'video', data: Partial<StudioNodeData> = {}): StudioCanvasNode {
  return createStudioNode(kind, { x: 0, y: 0 }, { title: `${kind}-test`, ...data })
}

function ratioOf(size: { width: number; height: number }): number {
  return size.width / size.height
}

function expectSafeSize(size: { width: number; height: number }): void {
  expect(Number.isFinite(size.width)).toBe(true)
  expect(Number.isFinite(size.height)).toBe(true)
  expect(size.width).toBeGreaterThanOrEqual(280)
  expect(size.width).toBeLessThanOrEqual(640)
  expect(size.height).toBeGreaterThanOrEqual(200)
  expect(size.height).toBeLessThanOrEqual(640)
}

describe('studioNodeDimensions empty visual aspect ratio', () => {
  it.each([
    ['3:4', 3 / 4],
    ['9:16', 9 / 16],
    ['1:1', 1],
    ['16:9', 16 / 9]
  ] as const)('recomputes empty video nodes for model aspect_ratio %s', (aspectRatio, expectedRatio) => {
    const node = visualNode('video', {
      generationOptions: { modelParameters: { aspect_ratio: aspectRatio } }
    })
    const size = studioNodeDimensions(node)
    expect(size).toEqual(studioMediaNodeDimensions(expectedRatio))
    expect(ratioOf(size)).toBeCloseTo(expectedRatio, 2)
    expectSafeSize(size)
  })

  it('changes an empty video node size between 16:9 and 3:4 without model-specific branches', () => {
    const wide = studioNodeDimensions(visualNode('video', {
      generationOptions: { modelParameters: { aspect_ratio: '16:9' } }
    }))
    const portrait = studioNodeDimensions(visualNode('video', {
      generationOptions: { modelParameters: { aspect_ratio: '3:4' } }
    }))
    expect(wide).not.toEqual(portrait)
    expect(wide.width).toBeGreaterThan(wide.height)
    expect(portrait.height).toBeGreaterThan(portrait.width)
    expect(ratioOf(portrait)).toBeCloseTo(3 / 4, 2)
  })

  it.each([
    ['aspect_ratio', { aspect_ratio: '3:4' }, 3 / 4],
    ['ratio', { ratio: '9:16' }, 9 / 16],
    ['settings.aspect_ratio', { settings: { aspect_ratio: '4:3' } }, 4 / 3],
    ['settings.ratio', { settings: { ratio: '3:2' } }, 3 / 2],
    ['size', { size: '1024x768' }, 4 / 3],
    ['settings.size', { settings: { size: '720×1280' } }, 9 / 16]
  ] as const)('recomputes empty image and video nodes for %s', (_, modelParameters, expectedRatio) => {
    for (const kind of ['image', 'video'] as const) {
      const size = studioNodeDimensions(visualNode(kind, {
        generationOptions: { modelParameters }
      }))
      expect(size).toEqual(studioMediaNodeDimensions(expectedRatio))
      expect(ratioOf(size)).toBeCloseTo(expectedRatio, 2)
      expectSafeSize(size)
    }
  })

  it('keeps the legacy aspectRatio fallback for empty visual nodes', () => {
    const size = studioNodeDimensions(visualNode('image', {
      generationOptions: { aspectRatio: '21:9' }
    }))
    expect(size).toEqual(studioMediaNodeDimensions(21 / 9))
  })

  it.each([
    ['missing', undefined],
    ['auto', { aspect_ratio: 'auto' }],
    ['adaptive', { aspect_ratio: 'adaptive' }],
    ['uppercase AUTO', { aspect_ratio: 'AUTO' }],
    ['unknown mode', { aspect_ratio: 'unknown-mode' }],
    ['zero denominator', { aspect_ratio: '3:0' }],
    ['empty ratio', { aspect_ratio: '' }],
    ['negative ratio', { aspect_ratio: -2 }],
    ['zero ratio', { aspect_ratio: 0 }],
    ['invalid size', { size: 'not-a-size' }],
    ['zero size', { size: '0x0' }]
  ] as const)('falls back to the 16:9 empty default for %s', (_, modelParameters) => {
    for (const kind of ['image', 'video'] as const) {
      const size = studioNodeDimensions(visualNode(kind, modelParameters
        ? { generationOptions: { modelParameters } }
        : {}))
      expect(size).toEqual({ width: 480, height: 270 })
      expect(ratioOf(size)).toBeCloseTo(16 / 9, 4)
      expectSafeSize(size)
    }
  })

  it('keeps real media and persisted media ratio ahead of generation parameter changes', () => {
    const withPersisted = visualNode('video', {
      mediaUrl: 'https://files.test/generated-video-a.mp4',
      mediaAspectRatio: 9 / 16,
      generationOptions: { modelParameters: { aspect_ratio: '16:9' } }
    })
    expect(studioNodeDimensions(withPersisted)).toEqual(studioMediaNodeDimensions(9 / 16))

    const withIntrinsic = visualNode('video', {
      mediaUrl: 'https://files.test/generated-video-b.mp4',
      generationOptions: { modelParameters: { aspect_ratio: '16:9' } }
    })
    expect(studioNodeDimensions(withIntrinsic, 4 / 3)).toEqual(studioMediaNodeDimensions(4 / 3))
  })

  it('keeps decoded media cache ahead of generation parameters for nodes with mediaUrl', () => {
    const mediaUrl = 'https://files.test/cached-video-ratio-check.mp4'
    rememberStudioMediaAspectRatio(mediaUrl, 400, 300)
    const node = visualNode('video', {
      mediaUrl,
      generationOptions: { modelParameters: { aspect_ratio: '9:16' } }
    })
    const size = studioNodeDimensions(node)
    expect(size).toEqual(studioMediaNodeDimensions(4 / 3))
    expect(ratioOf(size)).toBeCloseTo(4 / 3, 2)
  })

  it('keeps persisted mediaAspectRatio ahead of model parameters on nodes without mediaUrl', () => {
    const node = visualNode('video', {
      mediaAspectRatio: 3 / 4,
      generationOptions: { modelParameters: { aspect_ratio: '16:9' } }
    })
    expect(studioNodeDimensions(node)).toEqual(studioMediaNodeDimensions(3 / 4))
  })

  it('keeps studioMediaNodeDimensions bounds for extreme explicit ratios', () => {
    for (const ratio of ['0.001:1', '1:0.001', '100:1', '1:100']) {
      const size = studioNodeDimensions(visualNode('video', {
        generationOptions: { modelParameters: { aspect_ratio: ratio } }
      }))
      expectSafeSize(size)
    }
  })

  it('recognizes generic empty visual nodes for shared aspect UI without treating real media as empty', () => {
    expect(isStudioEmptyAspectNode(visualNode('video').data)).toBe(true)
    expect(isStudioEmptyAspectNode(visualNode('image').data)).toBe(true)
    expect(isStudioEmptyAspectNode(visualNode('video', {
      mediaUrl: 'https://files.test/real-video.mp4'
    }).data)).toBe(false)
    expect(isStudioEmptyAspectNode(visualNode('video', {
      videoPurpose: 'hd'
    }).data)).toBe(false)
  })
})
