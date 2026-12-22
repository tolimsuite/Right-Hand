import { describe, expect, it } from 'vitest'
import { STUDIO_EMPTY_PRESETS } from '@/config/studioEmptyPresets'
import { studioNodeEmptyNextSteps } from '@/config/studioNodeEmptyNextSteps'
import type { StudioNodeData, StudioNodeKind, StudioWorkspaceSnapshot } from '@/types/studio'
import { createStudioNode } from './studioGraph'
import { applyStudioEmptyPreset } from './applyStudioEmptyPreset'
import { isStudioNodeEmptyActionTarget } from './studioNodeEmptyActions'

function snapshotWith(kind: StudioNodeKind, patch: Partial<StudioNodeData> = {}): { snapshot: StudioWorkspaceSnapshot; anchorId: string } {
  const anchor = createStudioNode(kind, { x: 0, y: 0 }, patch)
  return { anchorId: anchor.id, snapshot: { nodes: [anchor], edges: [], zones: [], groups: [] } as StudioWorkspaceSnapshot }
}

function emptyTarget(data: StudioNodeData, connected = false) {
  return isStudioNodeEmptyActionTarget(data, connected)
}

describe('empty node quick next steps', () => {
  it('exposes the upstream workflow presets per node kind, independent of model capabilities', () => {
    expect(studioNodeEmptyNextSteps('text').map(step => step.label)).toEqual(['自己编写', '文生视频', '图片反推提示词', '文字生音乐'])
    expect(studioNodeEmptyNextSteps('video').map(step => step.label)).toEqual(['图生视频', '首帧生视频', '首尾帧生视频'])
    expect(studioNodeEmptyNextSteps('image').map(step => step.label)).toEqual(['图生图', '图片高清'])
    expect(studioNodeEmptyNextSteps('voice').map(step => step.label)).toEqual(['音频生视频'])
    expect(studioNodeEmptyNextSteps('storyboard_script').map(step => step.label)).toEqual(['自己编写分镜脚本', '剧本生成分镜脚本', '角色生成分镜脚本'])
    expect(studioNodeEmptyNextSteps('note')).toEqual([])
  })

  it('shows actions only for empty, unconnected, unconsumed and non-generating nodes', () => {
    const { snapshot } = snapshotWith('text')
    const text = snapshot.nodes[0].data
    expect(emptyTarget(text)).toBe(true)
    expect(emptyTarget({ ...text, emptyNextStepConsumed: true })).toBe(false)
    expect(emptyTarget(text, true)).toBe(false)
    expect(emptyTarget({ ...text, status: 'generating' })).toBe(false)
    expect(emptyTarget({ ...text, status: 'queued' })).toBe(false)
    expect(emptyTarget({ ...text, prompt: '已经有内容的文本' })).toBe(false)
    expect(emptyTarget({ ...text, textEditingEnabled: true })).toBe(false)
    const image = snapshotWith('image').snapshot.nodes[0].data
    expect(emptyTarget(image)).toBe(true)
    expect(emptyTarget({ ...image, mediaUrl: 'https://example.com/a.png' })).toBe(false)
  })

  it('applies every preset: patches the anchor, creates nodes/edges, links references and selects the target', () => {
    for (const preset of Object.values(STUDIO_EMPTY_PRESETS)) {
      const { snapshot, anchorId } = snapshotWith(preset.anchorKind, { prompt: '自定义空节点', documentContent: undefined })
      const result = applyStudioEmptyPreset({ snapshot, anchorNodeId: anchorId, presetId: preset.id })
      expect(result, preset.id).not.toBeNull()
      expect(result!.snapshot.nodes).toHaveLength(1 + preset.nodes.length)
      expect(result!.snapshot.edges).toHaveLength(preset.edges.length)
      expect(result!.childIds).toHaveLength(1 + preset.nodes.length)
      expect(result!.snapshot.nodes.filter(node => node.selected).map(node => node.id)).toEqual([result!.selectedNodeId])
      expect(result!.snapshot.nodes.every(node => node.data.emptyNextStepConsumed === true)).toBe(true)
      const anchor = result!.snapshot.nodes.find(node => node.id === anchorId)!
      for (const [key, value] of Object.entries(preset.anchorPatch ?? {})) {
        if (key !== 'generationOptions') expect(anchor.data[key as keyof StudioNodeData]).toEqual(value)
      }
      // Applying the same preset again on the consumed anchor must not create duplicates.
      expect(applyStudioEmptyPreset({ snapshot: result!.snapshot as StudioWorkspaceSnapshot, anchorNodeId: anchorId, presetId: preset.id })).toBeNull()
    }
  })

  it('sets the first/last frame option and storyboard source reference as upstream presets specify', () => {
    const firstLast = snapshotWith('video')
    const applied = applyStudioEmptyPreset({ snapshot: firstLast.snapshot, anchorNodeId: firstLast.anchorId, presetId: 'first-last-frame-to-video' })!
    const anchor = applied.snapshot.nodes.find(node => node.id === firstLast.anchorId)!
    expect(anchor.data.generationOptions?.endFrameEnabled).toBe(true)
    expect(anchor.data.title).toBe('首尾帧生视频')
    expect(applied.snapshot.edges).toHaveLength(2)

    const script = snapshotWith('storyboard_script')
    const storyboard = applyStudioEmptyPreset({ snapshot: script.snapshot, anchorNodeId: script.anchorId, presetId: 'script-to-storyboard' })!
    const source = storyboard.snapshot.nodes.find(node => node.data.kind === 'text')!
    expect(storyboard.snapshot.nodes.find(node => node.id === script.anchorId)?.data.sourceScriptNodeId).toBe(source.id)

    const hd = snapshotWith('image')
    const hdResult = applyStudioEmptyPreset({ snapshot: hd.snapshot, anchorNodeId: hd.anchorId, presetId: 'image-hd' })!
    expect(hdResult.snapshot.nodes.find(node => node.id !== hd.anchorId)?.data.mediaUrl).toMatch(/^data:image\/svg\+xml/)
    expect(hdResult.snapshot.nodes.find(node => node.id === hd.anchorId)?.data.imagePurpose).toBe('hd')
  })

  it('refuses presets on an anchor of another kind', () => {
    const text = snapshotWith('text')
    expect(applyStudioEmptyPreset({ snapshot: text.snapshot, anchorNodeId: text.anchorId, presetId: 'image-to-video' })).toBeNull()
  })
})
