'use client'

import {useTranslation} from '@/locales'
import {ScissorOutlined} from '@ant-design/icons'
import {useUiStore} from '@/stores/canvas/ui'
import {dispatchSmartEdit, openSmartEditEditor, useSmartEdit} from '@/stores/canvas/smart-edit'
import {SmartEditPreview, SmartEditSourcePreview} from './smart-edit-preview'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import type {NodeData} from '@/types'
import {defaultSmartEditState, SMART_EDIT_PLAYBOOKS, smartEditSources} from '@/utils/studio/smart-edit'
import './smart-edit-editor-styles'

export function SmartEditNode({nodeId, data}: {nodeId: string; data: NodeData}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const current = useUiStore((state) => state.nodes.find((node) => node.id === nodeId)?.data) ?? data
    const source = useUiStore((state) =>
        smartEditSources(nodeId, state.nodes, state.edges).find((item) => item.data.kind === 'video')
    )
    const hasSources = useUiStore((state) => smartEditSources(nodeId, state.nodes, state.edges).length > 0)
    const scopeKey = useUiStore((state) => state.scopeKey)
    const editorOpen = useSmartEdit((state) => state.scopeKey === scopeKey && state.nodeId === nodeId)
    const chrome = useSmartEdit((state) => state.chrome)
    const draft = useSmartEdit((state) =>
        state.scopeKey === scopeKey && state.nodeId === nodeId ? state.previewTimeline : null
    )
    const edit = current.smartEdit ?? defaultSmartEditState()
    const previewEdit = draft && !edit.timelineInitialized ? {...edit, timeline: draft} : edit
    const docked = editorOpen && chrome === 'docked'
    const exporting = useSmartEdit((state) => state.exportProgress[`${scopeKey}:${nodeId}`] !== undefined)
    const owner = runtime?.nodeEditLockOwner(nodeId)
    const readOnly = exporting || Boolean(runtime && (!runtime.canEdit || !runtime.canMutate || owner))
    const hasTimeline = Object.values(previewEdit.timeline).some((items) => Array.isArray(items) && items.length > 0)
    return (
        <section
            className={`smart-edit-node nowheel${docked ? ' is-preview' : ''}`}
            aria-label={
                docked
                    ? translate('components.canvas.node.smart.edit.smart.edit.node.d7752ab1')
                    : translate('components.canvas.node.smart.edit.smart.edit.node.914abab4')
            }
        >
            {!docked ? (
                <div
                    className="smart-edit-node__playbooks"
                    role="tablist"
                    aria-label={translate('components.canvas.node.smart.edit.smart.edit.node.24e62884')}
                >
                    {SMART_EDIT_PLAYBOOKS.map((item, index) => (
                        <StudioComposerChip
                            key={item.id}
                            label={item.label}
                            arrow={false}
                            role="tab"
                            aria-selected={edit.playbook === item.id}
                            active={edit.playbook === item.id}
                            tabIndex={edit.playbook === item.id ? 0 : -1}
                            className="nodrag"
                            disabled={readOnly || current.status === 'generating'}
                            onClick={() => dispatchSmartEdit(nodeId, {type: 'setPlaybook', playbook: item.id})}
                            onKeyDown={(event) => {
                                const next =
                                    event.key === 'ArrowRight'
                                        ? (index + 1) % 3
                                        : event.key === 'ArrowLeft'
                                          ? (index + 2) % 3
                                          : event.key === 'Home'
                                            ? 0
                                            : event.key === 'End'
                                              ? 2
                                              : -1
                                if (next < 0) return
                                event.preventDefault()
                                event.stopPropagation()
                                dispatchSmartEdit(nodeId, {
                                    type: 'setPlaybook',
                                    playbook: SMART_EDIT_PLAYBOOKS[next].id
                                })
                                ;(event.currentTarget.parentElement?.children[next] as HTMLElement)?.focus()
                            }}
                        />
                    ))}
                </div>
            ) : null}
            {hasSources || hasTimeline || current.mediaUrl ? (
                <div className="smart-edit-node__preview nodrag">
                    {editorOpen && chrome === 'expanded' ? (
                        <span className="smart-edit-node__hint">
                            {translate('components.canvas.node.smart.edit.smart.edit.node.0d3a628f')}
                        </span>
                    ) : hasTimeline ? (
                        <SmartEditPreview
                            nodeId={nodeId}
                            edit={previewEdit}
                            aspectRatio={current.generationOptions?.aspectRatio}
                            active={docked}
                        />
                    ) : source?.data.mediaUrl || current.mediaUrl ? (
                        <SmartEditSourcePreview url={source?.data.mediaUrl || current.mediaUrl!} />
                    ) : (
                        <span className="smart-edit-node__hint">
                            {translate('components.canvas.node.smart.edit.smart.edit.node.197c8362')}
                        </span>
                    )}
                    {!editorOpen ? (
                        <button
                            type="button"
                            data-smart-edit-open={nodeId}
                            className="smart-edit-node__open-label"
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.node.f81b6ceb')}
                            onClick={() => openSmartEditEditor(nodeId)}
                        >
                            <ScissorOutlined />{' '}
                            {translate('components.canvas.node.smart.edit.smart.edit.node.f81b6ceb')}
                        </button>
                    ) : null}
                </div>
            ) : (
                <div className="smart-edit-node__empty">
                    <ScissorOutlined />
                    <p>{translate('components.canvas.node.smart.edit.smart.edit.node.2daf862f')}</p>
                </div>
            )}
            {!docked && current.errorMessage ? <small role="alert">{current.errorMessage}</small> : null}
            {!docked && owner ? (
                <small>
                    {translate('components.canvas.node.smart.edit.smart.edit.node.ddcefe0b', {p0: owner ?? ''})}
                </small>
            ) : null}
        </section>
    )
}
