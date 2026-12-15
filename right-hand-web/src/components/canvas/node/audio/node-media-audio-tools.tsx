'use client'

import { ScissorOutlined, DashboardOutlined, SlidersOutlined } from '@ant-design/icons'
import { StudioChromeIcon } from '@/components/studio/theme/studio-chrome-icon'
import type { CanvasNode } from '@/types'
import type { AudioEdit, AudioOperation } from '@/types/audio'
import { useUiStore } from '@/stores/canvas/ui'
import { useAudioEditor } from '@/stores/canvas/audio-editor'
import { CanvasToolbarButton } from '../../chrome/canvas-toolbar-button'

export function NodeMediaAudioTools({ node }: { node: CanvasNode }) {
  const open = (operation: AudioOperation) => {
    const state = useUiStore.getState(), source = state.nodes.find((item) => item.id === node.id)
    if (!source?.data.mediaUrl || source.data.flowBinding) return
    const duration = Number(source.data.audioDurationSeconds) || 0
    const edit: AudioEdit = { operation, sourceNodeId: source.id, sourceAudioUrl: source.data.mediaUrl,
      sourceTitle: source.data.title, sourceRecordId: Number(source.data.recordId) || undefined,
      durationSeconds: duration, startSeconds: 0, endSeconds: duration, speed: 1, instruction: '' }
    if (operation === 'CUSTOM_SPLIT') {
      useAudioEditor.getState().close()
      state.deriveAudioNodes(source.id, [{ title: '音频生成器', status: 'empty', audioEdit: edit, composerHidden: false, prompt: '' }])
    } else useAudioEditor.getState().open({ ...edit, scopeKey: state.scopeKey })
  }
  return <>
    <CanvasToolbarButton showLabel label="裁剪" icon={<StudioChromeIcon name="audioTrim" fallback={<ScissorOutlined />} />} disabled={!node.data.audioDurationSeconds} onClick={() => open('TRIM')} />
    <CanvasToolbarButton showLabel label="变速" icon={<StudioChromeIcon name="audioSpeed" fallback={<DashboardOutlined />} />} onClick={() => open('SPEED')} />
    <CanvasToolbarButton showLabel label="自定义切分" icon={<StudioChromeIcon name="audioSplit" fallback={<SlidersOutlined />} />} onClick={() => open('CUSTOM_SPLIT')} />
  </>
}
