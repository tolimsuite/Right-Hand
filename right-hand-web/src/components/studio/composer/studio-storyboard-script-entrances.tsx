'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useState} from 'react'
import {FileTextOutlined, LinkOutlined} from '@ant-design/icons'
import {Button, message, Modal, Select, Tooltip} from 'antd'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {nodeToComposerRef as studioNodeToComposerRef} from '@/utils/studio/reference-picker'
import {upsertComposerRef} from '@/utils/studio/composer-refs'
import {storyboardRowsToPrompt, studioStoryboardProgress} from '@/utils/studio/storyboard-script'
import {resolveScriptNodeText as resolveStudioScriptNodeText} from '@/utils/studio/script-node'
import {StudioComposerChip} from './studio-composer-chip'
import {
    StudioStoryboardScriptWorkflowModal,
    type StudioStoryboardWorkflowDraft
} from './studio-storyboard-script-workflow-modal'

export function StudioStoryboardScriptEntrances({
    node,
    variant = 'chips'
}: {
    node: StudioCanvasNode
    variant?: 'chips' | 'legacy'
}) {
    const translate = useTranslation()
    const nodes = useStudioUiStore((state) => state.nodes)
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const addConnection = useStudioUiStore((state) => state.addConnection)
    const [tableOpen, setTableOpen] = useState(false)
    const [sourceOpen, setSourceOpen] = useState(false)
    const [sourceId, setSourceId] = useState('')
    const content = resolveStudioScriptNodeText(node.data)
    const empty = !content
    const candidates = nodes.filter(
        (item) =>
            item.id !== node.id &&
            (item.data.kind === 'text' || item.data.kind === 'storyboard_script') &&
            resolveStudioScriptNodeText(item.data)
    )
    const source = candidates.find((item) => item.id === sourceId)
    const realGenerateReason = translate('components.studio.composer.studio.storyboard.script.entrances.ec75cf0b')

    useEffect(() => {
        const openEditor = (event: Event) => {
            const nodeId = String((event as CustomEvent<{nodeId?: string}>).detail?.nodeId ?? '')
            if (nodeId === node.id) setTableOpen(true)
        }
        window.addEventListener('studio:open-storyboard-editor', openEditor)
        return () => window.removeEventListener('studio:open-storyboard-editor', openEditor)
    }, [node.id])

    const connectSource = () => {
        if (!source) return
        const sourceText = resolveStudioScriptNodeText(source.data)
        updateNodeData(node.id, {
            prompt: translate('components.studio.composer.studio.storyboard.script.entrances.cf89674f', {
                p0: source.data.title ?? '',
                p1: sourceText ?? ''
            }),
            composerRefs: upsertComposerRef(node.data.composerRefs, studioNodeToComposerRef(source)),
            sourceScriptNodeId: source.id
        })
        if (!useStudioUiStore.getState().edges.some((edge) => edge.source === source.id && edge.target === node.id)) {
            addConnection({source: source.id, target: node.id, sourceHandle: null, targetHandle: null}, 'reference')
        }
        message.success(translate('components.studio.composer.studio.storyboard.script.entrances.636c6b3a'))
    }

    const saveDraft = useCallback(
        (draft: StudioStoryboardWorkflowDraft, recordHistory = false) => {
            const prompt = storyboardRowsToPrompt(draft.rows)
            const complete = studioStoryboardProgress(draft.rows, draft.assets).complete
            updateNodeData(
                node.id,
                {
                    storyboardRows: draft.rows,
                    storyboardAssets: draft.assets,
                    storyboardWorkflowStep: draft.step,
                    storyboardPromptMode: draft.promptMode,
                    prompt,
                    resultSummary: prompt,
                    mediaKind: 'text',
                    status: complete ? 'success' : 'empty',
                    errorMessage: undefined
                },
                recordHistory
            )
        },
        [node.id, updateNodeData]
    )

    const actions = !empty ? (
        <div className={variant === 'chips' ? 'studio-script-entrance-chips' : 'studio-script-local-actions'}>
            {variant === 'chips' ? (
                <>
                    <StudioComposerChip
                        icon={<FileTextOutlined aria-hidden />}
                        label={translate('components.studio.composer.studio.storyboard.script.entrances.305a2154')}
                        arrow={false}
                        onClick={() => setTableOpen(true)}
                    />
                    <StudioComposerChip
                        icon={<LinkOutlined aria-hidden />}
                        label={translate('components.studio.composer.studio.storyboard.script.entrances.c4615149')}
                        arrow={false}
                        onClick={() => setSourceOpen(true)}
                    />
                </>
            ) : (
                <>
                    <Button icon={<FileTextOutlined />} onClick={() => setTableOpen(true)}>
                        {translate('components.studio.composer.studio.storyboard.script.entrances.305a2154')}
                    </Button>
                    <Button icon={<LinkOutlined />} onClick={() => setSourceOpen(true)}>
                        {translate('components.studio.composer.studio.storyboard.script.entrances.c4615149')}
                    </Button>
                </>
            )}
        </div>
    ) : null

    return (
        <>
            {actions}
            {tableOpen ? (
                <StudioStoryboardScriptWorkflowModal
                    open
                    node={node}
                    onClose={() => setTableOpen(false)}
                    onSave={saveDraft}
                />
            ) : null}
            <Modal
                open={sourceOpen}
                title={translate('components.studio.composer.studio.storyboard.script.entrances.4cf34e51')}
                footer={null}
                className="create-flow-modal studio-script-source-modal"
                onCancel={() => setSourceOpen(false)}
            >
                <div className="studio-script-source">
                    <Select
                        value={sourceId || undefined}
                        placeholder={translate(
                            'components.studio.composer.studio.storyboard.script.entrances.6ab68868'
                        )}
                        options={candidates.map((item) => ({value: item.id, label: item.data.title}))}
                        onChange={setSourceId}
                    />
                    {!candidates.length ? (
                        <p>{translate('components.studio.composer.studio.storyboard.script.entrances.414af50a')}</p>
                    ) : null}
                    <p>
                        {translate('components.studio.composer.studio.storyboard.script.entrances.532b2958', {
                            p0: realGenerateReason ?? ''
                        })}
                    </p>
                    <div>
                        <Button disabled={!source} onClick={connectSource}>
                            {translate('components.studio.composer.studio.storyboard.script.entrances.90447a5c')}
                        </Button>
                        <Tooltip title={realGenerateReason}>
                            <span>
                                <Button type="primary" disabled>
                                    {translate(
                                        'components.studio.composer.studio.storyboard.script.entrances.47286913'
                                    )}
                                </Button>
                            </span>
                        </Tooltip>
                    </div>
                </div>
            </Modal>
        </>
    )
}
