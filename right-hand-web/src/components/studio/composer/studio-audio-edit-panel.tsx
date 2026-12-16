'use client'

import {useTranslation} from '@/locales'
import {useRef} from 'react'
import {ArrowUpOutlined, CloseOutlined} from '@ant-design/icons'
import {InputNumber} from 'antd'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {AudioEdit as StudioAudioEdit} from '@/types/audio'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useAudioEditor as useStudioAudioEditor} from '@/stores/canvas/audio-editor'
import {runStudioAudioOperation} from '@/hooks/studio/use-audio-operation'
import {AUDIO_OPERATION_LABELS, audioDerivedTitle, audioEditProblem} from '@/utils/studio/audio-edit'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import '@/components/canvas/node/audio/audio-tools-styles'

export function StudioAudioEditPanel({
    node,
    edit,
    sourceEditor
}: {
    node: StudioCanvasNode
    edit: StudioAudioEdit
    sourceEditor: boolean
}) {
    const translate = useTranslation()
    const submitting = useRef(false)
    const busy = !sourceEditor && (node.data.status === 'generating' || Boolean(node.data.audioRunId))
    const problem = audioEditProblem(edit)
    const patch = (value: Partial<StudioAudioEdit>) => {
        if (busy) return
        if (sourceEditor) useStudioAudioEditor.getState().patch(value)
        else useStudioUiStore.getState().updateNodeData(node.id, {audioEdit: {...edit, ...value}}, false)
    }
    const cancel = () => {
        if (busy) return
        if (sourceEditor) useStudioAudioEditor.getState().close()
        else {
            const store = useStudioUiStore.getState()
            store.deleteNodes([node.id])
            store.selectNodes([edit.sourceNodeId])
        }
    }
    const submit = async () => {
        if (busy || problem || submitting.current) return
        submitting.current = true
        try {
            const state = useStudioUiStore.getState()
            if (sourceEditor && state.nodes.find((item) => item.id === node.id)?.data.mediaUrl !== edit.sourceAudioUrl)
                return
            const frozen = structuredClone(edit)
            const id = sourceEditor
                ? state.deriveAudioNodes(node.id, [
                      {
                          title: audioDerivedTitle(frozen),
                          audioEdit: frozen,
                          status: 'queued',
                          composerHidden: false,
                          prompt: ''
                      }
                  ])[0]
                : node.id
            if (!id) return
            if (sourceEditor) useStudioAudioEditor.getState().close()
            await runStudioAudioOperation(frozen, id)
        } finally {
            submitting.current = false
        }
    }
    const custom = edit.operation === 'CUSTOM_SPLIT'
    return (
        <div className={`audio-edit${custom ? ' audio-edit--custom' : ''}`}>
            <header>
                <StudioCanvasTooltip title={translate('components.studio.composer.studio.audio.edit.panel.e50dc700')}>
                    <button
                        type="button"
                        aria-label={translate('components.studio.composer.studio.audio.edit.panel.3c50a640')}
                        disabled={busy}
                        onClick={cancel}
                    >
                        <CloseOutlined />
                    </button>
                </StudioCanvasTooltip>
                <strong>{AUDIO_OPERATION_LABELS[edit.operation]}</strong>
            </header>
            {edit.operation === 'TRIM' && (
                <div className="audio-edit__range">
                    <label>
                        {translate('components.studio.composer.studio.audio.edit.panel.10f41ed0')}
                        <InputNumber
                            aria-label={translate('components.studio.composer.studio.audio.edit.panel.c5437cae')}
                            min={0}
                            max={edit.endSeconds - 0.05}
                            step={0.01}
                            precision={2}
                            value={edit.startSeconds}
                            disabled={busy}
                            onChange={(value) => {
                                if (value != null) patch({startSeconds: value})
                            }}
                        />
                    </label>
                    <label>
                        {translate('components.studio.composer.studio.audio.edit.panel.4f6e5cdb')}
                        <InputNumber
                            aria-label={translate('components.studio.composer.studio.audio.edit.panel.86104766')}
                            min={edit.startSeconds + 0.05}
                            max={edit.durationSeconds}
                            step={0.01}
                            precision={2}
                            value={edit.endSeconds}
                            disabled={busy}
                            onChange={(value) => {
                                if (value != null) patch({endSeconds: value})
                            }}
                        />
                    </label>
                </div>
            )}
            {edit.operation === 'SPEED' && (
                <div className="audio-edit__speed">
                    <span>0.2x</span>
                    <input
                        aria-label={translate('components.studio.composer.studio.audio.edit.panel.84d14632')}
                        type="range"
                        min="0.2"
                        max="3"
                        step="0.01"
                        value={edit.speed}
                        disabled={busy}
                        onChange={(event) => patch({speed: Number(event.target.value)})}
                    />
                    <span>3x</span>
                    <InputNumber
                        aria-label={translate('components.studio.composer.studio.audio.edit.panel.8df39dcd')}
                        min={0.2}
                        max={3}
                        step={0.01}
                        precision={2}
                        value={edit.speed}
                        disabled={busy}
                        onChange={(value) => {
                            if (value != null) patch({speed: value})
                        }}
                        suffix="x"
                    />
                </div>
            )}
            {custom && (
                <textarea
                    aria-label={translate('components.studio.composer.studio.audio.edit.panel.14c86fd2')}
                    maxLength={2000}
                    value={edit.instruction}
                    disabled={busy}
                    placeholder={translate('components.studio.composer.studio.audio.edit.panel.1b582b59')}
                    onChange={(event) => patch({instruction: event.target.value})}
                />
            )}
            <footer>
                {custom && (
                    <button type="button" disabled={busy} onClick={cancel}>
                        {translate('components.studio.composer.studio.audio.edit.panel.000894d0')}
                    </button>
                )}
                <StudioCanvasTooltip
                    title={
                        problem ||
                        (busy
                            ? translate('components.studio.composer.studio.audio.edit.panel.df2043c7')
                            : translate('components.studio.composer.studio.audio.edit.panel.caff9be0'))
                    }
                >
                    <button
                        type="button"
                        className="audio-edit__submit"
                        disabled={busy || Boolean(problem)}
                        aria-label={
                            custom
                                ? translate('components.studio.composer.studio.audio.edit.panel.83a1db40')
                                : translate('components.studio.composer.studio.audio.edit.panel.692d932f')
                        }
                        onClick={() => void submit()}
                    >
                        {busy ? (
                            translate('components.studio.composer.studio.audio.edit.panel.b5c590ac')
                        ) : custom ? (
                            translate('components.studio.composer.studio.audio.edit.panel.83a1db40')
                        ) : edit.operation === 'TRIM' ? (
                            translate('components.studio.composer.studio.audio.edit.panel.cf9c3c3d')
                        ) : (
                            <ArrowUpOutlined />
                        )}
                    </button>
                </StudioCanvasTooltip>
            </footer>
        </div>
    )
}
