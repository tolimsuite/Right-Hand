'use client'

import {useTranslation} from '@/locales'
import {DashboardOutlined, ScissorOutlined, SlidersOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import type {CanvasNode} from '@/types'
import type {AudioEdit, AudioOperation} from '@/types/audio'
import {useUiStore} from '@/stores/canvas/ui'
import {useAudioEditor} from '@/stores/canvas/audio-editor'
import {CanvasToolbarButton} from '../../chrome/canvas-toolbar-button'

export function NodeMediaAudioTools({node}: {node: CanvasNode}) {
    const translate = useTranslation()
    const open = (operation: AudioOperation) => {
        const state = useUiStore.getState(),
            source = state.nodes.find((item) => item.id === node.id)
        if (!source?.data.mediaUrl || source.data.flowBinding) return
        const duration = Number(source.data.audioDurationSeconds) || 0
        const edit: AudioEdit = {
            operation,
            sourceNodeId: source.id,
            sourceAudioUrl: source.data.mediaUrl,
            sourceTitle: source.data.title,
            sourceRecordId: Number(source.data.recordId) || undefined,
            durationSeconds: duration,
            startSeconds: 0,
            endSeconds: duration,
            speed: 1,
            instruction: ''
        }
        if (operation === 'CUSTOM_SPLIT') {
            useAudioEditor.getState().close()
            state.deriveAudioNodes(source.id, [
                {
                    title: translate('components.canvas.node.audio.node.media.audio.tools.0c5d1a2d'),
                    status: 'empty',
                    audioEdit: edit,
                    composerHidden: false,
                    prompt: ''
                }
            ])
        } else useAudioEditor.getState().open({...edit, scopeKey: state.scopeKey})
    }
    return (
        <>
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.audio.node.media.audio.tools.97e8368f')}
                icon={<StudioChromeIcon name="audioTrim" fallback={<ScissorOutlined />} />}
                disabled={!node.data.audioDurationSeconds}
                onClick={() => open('TRIM')}
            />
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.audio.node.media.audio.tools.4187e4b0')}
                icon={<StudioChromeIcon name="audioSpeed" fallback={<DashboardOutlined />} />}
                onClick={() => open('SPEED')}
            />
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.audio.node.media.audio.tools.b992ff64')}
                icon={<StudioChromeIcon name="audioSplit" fallback={<SlidersOutlined />} />}
                onClick={() => open('CUSTOM_SPLIT')}
            />
        </>
    )
}
