'use client'
import {useTranslation} from '@/locales'
import {createRandomUuid} from '@/utils/client-id'

import {StudioModelTypeTabs} from '@/components/studio/composer/studio-model-type-tabs'

import {type ReactNode, useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {Button, message, Modal} from 'antd'
import {
    ArrowRightOutlined,
    BulbOutlined,
    CloseOutlined,
    EditOutlined,
    HistoryOutlined,
    PlusOutlined,
    RobotOutlined,
    SearchOutlined,
    SyncOutlined
} from '@ant-design/icons'
import AgentConversationPanel from '@/components/share/agent-conversation/agent-conversation-panel'
import {StudioCanvasEmptyOrbAnchor} from './studio-canvas-empty-orb'
import {
    type CanvasDropdownItem as StudioCanvasDropdownItem,
    CanvasDropdownPopover as StudioCanvasDropdownPopover
} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {useCanvasSkillCatalog} from '@/hooks/studio/use-canvas-skill-catalog'
import {
    applyStudioSkillSlashChoice,
    listStudioSkillSlashChoices,
    studioSkillSlashQuery
} from '@/utils/studio/canvas-skill-catalog'
import {shouldPlayCanvasAgentTypewriter} from '@/utils/studio/canvas-agent-typewriter'
import {useCanvasAgentTypewriter} from './use-canvas-agent-typewriter'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {StudioModelProviderIcon} from '../composer/studio-model-provider-icon'
import {resolveUserModelProviderLogo} from '@/utils/user-model-option'
import type {UserModelListItem} from '@/types/business-api'
import {StudioCanvasSkillPicker} from './studio-canvas-skill-picker'
import {StudioCanvasSkillSlashMenu} from './studio-canvas-skill-slash-menu'
import {StudioComposerChip} from '../composer/studio-composer-chip'
import {StudioCreditSendButton} from '../composer/studio-credit-send-button'
import type {StudioFreeAgentPanelRenderProps} from './studio-free-agent-panel'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useModels as useStudioModels} from '@/hooks/studio/use-catalog'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {useCanvasProjectRuntime} from '../free/canvas-project-runtime-context'
import {
    canvasConversationCancel,
    canvasConversationConfirmPlan,
    canvasConversationConfirmStep,
    canvasConversationDetail,
    canvasConversationList,
    canvasConversationOpen,
    type CanvasConversationQuote,
    canvasConversationQuoteMessage,
    canvasConversationQuotePlan,
    type CanvasConversationReference,
    canvasConversationRequoteMessage,
    canvasConversationRetryMessage,
    canvasConversationSend,
    type CanvasConversationSession,
    type CanvasConversationTurn,
    canvasConversationUpdatePlan,
    subscribeCanvasConversation
} from '@/utils/business/canvas-conversation'
import './studio-canvas-conversation-styles'

type Starter = {
    id: string
    title: string
    detail: string
    prompt: string
    available: boolean
    icon: ReactNode
    reason?: string
}

function GenerationModeIcon({auto}: {auto?: boolean}) {
    useTranslation()
    if (auto) return <SyncOutlined />
    return (
        <svg viewBox="1 3.2 17 17" width="1em" height="1em" fill="none" aria-hidden>
            <path
                d="M8.2 11.2V6.6a1.4 1.4 0 0 1 2.8 0v4.6"
                stroke="currentColor"
                strokeWidth="1.7"
                strokeLinecap="round"
            />
            <path
                d="M11 10.6V5.5a1.4 1.4 0 0 1 2.8 0V11"
                stroke="currentColor"
                strokeWidth="1.7"
                strokeLinecap="round"
            />
            <path
                d="M13.8 11.2V7.4a1.4 1.4 0 0 1 2.8 0V13.2c0 3.3-2.1 6.1-5.5 6.1h-.7c-2.5 0-4.3-1.3-5.1-3.2L3.8 12.4a1.35 1.35 0 0 1 2.3-1.4L8.2 13"
                stroke="currentColor"
                strokeWidth="1.7"
                strokeLinecap="round"
                strokeLinejoin="round"
            />
        </svg>
    )
}

function CanvasAgentSelect({
    items,
    value,
    label,
    icon,
    ariaLabel,
    iconOnly = false,
    disabled = false,
    title,
    onSelect
}: {
    items: StudioCanvasDropdownItem[]
    value: string
    label: string
    icon: ReactNode
    ariaLabel: string
    iconOnly?: boolean
    disabled?: boolean
    title?: string
    onSelect: (key: string) => void
}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    return (
        <StudioCanvasDropdownPopover
            items={items}
            activeKey={value}
            onSelect={onSelect}
            open={open}
            onOpenChange={setOpen}
            placement="topLeft"
            ariaLabel={ariaLabel}
            getPopupContainer={getStudioComposerPopupContainer}
            trigger={
                iconOnly ? (
                    <StudioCanvasTooltip
                        title={
                            title ||
                            translate('components.studio.shell.studio.canvas.conversation.panel.376c2438', {
                                p0: ariaLabel,
                                p1: label
                            })
                        }
                        placement="top"
                    >
                        <StudioComposerChip
                            className="canvas-agent-tool-select is-icon-only"
                            icon={icon}
                            label={label}
                            arrow={false}
                            active={open}
                            disabled={disabled}
                            aria-label={translate('components.studio.shell.studio.canvas.conversation.panel.3b1c7a44', {
                                p0: ariaLabel ?? '',
                                p1: label ?? ''
                            })}
                            aria-haspopup="menu"
                            aria-expanded={open}
                        />
                    </StudioCanvasTooltip>
                ) : (
                    <StudioComposerChip
                        className="canvas-agent-tool-select"
                        icon={icon}
                        label={label}
                        active={open}
                        disabled={disabled}
                        aria-label={translate('components.studio.shell.studio.canvas.conversation.panel.3b1c7a44', {
                            p0: ariaLabel ?? '',
                            p1: label ?? ''
                        })}
                        aria-haspopup="menu"
                        aria-expanded={open}
                        title={title}
                    />
                )
            }
        />
    )
}

const MODEL_TABS = [
    {key: 'text', labelKey: 'components.studio.shell.studio.canvas.conversation.panel.2a405997'},
    {key: 'image', labelKey: 'components.studio.shell.studio.canvas.conversation.panel.1f7ddfb7'},
    {key: 'video', labelKey: 'components.studio.shell.studio.canvas.conversation.panel.f0387568'}
] as const
type ModelTab = (typeof MODEL_TABS)[number]['key']

function CanvasAgentModelSelect({
    lists,
    loading,
    value,
    disabled,
    onSelect
}: {
    lists: Record<ModelTab, UserModelListItem[]>
    loading: Record<ModelTab, boolean>
    value: string
    disabled: boolean
    onSelect: (modelCode: string) => void
}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const [tab, setTab] = useState<ModelTab>('text')
    const selected = MODEL_TABS.flatMap(({key}) => lists[key]).find((item) => item.modelCode === value)
    const options = lists[tab]
    const tabLoading = loading[tab] && !options.length
    return (
        <StudioCanvasPopover
            open={open}
            onOpenChange={setOpen}
            trigger="click"
            placement="topLeft"
            arrow={false}
            autoAdjustOverflow
            align={{htmlRegion: 'visible', overflow: {adjustX: true, adjustY: true, shiftX: true, shiftY: true}}}
            getPopupContainer={getStudioComposerPopupContainer}
            classNames={{
                root: 'studio-composer-popover studio-composer-popover--canvas studio-canvas-dropdown-popover'
            }}
            content={
                <div
                    className="studio-model-menu studio-model-menu--tabbed"
                    role="dialog"
                    aria-label={translate('components.studio.shell.studio.canvas.conversation.panel.603c6e1a')}
                >
                    <StudioModelTypeTabs
                        options={MODEL_TABS.map(({key, labelKey}) => ({value: key, label: translate(labelKey)}))}
                        value={tab}
                        onChange={setTab}
                    />
                    <div className="studio-model-menu__list canvas-popover-scroll" role="listbox">
                        {tabLoading ? (
                            <p className="studio-model-menu__state">
                                {translate('components.studio.shell.studio.canvas.conversation.panel.8a023b38')}
                            </p>
                        ) : null}
                        {!tabLoading && !options.length ? (
                            <p className="studio-model-menu__state">
                                {translate('components.studio.shell.studio.canvas.conversation.panel.0e5c0f55')}
                            </p>
                        ) : null}
                        {options.map((item) => (
                            <button
                                key={item.modelCode}
                                type="button"
                                role="option"
                                aria-selected={item.modelCode === value}
                                className={item.modelCode === value ? 'is-active' : ''}
                                onClick={() => {
                                    onSelect(item.modelCode)
                                    setOpen(false)
                                }}
                            >
                                <i>
                                    <StudioModelProviderIcon
                                        logo={resolveUserModelProviderLogo(item)}
                                        name={item.modelName}
                                    />
                                </i>
                                <span>
                                    <strong>{item.modelName}</strong>
                                    <small>{item.providerName || item.modelCode}</small>
                                </span>
                            </button>
                        ))}
                    </div>
                </div>
            }
        >
            <StudioComposerChip
                className="canvas-agent-tool-select"
                icon={
                    selected ? (
                        <StudioModelProviderIcon
                            logo={resolveUserModelProviderLogo(selected)}
                            name={selected.modelName}
                        />
                    ) : (
                        <RobotOutlined />
                    )
                }
                label={
                    selected?.modelName ||
                    (loading.text
                        ? translate('components.studio.shell.studio.canvas.conversation.panel.9615a70c')
                        : translate('components.studio.shell.studio.canvas.conversation.panel.47eb1006'))
                }
                active={open}
                disabled={disabled}
                aria-label={translate('components.studio.shell.studio.canvas.conversation.panel.103cb947', {
                    p0:
                        (selected?.modelName ||
                            translate('components.studio.shell.studio.canvas.conversation.panel.36055001')) ??
                        ''
                })}
                aria-haspopup="dialog"
                aria-expanded={open}
            />
        </StudioCanvasPopover>
    )
}

const quoteCredits = (value: number | null | undefined) =>
    Number(value ?? 0)
        .toFixed(6)
        .replace(/0+$/, '')
        .replace(/\.$/, '')

export function StudioCanvasConversationPanel({
    onClose,
    initialSessionId,
    onStartNew,
    headerProps,
    headerActions: panelHeaderActions
}: {
    onClose: () => void
    initialSessionId?: string
    onStartNew?: () => void
} & StudioFreeAgentPanelRenderProps) {
    const translate = useTranslation()
    const failure = useCallback(
        (error: unknown) =>
            message.error(
                error instanceof Error
                    ? error.message
                    : translate('components.studio.shell.studio.canvas.conversation.panel.02263e58')
            ),
        [translate]
    )
    const runtime = useCanvasProjectRuntime()
    const nodes = useStudioUiStore((state) => state.nodes)
    const contextIds = useStudioUiStore((state) => state.chatContextNodeIds)
    const selectNodes = useStudioUiStore((state) => state.selectNodes)
    const [session, setSession] = useState<CanvasConversationSession | null>(null)
    const [sessions, setSessions] = useState<Array<{sessionId: string; title: string}>>([])
    const [chat, setChat] = useState('')
    const [preferredModelCode, setModelCode] = useState('')
    const [mode, setMode] = useState<'MANUAL' | 'AUTO'>('MANUAL')
    const [selectedSkillCode, setSelectedSkillCode] = useState('')
    const [slashCursor, setSlashCursor] = useState(0)
    const [slashIndex, setSlashIndex] = useState(0)
    const [slashDismissed, setSlashDismissed] = useState(false)
    const [composerSheen, setComposerSheen] = useState(false)
    const [composerIntroDone, setComposerIntroDone] = useState(false)
    const [composerFocused, setComposerFocused] = useState(false)
    const [reducedMotion, setReducedMotion] = useState(false)
    const skillCatalog = useCanvasSkillCatalog()
    const chatRef = useRef<HTMLTextAreaElement>(null)
    const composerSheenTimer = useRef<number | null>(null)
    const playComposerSheen = useCallback(() => {
        if (composerSheenTimer.current !== null) window.clearTimeout(composerSheenTimer.current)
        if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
            setComposerSheen(false)
            setComposerIntroDone(true)
            return
        }
        setComposerIntroDone(false)
        setComposerSheen(false)
        window.requestAnimationFrame(() => {
            setComposerSheen(true)
            composerSheenTimer.current = window.setTimeout(() => {
                setComposerSheen(false)
                setComposerIntroDone(true)
            }, 3000)
        })
    }, [])
    const [quotedRequest, setQuote] = useState<{key: string; value: CanvasConversationQuote} | null>(null)
    const [quoteError, setQuoteError] = useState('')
    const [busy, setBusy] = useState(false)
    const [loading, setLoading] = useState(false)
    const [planDraft, setPlanDraft] = useState<{key: string; prompt: string; model: string} | null>(null)
    const [diagnostic, setDiagnostic] = useState('')
    const [sessionMenuOpen, setSessionMenuOpen] = useState(false)
    const [referenceRevision, setReferenceRevision] = useState(0)
    const requestKey = useRef<string | null>(null)
    const syncedResultId = useRef<string | null>(null)
    const workspaceId = runtime?.project?.workspace.workspaceId ? String(runtime.project.workspace.workspaceId) : ''
    const refreshWorkspace = runtime?.refreshWorkspace
    const {data: models, loading: modelLoading} = useStudioModels('text', {canvas: true, enabled: Boolean(workspaceId)})
    const {data: imageModels, loading: imageModelLoading} = useStudioModels('image', {
        canvas: true,
        enabled: Boolean(workspaceId)
    })
    const {data: videoModels, loading: videoModelLoading} = useStudioModels('video', {
        canvas: true,
        enabled: Boolean(workspaceId)
    })
    const modelCode = preferredModelCode || models[0]?.modelCode || ''
    const latest = session?.turns.at(-1)
    const planKey = latest ? `${latest.id}:${latest.planVersion}` : ''
    const planPrompt = planDraft?.key === planKey ? planDraft.prompt : latest?.planPrompt || ''
    const planModel = planDraft?.key === planKey ? planDraft.model : latest?.planModel || ''

    useEffect(() => {
        const media = window.matchMedia('(prefers-reduced-motion: reduce)')
        const sync = () => setReducedMotion(media.matches)
        sync()
        media.addEventListener('change', sync)
        return () => media.removeEventListener('change', sync)
    }, [])

    useEffect(() => {
        playComposerSheen()
        return () => {
            if (composerSheenTimer.current !== null) window.clearTimeout(composerSheenTimer.current)
        }
    }, [playComposerSheen])

    useEffect(() => {
        queueMicrotask(() => {
            setMode('MANUAL')
            setSelectedSkillCode('')
        })
        if (!workspaceId) {
            queueMicrotask(() => {
                setSession(null)
                setSessions([])
            })
            return
        }
        let alive = true
        Promise.resolve()
            .then(() => {
                if (alive) setLoading(true)
                return canvasConversationList(workspaceId)
            })
            .then(async (list) => {
                if (!alive) return
                setSessions(list.items)
                const current = initialSessionId
                    ? list.items.find((item) => item.sessionId === initialSessionId)
                    : list.items[0]
                if (initialSessionId && !current)
                    throw new Error(translate('components.studio.shell.studio.canvas.conversation.panel.0bc4bdd1'))
                const detail = current
                    ? await canvasConversationDetail(current.sessionId, workspaceId)
                    : await canvasConversationOpen(workspaceId)
                if (alive && !current) setSessions([{sessionId: detail.sessionId, title: detail.title}])
                if (alive) setSession(detail)
            })
            .catch((error) => failure(error))
            .finally(() => {
                if (alive) setLoading(false)
            })
        return () => {
            alive = false
        }
    }, [workspaceId, initialSessionId, failure, translate])

    useEffect(() => {
        if (!session?.sessionId) return
        const stop = subscribeCanvasConversation(session.sessionId, workspaceId, (next) => {
            setSession(next)
            setSessions((current) =>
                current.map((item) =>
                    item.sessionId === next.sessionId && item.title !== next.title ? {...item, title: next.title} : item
                )
            )
            const resultId = next.turns.at(-1)?.resultNodeId
            if (resultId && resultId !== syncedResultId.current) {
                syncedResultId.current = resultId
                void refreshWorkspace?.().catch((error) => failure(error))
            }
        })
        return stop
    }, [session?.sessionId, workspaceId, refreshWorkspace, failure])

    const referencedNodes = useMemo(() => nodes.filter((node) => contextIds.includes(node.id)), [nodes, contextIds])
    const references = useMemo<CanvasConversationReference[]>(() => {
        void referenceRevision
        return referencedNodes.flatMap((node) => {
            const version = runtime?.getNodeVersion(node.id)
            return node.data.kind === 'text' && node.data.documentContent?.trim() && version
                ? [{objectId: node.id, expectedVersion: version}]
                : []
        })
    }, [referencedNodes, runtime, referenceRevision])
    const supportedReferencedNodes = useMemo(() => {
        const supportedIds = new Set(references.map((reference) => reference.objectId))
        return referencedNodes.filter((node) => supportedIds.has(node.id))
    }, [referencedNodes, references])
    const refKey = references.map((ref) => `${ref.objectId}:${ref.expectedVersion}`).join('|')
    const quoteKey = `${session?.sessionId || ''}:${chat.trim()}:${modelCode}:${refKey}`
    const quote = quotedRequest?.key === quoteKey ? quotedRequest.value : null

    useEffect(() => {
        if (!session?.sessionId || !chat.trim() || !modelCode || !runtime?.canEdit) return
        let alive = true
        const timer = window.setTimeout(() => {
            void canvasConversationQuoteMessage({
                workspaceId,
                sessionId: session.sessionId,
                prompt: chat.trim(),
                modelCode,
                references
            })
                .then((value) => {
                    if (alive) {
                        setQuote({key: quoteKey, value})
                        setQuoteError('')
                    }
                })
                .catch((error: unknown) => {
                    if (alive) {
                        setQuote(null)
                        setQuoteError(
                            error instanceof Error
                                ? error.message
                                : translate('components.studio.shell.studio.canvas.conversation.panel.63d5b555')
                        )
                    }
                })
        }, 450)
        return () => {
            alive = false
            window.clearTimeout(timer)
        }
    }, [session?.sessionId, workspaceId, chat, modelCode, references, quoteKey, runtime?.canEdit, translate])

    const canText = Boolean(workspaceId && runtime?.canEdit && runtime?.canMutate && models.length)
    const canStartTurn = canText && (!latest || ['DONE', 'FAILED', 'CANCELLED'].includes(latest.status))
    const starters: Starter[] = [
        {
            id: 'story',
            title: translate('components.studio.shell.studio.canvas.conversation.panel.76040570'),
            detail: translate('components.studio.shell.studio.canvas.conversation.panel.6218570d'),
            prompt: translate('components.studio.shell.studio.canvas.conversation.panel.8ce16ba6'),
            available: canText,
            icon: <BulbOutlined />,
            reason: !workspaceId
                ? translate('components.studio.shell.studio.canvas.conversation.panel.8fad16f0')
                : !runtime?.canEdit
                  ? translate('components.studio.shell.studio.canvas.conversation.panel.1f2ed3e5')
                  : translate('components.studio.shell.studio.canvas.conversation.panel.5cf0cbe4')
        },
        ...(references.length > 0
            ? [
                  {
                      id: 'continue',
                      title: translate('components.studio.shell.studio.canvas.conversation.panel.01cbfc42'),
                      detail: translate('components.studio.shell.studio.canvas.conversation.panel.cfc6eee1'),
                      prompt: translate('components.studio.shell.studio.canvas.conversation.panel.60d99398'),
                      available: canText,
                      icon: <EditOutlined />,
                      reason: translate('components.studio.shell.studio.canvas.conversation.panel.01139f3a')
                  }
              ]
            : [])
    ]

    const ensureSession = async () => {
        if (session) return session
        if (!workspaceId)
            throw new Error(translate('components.studio.shell.studio.canvas.conversation.panel.f0903567'))
        const opened = await canvasConversationOpen(workspaceId)
        setSession(opened)
        setSessions((current) => [{sessionId: opened.sessionId, title: opened.title}, ...current])
        return opened
    }

    const submit = async () => {
        const prompt = chat.trim()
        if (!prompt || !modelCode || busy || !canStartTurn) return
        if (selectedSkillCode) {
            message.info(translate('components.studio.shell.studio.canvas.conversation.panel.f381475f'))
            return
        }
        setBusy(true)
        try {
            await runtime?.saveNow()
            const opened = await ensureSession()
            const savedReferences = referencedNodes.flatMap((node) => {
                const version = runtime?.getNodeVersion(node.id)
                return node.data.kind === 'text' && node.data.documentContent?.trim() && version
                    ? [{objectId: node.id, expectedVersion: version}]
                    : []
            })
            const savedRefKey = savedReferences.map((ref) => `${ref.objectId}:${ref.expectedVersion}`).join('|')
            const savedQuoteKey = `${opened.sessionId}:${prompt}:${modelCode}:${savedRefKey}`
            const freshQuote = await canvasConversationQuoteMessage({
                workspaceId,
                sessionId: opened.sessionId,
                prompt,
                modelCode,
                references: savedReferences
            })
            if (
                !quote ||
                savedQuoteKey !== quoteKey ||
                Number(quote.preHoldCredits) !== Number(freshQuote.preHoldCredits)
            ) {
                if (savedRefKey !== refKey) setReferenceRevision((value) => value + 1)
                setQuote({key: savedQuoteKey, value: freshQuote})
                message.info(translate('components.studio.shell.studio.canvas.conversation.panel.59bf4ac4'))
                return
            }
            const key = requestKey.current ?? createRandomUuid()
            requestKey.current = key
            const next = await canvasConversationSend({
                workspaceId,
                sessionId: opened.sessionId,
                prompt,
                modelCode,
                references: savedReferences,
                clientRequestId: key,
                authorizedCredits: Number(freshQuote.preHoldCredits)
            })
            requestKey.current = null
            setSession(next)
            setChat('')
            setQuote(null)
            setDiagnostic('')
        } catch (error) {
            failure(error)
        } finally {
            setBusy(false)
        }
    }

    const savePlan = async () => {
        if (!session || !latest || busy) return
        setBusy(true)
        try {
            setSession(
                await canvasConversationUpdatePlan({
                    workspaceId,
                    sessionId: session.sessionId,
                    planVersion: latest.planVersion,
                    prompt: planPrompt.trim(),
                    modelCode: planModel
                })
            )
            setPlanDraft(null)
        } catch (error) {
            failure(error)
        } finally {
            setBusy(false)
        }
    }

    const confirmPlan = async () => {
        if (!session || !latest) return
        if (planPrompt.trim() !== latest.planPrompt || planModel !== latest.planModel) {
            message.info(translate('components.studio.shell.studio.canvas.conversation.panel.9121281e'))
            return
        }
        let quoted: CanvasConversationQuote
        try {
            quoted = await canvasConversationQuotePlan(session.sessionId, workspaceId)
        } catch (error) {
            failure(error)
            return
        }
        const quote = Number(quoted.preHoldCredits)
        Modal.confirm({
            title:
                mode === 'AUTO'
                    ? translate('components.studio.shell.studio.canvas.conversation.panel.6f5876e4')
                    : translate('components.studio.shell.studio.canvas.conversation.panel.24d55132'),
            content:
                mode === 'AUTO'
                    ? translate('components.studio.shell.studio.canvas.conversation.panel.17153450', {
                          p0: quoteCredits(quote) ?? ''
                      })
                    : translate('components.studio.shell.studio.canvas.conversation.panel.2c0499d4', {
                          p0: quoteCredits(quote) ?? ''
                      }),
            okText: translate('components.studio.shell.studio.canvas.conversation.panel.e8a064e9'),
            cancelText: translate('components.studio.shell.studio.canvas.conversation.panel.5c0f25fd'),
            onOk: async () => {
                try {
                    setSession(
                        await canvasConversationConfirmPlan({
                            workspaceId,
                            sessionId: session.sessionId,
                            planVersion: latest.planVersion,
                            mode,
                            quotedCredits: quote,
                            budgetCap: quote
                        })
                    )
                } catch (error) {
                    failure(error)
                    throw error
                }
            }
        })
    }

    const confirmStep = () => {
        if (!session || !latest) return
        Modal.confirm({
            title: translate('components.studio.shell.studio.canvas.conversation.panel.aea77fd4'),
            content: translate('components.studio.shell.studio.canvas.conversation.panel.145a8b97', {
                p0: latest.planModel ?? '',
                p1: quoteCredits(latest.planQuote) ?? ''
            }),
            okText: translate('components.studio.shell.studio.canvas.conversation.panel.ea8cfe2e'),
            cancelText: translate('components.studio.shell.studio.canvas.conversation.panel.b849e17b'),
            onOk: async () => {
                try {
                    setSession(
                        await canvasConversationConfirmStep({
                            workspaceId,
                            sessionId: session.sessionId,
                            planVersion: latest.planVersion,
                            quotedCredits: Number(latest.planQuote ?? 0)
                        })
                    )
                } catch (error) {
                    failure(error)
                    throw error
                }
            }
        })
    }

    const retryChat = async () => {
        if (!session || !latest || latest.status !== 'PAUSED_CHAT' || busy) return
        setBusy(true)
        try {
            const quoted = await canvasConversationRequoteMessage(session.sessionId, workspaceId)
            Modal.confirm({
                title: translate('components.studio.shell.studio.canvas.conversation.panel.258070de'),
                content: translate('components.studio.shell.studio.canvas.conversation.panel.815b72dc', {
                    p0: quoteCredits(quoted.preHoldCredits) ?? ''
                }),
                okText: translate('components.studio.shell.studio.canvas.conversation.panel.fc8de680'),
                cancelText: translate('components.studio.shell.studio.canvas.conversation.panel.683d812e'),
                onOk: async () => {
                    try {
                        setSession(
                            await canvasConversationRetryMessage({
                                workspaceId,
                                sessionId: session.sessionId,
                                authorizedCredits: Number(quoted.preHoldCredits)
                            })
                        )
                        requestKey.current = null
                        setChat('')
                        setQuote(null)
                    } catch (error) {
                        failure(error)
                        throw error
                    }
                }
            })
        } catch (error) {
            failure(error)
        } finally {
            setBusy(false)
        }
    }

    const cancelTurn = async () => {
        if (!session) return
        try {
            setSession(await canvasConversationCancel(session.sessionId, workspaceId))
            requestKey.current = null
        } catch (error) {
            failure(error)
        }
    }

    const locateResult = async (nodeId: string | null | undefined) => {
        if (!nodeId) return
        try {
            await refreshWorkspace?.()
            selectNodes([nodeId])
            window.requestAnimationFrame(() =>
                window.dispatchEvent(new CustomEvent('studio:focus-node', {detail: {nodeId}}))
            )
        } catch (error) {
            failure(error)
        }
    }

    const diagnose = () => {
        const count = nodes.length
        const blank = nodes.filter((node) =>
            node.data.kind === 'text'
                ? !node.data.documentContent?.trim()
                : node.data.kind === 'image' || node.data.kind === 'video'
                  ? !node.data.mediaUrl
                  : false
        ).length
        setDiagnostic(
            translate('components.studio.shell.studio.canvas.conversation.panel.5f49d952', {
                p0: count ?? '',
                p1: blank ?? ''
            })
        )
    }

    const turnCard = (turn: CanvasConversationTurn) => (
        <div key={turn.id} className="canvas-agent-turn">
            <div className="canvas-agent-turn__user">
                <small>{translate('components.studio.shell.studio.canvas.conversation.panel.eba2eafe')}</small>
                <p>{turn.prompt}</p>
            </div>
            <div className="canvas-agent-turn__reply">
                <small>{translate('components.studio.shell.studio.canvas.conversation.panel.b0cee48d')}</small>
                <p>
                    {turn.replyText ||
                        (turn.status.startsWith('CHAT_')
                            ? turn.chatTaskStatus === 'QUEUED'
                                ? translate('components.studio.shell.studio.canvas.conversation.panel.dc20d50c')
                                : translate('components.studio.shell.studio.canvas.conversation.panel.849906be')
                            : turn.errorMessage || '')}
                </p>
            </div>
            {turn.status === 'PLAN_READY' ||
            turn.status === 'AWAITING_STEP' ||
            turn.status.startsWith('ACTION_') ||
            turn.status === 'PAUSED_RESULT' ||
            turn.status === 'DONE' ? (
                <section className="canvas-agent-plan">
                    <strong>
                        {translate('components.studio.shell.studio.canvas.conversation.panel.57e0c2e0', {
                            p0: turn.planVersion ?? ''
                        })}
                    </strong>
                    {turn.references?.length ? (
                        <div className="canvas-agent-plan__meta">
                            {translate('components.studio.shell.studio.canvas.conversation.panel.9398b1c6', {
                                p0:
                                    turn.references
                                        .map((ref) => ref.objectId)
                                        .join(translate('components.shared.bac0ba03')) ?? ''
                            })}
                        </div>
                    ) : (
                        <div className="canvas-agent-plan__meta">
                            {translate('components.studio.shell.studio.canvas.conversation.panel.7d5311b0')}
                        </div>
                    )}
                    <label>
                        {translate('components.studio.shell.studio.canvas.conversation.panel.64a36a31')}
                        <textarea
                            value={turn.id === latest?.id ? planPrompt : turn.planPrompt || ''}
                            disabled={turn.status !== 'PLAN_READY' || busy}
                            onChange={(event) =>
                                setPlanDraft({
                                    key: planKey,
                                    prompt: event.target.value,
                                    model: planModel
                                })
                            }
                        />
                    </label>
                    <label>
                        {translate('components.studio.shell.studio.canvas.conversation.panel.a2e6d3ca')}
                        <select
                            value={turn.id === latest?.id ? planModel : turn.planModel || ''}
                            disabled={turn.status !== 'PLAN_READY' || busy}
                            onChange={(event) =>
                                setPlanDraft({
                                    key: planKey,
                                    prompt: planPrompt,
                                    model: event.target.value
                                })
                            }
                        >
                            {models.map((model) => (
                                <option key={model.modelCode} value={model.modelCode}>
                                    {model.modelName}
                                </option>
                            ))}
                        </select>
                    </label>
                    <div className="canvas-agent-plan__meta">
                        {translate('components.studio.shell.studio.canvas.conversation.panel.f9153f5b')}
                    </div>
                    {turn.errorMessage ? (
                        <div role="alert" className="canvas-agent-turn__error">
                            {turn.errorMessage}
                        </div>
                    ) : null}
                    {turn.status === 'PLAN_READY' && turn.id === latest?.id ? (
                        <div className="canvas-agent-plan__actions">
                            <Button size="small" onClick={() => void savePlan()} disabled={busy || !planPrompt.trim()}>
                                {translate('components.studio.shell.studio.canvas.conversation.panel.0df97156')}
                            </Button>
                            <Button size="small" type="primary" onClick={() => void confirmPlan()}>
                                {translate('components.studio.shell.studio.canvas.conversation.panel.e8a064e9')}
                            </Button>
                        </div>
                    ) : null}
                    {turn.status === 'AWAITING_STEP' && turn.id === latest?.id ? (
                        <Button size="small" type="primary" onClick={confirmStep}>
                            {translate('components.studio.shell.studio.canvas.conversation.panel.c050616d')}
                        </Button>
                    ) : null}
                    {['ACTION_SUBMITTING', 'ACTION_RUNNING', 'PAUSED_RESULT'].includes(turn.status) ? (
                        <div role="status">
                            {turn.status === 'PAUSED_RESULT'
                                ? translate('components.studio.shell.studio.canvas.conversation.panel.82e1141c')
                                : turn.actionTaskStatus === 'QUEUED'
                                  ? translate('components.studio.shell.studio.canvas.conversation.panel.129978cc')
                                  : translate('components.studio.shell.studio.canvas.conversation.panel.419583ae')}
                        </div>
                    ) : null}
                    {turn.status === 'DONE' ? (
                        <button
                            type="button"
                            className="canvas-agent-plan__result"
                            onClick={() => void locateResult(turn.resultNodeId)}
                        >
                            {translate('components.studio.shell.studio.canvas.conversation.panel.7295036e')}
                        </button>
                    ) : null}
                </section>
            ) : null}
            {['FAILED', 'PAUSED', 'PAUSED_CHAT', 'CANCELLED'].includes(turn.status) ? (
                <div role="alert" className="canvas-agent-turn__error">
                    {turn.errorMessage ||
                        translate('components.studio.shell.studio.canvas.conversation.panel.a169c245')}
                    {turn.status === 'PAUSED' && turn.id === latest?.id ? (
                        <Button size="small" onClick={() => void confirmPlan()}>
                            {translate('components.studio.shell.studio.canvas.conversation.panel.9be51dc2')}
                        </Button>
                    ) : null}
                    {turn.status === 'PAUSED_CHAT' && turn.id === latest?.id ? (
                        <Button size="small" onClick={() => void retryChat()}>
                            {translate('components.studio.shell.studio.canvas.conversation.panel.4ea3eb71')}
                        </Button>
                    ) : null}
                </div>
            ) : null}
        </div>
    )

    const slashToken = studioSkillSlashQuery(chat, slashCursor)
    const slashChoices = slashToken
        ? listStudioSkillSlashChoices(skillCatalog.items, skillCatalog.favorites, slashToken.query)
        : []
    const slashActive = Math.min(slashIndex, Math.max(slashChoices.length - 1, 0))
    const composerEnabled = Boolean(workspaceId) && !busy
    const typewriterActive = shouldPlayCanvasAgentTypewriter({
        introDone: composerIntroDone,
        value: chat,
        focused: composerFocused,
        enabled: composerEnabled,
        reducedMotion
    })
    const typewriterText = useCanvasAgentTypewriter(typewriterActive)
    const composerPlaceholder = workspaceId
        ? translate('components.studio.shell.studio.canvas.conversation.panel.8699c819')
        : translate('components.studio.shell.studio.canvas.conversation.panel.121d5cc1')
    const applySlashChoice = (item: {code: string}) => {
        if (!slashToken) return
        const next = applyStudioSkillSlashChoice(chat, slashToken)
        const cursor = Math.min(slashToken.start, next.length)
        setChat(next)
        setSelectedSkillCode(item.code)
        setSlashIndex(0)
        setSlashDismissed(true)
        setSlashCursor(cursor)
        setQuoteError('')
        requestKey.current = null
        requestAnimationFrame(() => {
            const field = chatRef.current
            if (!field) return
            field.focus()
            field.setSelectionRange(cursor, cursor)
        })
    }

    return (
        <AgentConversationPanel
            className="canvas-agent-panel"
            title={translate('components.studio.shell.studio.canvas.conversation.panel.b0cee48d')}
            updateToken={`${session?.sessionId}:${latest?.id}:${latest?.status}`}
            scopeKey={session?.sessionId || 'new'}
            orbMode={latest && ['CHAT_RUNNING', 'ACTION_RUNNING'].includes(latest.status) ? 'thinking' : 'listening'}
            showBrandOrb={false}
            headerProps={headerProps}
            headerActions={
                <div className="canvas-agent-header">
                    <StudioCanvasDropdownPopover
                        items={sessions.map((item) => ({
                            key: item.sessionId,
                            label: item.title,
                            icon: <HistoryOutlined />
                        }))}
                        activeKey={session?.sessionId}
                        onSelect={(sessionId) => {
                            setLoading(true)
                            setQuoteError('')
                            void canvasConversationDetail(sessionId, workspaceId)
                                .then(setSession)
                                .catch((error) => failure(error))
                                .finally(() => setLoading(false))
                        }}
                        open={sessionMenuOpen}
                        onOpenChange={setSessionMenuOpen}
                        placement="bottomRight"
                        ariaLabel={translate('components.studio.shell.studio.canvas.conversation.panel.d917d1b7')}
                        getPopupContainer={getStudioComposerPopupContainer}
                        trigger={
                            <StudioCanvasTooltip
                                title={translate('components.studio.shell.studio.canvas.conversation.panel.a85df328')}
                                placement="bottomRight"
                            >
                                <button
                                    type="button"
                                    className="canvas-agent-header__action"
                                    aria-label={translate(
                                        'components.studio.shell.studio.canvas.conversation.panel.a85df328'
                                    )}
                                    aria-haspopup="menu"
                                    aria-expanded={sessionMenuOpen}
                                    disabled={!sessions.length}
                                >
                                    <HistoryOutlined />
                                </button>
                            </StudioCanvasTooltip>
                        }
                    />
                    <StudioCanvasTooltip
                        title={translate('components.studio.shell.studio.canvas.conversation.panel.15410133')}
                        placement="bottomRight"
                    >
                        <button
                            type="button"
                            className="canvas-agent-header__action"
                            aria-label={translate('components.studio.shell.studio.canvas.conversation.panel.15410133')}
                            onClick={() => {
                                if (busy) return
                                if (onStartNew) {
                                    onStartNew()
                                    return
                                }
                                if (!workspaceId) return
                                setLoading(true)
                                void canvasConversationOpen(workspaceId)
                                    .then((opened) => {
                                        setSession(opened)
                                        setSessions((current) => [
                                            {
                                                sessionId: opened.sessionId,
                                                title: opened.title
                                            },
                                            ...current
                                        ])
                                        setChat('')
                                        setQuote(null)
                                        setQuoteError('')
                                        setMode('MANUAL')
                                        playComposerSheen()
                                    })
                                    .catch((error) => failure(error))
                                    .finally(() => setLoading(false))
                            }}
                        >
                            <PlusOutlined />
                        </button>
                    </StudioCanvasTooltip>
                    {panelHeaderActions}
                    <StudioCanvasTooltip
                        title={translate('components.studio.shell.studio.canvas.conversation.panel.408a1ea5')}
                        placement="bottomRight"
                    >
                        <button
                            type="button"
                            className="canvas-agent-header__action"
                            aria-label={translate('components.studio.shell.studio.canvas.conversation.panel.408a1ea5')}
                            onClick={onClose}
                        >
                            <CloseOutlined />
                        </button>
                    </StudioCanvasTooltip>
                </div>
            }
            initialLoading={loading}
            emptySlot={
                !session?.turns.length ? (
                    <div className="canvas-agent-empty">
                        <div className="canvas-agent-empty__intro">
                            <StudioCanvasEmptyOrbAnchor />
                            <div className="canvas-agent-empty__headline">
                                {references.length
                                    ? translate('components.studio.shell.studio.canvas.conversation.panel.48775993')
                                    : translate('components.studio.shell.studio.canvas.conversation.panel.38f0bbd6')}
                            </div>
                            <p>
                                {references.length
                                    ? translate('components.studio.shell.studio.canvas.conversation.panel.cefb6434')
                                    : translate('components.studio.shell.studio.canvas.conversation.panel.b9021060')}
                            </p>
                        </div>
                        <section
                            className="canvas-agent-empty__actions"
                            aria-label={translate('components.studio.shell.studio.canvas.conversation.panel.56484c79')}
                        >
                            <div className="canvas-agent-empty__section-title">
                                {translate('components.studio.shell.studio.canvas.conversation.panel.56484c79')}
                            </div>
                            <div className="canvas-agent-starters">
                                {starters.map((starter) => (
                                    <button
                                        key={starter.id}
                                        type="button"
                                        className={`canvas-agent-starter is-${starter.id}`}
                                        disabled={!starter.available}
                                        title={starter.reason}
                                        onClick={() => {
                                            setChat(starter.prompt)
                                            setDiagnostic('')
                                        }}
                                    >
                                        <span className="canvas-agent-starter__icon" aria-hidden>
                                            {starter.icon}
                                        </span>
                                        <span className="canvas-agent-starter__copy">
                                            <strong>{starter.title}</strong>
                                            <small>{starter.available ? starter.detail : starter.reason}</small>
                                        </span>
                                        <ArrowRightOutlined className="canvas-agent-starter__arrow" aria-hidden />
                                    </button>
                                ))}
                            </div>
                            <button type="button" className="canvas-agent-diagnostic" onClick={diagnose}>
                                <span className="canvas-agent-starter__icon" aria-hidden>
                                    <SearchOutlined />
                                </span>
                                <span className="canvas-agent-starter__copy">
                                    <strong>
                                        {translate('components.studio.shell.studio.canvas.conversation.panel.52be338a')}
                                    </strong>
                                    <small>
                                        {translate('components.studio.shell.studio.canvas.conversation.panel.bb1d3b2d')}
                                    </small>
                                </span>
                                <ArrowRightOutlined className="canvas-agent-starter__arrow" aria-hidden />
                            </button>
                        </section>
                        {diagnostic ? (
                            <p className="canvas-agent-empty__diagnostic" role="status">
                                {diagnostic}
                            </p>
                        ) : null}
                    </div>
                ) : null
            }
            composer={
                <div
                    className={`canvas-agent-composer${composerSheen ? ' is-awakening' : ''}${typewriterActive ? ' is-typewriting' : ''}`}
                    onMouseDown={(event) => {
                        const target = event.target as HTMLElement
                        if (target.closest('button, textarea, input, a, select')) return
                        chatRef.current?.focus()
                    }}
                >
                    {composerSheen ? (
                        <span className="canvas-agent-composer__glow" aria-hidden>
                            <span className="canvas-agent-composer__glow-halo" />
                            <span className="canvas-agent-composer__glow-aura" />
                            <span className="canvas-agent-composer__glow-shine" />
                            <span className="canvas-agent-composer__glow-ring" />
                        </span>
                    ) : null}
                    {slashToken && !slashDismissed && canStartTurn && !busy ? (
                        <StudioCanvasSkillSlashMenu
                            query={slashToken.query}
                            items={slashChoices}
                            activeIndex={slashActive}
                            onHover={setSlashIndex}
                            onSelect={applySlashChoice}
                        />
                    ) : null}
                    {supportedReferencedNodes.length ? (
                        <div
                            className="canvas-agent-composer__refs"
                            aria-label={translate('components.studio.shell.studio.canvas.conversation.panel.01735b6f')}
                        >
                            {supportedReferencedNodes.map((node) => (
                                <span key={node.id}>{node.data.title}</span>
                            ))}
                        </div>
                    ) : null}
                    <div className="canvas-agent-composer__field">
                        {typewriterActive ? (
                            <span className="canvas-agent-composer__typewriter" aria-hidden="true">
                                {typewriterText}
                                <i />
                            </span>
                        ) : null}
                        <textarea
                            ref={chatRef}
                            value={chat}
                            rows={3}
                            placeholder={composerPlaceholder}
                            disabled={!composerEnabled}
                            onFocus={() => setComposerFocused(true)}
                            onBlur={() => setComposerFocused(false)}
                            onChange={(event) => {
                                setChat(event.target.value)
                                setSlashCursor(event.target.selectionStart ?? event.target.value.length)
                                setSlashIndex(0)
                                setSlashDismissed(false)
                                setQuoteError('')
                                requestKey.current = null
                            }}
                            onClick={(event) => setSlashCursor(event.currentTarget.selectionStart ?? 0)}
                            onKeyUp={(event) => setSlashCursor(event.currentTarget.selectionStart ?? 0)}
                            onKeyDown={(event) => {
                                if (event.nativeEvent.isComposing) return
                                if (slashToken && !slashDismissed && slashChoices.length) {
                                    if (event.key === 'ArrowDown') {
                                        event.preventDefault()
                                        setSlashIndex((index) => (index + 1) % slashChoices.length)
                                        return
                                    }
                                    if (event.key === 'ArrowUp') {
                                        event.preventDefault()
                                        setSlashIndex(
                                            (index) => (index - 1 + slashChoices.length) % slashChoices.length
                                        )
                                        return
                                    }
                                    if (event.key === 'Enter' && !event.shiftKey) {
                                        event.preventDefault()
                                        applySlashChoice(slashChoices[slashActive])
                                        return
                                    }
                                    if (event.key === 'Escape') {
                                        event.preventDefault()
                                        setSlashDismissed(true)
                                        return
                                    }
                                }
                                if (event.key === 'Enter' && !event.shiftKey) {
                                    event.preventDefault()
                                    void submit()
                                }
                            }}
                        />
                    </div>
                    <div className="canvas-agent-composer__toolbar">
                        <div className="canvas-agent-composer__tools">
                            <CanvasAgentModelSelect
                                lists={{text: models, image: imageModels, video: videoModels}}
                                loading={{text: modelLoading, image: imageModelLoading, video: videoModelLoading}}
                                value={modelCode}
                                disabled={!workspaceId || busy}
                                onSelect={setModelCode}
                            />
                            <StudioCanvasSkillPicker
                                selectedCode={selectedSkillCode}
                                defaultModelCode={modelCode}
                                catalog={skillCatalog}
                                onSelect={setSelectedSkillCode}
                            />
                            <CanvasAgentSelect
                                items={[
                                    {
                                        key: 'MANUAL',
                                        label: translate(
                                            'components.studio.shell.studio.canvas.conversation.panel.5feb4028'
                                        ),
                                        description: translate(
                                            'components.studio.shell.studio.canvas.conversation.panel.5b25f5d9'
                                        ),
                                        icon: <GenerationModeIcon />
                                    },
                                    {
                                        key: 'AUTO',
                                        label: translate(
                                            'components.studio.shell.studio.canvas.conversation.panel.2e5bbca1'
                                        ),
                                        description: translate(
                                            'components.studio.shell.studio.canvas.conversation.panel.13516bdb'
                                        ),
                                        icon: <GenerationModeIcon auto />
                                    }
                                ]}
                                value={mode}
                                label={
                                    mode === 'AUTO'
                                        ? translate('components.studio.shell.studio.canvas.conversation.panel.2e5bbca1')
                                        : translate('components.studio.shell.studio.canvas.conversation.panel.5feb4028')
                                }
                                icon={mode === 'AUTO' ? <GenerationModeIcon auto /> : <GenerationModeIcon />}
                                ariaLabel={translate(
                                    'components.studio.shell.studio.canvas.conversation.panel.eb64d1b3'
                                )}
                                iconOnly
                                title={translate('components.studio.shell.studio.canvas.conversation.panel.f8777c24', {
                                    p0:
                                        (mode === 'AUTO'
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.conversation.panel.2e5bbca1'
                                              )
                                            : translate(
                                                  'components.studio.shell.studio.canvas.conversation.panel.5feb4028'
                                              )) ?? ''
                                })}
                                disabled={
                                    busy ||
                                    Boolean(
                                        latest && !['PLAN_READY', 'DONE', 'FAILED', 'CANCELLED'].includes(latest.status)
                                    )
                                }
                                onSelect={(key) => setMode(key as 'MANUAL' | 'AUTO')}
                            />
                        </div>
                        <StudioCreditSendButton
                            className="canvas-agent-composer__send-button"
                            credits={Number(quote?.preHoldCredits ?? 0)}
                            showCredits={false}
                            authoritative
                            hasContent={Boolean(chat.trim())}
                            mode="agent"
                            loading={busy}
                            disabled={!canStartTurn || !quote || busy || Boolean(selectedSkillCode)}
                            disabledReason={
                                selectedSkillCode
                                    ? translate('components.studio.shell.studio.canvas.conversation.panel.2ba95640')
                                    : quoteError ||
                                      (!quote && chat.trim()
                                          ? translate(
                                                'components.studio.shell.studio.canvas.conversation.panel.9b6fe252'
                                            )
                                          : '')
                            }
                            onSend={() => void submit()}
                        />
                    </div>
                    {quoteError ? (
                        <div className="canvas-agent-composer__error" role="alert">
                            {quoteError}
                        </div>
                    ) : null}
                    <span className="sr-only" aria-live="polite">
                        {quoteError ||
                            (chat.trim() && !quote
                                ? translate('components.studio.shell.studio.canvas.conversation.panel.9b6fe252')
                                : '')}
                    </span>
                    {latest &&
                    ['CHAT_RUNNING', 'ACTION_RUNNING', 'AWAITING_STEP', 'PAUSED_CHAT', 'PAUSED'].includes(
                        latest.status
                    ) ? (
                        <button type="button" className="canvas-agent-cancel" onClick={() => void cancelTurn()}>
                            {translate('components.studio.shell.studio.canvas.conversation.panel.24713cc5')}
                        </button>
                    ) : null}
                </div>
            }
        >
            {session?.turns.map(turnCard)}
        </AgentConversationPanel>
    )
}
