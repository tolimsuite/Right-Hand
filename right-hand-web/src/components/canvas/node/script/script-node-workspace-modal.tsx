'use client'

import {useLocale, useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import {Button, message, Modal} from 'antd'
import {CloseOutlined, CopyOutlined, EditOutlined, HighlightOutlined} from '@ant-design/icons'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {CanvasScriptAgentPanel} from '../../chrome/canvas-script-agent-panel'
import StoryScriptAgentPanel from '@/components/steps/story-script-agent/story-script-agent-panel'
import {useStoryScriptAgent} from '@/hooks/use-story-script-agent'
import {useCreationStore} from '@/stores/canvas/creation'
import {useStudioStoryScriptAgent} from '@/components/studio/studio-story-script-agent-provider'
import {usePanelPresence} from '@/hooks/studio/use-panel-presence'
import {useScriptNodeSave} from '@/hooks/studio/use-script-node-save'
import type {FlowBinding} from '@/types'
import type {EditorTextSelection} from '@/utils/quill/editor-text-selection'
import {formatEditorSelectionLocation} from '@/utils/quill/editor-text-selection'
import {
    htmlPureTextCharCount,
    htmlToPlainText,
    isHtmlContentEmpty,
    scriptApiTextToEditorHtml,
    STORY_SCRIPT_MAX_CHARS_MOVIE,
    STORY_SCRIPT_MAX_CHARS_SERIES
} from '@/utils/html-plain'
import {
    editorTextSelectionKey,
    normalizeStoryScriptAgentReferences,
    parseStoryScriptAgentReplacements,
    storyScriptAgentReferencesOverlap
} from '@/utils/story-script-agent-reference'
import {applyPlainTextReplacements, readPlainTextSelectionFromElement} from '@/utils/studio/plain-text-selection'
import {resolveScriptScopeFromBinding} from '@/utils/studio/script-node'
import {copyScriptText} from './script-node-preview'
import '@/components/steps/story-script-agent/story-script-agent-styles'

type WorkspaceMode = 'view' | 'edit'

export function ScriptNodeWorkspaceModal({
    open,
    nodeId,
    title,
    initialContent,
    flowBinding,
    plainText = false,
    readOnly = false,
    onClose,
    onExited
}: {
    open: boolean
    nodeId: string
    title: string
    initialContent: string
    flowBinding?: FlowBinding
    plainText?: boolean
    readOnly?: boolean
    onClose: () => void
    onExited: () => void
}) {
    const translate = useTranslation()
    const locale = useLocale()
    const [mounted, setMounted] = useState(false)
    const workspaceRef = useRef<HTMLDivElement>(null)
    const presence = usePanelPresence(open)
    const [mode, setMode] = useState<WorkspaceMode>('view')
    const [baseline, setBaseline] = useState(initialContent)
    const [draft, setDraft] = useState(initialContent)
    const [references, setReferences] = useState<EditorTextSelection[]>([])
    const [selectionHint, setSelectionHint] = useState<string | null>(null)
    const [saving, setSaving] = useState(false)
    const scriptPaneRef = useRef<HTMLDivElement>(null)
    const openedNode = useRef<string | null>(null)
    const lastExternalContent = useRef(initialContent)
    const [externalConflict, setExternalConflict] = useState(false)
    const canvasRuntime = useCanvasProjectRuntime()
    const saveScript = useScriptNodeSave(nodeId, flowBinding, plainText)
    const canEdit = !readOnly && (!canvasRuntime || Boolean(flowBinding) || canvasRuntime.canEdit)
    const contentLabel = plainText
        ? translate('components.canvas.node.script.script.node.workspace.modal.b8d230cc')
        : translate('components.canvas.node.script.script.node.workspace.modal.39fb1497')

    const globalSetting = useCreationStore((state) => state.formData.globalSetting)
    const workTitle = useCreationStore((state) => state.workTitle)
    const currentProjectId = useCreationStore((state) => state.currentProjectId)
    const currentEpisodeId = useCreationStore((state) => state.currentEpisodeId)
    const currentProjectType = useCreationStore((state) => state.currentProjectType)

    const bindingScope = useMemo(() => resolveScriptScopeFromBinding(flowBinding), [flowBinding])
    const projectId = bindingScope.projectId ?? (currentProjectId && currentProjectId > 0 ? currentProjectId : null)
    const episodeId = bindingScope.episodeId ?? (currentProjectType === 'movie' ? 0 : (currentEpisodeId ?? null))
    const sharedAgentScope = useStudioStoryScriptAgent()
    const matchingSharedAgentScope =
        sharedAgentScope && sharedAgentScope.projectId === projectId && sharedAgentScope.episodeId === episodeId
            ? sharedAgentScope
            : null

    const projectStyle = useMemo(() => {
        const selectedName = String(globalSetting.selectedStyle?.name || '').trim()
        return [selectedName || globalSetting.style, globalSetting.selectedStyle?.promptText]
            .map((value) => String(value || '').trim())
            .filter(Boolean)
            .join('\n')
            .slice(0, 2000)
    }, [globalSetting.selectedStyle?.name, globalSetting.selectedStyle?.promptText, globalSetting.style])

    const localAgent = useStoryScriptAgent({
        projectId,
        episodeId,
        projectTitle:
            workTitle ||
            globalSetting.title ||
            title ||
            translate('components.canvas.node.script.script.node.workspace.modal.9a5f9082'),
        projectStyle,
        enabled: open && canEdit && matchingSharedAgentScope == null && !(canvasRuntime?.project && !flowBinding)
    })
    const agent = matchingSharedAgentScope?.agent ?? localAgent

    const dirty = draft !== baseline
    const agentReady = Boolean(projectId)

    useEffect(() => {
        setMounted(true)
    }, [])

    useEffect(() => {
        if (!open && !presence.rendered) onExited()
    }, [onExited, open, presence.rendered])

    useEffect(() => {
        const root = workspaceRef.current
        if (!open || !mounted || !root) return
        const previous = document.activeElement
        root.focus({preventScroll: true})
        return () => {
            if (
                previous instanceof HTMLElement &&
                previous.isConnected &&
                (document.activeElement === document.body || root.contains(document.activeElement))
            ) {
                previous.focus({preventScroll: true})
            }
        }
    }, [mounted, open])

    useEffect(() => {
        if (!open) {
            openedNode.current = null
            return
        }
        if (openedNode.current !== nodeId) {
            openedNode.current = nodeId
            lastExternalContent.current = initialContent
            setBaseline(initialContent)
            setDraft(initialContent)
            setMode('view')
            setReferences([])
            setSelectionHint(null)
            setExternalConflict(false)
            return
        }
        if (lastExternalContent.current === initialContent) return
        lastExternalContent.current = initialContent
        if (initialContent === draft || initialContent === draft.trim()) return
        if (draft !== baseline) {
            setExternalConflict(true)
            return
        }
        setBaseline(initialContent)
        setDraft(initialContent)
        setReferences([])
        setSelectionHint(null)
        setExternalConflict(false)
    }, [initialContent, open, nodeId, baseline, draft])

    const requestClose = useCallback(() => {
        if (dirty) {
            Modal.confirm({
                title: translate('components.canvas.node.script.script.node.workspace.modal.a2ac41d9'),
                content: translate('components.canvas.node.script.script.node.workspace.modal.cbb2fdf4', {
                    p0: contentLabel ?? ''
                }),
                okText: translate('components.canvas.node.script.script.node.workspace.modal.9cfe40f3'),
                cancelText: translate('components.canvas.node.script.script.node.workspace.modal.163d0d0c'),
                className: 'create-flow-modal',
                onOk: onClose
            })
            return
        }
        onClose()
    }, [contentLabel, dirty, onClose, translate])

    useEffect(() => {
        if (!open) return
        const onKeyDown = (event: KeyboardEvent) => {
            if (event.key === 'Escape') requestClose()
        }
        window.addEventListener('keydown', onKeyDown)
        return () => window.removeEventListener('keydown', onKeyDown)
    }, [open, requestClose])

    useEffect(() => {
        if (!open) return
        const previous = document.body.style.overflow
        document.body.style.overflow = 'hidden'
        return () => {
            document.body.style.overflow = previous
        }
    }, [open])

    const addReferenceFromSelection = useCallback(() => {
        const root = scriptPaneRef.current
        if (!root) return
        const selection = readPlainTextSelectionFromElement(root, draft)
        if (!selection) {
            message.info(translate('components.canvas.node.script.script.node.workspace.modal.60c92bb0'))
            return
        }
        if (references.some((item) => editorTextSelectionKey(item) === editorTextSelectionKey(selection))) {
            message.info(translate('components.canvas.node.script.script.node.workspace.modal.f14364df'))
            return
        }
        if (references.some((item) => storyScriptAgentReferencesOverlap(item, selection))) {
            message.warning(translate('components.canvas.node.script.script.node.workspace.modal.f62ce4a0'))
            return
        }
        setReferences((current) => normalizeStoryScriptAgentReferences([...current, selection]))
        setSelectionHint(formatEditorSelectionLocation(selection))
        window.getSelection()?.removeAllRanges()
    }, [draft, references, translate])

    const applyAgentScript = useCallback(
        (raw: string, agentReferences?: EditorTextSelection[]) => {
            const normalizedReferences = normalizeStoryScriptAgentReferences(agentReferences ?? references)
            if (normalizedReferences.length) {
                let replacements
                if (normalizedReferences.length === 1) {
                    replacements = [
                        {
                            selection: normalizedReferences[0],
                            replacement: htmlToPlainText(scriptApiTextToEditorHtml(raw))
                        }
                    ]
                } else {
                    const parsed = parseStoryScriptAgentReplacements(raw, normalizedReferences.length)
                    if (!parsed) {
                        message.warning(translate('components.canvas.node.script.script.node.workspace.modal.2ed20236'))
                        return
                    }
                    replacements = parsed.map((item) => ({
                        selection: normalizedReferences[item.referenceIndex],
                        replacement: htmlToPlainText(scriptApiTextToEditorHtml(item.replacement))
                    }))
                }
                const applySelections = () => {
                    const {result, text} = applyPlainTextReplacements(draft, replacements)
                    if (result === 'applied') {
                        setDraft(text)
                        setMode('edit')
                        setReferences([])
                        setSelectionHint(null)
                        message.success(
                            normalizedReferences.length > 1
                                ? translate('components.canvas.node.script.script.node.workspace.modal.6b85a358', {
                                      p0: normalizedReferences.length ?? ''
                                  })
                                : translate('components.canvas.node.script.script.node.workspace.modal.af904507')
                        )
                        return
                    }
                    if (result === 'stale') {
                        message.warning(translate('components.canvas.node.script.script.node.workspace.modal.780a37c7'))
                        return
                    }
                    message.warning(translate('components.canvas.node.script.script.node.workspace.modal.168ebb51'))
                }
                Modal.confirm({
                    title:
                        normalizedReferences.length > 1
                            ? translate('components.canvas.node.script.script.node.workspace.modal.a897ade3', {
                                  p0: normalizedReferences.length ?? ''
                              })
                            : translate('components.canvas.node.script.script.node.workspace.modal.f98d2185'),
                    content: translate('components.canvas.node.script.script.node.workspace.modal.40582e37'),
                    okText: translate('components.canvas.node.script.script.node.workspace.modal.9d5c4bd1'),
                    cancelText: translate('components.canvas.node.script.script.node.workspace.modal.000894d0'),
                    className: 'create-flow-modal',
                    onOk: applySelections
                })
                return
            }

            const nextHtml = scriptApiTextToEditorHtml(raw)
            if (!nextHtml) {
                message.warning(translate('components.canvas.node.script.script.node.workspace.modal.9ce2fc59'))
                return
            }
            const maxLength =
                currentProjectType === 'series' ? STORY_SCRIPT_MAX_CHARS_SERIES : STORY_SCRIPT_MAX_CHARS_MOVIE
            if (htmlPureTextCharCount(nextHtml) > maxLength) {
                message.warning(
                    translate('components.canvas.node.script.script.node.workspace.modal.88525bf7', {
                        p0: maxLength.toLocaleString(locale)
                    })
                )
                return
            }
            const nextText = htmlToPlainText(nextHtml)
            const apply = () => {
                setDraft(nextText)
                setMode('edit')
                setReferences([])
                setSelectionHint(null)
                message.success(translate('components.canvas.node.script.script.node.workspace.modal.a53464f3'))
            }
            if (isHtmlContentEmpty(draft)) {
                apply()
                return
            }
            Modal.confirm({
                title: translate('components.canvas.node.script.script.node.workspace.modal.6966c3cb'),
                content: translate('components.canvas.node.script.script.node.workspace.modal.48fa79aa'),
                okText: translate('components.canvas.node.script.script.node.workspace.modal.9d5c4bd1'),
                cancelText: translate('components.canvas.node.script.script.node.workspace.modal.000894d0'),
                className: 'create-flow-modal',
                onOk: apply
            })
        },
        [currentProjectType, draft, locale, references, translate]
    )

    const handleSave = useCallback(async () => {
        if (!canEdit || !dirty || saving || externalConflict) return
        setSaving(true)
        try {
            const ok = await saveScript(draft)
            if (!ok) return
            setBaseline(draft.trim())
            setDraft(draft.trim())
            setMode('view')
        } finally {
            setSaving(false)
        }
    }, [canEdit, dirty, draft, externalConflict, saveScript, saving])

    if (!presence.rendered || !mounted) return null

    return createPortal(
        <div
            ref={workspaceRef}
            className="script-workspace"
            role="dialog"
            tabIndex={-1}
            aria-modal={open || undefined}
            aria-hidden={presence.exiting || undefined}
            inert={presence.exiting}
            data-text-workspace-exiting={presence.exiting ? '' : undefined}
            aria-label={`${title} · ${plainText ? translate('components.canvas.node.script.script.node.workspace.modal.1481223d') : translate('components.canvas.node.script.script.node.workspace.modal.b37cfe13')}`}
        >
            <div className="script-workspace__toolbar">
                {mode === 'view' ? (
                    <>
                        <Button
                            type="text"
                            icon={<CopyOutlined />}
                            aria-label={translate(
                                'components.canvas.node.script.script.node.workspace.modal.67e6a2db',
                                {p0: contentLabel ?? ''}
                            )}
                            onClick={() => void copyScriptText(draft, title)}
                        />
                        {canEdit ? (
                            <Button
                                type="text"
                                icon={<EditOutlined />}
                                aria-label={translate(
                                    'components.canvas.node.script.script.node.workspace.modal.07efe149',
                                    {p0: contentLabel ?? ''}
                                )}
                                onClick={() => setMode('edit')}
                            />
                        ) : null}
                    </>
                ) : (
                    <>
                        <Button
                            type="text"
                            onClick={() => {
                                setDraft(baseline)
                                setMode('view')
                                setReferences([])
                                setSelectionHint(null)
                            }}
                        >
                            {translate('components.canvas.node.script.script.node.workspace.modal.e50dc700')}
                        </Button>
                        <Button
                            type="primary"
                            disabled={!canEdit || !dirty || saving || externalConflict}
                            loading={saving}
                            onClick={() => void handleSave()}
                        >
                            {translate('components.canvas.node.script.script.node.workspace.modal.5b4f366c')}
                        </Button>
                    </>
                )}
                <Button
                    type="text"
                    icon={<CloseOutlined />}
                    aria-label={translate('components.canvas.node.script.script.node.workspace.modal.5d549bfd')}
                    onClick={requestClose}
                />
            </div>

            <div className="script-workspace__body">
                <section className="script-workspace__script-pane">
                    <header className="script-workspace__script-head">
                        <strong>{title}</strong>
                        {mode === 'view' && canEdit ? (
                            <button
                                type="button"
                                className="script-workspace__annotate"
                                onClick={addReferenceFromSelection}
                            >
                                <HighlightOutlined />
                                {translate('components.canvas.node.script.script.node.workspace.modal.a0e7608c')}
                            </button>
                        ) : mode === 'edit' && canEdit ? (
                            <span className="script-workspace__edit-hint">
                                {translate('components.canvas.node.script.script.node.workspace.modal.434f7d5c')}
                            </span>
                        ) : null}
                    </header>
                    {externalConflict ? (
                        <div role="alert" className="script-workspace__selection-hint">
                            <p>{translate('components.canvas.node.script.script.node.workspace.modal.4fae72db')}</p>
                            <Button
                                size="small"
                                onClick={() =>
                                    Modal.confirm({
                                        title: translate(
                                            'components.canvas.node.script.script.node.workspace.modal.e0e6163c'
                                        ),
                                        content: translate(
                                            'components.canvas.node.script.script.node.workspace.modal.13937cfe'
                                        ),
                                        okText: translate(
                                            'components.canvas.node.script.script.node.workspace.modal.8f58674a'
                                        ),
                                        cancelText: translate(
                                            'components.canvas.node.script.script.node.workspace.modal.464d9dc9'
                                        ),
                                        className: 'create-flow-modal',
                                        onOk: () => {
                                            setBaseline(initialContent)
                                            setDraft(initialContent)
                                            setExternalConflict(false)
                                            setReferences([])
                                            setSelectionHint(null)
                                            setMode('view')
                                        }
                                    })
                                }
                            >
                                {translate('components.canvas.node.script.script.node.workspace.modal.8f58674a')}
                            </Button>
                        </div>
                    ) : null}
                    {selectionHint ? (
                        <p className="script-workspace__selection-hint">
                            {translate('components.canvas.node.script.script.node.workspace.modal.6fa7ec22', {
                                p0: selectionHint ?? ''
                            })}
                        </p>
                    ) : null}
                    {references.length ? (
                        <div className="script-workspace__reference-chips">
                            {references.map((reference, index) => (
                                <button
                                    key={editorTextSelectionKey(reference)}
                                    type="button"
                                    onClick={() =>
                                        setReferences((current) => current.filter((item) => item !== reference))
                                    }
                                >
                                    {translate('components.canvas.node.script.script.node.workspace.modal.ff38ab39', {
                                        p0: index + 1,
                                        p1: formatEditorSelectionLocation(reference)
                                    })}
                                </button>
                            ))}
                        </div>
                    ) : null}
                    {mode === 'view' ? (
                        <div ref={scriptPaneRef} className="script-workspace__script-view">
                            {draft}
                        </div>
                    ) : (
                        <textarea
                            className="script-workspace__script-editor"
                            aria-label={translate(
                                'components.canvas.node.script.script.node.workspace.modal.07efe149',
                                {p0: contentLabel ?? ''}
                            )}
                            readOnly={!canEdit}
                            value={draft}
                            onChange={(event) => setDraft(event.target.value)}
                            spellCheck={false}
                        />
                    )}
                </section>

                <section className="script-workspace__agent-pane">
                    {!canEdit ? null : canvasRuntime?.project && !flowBinding ? (
                        <CanvasScriptAgentPanel
                            key={nodeId}
                            nodeId={nodeId}
                            title={title}
                            draft={draft}
                            baseline={baseline}
                            references={references}
                            draftBlocked={dirty || saving || externalConflict}
                            onTargetLocated={requestClose}
                        />
                    ) : agentReady ? (
                        <StoryScriptAgentPanel
                            runtimeFeedbackEnabled
                            open
                            onClose={() => undefined}
                            skills={agent.skills}
                            selectedSkillCode={agent.selectedSkillCode}
                            onSkillChange={agent.selectSkill}
                            selectedModelCode={agent.selectedModelCode}
                            onModelChange={agent.selectModel}
                            skillsLoading={agent.skillsLoading}
                            skillsError={agent.skillsError}
                            onSkillsRequest={() => {
                                void agent.loadSkills()
                            }}
                            messages={agent.messages}
                            conversationScopeKey={`script-node:${nodeId}:${agent.selectedSkillCode || 'default'}`}
                            sending={agent.sending}
                            paused={agent.paused}
                            statusText={agent.statusText}
                            lastError={agent.lastError}
                            canRetry={agent.canRetry}
                            canStop={agent.canStop}
                            stopping={agent.stopping}
                            onRetry={agent.retry}
                            onStop={() => void agent.stop()}
                            onResumeReceiving={agent.resumeReceiving}
                            onSend={agent.send}
                            onSubmitInputRequest={agent.submitInputRequest}
                            references={references}
                            onReferencesChange={setReferences}
                            onApplyScript={applyAgentScript}
                            emptyHint={translate('components.canvas.node.script.script.node.workspace.modal.e272c93a')}
                        />
                    ) : (
                        <div className="script-workspace__agent-empty">
                            <strong>
                                {translate('components.canvas.node.script.script.node.workspace.modal.a3b3b3b2')}
                            </strong>
                            <p>{translate('components.canvas.node.script.script.node.workspace.modal.cb6bf2d3')}</p>
                            <p>{translate('components.canvas.node.script.script.node.workspace.modal.49e99d45')}</p>
                        </div>
                    )}
                </section>
            </div>
        </div>,
        document.body
    )
}
