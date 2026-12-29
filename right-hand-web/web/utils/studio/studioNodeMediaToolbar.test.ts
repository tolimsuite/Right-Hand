import { describe, expect, it } from 'vitest'
import type { StudioCanvasNode } from '@/types/studio'
import { shouldShowStudioNodeMediaToolbar } from './studioNodeMediaToolbar'
import {
  resolveStudioNodeMediaPreviewKind,
  studioNodeMediaDownloadType
} from './studioNodeMedia'

const isImagePreviewUrl = (url: string) => /\.(?:avif|gif|jpe?g|png|svg|webp)(?:[?#]|$)/i.test(url)

function voiceNode(overrides: Partial<StudioCanvasNode['data']> = {}): StudioCanvasNode {
  return {
    id: 'voice-local',
    position: { x: 0, y: 0 },
    data: {
      kind: 'voice',
      mediaKind: 'audio',
      title: '音频',
      status: 'success',
      mediaUrl: 'http://127.0.0.1:8080/profile/upload/demo.mp3',
      ...overrides
    }
  } as StudioCanvasNode
}

describe('StudioNodeMediaToolbar audio download availability', () => {
  it('shows the selected single voice node toolbar in free mode so the media download action renders', () => {
    expect(shouldShowStudioNodeMediaToolbar(voiceNode(), 'free', 1)).toBe(true)
    expect(shouldShowStudioNodeMediaToolbar(voiceNode(), 'flow', 1)).toBe(false)
    expect(shouldShowStudioNodeMediaToolbar(voiceNode(), 'free', 2)).toBe(false)
    expect(shouldShowStudioNodeMediaToolbar(voiceNode({ mediaUrl: '' }), 'free', 1)).toBe(false)
    expect(shouldShowStudioNodeMediaToolbar(voiceNode({ status: 'generating' }), 'free', 1)).toBe(false)
  })

  it('labels audio node downloads as audio', () => {
    expect(studioNodeMediaDownloadType('voice', 'audio')).toBe('音频')
  })

  it('resolves preview actions for audio nodes alongside image and video nodes', () => {
    const audioUrl = 'http://127.0.0.1:8080/profile/upload/demo.mp3'
    expect(resolveStudioNodeMediaPreviewKind('voice', 'audio', audioUrl, isImagePreviewUrl)).toBe('audio')
    expect(resolveStudioNodeMediaPreviewKind('voice', undefined, audioUrl, isImagePreviewUrl)).toBeNull()
    expect(resolveStudioNodeMediaPreviewKind('image', 'image', 'http://127.0.0.1:8080/demo.png', isImagePreviewUrl)).toBe('image')
    expect(resolveStudioNodeMediaPreviewKind('video', 'video', 'http://127.0.0.1:8080/demo.mp4', isImagePreviewUrl)).toBe('video')
    expect(resolveStudioNodeMediaPreviewKind('video', undefined, 'http://127.0.0.1:8080/poster.png', isImagePreviewUrl)).toBe('image')
    expect(resolveStudioNodeMediaPreviewKind('voice', 'audio', '', isImagePreviewUrl)).toBeNull()
  })
})
