'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {Checkbox, message, Modal} from 'antd'
import {CloseOutlined, PlusOutlined, SettingOutlined} from '@ant-design/icons'
import AgentConversationPanel from '@/components/share/agent-conversation/agent-conversation-panel'
import {AssistantSessionPanel} from '@/components/assistant/assistant-session-panel'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {AssistantScope, AssistantSessionSnapshot} from '@/types/assistant-api'
import type {CanvasBudget} from '@/types/assistant-budget'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {CanvasSkillItem} from '@/utils/studio/canvas-skill-catalog'
import {
    readAssistantDurable,
    removeAssistantDurable,
    writeAssistantDurable
} from '@/utils/assistant/assistant-durable-storage'
import {
    LOCAL_CANVAS_ASSISTANT_ACTOR_ID,
    LOCAL_CANVAS_BUDGET_KEY,
    localCanvasAssistantTransport,
    localCanvasContextRef,
    readLocalAssistantProposal,
    settleLocalAssistantProposal
} from '@/utils/assistant/local-canvas-assistant'
import {
    ASSISTANT_HISTORY_MORE_KEY,
    assistantHistoryItems as studioAssistantHistoryItems
} from '@/components/canvas/chrome/assistant-history-menu'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {
    StudioCanvasAssistantComposerSurface,
    useCanvasAssistantComposerMotion
} from './studio-canvas-assistant-composer-surface'
import {StudioCanvasAssistantComposerTools} from './studio-canvas-assistant-composer-tools'
import {StudioCanvasAssistantMessageEditor} from './studio-canvas-assistant-message-editor'
import {StudioCanvasAssistantReferences} from './studio-canvas-assistant-references'
import {StudioCanvasAssistantSessionStatus} from './studio-canvas-assistant-session-status'
import {StudioCanvasAssistantSettingsDialog} from './studio-canvas-assistant-settings'
import {StudioCanvasAssistantStart} from './studio-canvas-assistant-start'
import type {StudioFreeAgentPanelRenderProps} from './studio-free-agent-panel'
import './studio-canvas-conversation-styles'
import './studio-canvas-assistant-styles'
import './studio-canvas-assistant-interaction-styles'
import './studio-canvas-assistant-controls-styles'

const LOCAL_SCOPE_KEY = 'local_free'

function nodeLabel(node: StudioCanvasNode, translate: ReturnType<typeof useTranslation>): string {
    return String(
        node.data.title || node.data.label || translate('components.studio.shell.studio.local.assistant.panel.be96c6a3')
    )
}

function nodeKindLabel(kind: StudioCanvasNode['data']['kind'], translate: ReturnType<typeof useTranslation>): string {
    return kind === 'image'
        ? translate('components.studio.shell.studio.local.assistant.panel.1f7ddfb7')
        : kind === 'video'
          ? translate('components.studio.shell.studio.local.assistant.panel.f0387568')
          : kind === 'voice'
            ? translate('components.studio.shell.studio.local.assistant.panel.4ff8df03')
            : translate('components.studio.shell.studio.local.assistant.panel.2a405997')
}

function readBudget(): CanvasBudget | undefined {
    try {
        return readAssistantDurable<CanvasBudget>(LOCAL_CANVAS_BUDGET_KEY) ?? undefined
    } catch {
        return undefined
    }
}

export function StudioLocalAssistantPanel(props: StudioFreeAgentPanelRenderProps & {onClose: () => void}) {
    const translate = useTranslation()
    const localSkillCatalog = useMemo(() => {
        const generalSkill: CanvasSkillItem = {
            code: '',
            name: translate('components.studio.shell.studio.local.assistant.panel.d6e47e42'),
            description: translate('components.studio.shell.studio.local.assistant.panel.d22f4e80'),
            group: translate('components.studio.shell.studio.local.assistant.panel.707fc798'),
            groupCode: '',
            own: false,
            available: true,
            outputKind: 'TEXT',
            iconUrl: ''
        }
        return {
            items: [generalSkill],
            groups: [],
            favorites: [] as string[],
            loading: false,
            error: '',
            reload: async () => {},
            toggleFavorite: (_code: string) => {}
        }
    }, [translate])
    const nodes = useStudioUiStore((state) => state.nodes)
    const composerMotion = useCanvasAssistantComposerMotion()
    const fileInput = useRef<HTMLInputElement>(null)
    const lastSessionId = useRef('')
    const [moduleCode, setModuleCode] = useState<AssistantScope['moduleCode']>('UNIVERSAL')
    const [mode, setMode] = useState<NonNullable<AssistantScope['mode']>>('CRAFT')
    const [executionPreference, setExecutionPreference] = useState<'MANUAL' | 'AUTO'>('MANUAL')
    const [selectedSkillCode, setSelectedSkillCode] = useState('')
    const [skillPickerOpen, setSkillPickerOpen] = useState(false)
    const [historyOpen, setHistoryOpen] = useState(false)
    const [settingsScope, setSettingsScope] = useState<string>()
    const [referenceIds, setReferenceIds] = useState<string[]>([])
    const [referencePickerOpen, setReferencePickerOpen] = useState(false)
    const [proposalRevision, setProposalRevision] = useState(0)
    const [budget, setBudget] = useState<CanvasBudget | undefined>(readBudget)

    const scope = useMemo<AssistantScope>(
        () => ({
            moduleCode,
            ...(moduleCode === 'SCREENWRITER' ? {mode} : {})
        }),
        [moduleCode, mode]
    )
    const initialization = useMemo(
        () => ({
            enabled: true,
            onCapabilities: () => {}
        }),
        []
    )
    const existingNodeIds = useMemo(() => new Set(nodes.map((node) => node.id)), [nodes])
    const activeReferenceIds = useMemo(
        () => referenceIds.filter((id) => existingNodeIds.has(id)),
        [existingNodeIds, referenceIds]
    )

    const onSnapshot = useCallback((snapshot: AssistantSessionSnapshot) => {
        if (lastSessionId.current === snapshot.sessionId) return
        lastSessionId.current = snapshot.sessionId
        setReferenceIds([])
    }, [])

    const saveBudget = (value?: CanvasBudget) => {
        if (value) writeAssistantDurable(LOCAL_CANVAS_BUDGET_KEY, value)
        else removeAssistantDurable(LOCAL_CANVAS_BUDGET_KEY)
        setBudget(value)
    }

    const openLocalFiles = () => {
        fileInput.current?.click()
    }

    const importFiles = async (files: File[]) => {
        if (!files.length) return
        const ids: string[] = []
        for (const file of files) {
            const title =
                file.name.replace(/\.[^.]+$/, '') ||
                translate('components.studio.shell.studio.local.assistant.panel.24c2f82f')
            const textFile = /\.(txt|md)$/i.test(file.name)
            const imageFile = file.type.startsWith('image/') || /\.(png|jpe?g|webp|gif|bmp)$/i.test(file.name)
            const videoFile = file.type.startsWith('video/') || /\.(mp4|webm|mov|avi|mkv|m4v)$/i.test(file.name)
            try {
                if (textFile) {
                    if (file.size > 2 * 1024 * 1024) {
                        void message.warning(
                            translate('components.studio.shell.studio.local.assistant.panel.f617db24', {
                                p0: file.name ?? ''
                            })
                        )
                        continue
                    }
                    const content = await file.text()
                    if (!content.trim()) {
                        void message.warning(
                            translate('components.studio.shell.studio.local.assistant.panel.3c26144e', {
                                p0: file.name ?? ''
                            })
                        )
                        continue
                    }
                    const id = useStudioUiStore.getState().addUserNode('text', undefined, {
                        title,
                        documentContent: content,
                        mediaKind: 'text',
                        status: 'success'
                    })
                    if (id) ids.push(id)
                    continue
                }
                if (imageFile || videoFile) {
                    const kind = imageFile ? 'image' : 'video'
                    const objectUrl = URL.createObjectURL(file)
                    const id = useStudioUiStore.getState().addUserNode(kind, undefined, {
                        title,
                        mediaUrl: objectUrl,
                        mediaKind: kind,
                        status: 'success'
                    })
                    if (id) ids.push(id)
                    else URL.revokeObjectURL(objectUrl)
                    continue
                }
                void message.warning(
                    translate('components.studio.shell.studio.local.assistant.panel.16cf2a3b', {p0: file.name ?? ''})
                )
            } catch (cause) {
                void message.error(
                    cause instanceof Error
                        ? cause.message
                        : translate('components.studio.shell.studio.local.assistant.panel.e71f5159', {
                              p0: file.name ?? ''
                          })
                )
            }
        }
        if (ids.length) setReferenceIds((current) => [...new Set([...current, ...ids])])
    }

    const resolveContext = activeReferenceIds.length
        ? async () => {
              const current = useStudioUiStore.getState()
              return activeReferenceIds.map((id) => {
                  const node = current.nodes.find((item) => item.id === id)
                  if (!node) throw new Error(translate('components.studio.shell.studio.local.assistant.panel.7b989e43'))
                  return localCanvasContextRef(id, nodeLabel(node, translate))
              })
          }
        : undefined

    const skillCommands = useMemo(
        () => ({
            items: localSkillCatalog.items,
            favorites: [] as string[],
            loading: false,
            error: '',
            reload: localSkillCatalog.reload,
            onSelect: (code: string) => {
                setSelectedSkillCode(code)
                setSkillPickerOpen(false)
            },
            search: async () => {},
            hasMore: false,
            loadMore: async () => {},
            locked: false
        }),
        [localSkillCatalog]
    )

    return (
        <div className="flex h-full min-h-0 min-w-0 flex-col text-[var(--studio-text)]">
            <input
                ref={fileInput}
                type="file"
                multiple
                accept=".txt,.md,image/*,video/*"
                className="sr-only"
                aria-label={translate('components.studio.shell.studio.local.assistant.panel.e2d9e868')}
                onChange={(event) => {
                    const files = Array.from(event.target.files || [])
                    event.target.value = ''
                    void importFiles(files)
                }}
            />
            <div className="min-h-0 flex-1 overflow-hidden">
                <AssistantSessionPanel
                    presentation="canvas"
                    conversational
                    key={`${LOCAL_SCOPE_KEY}:${moduleCode}:${mode}`}
                    scope={scope}
                    initialization={initialization}
                    actorId={LOCAL_CANVAS_ASSISTANT_ACTOR_ID}
                    transport={localCanvasAssistantTransport}
                    onSnapshot={onSnapshot}
                    executionPreference={executionPreference}
                    onExecutionPreferenceChange={setExecutionPreference}
                    selectedSkillCode={selectedSkillCode}
                    canvasBudget={budget}
                    captureSelectedSkillCode={() => selectedSkillCode}
                    attachmentTools={({disabled}) => (
                        <StudioCanvasTooltip
                            title={
                                disabled
                                    ? translate('components.studio.shell.studio.local.assistant.panel.cd35f497')
                                    : translate('components.studio.shell.studio.local.assistant.panel.c9ce48de')
                            }
                        >
                            <button
                                type="button"
                                className="canvas-agent-attachment-trigger"
                                aria-label={translate('components.studio.shell.studio.local.assistant.panel.c9ce48de')}
                                disabled={disabled}
                                onClick={openLocalFiles}
                            >
                                <PlusOutlined />
                            </button>
                        </StudioCanvasTooltip>
                    )}
                    composerTools={({
                        disabled,
                        skillLocked,
                        selectedSkillCode: activeSkillCode,
                        prepareSwitch,
                        changeExecutionPreference
                    }) => (
                        <StudioCanvasAssistantComposerTools
                            disabled={disabled}
                            skillLocked={skillLocked}
                            moduleCode={moduleCode}
                            mode={mode}
                            executionPreference={executionPreference}
                            onExecutionChange={(value) => {
                                void changeExecutionPreference(value)
                            }}
                            selectedSkillCode={activeSkillCode}
                            onSkillChange={(code) => {
                                setSelectedSkillCode(code)
                                setSkillPickerOpen(false)
                            }}
                            skillCatalog={localSkillCatalog}
                            defaultModelCode=""
                            modePending={false}
                            modeError=""
                            modelControl={null}
                            skillPickerOpen={skillPickerOpen}
                            onSkillPickerOpenChange={setSkillPickerOpen}
                            onModuleChange={async (nextModule, nextMode) => {
                                if (!(await prepareSwitch())) return
                                setSkillPickerOpen(false)
                                setHistoryOpen(false)
                                setSelectedSkillCode('')
                                setReferenceIds([])
                                setModuleCode(nextModule)
                                setMode(nextMode)
                            }}
                        />
                    )}
                    renderShell={(view) => {
                        const settingsKey = `${LOCAL_SCOPE_KEY}:${view.snapshot?.sessionId || 'new'}`
                        const settingsOpen = settingsScope === settingsKey
                        const openSettings = () => setSettingsScope(settingsKey)
                        return (
                            <>
                                <AgentConversationPanel
                                    className="canvas-agent-panel canvas-assistant-panel"
                                    title={
                                        view.displaySnapshot?.title ||
                                        view.snapshot?.title ||
                                        translate('components.studio.shell.studio.local.assistant.panel.15410133')
                                    }
                                    showBrandOrb={false}
                                    followContentResize
                                    headerProps={props.headerProps}
                                    updateToken={`${view.updateToken}:${proposalRevision}`}
                                    scopeKey={view.displaySnapshot?.sessionId || view.snapshot?.sessionId || 'new'}
                                    initialLoading={view.loading && !view.hasConversation}
                                    contextSlot={
                                        <StudioCanvasAssistantSessionStatus
                                            pending={view.loading && !view.hasConversation && !view.snapshot}
                                            error={view.error}
                                            errorPresentation={view.errorPresentation}
                                            onRetry={view.retry}
                                        />
                                    }
                                    headerActions={
                                        <div className="canvas-agent-header">
                                            <StudioCanvasTooltip
                                                title={translate(
                                                    'components.studio.shell.studio.local.assistant.panel.15410133'
                                                )}
                                            >
                                                <button
                                                    type="button"
                                                    aria-label={translate(
                                                        'components.studio.shell.studio.local.assistant.panel.15410133'
                                                    )}
                                                    disabled={view.picker.disabled}
                                                    onClick={view.newSession}
                                                >
                                                    <StudioIconGlyph name="newChat" />
                                                </button>
                                            </StudioCanvasTooltip>
                                            <StudioCanvasDropdownPopover
                                                items={studioAssistantHistoryItems(
                                                    view.picker,
                                                    <StudioIconGlyph name="history" />
                                                )}
                                                activeKey={view.picker.value}
                                                onSelect={(key) => {
                                                    if (key === ASSISTANT_HISTORY_MORE_KEY) {
                                                        view.picker.onLoadMore?.()
                                                        return
                                                    }
                                                    view.picker.onChange(key)
                                                }}
                                                open={historyOpen}
                                                onOpenChange={setHistoryOpen}
                                                placement="bottomRight"
                                                ariaLabel={translate(
                                                    'components.studio.shell.studio.local.assistant.panel.a85df328'
                                                )}
                                                getPopupContainer={getStudioComposerPopupContainer}
                                                trigger={
                                                    <StudioCanvasTooltip
                                                        open={historyOpen ? false : undefined}
                                                        title={translate(
                                                            'components.studio.shell.studio.local.assistant.panel.a85df328'
                                                        )}
                                                    >
                                                        <button
                                                            type="button"
                                                            aria-label={translate(
                                                                'components.studio.shell.studio.local.assistant.panel.a85df328'
                                                            )}
                                                            disabled={
                                                                view.picker.disabled ||
                                                                (!view.picker.options.length && !view.picker.hasMore)
                                                            }
                                                            aria-haspopup="menu"
                                                            aria-expanded={historyOpen}
                                                        >
                                                            <StudioIconGlyph name="history" />
                                                        </button>
                                                    </StudioCanvasTooltip>
                                                }
                                            />
                                            <StudioCanvasTooltip
                                                title={translate(
                                                    'components.studio.shell.studio.local.assistant.panel.3845a2c1'
                                                )}
                                            >
                                                <button
                                                    type="button"
                                                    aria-label={translate(
                                                        'components.studio.shell.studio.local.assistant.panel.3845a2c1'
                                                    )}
                                                    aria-haspopup="dialog"
                                                    aria-expanded={settingsOpen}
                                                    onClick={openSettings}
                                                >
                                                    <SettingOutlined />
                                                </button>
                                            </StudioCanvasTooltip>
                                            {props.headerActions}
                                            <StudioCanvasTooltip
                                                title={translate(
                                                    'components.studio.shell.studio.local.assistant.panel.408a1ea5'
                                                )}
                                            >
                                                <button
                                                    type="button"
                                                    aria-label={translate(
                                                        'components.studio.shell.studio.local.assistant.panel.408a1ea5'
                                                    )}
                                                    onClick={props.onClose}
                                                >
                                                    <CloseOutlined />
                                                </button>
                                            </StudioCanvasTooltip>
                                        </div>
                                    }
                                    emptySlot={
                                        !view.hasConversation && !view.loading ? (
                                            <StudioCanvasAssistantStart
                                                moduleCode={moduleCode}
                                                mode={mode}
                                                onPrompt={view.insertComposerPrompt}
                                                onSkill={() => setSkillPickerOpen(true)}
                                                onUpload={openLocalFiles}
                                                onLibrary={() => setReferencePickerOpen(true)}
                                                disabledReason={
                                                    view.composerDisabled
                                                        ? translate(
                                                              'components.studio.shell.studio.local.assistant.panel.cd35f497'
                                                          )
                                                        : undefined
                                                }
                                            />
                                        ) : null
                                    }
                                    composer={
                                        <StudioCanvasAssistantComposerSurface awakening={composerMotion.awakening}>
                                            {view.composer}
                                        </StudioCanvasAssistantComposerSurface>
                                    }
                                >
                                    {view.thread}
                                </AgentConversationPanel>
                                <StudioCanvasAssistantSettingsDialog
                                    open={settingsOpen}
                                    onClose={() => setSettingsScope(undefined)}
                                    snapshot={view.snapshot}
                                    store={view.store}
                                    busy={view.mutationBlocked}
                                    budgetKey={LOCAL_CANVAS_BUDGET_KEY}
                                    budget={budget}
                                    onSave={saveBudget}
                                />
                            </>
                        )
                    }}
                    renderMessageActions={(message) => (
                        <LocalAssistantProposalActions
                            messageId={message.id}
                            onSettled={() => setProposalRevision((value) => value + 1)}
                        />
                    )}
                    renderMessageEditor={(view) => (
                        <StudioCanvasAssistantMessageEditor
                            {...view}
                            introDone={composerMotion.introDone}
                            reducedMotion={composerMotion.reducedMotion}
                            moduleCode={moduleCode}
                            mode={mode}
                            nodes={nodes}
                            skillCommands={skillCommands}
                            modelCommands={{
                                enabled: false,
                                locked: false,
                                onSelect: () => {}
                            }}
                            unavailable={(node) =>
                                node.data.flowBinding
                                    ? translate('components.studio.shell.studio.local.assistant.panel.2e9cc930')
                                    : node.data.canvasTransient
                                      ? translate('components.studio.shell.studio.local.assistant.panel.19441fe7')
                                      : undefined
                            }
                            onReference={(id) => {
                                const node = useStudioUiStore.getState().nodes.find((item) => item.id === id)
                                if (!node || node.data.flowBinding || node.data.canvasTransient) return false
                                setReferenceIds((current) => (current.includes(id) ? current : [...current, id]))
                                return true
                            }}
                        />
                    )}
                    contextSlot={({disabled}) => (
                        <StudioCanvasAssistantReferences
                            ids={activeReferenceIds}
                            nodes={nodes}
                            disabled={disabled}
                            onRemove={(id) => setReferenceIds((current) => current.filter((value) => value !== id))}
                        />
                    )}
                    hasDraftReferences={activeReferenceIds.length > 0}
                    resolveContext={resolveContext}
                    onReferencesConsumed={() => setReferenceIds([])}
                />
            </div>
            <LocalCanvasReferenceDialog
                open={referencePickerOpen}
                nodes={nodes}
                selectedIds={activeReferenceIds}
                onClose={() => setReferencePickerOpen(false)}
                onConfirm={(ids) => {
                    setReferenceIds((current) => [...new Set([...current, ...ids])])
                    setReferencePickerOpen(false)
                }}
            />
        </div>
    )
}

function LocalAssistantProposalActions({messageId, onSettled}: {messageId: string; onSettled: () => void}) {
    const translate = useTranslation()
    const proposal = readLocalAssistantProposal(messageId)
    if (!proposal) return null
    const pending = proposal.status === 'pending'
    const accept = () => {
        const nodeId = useStudioUiStore.getState().addUserNode(proposal.command.kind, undefined, {
            title: proposal.command.title,
            prompt: proposal.command.prompt,
            status: 'empty'
        })
        if (!nodeId) {
            void message.error(translate('components.studio.shell.studio.local.assistant.panel.23a7a98f'))
            return
        }
        settleLocalAssistantProposal(messageId, 'accepted')
        onSettled()
    }
    const reject = () => {
        settleLocalAssistantProposal(messageId, 'rejected')
        onSettled()
    }
    return (
        <section
            className="canvas-assistant-deliverables"
            aria-label={translate('components.studio.shell.studio.local.assistant.panel.22a0bcaf', {
                p0: proposal.title ?? ''
            })}
        >
            <span>{translate('components.studio.shell.studio.local.assistant.panel.a1748357')}</span>
            <strong>{proposal.title}</strong>
            <p>{proposal.summary}</p>
            <div className="canvas-assistant-actions">
                {pending ? (
                    <>
                        <button type="button" className="canvas-assistant-action is-primary" onClick={accept}>
                            {translate('components.studio.shell.studio.local.assistant.panel.ac789cf5')}
                        </button>
                        <button type="button" className="canvas-assistant-action" onClick={reject}>
                            {translate('components.studio.shell.studio.local.assistant.panel.f5ddb8c6')}
                        </button>
                    </>
                ) : (
                    <span className="canvas-assistant-muted" role="status">
                        {proposal.status === 'accepted'
                            ? translate('components.studio.shell.studio.local.assistant.panel.82c8aef7')
                            : translate('components.studio.shell.studio.local.assistant.panel.2600896a')}
                    </span>
                )}
            </div>
        </section>
    )
}

function LocalCanvasReferenceDialog({
    open,
    nodes,
    selectedIds,
    onClose,
    onConfirm
}: {
    open: boolean
    nodes: StudioCanvasNode[]
    selectedIds: string[]
    onClose: () => void
    onConfirm: (ids: string[]) => void
}) {
    const translate = useTranslation()
    const [checked, setChecked] = useState<Set<string>>(new Set())
    const candidates = useMemo(
        () =>
            nodes.filter(
                (node) =>
                    ['text', 'image', 'video', 'voice'].includes(node.data.kind) &&
                    !node.data.flowBinding &&
                    !node.data.canvasTransient
            ),
        [nodes]
    )
    useEffect(() => {
        if (open) setChecked(new Set(selectedIds))
    }, [open, selectedIds])
    return (
        <Modal
            open={open}
            title={translate('components.studio.shell.studio.local.assistant.panel.cdf337d7')}
            okText={translate('components.studio.shell.studio.local.assistant.panel.733c802c')}
            cancelText={translate('components.studio.shell.studio.local.assistant.panel.000894d0')}
            onCancel={onClose}
            onOk={() => onConfirm([...checked])}
            destroyOnHidden
        >
            {candidates.length ? (
                <div className="flex max-h-[360px] flex-col gap-1 overflow-auto">
                    {candidates.map((node) => (
                        <label
                            key={node.id}
                            className="flex cursor-pointer items-center gap-3 rounded-lg px-2 py-2 text-sm"
                        >
                            <Checkbox
                                checked={checked.has(node.id)}
                                onChange={(event) => {
                                    setChecked((current) => {
                                        const next = new Set(current)
                                        if (event.target.checked) next.add(node.id)
                                        else next.delete(node.id)
                                        return next
                                    })
                                }}
                            />
                            <span className="min-w-0 flex-1 truncate">{nodeLabel(node, translate)}</span>
                            <span className="shrink-0 text-xs text-[var(--studio-ui-muted)]">
                                {nodeKindLabel(node.data.kind, translate)}
                            </span>
                        </label>
                    ))}
                </div>
            ) : (
                <p className="m-0 text-sm text-[var(--studio-ui-muted)]">
                    {translate('components.studio.shell.studio.local.assistant.panel.9f31dd64')}
                </p>
            )}
        </Modal>
    )
}
