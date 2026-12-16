'use client'

import {useI18n, useTranslation} from '@/locales'
import {ComposerSendGlyph} from '@/components/share/composer-send/composer-send-button'

import type {AssistantSeriesEditorAdapter} from '@/types/assistant-series'

import type {ReactNode, SetStateAction} from 'react'
import {
    useCallback,
    useEffect,
    useEffectEvent,
    useId,
    useLayoutEffect,
    useMemo,
    useRef,
    useState,
    useSyncExternalStore
} from 'react'
import './assistant-styles'
import {Button, Modal, Tooltip} from 'antd'
import {
    ArrowUpOutlined,
    DeleteOutlined,
    HistoryOutlined,
    PaperClipOutlined,
    PlusOutlined,
    ReloadOutlined
} from '@ant-design/icons'
import {CanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {ASSISTANT_HISTORY_MORE_KEY, assistantHistoryItems} from '@/components/canvas/chrome/assistant-history-menu'
import {
    type AssistantComposerDraftStore,
    useAssistantComposerDraft
} from '@/hooks/assistant/use-assistant-composer-draft'
import type {
    AssistantArtifact,
    AssistantCapabilities,
    AssistantContextRef,
    AssistantMessage,
    AssistantMessageReference,
    AssistantModelSelection,
    AssistantScope,
    AssistantSessionSnapshot
} from '@/types/assistant-api'
import {assistantModelSelectionWire} from '@/utils/assistant/assistant-model-selections'
import type {AssistantTargetRef} from '@/types/assistant-effects'
import type {AssistantAdoptionAdapter, AssistantAdoptionReceipt} from '@/types/assistant-artifact'
import type {AssistantTransport} from '@/utils/business/assistant'
import {useAssistantSession} from '@/hooks/assistant/use-assistant-session'
import {
    assistantCommandId,
    assistantDigest,
    assistantErrorCode,
    assistantErrorMessage,
    type AssistantErrorPresentation
} from '@/utils/assistant/assistant-request-coordinator'
import {assistantRunBudgetInput} from '@/utils/assistant/assistant-budget'
import {assistantContextIdentity, assistantContextWire} from '@/utils/assistant/assistant-context'
import {AssistantSourceImportPanel} from './assistant-source-import-panel'
import {AssistantSourcesPanel} from './assistant-sources-panel'
import {AssistantArtifactsPanel} from './assistant-artifacts-panel'
import {AssistantStepHistory} from './assistant-step-history'
import {AssistantQuestionDeck} from './assistant-question-deck'
import {AssistantApprovalCard} from './assistant-approval-card'
import {AssistantTaskCard} from './assistant-result-cards'
import {AssistantEffectLocator} from '@/utils/assistant/assistant-effects'
import {AssistantComposerQueue, assistantQueuedRejectionIsFinal} from '@/utils/assistant/assistant-composer-queue'
import {
    type AssistantComposerCommand,
    assistantComposerReceiptMatches,
    assistantComposerSettlement
} from '@/utils/assistant/assistant-composer-command'
import type {AssistantDispatchReceipt, AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {AssistantConversationContent, AssistantConversationTimeline} from './assistant-conversation-timeline'
import AgentConversationViewport from '@/components/share/agent-conversation/agent-conversation-viewport'
import {StudioCanvasAssistantLatest} from '@/components/studio/shell/studio-canvas-assistant-latest'
import {AssistantRunActivity} from './assistant-run-activity'
import {
    assistantCanResume,
    assistantOperationFailedPause,
    assistantResumeCopy,
    assistantResumeStillCurrent
} from '@/utils/assistant/assistant-paused-resume'
import {assistantComposerPolicy} from '@/utils/assistant/assistant-composer-policy'
import {
    assistantContextRecoveryAction,
    assistantConversationContextBlocked
} from '@/utils/assistant/assistant-conversation-presentation'
import {assistantReadSourceScopeBlocked} from '@/utils/assistant/assistant-read-source-recovery'
import {canvasAssistantComposerState} from '@/utils/studio/canvas-assistant-composer-state'
import {useCanvasAssistantContextSync} from '@/hooks/studio/use-canvas-assistant-context-sync'
import {assistantContextChangeText} from '@/utils/assistant/assistant-context-change'
import {isAssistantDefaultSessionTitle} from '@/utils/assistant/assistant-session-title'

export type {AssistantComposerDraftStore} from '@/hooks/assistant/use-assistant-composer-draft'

export interface AssistantSessionPickerProps {
    onDelete?: (sessionId: string) => void
    deleteDisabled?: boolean
    value?: string
    options: {value: string; label: string}[]
    loading: boolean
    disabled: boolean
    onChange: (sessionId: string) => void
    hasMore?: boolean
    onLoadMore?: () => void
    error?: string | null
}

export interface AssistantConversationView {
    snapshot: AssistantSessionSnapshot
    capabilities: AssistantCapabilities
    store: AssistantSessionStore
    busy: boolean
    pendingPrompt?: string
    pendingState?: 'sending' | 'accepted' | 'unknown'
    records: ReactNode
    executionPreference?: 'MANUAL' | 'AUTO'
    onBudgetMode?: (value: 'MANUAL' | 'AUTO') => void
    canRefreshContext: boolean
    refreshingContext: boolean
    refreshContext: () => void
}

interface AssistantMessageEditorView {
    id: string
    value: string
    disabled: boolean
    active?: boolean
    idle?: boolean
    placeholder: string
    onChange: (value: string) => void
    onSubmit: () => void
}

function AssistantMessageEditorSlot({
    render,
    view
}: {
    render: (view: AssistantMessageEditorView) => ReactNode
    view: AssistantMessageEditorView
}) {
    return render(view)
}

interface AssistantComposerClaim {
    sessionId: string
    revision: number
    content: string
    clientRequestId?: string
}

export interface AssistantSessionPanelProps {
    scope: AssistantScope
    actorId: string
    transport?: AssistantTransport
    conversational?: boolean
    canvasLayout?: boolean
    segmentedTimeline?: boolean
    modalRootClassName?: string
    composerSendIcon?: (hasContent: boolean) => ReactNode
    composerStopIcon?: ReactNode
    composerActionMode?: 'exclusive'
    composerFeedbackPlacement?: 'thread'
    presentation?: 'canvas'
    onReferencesConsumed?: (refs: AssistantContextRef[]) => void
    onRestoreReferences?: (refs: AssistantMessageReference[], sessionId: string) => void
    contextLabel?: string
    contextSlot?:
        | ReactNode
        | ((view: {
              disabled: boolean
              interjecting: boolean
              documentRefs: readonly AssistantContextRef[]
              removeDocument: (ref: AssistantContextRef) => void
          }) => ReactNode)
    threadFeedback?: ReactNode
    hasDraftReferences?: boolean
    resolveContext?: () => Promise<AssistantContextRef[]>
    captureQueuedContext?: () => AssistantContextRef[]
    prepareExistingContextRefresh?: () => Promise<void>
    requiredContext?: boolean
    prepareMessage?: (text: string) => Promise<string>
    prepareQueuedMessage?: (text: string) => string
    renderMessageEditor?: (view: AssistantMessageEditorView) => ReactNode
    renderArtifact?: (artifact: AssistantArtifact) => ReactNode | undefined
    onLocateTarget?: (target: AssistantTargetRef, isCurrent: () => boolean) => void | Promise<void>
    renderSessionPicker?: (props: AssistantSessionPickerProps) => ReactNode
    disabledReason?: string
    messageDisabledReason?: string
    renderMessageDisabledReason?: (reason: string) => ReactNode
    isContextErrorHandled?: (error: unknown) => boolean
    renderDisabledHint?: (control: ReactNode, reason?: string) => ReactNode
    onSnapshot?: (snapshot: AssistantSessionSnapshot) => void
    onComposerSessionReady?: (snapshot: AssistantSessionSnapshot) => void
    onMessageSubmit?: () => void
    renderMessageActions?: (message: AssistantMessage) => ReactNode
    adoptionAdapter?: AssistantAdoptionAdapter
    seriesAdapter?: AssistantSeriesEditorAdapter
    executionPreference?: 'MANUAL' | 'AUTO'
    canvasBudget?: import('@/types/assistant-budget').CanvasBudget
    onExecutionPreferenceChange?: (value: 'MANUAL' | 'AUTO') => void
    selectedSkillCode?: string
    captureSelectedSkillCode?: () => string
    captureSelectedModels?: () => AssistantModelSelection[]
    captureSelectedTextModelCode?: () => string | undefined
    allowDocumentAttachments?: boolean
    documentAttachmentMode?: 'direct'
    composerPlaceholder?: string
    attachmentTools?: ReactNode | ((view: {disabled: boolean; openDocuments: () => void}) => ReactNode)
    startNewToken?: number
    composerDraftStore?: AssistantComposerDraftStore
    initialSubmission?: {id: string; sessionId: string; content: string; claim: () => boolean; onAccepted: () => void}
    initialization?: {enabled: boolean; onCapabilities: (capabilities: AssistantCapabilities) => void}
    composerTools?:
        | ReactNode
        | ((view: {
              disabled: boolean
              skillLocked: boolean
              selectedSkillCode: string
              prepareSwitch: () => Promise<boolean>
              changeExecutionPreference: (value: 'MANUAL' | 'AUTO') => Promise<void>
          }) => ReactNode)
    renderShell?: (view: {
        store: AssistantSessionStore
        mutationBlocked: boolean
        snapshot?: AssistantSessionSnapshot | null
        displaySnapshot?: AssistantSessionSnapshot | null
        loading: boolean
        errorPresentation: AssistantErrorPresentation | null
        error?: string | null
        retry: () => void
        hasConversation: boolean
        updateToken: string
        picker: AssistantSessionPickerProps
        newSession: () => void
        prepareSwitch: () => Promise<boolean>
        thread: ReactNode
        composer: ReactNode
        composerDisabled: boolean
        insertComposerPrompt: (prompt: string) => void
    }) => ReactNode
}

const emptyDocumentRefs: AssistantContextRef[] = []

const PAUSE_LABEL_KEYS: Record<string, string> = {
    USER_REQUEST: 'components.assistant.assistant.session.panel.3f2dd14f',
    INPUT_CANCELLED: 'components.assistant.assistant.session.panel.e6f9f5c4',
    INPUT_DISMISSED: 'components.assistant.assistant.session.panel.e6f9f5c4',
    INPUT_SUSPENDED: 'components.assistant.assistant.session.panel.3119b5e5',
    USER_SUSPEND: 'components.assistant.assistant.session.panel.3119b5e5',
    BUDGET_EXCEEDED: 'components.assistant.assistant.session.panel.cafd5a53',
    WAITING_RECONCILIATION: 'components.assistant.assistant.session.panel.32968594',
    OPERATION_FAILED: 'components.assistant.assistant.session.panel.c5b08875',
    OPERATION_PREPARATION_REJECTED: 'components.assistant.assistant.session.panel.1bbcf4d8'
}
const RUN_LABEL_KEYS: Record<string, string> = {
    READY: 'components.assistant.assistant.session.panel.ef06f2c2',
    WAITING_APPROVAL: 'components.assistant.assistant.session.panel.d2cd193b',
    WAITING_INPUT: 'components.assistant.assistant.session.panel.226f832a',
    RUNNING: 'components.assistant.assistant.session.panel.c2f177c4',
    STOPPING: 'components.assistant.assistant.session.panel.397ccca9',
    PAUSING: 'components.assistant.assistant.session.panel.feb106cb',
    RECONCILING: 'components.assistant.assistant.session.panel.f8c0f482',
    PAUSED: 'components.assistant.assistant.session.panel.8e042318',
    STOPPED: 'components.assistant.assistant.session.panel.25ede959',
    CANCELLED: 'components.assistant.assistant.session.panel.212e800b',
    COMPLETED: 'components.assistant.assistant.session.panel.5e7b376a',
    SUCCEEDED: 'components.assistant.assistant.session.panel.5e7b376a',
    FAILED: 'components.assistant.assistant.session.panel.9f3e7d33',
    PLANNING: 'components.assistant.assistant.session.panel.872ff109'
}

export function AssistantSessionPanel(props: AssistantSessionPanelProps) {
    const translate = useTranslation()
    const i18n = useI18n()
    const pauseLabel = (reason: string) =>
        translate(PAUSE_LABEL_KEYS[reason] || 'components.assistant.assistant.session.panel.d8f864b1')
    const runLabel = (status: string) =>
        translate(RUN_LABEL_KEYS[status] || 'components.assistant.assistant.session.panel.c72eab4e')
    const session = useAssistantSession(
        props.scope,
        props.actorId,
        props.transport,
        Boolean(props.startNewToken),
        props.initialization?.enabled ?? true
    )
    const onCapabilities = props.initialization?.onCapabilities
    useEffect(() => {
        if (session.capabilities) onCapabilities?.(session.capabilities)
    }, [session.capabilities, onCapabilities])
    const conversational = props.conversational === true
    const composerId = useId()
    const [includeContext, setIncludeContext] = useState(props.requiredContext === true)
    const [documentDrafts, setDocumentDrafts] = useState<Record<string, AssistantContextRef[]>>({})
    const [refreshingContext, setRefreshingContext] = useState(false)
    const [sending, setSending] = useState(false)
    const [resuming, setResuming] = useState(false)
    const resumeFlight = useRef(false)
    const [pendingMessage, setPendingMessage] = useState<{
        sessionId: string
        clientRequestId: string
        content: string
        afterSeq: number
        status: 'sending' | 'accepted' | 'unknown'
    } | null>(null)
    const sendFlight = useRef(false)
    const composerRevision = useRef(0)
    const consumedComposer = useRef<AssistantComposerClaim | null>(null)
    const directComposer = useRef<{
        command: AssistantComposerCommand
        claim: AssistantComposerClaim
        documentRefs: AssistantContextRef[]
        sentRefs: AssistantContextRef[]
        precleared: boolean
        consumeReferences: boolean
    } | null>(null)
    const [referenceOpen, setReferenceOpen] = useState(false)
    const [referenceSelectionActivation, setReferenceSelectionActivation] = useState(0)
    const openReferenceDocuments = () => {
        if (props.allowDocumentAttachments === false) return
        setReferenceSelectionActivation((value) => value + 1)
        setReferenceOpen(true)
    }
    const [localError, setLocalError] = useState<string | null>(null)
    const [localNotice, setLocalNotice] = useState<string | null>(null)
    const snapshot = session.snapshot
    const displaySnapshot = snapshot ?? session.rememberedTranscript
    const run = snapshot?.activeRun
    const runStatusText = run
        ? ['SUCCEEDED', 'COMPLETED'].includes(run.status) && !snapshot?.plan
            ? translate('components.assistant.assistant.session.panel.72d7c380')
            : runLabel(run.status)
        : ''
    const draft = useAssistantComposerDraft(displaySnapshot?.sessionId || '', props.composerDraftStore)
    const {text, setText} = draft
    const documentSessionId = snapshot?.sessionId || ''
    const documentRefs = draft.transitioning
        ? emptyDocumentRefs
        : documentDrafts[documentSessionId] || emptyDocumentRefs
    const setDocumentRefs = (value: SetStateAction<AssistantContextRef[]>) =>
        setDocumentDrafts((previous) => ({
            ...previous,
            [documentSessionId]: typeof value === 'function' ? value(previous[documentSessionId] || []) : value
        }))
    const sourceImport =
        props.allowDocumentAttachments !== false && snapshot && session.capabilities?.contextKinds.includes('DOCUMENT')
            ? {
                  key: [
                      'source-import',
                      session.store.api.transport.storageNamespace?.() || session.store.api.transport.kind,
                      session.store.api.transport.identityKey(),
                      props.actorId,
                      snapshot.sessionId
                  ].join(':'),
                  store: session.store,
                  sessionId: snapshot.sessionId,
                  actorId: props.actorId
              }
            : null
    const directAttachments = props.documentAttachmentMode === 'direct'
    const [uploadingDocumentSession, setUploadingDocumentSession] = useState('')
    const uploadingDocument = Boolean(documentSessionId && uploadingDocumentSession === documentSessionId)
    const setUploadingDocument = (busy: boolean) =>
        setUploadingDocumentSession((previous) =>
            busy ? documentSessionId : previous === documentSessionId ? '' : previous
        )
    const addDocument = (ref: AssistantContextRef) => {
        if (session.store.getSnapshot().snapshot?.sessionId !== documentSessionId) return
        composerRevision.current += 1
        setDocumentRefs((current) =>
            current.some(
                (item) => item.kind === 'DOCUMENT' && ref.kind === 'DOCUMENT' && item.documentId === ref.documentId
            )
                ? current
                : [...current, ref]
        )
    }
    const removeDocument = (ref: AssistantContextRef) => {
        composerRevision.current += 1
        setDocumentRefs((current) => current.filter((item) => item !== ref))
    }
    const contextBlocked = Boolean(
        snapshot &&
        (assistantConversationContextBlocked(snapshot) ||
            (props.presentation === 'canvas' && assistantReadSourceScopeBlocked(snapshot)) ||
            (session.contextConflict?.sessionId === snapshot.sessionId && session.contextConflict.runId === run?.runId))
    )
    const contextRecovery = snapshot ? assistantContextRecoveryAction(snapshot) : 'UNAVAILABLE'
    const queue = useMemo(
        () =>
            new AssistantComposerQueue(
                session.store.recoveryScopeKey + ':composer-queue:' + (snapshot?.sessionId || 'unopened'),
                snapshot?.sessionId || 'unopened'
            ),
        [session.store, snapshot?.sessionId]
    )
    const queued = useSyncExternalStore(queue.subscribe, queue.getSnapshot, queue.getServerSnapshot)
    useEffect(() => queue.activate(), [queue])
    useEffect(() => {
        const result = session.lastCommandResult
        if (result?.action !== 'send' || result.body.sessionId !== snapshot?.sessionId) return
        if (queued.items.some((item) => item.commandId === result.body.clientRequestId))
            setPendingMessage((current) =>
                current &&
                current.sessionId === result.body.sessionId &&
                current.clientRequestId === result.body.clientRequestId
                    ? {
                          ...current,
                          status: 'accepted'
                      }
                    : current
            )
        try {
            queue.accepted(String(result.body.clientRequestId))
        } catch (cause) {
            session.store.reportError(cause)
        }
    }, [session.lastCommandResult, snapshot?.sessionId, queue, queued.items, session.store])
    useEffect(() => {
        const rejected = session.lastRejectedCommand
        if (
            rejected?.action !== 'send' ||
            rejected.sessionId !== snapshot?.sessionId ||
            !assistantQueuedRejectionIsFinal(rejected.errorCode)
        )
            return
        if (!queued.items.some((item) => item.commandId === rejected.clientRequestId)) return
        setPendingMessage((current) =>
            current?.sessionId === rejected.sessionId && current.clientRequestId === rejected.clientRequestId
                ? null
                : current
        )
        try {
            queue.rejected(rejected.clientRequestId)
        } catch (cause) {
            session.store.reportError(cause)
        }
    }, [session.lastRejectedCommand, snapshot?.sessionId, queue, queued.items, session.store])
    const openedToken = useRef<number | null>(null)
    const openSession = useRef<() => Promise<void>>(async () => {})
    useEffect(() => {
        if (
            props.disabledReason ||
            (props.initialization && (!props.initialization.enabled || !session.capabilities?.freeCanvasAvailable)) ||
            session.loading ||
            session.error ||
            !session.capabilities ||
            !session.writable ||
            session.busy ||
            session.pendingCommand
        )
            return
        const token = props.startNewToken || 0
        if (openedToken.current === token) return
        if (snapshot && !token) {
            openedToken.current = token
            return
        }
        openedToken.current = token
        void openSession.current()
    }, [
        props.disabledReason,
        props.initialization,
        session.loading,
        session.error,
        session.capabilities,
        session.writable,
        session.busy,
        session.pendingCommand,
        snapshot,
        session.store,
        props.startNewToken
    ])
    const locateTarget = props.onLocateTarget
    const locator = useMemo(() => {
        const sessionId = snapshot?.sessionId,
            actorId = props.actorId
        return locateTarget && sessionId
            ? new AssistantEffectLocator(
                  session.store.api,
                  () => {
                      const current = session.store.getSnapshot().snapshot
                      return current?.sessionId === sessionId && current.actorId === actorId ? current : null
                  },
                  locateTarget
              )
            : null
    }, [session.store, locateTarget, snapshot?.sessionId, props.actorId])
    useEffect(() => {
        locator?.activate()
        return () => locator?.dispose()
    }, [locator])
    const pausedInterjection = run?.status === 'PAUSED'
    const waitingForApproval = !!run && ['WAITING_APPROVAL', 'PAUSED'].includes(run.status)
    const interjecting =
        !!run &&
        !run.stopRequested &&
        ['RUNNING', 'PAUSING', 'RECONCILING', 'PAUSED', 'WAITING_APPROVAL'].includes(run.status)
    const hasComposerReferences = Boolean(
        props.hasDraftReferences || documentRefs.length || ((conversational || includeContext) && props.resolveContext)
    )
    const queueInterjection = interjecting && (hasComposerReferences || (!!props.renderShell && !waitingForApproval))
    const pendingInSession = conversational && pendingMessage?.sessionId === snapshot?.sessionId ? pendingMessage : null
    const pendingRecorded =
        !!pendingInSession &&
        !!snapshot?.messages.some(
            (item) =>
                item.role === 'user' &&
                item.seq > pendingInSession.afterSeq &&
                item.content.trim() === pendingInSession.content.trim()
        )
    const pendingPrompt = pendingInSession && !pendingRecorded ? pendingInSession.content : undefined
    const awaitingMessageSync = pendingInSession?.status === 'accepted' && !pendingRecorded
    const canSend =
        !awaitingMessageSync &&
        (!run || interjecting || ['COMPLETED', 'SUCCEEDED', 'FAILED', 'STOPPED', 'CANCELLED'].includes(run.status))
    const skillLocked = !!run && !['COMPLETED', 'SUCCEEDED', 'FAILED', 'STOPPED', 'CANCELLED'].includes(run.status)
    const busy =
        draft.transitioning || session.busy || sending || resuming || refreshingContext || Boolean(props.disabledReason)
    const mutationBlocked = busy || !session.writable || !!session.queuedControl
    const controlBlocked =
        draft.transitioning || !session.writable || Boolean(props.disabledReason) || !!session.queuedControl
    const contextSync = useCanvasAssistantContextSync({
        enabled: props.presentation === 'canvas',
        store: session.store,
        prepare: props.prepareExistingContextRefresh,
        blocked: draft.transitioning || sending || resuming || refreshingContext || Boolean(props.disabledReason)
    })
    useEffect(() => {
        if (props.presentation !== 'canvas' || !assistantContextChangeText(session.error)) return
        session.store.reportContextConflict({errorCode: 'ASSISTANT_CONTEXT_STALE', message: session.error})
    }, [props.presentation, session.error, session.store])
    const composerPolicy = assistantComposerPolicy({
        conversational,
        hasShell: !!props.renderShell,
        hasSession: !!snapshot,
        runStatus: run?.status,
        hasDraftReferences: hasComposerReferences,
        disabledReason: props.disabledReason,
        messageDisabledReason: props.messageDisabledReason,
        canSend,
        mutationBlocked,
        pendingCommand: !!session.pendingCommand,
        awaitingMessageSync: !!awaitingMessageSync,
        sending
    })
    if (draft.transitioning || (props.initialization && !snapshot))
        composerPolicy.editorDisabled = Boolean(props.disabledReason)
    if (draft.transitioning) composerPolicy.submitDisabled = true
    const exclusiveComposerActions = props.composerActionMode === 'exclusive'
    const primaryIsStop = Boolean(
        (props.initialization || props.presentation === 'canvas' || exclusiveComposerActions) &&
        ((skillLocked && !waitingForApproval) || sending || awaitingMessageSync || session.pendingCommand)
    )
    const showComposerStop = Boolean(
        props.renderShell &&
        (primaryIsStop ||
            (!exclusiveComposerActions &&
                !props.initialization &&
                props.presentation !== 'canvas' &&
                run?.allowedActions.includes('STOP')))
    )
    const showComposerSend = exclusiveComposerActions
        ? !showComposerStop
        : !primaryIsStop || (composerPolicy.queueing && Boolean(text.trim()))
    const canvasComposer =
        props.presentation === 'canvas'
            ? canvasAssistantComposerState(
                  snapshot,
                  busy ||
                      session.loading ||
                      !session.writable ||
                      !!session.pendingCommand ||
                      !!pendingPrompt ||
                      !!awaitingMessageSync ||
                      !!session.offline ||
                      !!session.error ||
                      !!localError ||
                      !!props.messageDisabledReason ||
                      Boolean(session.reasoning?.live || session.liveReply?.live || session.progress)
              )
            : null
    const hint = (control: ReactNode, reason = props.disabledReason) =>
        props.renderDisabledHint ? props.renderDisabledHint(control, reason) : control
    const appliedCommand = useRef('')
    const adoptionAdapter = props.adoptionAdapter
    useEffect(() => {
        const result = session.lastCommandResult
        if (!adoptionAdapter || result?.action !== 'adopt' || appliedCommand.current === result.body.clientRequestId)
            return
        appliedCommand.current = String(result.body.clientRequestId)
        let active = true
        void adoptionAdapter
            .applied(result.result as AssistantAdoptionReceipt, result.body)
            .then((notice) => {
                if (active && notice) setLocalNotice(notice)
            })
            .catch((cause) => {
                if (active)
                    setLocalError(
                        translate('components.assistant.assistant.session.panel.adoptionRefreshFailed', {
                            p0: assistantErrorMessage(cause)
                        })
                    )
            })
        return () => {
            active = false
        }
    }, [session.lastCommandResult, adoptionAdapter])
    const onSnapshot = props.onSnapshot
    useEffect(() => {
        if (snapshot) onSnapshot?.(snapshot)
    }, [snapshot, onSnapshot])
    const onComposerSessionReady = props.onComposerSessionReady
    useEffect(() => {
        if (snapshot && !draft.transitioning && !session.loading) onComposerSessionReady?.(snapshot)
    }, [snapshot, draft.transitioning, session.loading, onComposerSessionReady])
    const editComposer = (value: string) => {
        composerRevision.current += 1
        setText(value)
    }
    const claimComposer = (): AssistantComposerClaim | null => {
        if (!snapshot) return null
        const revision = composerRevision.current
        if (
            consumedComposer.current?.sessionId === snapshot.sessionId &&
            consumedComposer.current.revision === revision
        )
            return null
        if (!text.trim()) return null
        if (text.length > 100000) {
            setLocalError(translate('components.assistant.assistant.session.panel.af6a490f'))
            return null
        }
        const claim = {sessionId: snapshot.sessionId, revision, content: text}
        consumedComposer.current = claim
        return claim
    }
    const releaseComposer = (claim: AssistantComposerClaim) => {
        const consumed = consumedComposer.current
        const current = session.store.getSnapshot().snapshot
        if (
            consumed?.sessionId === claim.sessionId &&
            consumed.revision === claim.revision &&
            composerRevision.current === claim.revision &&
            current?.sessionId === claim.sessionId
        )
            consumedComposer.current = null
    }
    const composerView = useRef({
        text,
        setText,
        documentRefs,
        documentSessionId,
        conversational,
        onReferencesConsumed: props.onReferencesConsumed
    })
    useLayoutEffect(() => {
        composerView.current = {
            text,
            setText,
            documentRefs,
            documentSessionId,
            conversational,
            onReferencesConsumed: props.onReferencesConsumed
        }
    })
    const settleComposer = useCallback(
        (receipt?: AssistantDispatchReceipt) => {
            const direct = directComposer.current
            if (!direct) return
            if (
                receipt &&
                assistantComposerReceiptMatches(direct.command, receipt) &&
                receipt.dispatchState === 'DISPATCHED'
            )
                direct.command.everDispatched = true
            const state = session.store.getSnapshot()
            const outcome = assistantComposerSettlement(direct.command, state, receipt)
            if (!outcome) {
                if (
                    receipt &&
                    assistantComposerReceiptMatches(direct.command, receipt) &&
                    receipt.dispatchState === 'DISPATCHED'
                ) {
                    setPendingMessage((current) =>
                        current?.sessionId === direct.command.sessionId &&
                        current.clientRequestId === direct.command.clientRequestId
                            ? {
                                  ...current,
                                  status: 'unknown'
                              }
                            : current
                    )
                }
                return
            }
            directComposer.current = null
            setPendingMessage((current) =>
                current?.sessionId === direct.command.sessionId &&
                current.clientRequestId === direct.command.clientRequestId
                    ? outcome === 'ACCEPTED'
                        ? {...current, status: 'accepted'}
                        : null
                    : current
            )
            const {claim} = direct,
                view = composerView.current
            if (
                consumedComposer.current !== claim ||
                composerRevision.current !== claim.revision ||
                state.snapshot?.sessionId !== claim.sessionId ||
                view.documentSessionId !== claim.sessionId
            )
                return
            if (outcome !== 'ACCEPTED') {
                consumedComposer.current = null
                if (direct.precleared) {
                    composerRevision.current += 1
                    view.setText((current) => (current === '' ? claim.content : current))
                }
                return
            }
            if (!direct.precleared) view.setText((current) => (current === claim.content ? '' : current))
            if (direct.consumeReferences && view.documentRefs === direct.documentRefs) {
                setDocumentDrafts((previous) =>
                    previous[claim.sessionId] && previous[claim.sessionId] !== direct.documentRefs
                        ? previous
                        : {
                              ...previous,
                              [claim.sessionId]: direct.documentRefs.filter(
                                  (ref) =>
                                      !direct.sentRefs.some(
                                          (sent) =>
                                              assistantDigest(assistantContextIdentity(sent)) ===
                                              assistantDigest(assistantContextIdentity(ref))
                                      )
                              )
                          }
                )
                try {
                    view.onReferencesConsumed?.(direct.sentRefs)
                } catch (cause) {
                    setLocalError(
                        translate('components.assistant.assistant.session.panel.referenceSyncFailed', {
                            p0: assistantErrorMessage(cause)
                        })
                    )
                }
            }
            const result = state.lastCommandResult?.result as {status?: string; nextAction?: string} | undefined
            setLocalNotice(
                view.conversational
                    ? null
                    : result?.nextAction === 'CANCEL_FOR_REPLAN'
                      ? translate('components.assistant.assistant.session.panel.4bdf636a')
                      : result?.status === 'PAUSED' && result.nextAction === 'REPLANNING_REQUIRED'
                        ? translate('components.assistant.assistant.session.panel.d9877a02')
                        : result?.nextAction === 'QUEUED_FOR_NEXT_AGENT_TURN'
                          ? translate('components.assistant.assistant.session.panel.44191d6a')
                          : translate('components.assistant.assistant.session.panel.a2bfa443')
            )
        },
        [session.store, translate]
    )
    useEffect(() => {
        settleComposer()
    }, [session.lastCommandResult, session.lastRejectedCommand, snapshot?.sessionId, settleComposer])
    const switchSession = async (target?: string) => {
        if ((target && target === snapshot?.sessionId) || session.busy || session.pendingCommand) return
        const token = draft.begin(target)
        if (!token) return
        composerRevision.current += 1
        consumedComposer.current = null
        directComposer.current = null
        setLocalNotice(null)
        setLocalError(null)
        setReferenceOpen(false)
        const before = snapshot?.sessionId
        let selected: string | undefined
        try {
            selected = target ? await session.store.select(target) : await session.store.create()
        } catch (cause) {
            setLocalError(assistantErrorMessage(cause))
        } finally {
            const destination = selected ?? session.store.getSnapshot().snapshot?.sessionId
            const changed = target ? destination === target : Boolean(destination && destination !== before)
            draft.finish(token, changed ? destination : undefined)
            if (changed) {
                setPendingMessage(null)
                setIncludeContext(props.requiredContext === true)
            } else if (!target) setLocalNotice(translate('components.assistant.assistant.session.panel.b7e3e180'))
        }
    }
    const newSession = () => switchSession()
    useLayoutEffect(() => {
        openSession.current = newSession
    })
    const deleteSession = (sessionId: string) => {
        const target = session.sessions.find((item) => item.sessionId === sessionId)
        if (!target || busy || session.loading || session.pendingCommand) return
        Modal.confirm({
            rootClassName: props.modalRootClassName,
            title: translate('components.assistant.assistant.session.panel.05c0c305', {p0: target.title ?? ''}),
            okText: translate('components.assistant.assistant.session.panel.7527087e'),
            okButtonProps: {danger: true},
            cancelText: translate('components.assistant.assistant.session.panel.000894d0'),
            content: translate('components.assistant.assistant.session.panel.4fe38e65'),
            onOk: async () => {
                try {
                    const deletingCurrent = session.store.getSnapshot().snapshot?.sessionId === sessionId
                    const deletionIdentity = session.store.api.transport.identityKey()
                    if (!(await session.store.deleteSession(sessionId)))
                        throw new Error(translate('components.assistant.assistant.session.panel.5544bc3d'))
                    if (session.store.api.transport.identityKey() !== deletionIdentity) return
                    draft.clear(sessionId)
                    setDocumentDrafts((previous) => {
                        const next = {...previous}
                        delete next[sessionId]
                        return next
                    })
                    if (deletingCurrent && !session.store.getSnapshot().snapshot) {
                        composerRevision.current += 1
                        consumedComposer.current = null
                        directComposer.current = null
                        setPendingMessage(null)
                        await switchSession()
                    }
                } catch (cause) {
                    setLocalError(assistantErrorMessage(cause))
                    throw cause
                }
            }
        })
    }
    const picker: AssistantSessionPickerProps = {
        onDelete: session.capabilities?.sessionDeletionAvailable ? deleteSession : undefined,
        deleteDisabled: busy || session.loading || !!session.pendingCommand || !session.writable,
        value: snapshot?.sessionId,
        options: session.sessions.map((item) => {
            const time = item.updatedAt ? new Date(item.updatedAt) : null
            const suffix =
                time && Number.isFinite(time.getTime())
                    ? i18n.formatDate(time, {
                          month: '2-digit',
                          day: '2-digit',
                          hour: '2-digit',
                          minute: '2-digit',
                          second: '2-digit',
                          hour12: false
                      })
                    : ''
            const defaultTitle = isAssistantDefaultSessionTitle(item.title)
            const title = defaultTitle
                ? translate('components.assistant.assistant.session.panel.defaultSessionTitle')
                : item.title
            return {
                value: item.sessionId,
                label:
                    defaultTitle && suffix
                        ? translate('components.assistant.assistant.session.panel.defaultSessionTitleWithTime', {
                              p0: suffix
                          })
                        : title
            }
        }),
        error: session.sessionPageError,
        hasMore: Boolean(session.nextSessionCursor),
        onLoadMore: () => {
            if (busy || session.loading || session.pendingCommand) return
            void session.store.loadMoreSessions()
        },
        loading: session.loading,
        disabled:
            busy ||
            session.loading ||
            !!session.pendingCommand ||
            (!!props.initialization && (!props.initialization.enabled || !session.capabilities || !session.writable)),
        onChange: (id) => {
            void switchSession(id)
        }
    }
    const changeExecutionPreference = async (preference: 'MANUAL' | 'AUTO') => {
        if (mutationBlocked || session.pendingCommand || preference === props.executionPreference) return
        setSending(true)
        setLocalError(null)
        try {
            if (run && !['COMPLETED', 'SUCCEEDED', 'FAILED', 'STOPPED', 'CANCELLED'].includes(run.status)) {
                let budget
                try {
                    budget = await session.store.api.budgetDetail(run.runId)
                } catch (cause) {
                    if (assistantErrorCode(cause) !== 'RUN_BUDGET_NOT_FOUND') throw cause
                }
                if (budget && budget.mode !== preference) {
                    if (budget.scopeState !== 'CURRENT' || !budget.availableRunBudgetScope)
                        throw new Error(translate('components.assistant.assistant.session.panel.efae0e97'))
                    const current = session.store.getSnapshot()
                    if (
                        current.snapshot?.sessionId !== snapshot?.sessionId ||
                        current.snapshot.activeRun?.runId !== run.runId ||
                        current.busy ||
                        current.pendingCommand
                    )
                        throw new Error(translate('components.assistant.assistant.session.panel.44410dee'))
                    const runBudget = assistantRunBudgetInput(
                        budget.availableRunBudgetScope,
                        {
                            ...budget,
                            mode: preference,
                            automaticConsent: preference === 'AUTO'
                        },
                        {policy: budget}
                    )
                    Object.assign(runBudget, {
                        allowedToolCodes: [...budget.allowedToolCodes],
                        allowedModelCodes: [...budget.allowedModelCodes],
                        allowedCapabilityCodes: [...budget.allowedCapabilityCodes],
                        allowedMediaTypes: [...budget.allowedMediaTypes],
                        targetRefs: structuredClone(budget.targetRefs),
                        automaticForbiddenOperationKinds: [...budget.automaticForbiddenOperationKinds]
                    })
                    if (
                        !(await session.store.execute('reviseBudget', {
                            runId: run.runId,
                            expectedRunRevision: budget.runRevision,
                            expectedPolicyRevision: budget.policyRevision,
                            expectedAuthorizationRevision: budget.authorizationRevision,
                            clientRequestId: assistantCommandId(),
                            runBudget
                        }))
                    )
                        return
                }
            }
            props.onExecutionPreferenceChange?.(preference)
        } catch (cause) {
            setLocalError(assistantErrorMessage(cause))
        } finally {
            setSending(false)
        }
    }
    const send = async (
        queuedContent?: string,
        queuedCommandId?: string,
        queuedRefs: AssistantContextRef[] = [],
        composerClaim?: AssistantComposerClaim,
        initialRequestId?: string
    ): Promise<boolean> => {
        const content = queuedContent ?? composerClaim?.content ?? text
        if (
            !snapshot ||
            !canSend ||
            !content.trim() ||
            content.length > 100000 ||
            sendFlight.current ||
            mutationBlocked ||
            props.messageDisabledReason ||
            session.pendingCommand ||
            (interjecting && queuedRefs.length)
        ) {
            if (composerClaim) releaseComposer(composerClaim)
            return false
        }
        const submittedSkillCode =
            props.scope.moduleCode === 'UNIVERSAL'
                ? skillLocked
                    ? run?.selectedSkillCode
                    : (props.captureSelectedSkillCode?.() ?? props.selectedSkillCode)
                : undefined
        const submittedModels =
            props.presentation === 'canvas' && props.scope.moduleCode === 'UNIVERSAL'
                ? assistantModelSelectionWire(
                      skillLocked ? run?.selectedModels || [] : props.captureSelectedModels?.() || []
                  )
                : []
        const submittedTextModel =
            props.scope.moduleCode === 'PREVIZ_3DBOX' && !interjecting
                ? props.captureSelectedTextModelCode?.()
                : undefined
        setSending(true)
        setLocalError(null)
        sendFlight.current = true
        const clientRequestId = queuedCommandId || initialRequestId || assistantCommandId()
        if (composerClaim) composerClaim.clientRequestId = clientRequestId
        let calledStore = false
        if (conversational) {
            setPendingMessage({
                sessionId: snapshot.sessionId,
                clientRequestId,
                content,
                afterSeq: snapshot.messages.at(-1)?.seq || 0,
                status: 'sending'
            })
            if (
                composerClaim &&
                composerRevision.current === composerClaim.revision &&
                session.store.getSnapshot().snapshot?.sessionId === composerClaim.sessionId
            )
                setText('')
        }
        const restoreUndispatchedDraft = () => {
            if (!conversational || !composerClaim) {
                if (composerClaim) releaseComposer(composerClaim)
                return
            }
            const consumed = consumedComposer.current
            const currentSession = session.store.getSnapshot().snapshot?.sessionId
            if (
                consumed?.sessionId !== composerClaim.sessionId ||
                consumed.revision !== composerClaim.revision ||
                composerRevision.current !== composerClaim.revision ||
                currentSession !== composerClaim.sessionId
            )
                return
            consumedComposer.current = null
            composerRevision.current += 1
            composerView.current.setText((current) => (current === '' ? composerClaim.content : current))
        }
        try {
            const refs =
                queuedContent !== undefined
                    ? queuedRefs
                    : interjecting
                      ? []
                      : [
                            ...((conversational || includeContext) && props.resolveContext
                                ? await props.resolveContext()
                                : []),
                            ...documentRefs
                        ]
            const preparedContent =
                !interjecting && queuedContent === undefined && props.prepareMessage
                    ? await props.prepareMessage(content)
                    : content
            if (preparedContent !== content)
                setPendingMessage((current) =>
                    current?.clientRequestId === clientRequestId
                        ? {
                              ...current,
                              content: preparedContent
                          }
                        : current
                )
            if (session.store.getSnapshot().snapshot?.sessionId !== snapshot.sessionId)
                throw new Error(translate('components.assistant.assistant.session.panel.8d752ae3'))
            if (refs.some((ref) => !session.capabilities?.contextKinds.includes(ref.kind)))
                throw new Error(translate('components.assistant.assistant.session.panel.20351f56'))
            const current = session.store.getSnapshot().snapshot,
                currentRun = current?.activeRun
            const currentlyInterjecting =
                !!currentRun &&
                !currentRun.stopRequested &&
                ['RUNNING', 'PAUSING', 'RECONCILING', 'PAUSED', 'WAITING_APPROVAL'].includes(currentRun.status)
            if (
                !current ||
                currentRun?.runId !== run?.runId ||
                currentlyInterjecting !== interjecting ||
                (!interjecting &&
                    currentRun &&
                    !['COMPLETED', 'SUCCEEDED', 'FAILED', 'STOPPED', 'CANCELLED'].includes(currentRun.status))
            )
                throw new Error(translate('components.assistant.assistant.session.panel.60f3ab27'))
            const body = {
                sessionId: snapshot.sessionId,
                clientRequestId,
                expectedSessionRevision: current.revision,
                ...(interjecting && currentRun ? {expectedRunRevision: currentRun.stateRevision} : {}),
                parts: [{type: 'TEXT', text: preparedContent}],
                contextRefs: refs.map(assistantContextWire),
                executionPreference: props.executionPreference || 'MANUAL',
                ...(!interjecting && props.canvasBudget ? {canvasBudget: props.canvasBudget} : {}),
                ...(submittedSkillCode ? {selectedSkillCode: submittedSkillCode} : {}),
                ...(submittedTextModel ? {selectedTextModelCode: submittedTextModel} : {}),
                ...(submittedModels.length ? {selectedModels: submittedModels} : {})
            }
            if (queuedCommandId) queue.attachBody(queuedCommandId, body)
            if (composerClaim)
                directComposer.current = {
                    claim: composerClaim,
                    command: {
                        sessionId: composerClaim.sessionId,
                        revision: composerClaim.revision,
                        content: composerClaim.content,
                        clientRequestId,
                        bodyDigest: assistantDigest(body),
                        everDispatched: false
                    },
                    documentRefs,
                    sentRefs: refs,
                    precleared: conversational,
                    consumeReferences: !interjecting
                }
            calledStore = true
            const dispatch = composerClaim ? await session.store.executeWithReceipt('send', body) : null
            const accepted = dispatch ? dispatch.accepted : await session.store.execute('send', body)
            if (dispatch) settleComposer(dispatch.receipt)
            if (composerClaim) return accepted
            if (accepted)
                setPendingMessage((current) =>
                    current?.clientRequestId === clientRequestId
                        ? {
                              ...current,
                              status: 'accepted'
                          }
                        : current
                )
            else
                setPendingMessage((current) =>
                    current?.clientRequestId === clientRequestId
                        ? {
                              ...current,
                              status: 'unknown'
                          }
                        : current
                )
            return accepted
        } catch (cause) {
            if (!calledStore) {
                if (directComposer.current?.claim === composerClaim) directComposer.current = null
                restoreUndispatchedDraft()
                setPendingMessage((current) => (current?.clientRequestId === clientRequestId ? null : current))
            } else settleComposer()
            if (calledStore || !props.isContextErrorHandled?.(cause)) setLocalError(assistantErrorMessage(cause))
            return false
        } finally {
            sendFlight.current = false
            setSending(false)
        }
    }
    const submitComposer = () => {
        if (exclusiveComposerActions && showComposerStop) return
        if (draft.transitioning || uploadingDocument) return
        if (composerPolicy.queueing || queueInterjection) {
            if (composerPolicy.editorDisabled) return
            const claim = claimComposer()
            if (!claim) return
            let refs: AssistantContextRef[]
            try {
                if ((conversational || includeContext) && props.resolveContext && !props.captureQueuedContext)
                    throw new Error(translate('components.assistant.assistant.session.panel.12140d7f'))
                refs = [
                    ...(conversational || includeContext ? props.captureQueuedContext?.() || [] : []),
                    ...documentRefs
                ]
                const queuedText =
                    claim.content.trim() && props.prepareQueuedMessage
                        ? props.prepareQueuedMessage(claim.content)
                        : claim.content
                queue.enqueue(queuedText, refs)
            } catch (cause) {
                releaseComposer(claim)
                setLocalError(assistantErrorMessage(cause))
                return
            }
            setDocumentRefs((current) =>
                current !== documentRefs
                    ? current
                    : current.filter(
                          (ref) =>
                              !refs.some(
                                  (saved) =>
                                      JSON.stringify(assistantContextIdentity(saved)) ===
                                      JSON.stringify(assistantContextIdentity(ref))
                              )
                      )
            )
            if (
                consumedComposer.current === claim &&
                composerRevision.current === claim.revision &&
                session.store.getSnapshot().snapshot?.sessionId === claim.sessionId
            )
                setText((current) => (current === claim.content ? '' : current))
            setLocalError(null)
            setLocalNotice(null)
            try {
                props.onReferencesConsumed?.(refs)
            } catch (cause) {
                setLocalError(
                    translate('components.assistant.assistant.session.panel.queuedReferenceSyncFailed', {
                        p0: assistantErrorMessage(cause)
                    })
                )
            }
        } else {
            if (composerPolicy.submitDisabled || sendFlight.current) return
            const claim = claimComposer()
            if (claim) {
                props.onMessageSubmit?.()
                void send(undefined, undefined, [], claim)
            }
        }
    }
    const initialSubmission = props.initialSubmission
    const initialSubmissionReady = Boolean(
        initialSubmission &&
        snapshot?.sessionId === initialSubmission.sessionId &&
        !snapshot?.messages.length &&
        !run &&
        text === initialSubmission.content &&
        !composerPolicy.submitDisabled &&
        !composerPolicy.queueing &&
        !uploadingDocument
    )
    const submitInitialDraft = useEffectEvent(() => {
        if (!initialSubmission || !initialSubmissionReady || sendFlight.current) return
        const claim = claimComposer()
        if (!claim) return
        try {
            if (!initialSubmission.claim()) {
                releaseComposer(claim)
                return
            }
        } catch (cause) {
            releaseComposer(claim)
            setLocalError(assistantErrorMessage(cause))
            return
        }
        void send(undefined, undefined, [], claim, initialSubmission.id).then((accepted) => {
            if (accepted) initialSubmission.onAccepted()
        })
    })
    useEffect(() => {
        if (initialSubmissionReady) submitInitialDraft()
    }, [initialSubmission?.id, initialSubmissionReady])
    const guideQueued = async (id: string) => {
        if (mutationBlocked || session.pendingCommand || props.messageDisabledReason || sendFlight.current) return
        const queuedItem = queued.items.find((item) => item.id === id)
        if (!queuedItem || (!queuedItem.body && (!canSend || (interjecting && !!queuedItem.contextRefs?.length))))
            return
        let commandId: string | undefined
        try {
            const item = queue.begin(id)
            commandId = item.commandId
            const accepted = item.body
                ? await session.store.execute('send', item.body)
                : await send(item.text, commandId, item.contextRefs || [])
            const latest = session.store.getSnapshot()
            if (accepted || latest.lastCommandResult?.body.clientRequestId === commandId) queue.accepted(commandId)
            else if (
                (latest.lastRejectedCommand?.action === 'send' &&
                    latest.lastRejectedCommand.clientRequestId === commandId &&
                    assistantQueuedRejectionIsFinal(latest.lastRejectedCommand.errorCode)) ||
                (!queue.getSnapshot().items.find((row) => row.commandId === commandId)?.body &&
                    latest.pendingCommand?.body.clientRequestId !== commandId)
            )
                queue.rejected(commandId)
        } catch (cause) {
            setLocalError(assistantErrorMessage(cause))
        }
    }
    const refreshContext = () => {
        if (
            !run ||
            !snapshot ||
            (!props.resolveContext && !props.prepareExistingContextRefresh && !documentRefs.length) ||
            mutationBlocked ||
            session.pendingCommand
        )
            return
        const sessionId = snapshot.sessionId,
            runId = run.runId
        if (contextRecovery === 'END_QUESTION') {
            Modal.confirm({
                rootClassName: props.modalRootClassName,
                title: translate('components.assistant.assistant.session.panel.2ad87221'),
                okText: translate('components.assistant.assistant.session.panel.b2c384b3'),
                cancelText: translate('components.assistant.assistant.session.panel.4663194b'),
                content: translate('components.assistant.assistant.session.panel.0543a0d2'),
                onOk: async () => {
                    setRefreshingContext(true)
                    setLocalError(null)
                    try {
                        if (!(await session.store.prepareContextReplacement()))
                            throw new Error(translate('components.assistant.assistant.session.panel.100215e9'))
                        const current = session.store.getSnapshot()
                        if (
                            current.snapshot?.sessionId !== sessionId ||
                            current.snapshot.activeRun?.runId !== runId ||
                            current.busy ||
                            current.pendingCommand ||
                            assistantContextRecoveryAction(current.snapshot) !== 'END_QUESTION'
                        )
                            throw new Error(translate('components.assistant.assistant.session.panel.5a06ab11'))
                        const refs =
                            snapshot.messages.find(
                                (item) => item.runId === runId && item.role === 'user' && item.references?.length
                            )?.references || []
                        if (await session.store.control('stop')) props.onRestoreReferences?.(refs, sessionId)
                    } catch (cause) {
                        setLocalError(assistantErrorMessage(cause))
                    } finally {
                        setRefreshingContext(false)
                    }
                }
            })
            return
        }
        if (contextRecovery !== 'REFRESH') {
            setLocalError(translate('components.assistant.assistant.session.panel.ee1f758f'))
            return
        }
        Modal.confirm({
            rootClassName: props.modalRootClassName,
            title: translate('components.assistant.assistant.session.panel.d4fafde6'),
            okText: translate('components.assistant.assistant.session.panel.fbee9262'),
            cancelText: translate('components.assistant.assistant.session.panel.90cd8594'),
            content: contextBlocked
                ? translate('components.assistant.assistant.session.panel.9291b93e')
                : conversational
                  ? translate('components.assistant.assistant.session.panel.25502740')
                  : translate('components.assistant.assistant.session.panel.de4744bf'),
            onOk: async () => {
                setRefreshingContext(true)
                setLocalError(null)
                try {
                    const before = session.store.getSnapshot()
                    if (
                        before.snapshot?.sessionId !== sessionId ||
                        before.snapshot.activeRun?.runId !== runId ||
                        before.busy ||
                        before.pendingCommand
                    )
                        throw new Error(translate('components.assistant.assistant.session.panel.e649c69d'))
                    if (!(await session.store.prepareContextReplacement()))
                        throw new Error(translate('components.assistant.assistant.session.panel.6d12efb7'))
                    const preserveExistingTargets =
                        !!props.prepareExistingContextRefresh &&
                        !documentRefs.length &&
                        (contextBlocked || (!conversational && !includeContext) || !props.resolveContext)
                    if (preserveExistingTargets) await props.prepareExistingContextRefresh!()
                    const refs = preserveExistingTargets
                        ? []
                        : [
                              ...((conversational || includeContext) && props.resolveContext
                                  ? await props.resolveContext()
                                  : []),
                              ...documentRefs
                          ]
                    if (!refs.length && !preserveExistingTargets)
                        throw new Error(translate('components.assistant.assistant.session.panel.44be32e4'))
                    if (refs.some((ref) => !session.capabilities?.contextKinds.includes(ref.kind)))
                        throw new Error(translate('components.assistant.assistant.session.panel.20351f56'))
                    const current = session.store.getSnapshot()
                    if (
                        current.snapshot?.sessionId !== sessionId ||
                        current.snapshot.activeRun?.runId !== runId ||
                        current.busy ||
                        current.pendingCommand
                    )
                        throw new Error(translate('components.assistant.assistant.session.panel.e649c69d'))
                    const accepted = await session.store.execute('refreshContext', {
                        runId,
                        expectedRunRevision: current.snapshot.activeRun.stateRevision,
                        clientRequestId: assistantCommandId(),
                        targetRefs: refs.map(assistantContextIdentity),
                        ...(preserveExistingTargets ? {preserveExistingTargets: true} : {})
                    })
                    if (accepted) {
                        setLocalError(null)
                        const result = session.store.getSnapshot().lastCommandResult?.result as
                            | {
                                  status?: string
                              }
                            | undefined
                        setLocalNotice(
                            result?.status === 'PAUSING'
                                ? translate('components.assistant.assistant.session.panel.9a849b74')
                                : result?.status === 'PAUSED'
                                  ? translate('components.assistant.assistant.session.panel.ab037d69')
                                  : translate('components.assistant.assistant.session.panel.ea7d8b14')
                        )
                    }
                } catch (cause) {
                    if (!props.isContextErrorHandled?.(cause)) setLocalError(assistantErrorMessage(cause))
                } finally {
                    setRefreshingContext(false)
                }
            }
        })
    }
    const resume = async () => {
        if (resumeFlight.current) return
        const latest = session.store.getSnapshot()
        const latestContextBlocked = Boolean(
            latest.snapshot &&
            (assistantConversationContextBlocked(latest.snapshot) ||
                (latest.contextConflict?.sessionId === latest.snapshot.sessionId &&
                    latest.contextConflict.runId === latest.snapshot.activeRun?.runId))
        )
        if (
            mutationBlocked ||
            !assistantCanResume(snapshot, contextBlocked) ||
            !assistantResumeStillCurrent(snapshot, latest, latestContextBlocked)
        ) {
            setLocalError(translate('components.assistant.assistant.session.panel.10c707d3'))
            return
        }
        resumeFlight.current = true
        setResuming(true)
        setLocalError(null)
        try {
            await session.store.control('resume')
        } catch (cause) {
            setLocalError(assistantErrorMessage(cause))
        } finally {
            resumeFlight.current = false
            setResuming(false)
        }
    }
    if (!props.actorId && !props.initialization)
        return (
            <p className="p-4 text-sm text-[var(--ant-color-text-secondary)]">
                {translate('components.assistant.assistant.session.panel.8ad411c4')}
            </p>
        )
    const toolbar = (
        <div className="assistant-toolbar flex flex-wrap gap-2 border-b border-[var(--ant-color-border-secondary)] p-3">
            {props.renderSessionPicker ? (
                props.renderSessionPicker(picker)
            ) : (
                <CanvasDropdownPopover
                    items={assistantHistoryItems(picker, <HistoryOutlined />)}
                    activeKey={picker.value}
                    ariaLabel={translate('components.assistant.assistant.session.panel.8ee4d050')}
                    placement="bottomLeft"
                    onSelect={(key) => {
                        if (key === ASSISTANT_HISTORY_MORE_KEY) picker.onLoadMore?.()
                        else picker.onChange(key)
                    }}
                    trigger={
                        <Button
                            aria-label={translate('components.assistant.assistant.session.panel.8ee4d050')}
                            icon={<HistoryOutlined />}
                            disabled={picker.disabled || (!picker.options.length && !picker.hasMore)}
                        >
                            {picker.options.find((item) => item.value === picker.value)?.label ||
                                translate('components.assistant.assistant.session.panel.a85df328')}
                        </Button>
                    }
                />
            )}
            {hint(
                <Tooltip title={translate('components.assistant.assistant.session.panel.15410133')}>
                    <Button
                        aria-label={translate('components.assistant.assistant.session.panel.15410133')}
                        icon={<PlusOutlined />}
                        disabled={
                            mutationBlocked ||
                            session.loading ||
                            !!session.pendingCommand ||
                            !session.capabilities?.modules.includes(props.scope.moduleCode)
                        }
                        onClick={() => void newSession()}
                    />
                </Tooltip>
            )}
            {picker.error ? (
                <span role="status">{translate('components.assistant.assistant.session.panel.f2e54574')}</span>
            ) : null}
            <Tooltip title={translate('components.assistant.assistant.session.panel.c491b5bb')}>
                <Button
                    aria-label={translate('components.assistant.assistant.session.panel.c491b5bb')}
                    icon={<ReloadOutlined />}
                    disabled={busy}
                    onClick={() => void session.store.retryRead()}
                />
            </Tooltip>
        </div>
    )
    const composerInput = canvasComposer ? canvasComposer.input : snapshot?.inputRequest
    const questionCard =
        !draft.transitioning &&
        composerInput &&
        (!conversational ||
            (!run?.stopRequested && ['OPEN', 'DRAFTING', 'SUSPENDED'].includes(composerInput.status))) ? (
            <AssistantQuestionDeck
                key={'questions:' + composerInput.requestId + ':' + composerInput.schemaDigest}
                input={composerInput}
                store={session.store}
                busy={mutationBlocked}
                conversational={conversational}
                presentation={props.presentation}
                waitForAutosaveOnSubmit={props.presentation === 'canvas'}
            />
        ) : null
    const answeringQuestion =
        conversational && Boolean(props.renderShell && questionCard) && snapshot?.inputRequest?.status !== 'SUSPENDED'
    const showApproval =
        props.scope.moduleCode !== 'SPATIAL_PREVIS' &&
        (!conversational ||
            (!!run && ['WAITING_APPROVAL', 'PAUSED'].includes(run.status) && run.stopRequested !== true))
    const approvalCard =
        !draft.transitioning && showApproval && snapshot && session.capabilities ? (
            <AssistantApprovalCard
                key={'approval:' + (run?.runId || 'none')}
                snapshot={snapshot}
                capabilities={session.capabilities}
                store={session.store}
                busy={mutationBlocked}
                executionPreference={props.executionPreference}
                onBudgetMode={props.onExecutionPreferenceChange}
                conversational={conversational}
                onLocateTarget={locator?.resolve}
                presentation={props.presentation}
            />
        ) : null
    const feedbackInThread = props.presentation === 'canvas' || props.composerFeedbackPlacement === 'thread'
    const composerFeedback = (
        <>
            {queued.error ? (
                <p role="alert" className="m-0 text-xs">
                    {queued.error}
                </p>
            ) : null}
            {props.messageDisabledReason ? (
                props.renderMessageDisabledReason ? (
                    props.renderMessageDisabledReason(props.messageDisabledReason)
                ) : (
                    <p role="status" className="m-0 text-xs">
                        {props.messageDisabledReason}
                    </p>
                )
            ) : null}
            {props.disabledReason ? (
                <p role="status" className="m-0 text-xs text-[var(--ant-color-error)]">
                    {props.disabledReason}
                </p>
            ) : null}
            {session.offline ? (
                <p role="status" className="m-0 text-xs text-[var(--ant-color-error)]">
                    {translate('components.assistant.assistant.session.panel.487d3142')}
                </p>
            ) : null}
            {session.writeNotice ? (
                <p role="status" className="m-0 text-xs leading-5">
                    {session.writeNotice}
                </p>
            ) : null}
            {!conversational && localNotice ? (
                <p role="status" className="m-0 text-xs leading-5">
                    {localNotice}
                </p>
            ) : null}
            {localError || (!props.initialization && session.error) ? (
                <p role="alert" className="m-0 text-xs leading-5 text-[var(--ant-color-error)]">
                    {localError || session.error}
                </p>
            ) : null}
            {!conversational && session.pendingCommand ? (
                <div className="text-xs leading-5">
                    <p className="m-0">{translate('components.assistant.assistant.session.panel.cbe4d6a1')}</p>
                    <Button size="small" disabled={mutationBlocked} onClick={() => void session.store.retryPending()}>
                        {translate('components.assistant.assistant.session.panel.27ba8abe')}
                    </Button>
                </div>
            ) : null}
            {!conversational && session.pendingCommand ? (
                <Button size="small" disabled={busy} onClick={() => void session.store.inspectPending()}>
                    {translate('components.assistant.assistant.session.panel.72a8f889')}
                </Button>
            ) : null}
            {!conversational && session.pendingCommand && session.commandRecovery ? (
                <p role="status" className="m-0 text-xs leading-5">
                    {session.commandRecovery.recoveryDirective === 'REFRESH_AUTHORITATIVE_STATE'
                        ? translate('components.assistant.assistant.session.panel.278e3f2f')
                        : session.commandRecovery.observation === 'NOT_OBSERVED'
                          ? translate('components.assistant.assistant.session.panel.8f9cc7c3')
                          : translate('components.assistant.assistant.session.panel.a2859dce')}
                </p>
            ) : null}
        </>
    )
    const composerReferenceHint = (
        <>
            {conversational && interjecting && (props.hasDraftReferences || documentRefs.length) ? (
                <p className="assistant-inline-loading" role="status">
                    {exclusiveComposerActions && showComposerStop
                        ? translate('components.assistant.assistant.session.panel.9576ed0e')
                        : translate('components.assistant.assistant.session.panel.cc060d67')}
                </p>
            ) : null}
        </>
    )
    const composerRunHint = (
        <>
            {!conversational && pausedInterjection ? (
                <p className="m-0 text-xs">
                    {translate('components.assistant.assistant.session.panel.53168bc2', {
                        p0:
                            (props.renderShell
                                ? translate('components.assistant.assistant.session.panel.86a40162')
                                : translate('components.assistant.assistant.session.panel.662211e6')) ?? ''
                    })}
                </p>
            ) : !conversational && interjecting ? (
                <p className="m-0 text-xs">
                    {translate('components.assistant.assistant.session.panel.91e255c0', {
                        p0:
                            (props.renderShell
                                ? translate('components.assistant.assistant.session.panel.035d3474')
                                : translate('components.assistant.assistant.session.panel.aa983236')) ?? ''
                    })}
                </p>
            ) : !conversational && run && !canSend ? (
                <p className="m-0 text-xs">{translate('components.assistant.assistant.session.panel.21c75296')}</p>
            ) : null}
        </>
    )
    const thread = (
        <div
            className={`assistant-thread flex min-h-0 flex-1 flex-col gap-3${props.canvasLayout || props.renderShell ? '' : ' overflow-y-auto overscroll-contain p-3'}`}
            aria-label={translate('components.assistant.assistant.session.panel.1d45d995')}
        >
            {!props.initialization && session.loading ? (
                <p role="status" className="text-sm text-[var(--ant-color-text-secondary)]">
                    {translate('components.assistant.assistant.session.panel.5744d03c')}
                </p>
            ) : null}
            {!props.initialization && !session.loading && !snapshot ? (
                <p className="text-sm leading-6 text-[var(--ant-color-text-secondary)]">
                    {translate('components.assistant.assistant.session.panel.891d765a')}
                </p>
            ) : null}
            {!conversational && snapshot?.nextMessageCursor ? (
                <Button disabled={busy} onClick={() => void session.store.loadOlder()}>
                    {translate('components.assistant.assistant.session.panel.3e5416ef')}
                </Button>
            ) : null}
            {conversational && displaySnapshot ? (
                <AssistantConversationTimeline
                    activeApprovalId={
                        showApproval && snapshot?.approval?.scopeKind === 'PLAN_EXECUTION'
                            ? snapshot.approval.approvalId
                            : undefined
                    }
                    renderArtifact={props.renderArtifact}
                    renderMessageActions={snapshot ? props.renderMessageActions : undefined}
                    presentation={props.segmentedTimeline ? 'segmented' : props.presentation}
                    snapshot={displaySnapshot}
                    store={session.store}
                    busy={mutationBlocked}
                    onLocateTarget={locator?.resolve}
                    inputHistory={displaySnapshot.inputHistory}
                    reasoning={session.reasoning || undefined}
                    publicSummaries={session.publicSummaries}
                    transientActivities={session.transientActivities}
                    liveReply={session.liveReply || undefined}
                    progress={session.progress || undefined}
                    pendingPrompt={pendingPrompt}
                    pendingState={pendingInSession?.status}
                />
            ) : null}
            {contextSync.error ? (
                <div className="assistant-inline-error" role="alert">
                    <span>{contextSync.error}</span>
                    <Button
                        size="small"
                        disabled={mutationBlocked || !!session.pendingCommand}
                        onClick={contextSync.retry}
                    >
                        {translate('components.assistant.assistant.session.panel.5894a012')}
                    </Button>
                </div>
            ) : null}
            {run?.automaticTextFailure ? (
                <p className="assistant-inline-error" role="alert">
                    {run.automaticTextFailure}
                </p>
            ) : null}
            {conversational &&
            !contextSync.automatic &&
            (contextBlocked || (snapshot?.inputRequest?.status === 'SUSPENDED' && props.hasDraftReferences)) &&
            (props.resolveContext || props.prepareExistingContextRefresh || documentRefs.length > 0) ? (
                <div className="assistant-context-recovery" role="status">
                    <p>
                        {contextRecovery === 'END_QUESTION'
                            ? translate('components.assistant.assistant.session.panel.c7a373a3')
                            : translate('components.assistant.assistant.session.panel.e45cd4cf')}
                    </p>
                    <Button
                        size="small"
                        disabled={contextRecovery === 'UNAVAILABLE' || mutationBlocked || !!session.pendingCommand}
                        loading={refreshingContext}
                        onClick={refreshContext}
                    >
                        {contextRecovery === 'END_QUESTION'
                            ? translate('components.assistant.assistant.session.panel.145a7146')
                            : translate('components.assistant.assistant.session.panel.bab09194')}
                    </Button>
                    {localError || (session.error && !assistantContextChangeText(session.error)) ? (
                        <p role="alert">{localError || session.error}</p>
                    ) : null}
                </div>
            ) : null}
            {conversational && assistantCanResume(snapshot, contextBlocked) ? (
                <div
                    className={`assistant-context-recovery${props.presentation === 'canvas' ? ' is-inline' : ''}`}
                    role="status"
                >
                    <p>
                        {assistantOperationFailedPause(snapshot)
                            ? translate('components.assistant.assistant.session.panel.927fdb40')
                            : assistantResumeCopy(run?.nextAction)}
                    </p>
                    {props.presentation === 'canvas' ? (
                        <Button
                            type="primary"
                            disabled={mutationBlocked || !!session.pendingCommand}
                            loading={resuming}
                            aria-busy={resuming}
                            onClick={() => void resume()}
                        >
                            {translate('components.assistant.assistant.session.panel.17b8773c')}
                        </Button>
                    ) : (
                        <Button
                            size="small"
                            disabled={mutationBlocked || !!session.pendingCommand}
                            loading={resuming}
                            aria-busy={resuming}
                            onClick={() => void resume()}
                        >
                            {translate('components.assistant.assistant.session.panel.17b8773c')}
                        </Button>
                    )}
                </div>
            ) : null}
            {session.queuedControl && !session.queuedControl.dispatched ? (
                <p className="m-0 text-xs leading-5" role="status">
                    {translate('components.assistant.assistant.session.panel.390ac7fa', {
                        p0:
                            (session.queuedControl.action === 'stop'
                                ? translate('components.assistant.assistant.session.panel.fff52cc3')
                                : translate('components.assistant.assistant.session.panel.706a8603')) ?? ''
                    })}
                </p>
            ) : null}
            {conversational && session.pendingCommand?.action === 'stop' && session.busy ? (
                <div className="assistant-inline-error" role="status">
                    <span className={props.presentation === 'canvas' ? 'canvas-assistant-status-shimmer' : undefined}>
                        {translate('components.assistant.assistant.session.panel.6255f33a')}
                    </span>
                </div>
            ) : null}
            {conversational && session.pendingCommand && !session.busy ? (
                <div className="assistant-inline-error" role="status">
                    <span className={props.presentation === 'canvas' ? 'canvas-assistant-status-shimmer' : undefined}>
                        {session.pendingCommand.action === 'stop'
                            ? translate('components.assistant.assistant.session.panel.a27b7453')
                            : translate('components.assistant.assistant.session.panel.5f01bd92')}
                    </span>
                    <Button
                        type="link"
                        size="small"
                        disabled={mutationBlocked}
                        onClick={() => void session.store.retryPending()}
                    >
                        {session.pendingCommand.action === 'stop'
                            ? translate('components.assistant.assistant.session.panel.427a7617')
                            : translate('components.assistant.assistant.session.panel.2853291e')}
                    </Button>
                </div>
            ) : null}
            {conversational &&
            session.lastRejectedCommand?.action === 'stop' &&
            session.lastRejectedCommand.sessionId === snapshot?.sessionId &&
            !session.pendingCommand ? (
                <p className="assistant-inline-error" role="status">
                    {translate('components.assistant.assistant.session.panel.220ae8d8')}
                </p>
            ) : null}
            {!conversational &&
                snapshot?.messages.map((item) => (
                    <article
                        key={item.id}
                        className={
                            props.canvasLayout
                                ? 'assistant-conversation-message is-' + item.role
                                : item.role === 'user'
                                  ? 'assistant-message assistant-message-user ml-6 rounded-xl bg-[var(--ant-color-fill-secondary)] p-3'
                                  : 'assistant-message assistant-message-other mr-3 rounded-xl border border-[var(--ant-color-border-secondary)] p-3'
                        }
                    >
                        <span className="assistant-message-role mb-1 block text-xs text-[var(--ant-color-text-secondary)]">
                            {item.role === 'user'
                                ? translate('components.assistant.assistant.session.panel.2c7336e6')
                                : item.role === 'assistant'
                                  ? translate('components.assistant.assistant.session.panel.f9726564')
                                  : translate('components.assistant.assistant.session.panel.d4f47a53')}
                        </span>
                        {item.messageKind === 'USER_INTERJECTION_PENDING' ? (
                            <span className="mb-1 block text-xs">
                                {translate('components.assistant.assistant.session.panel.d7a07c11')}
                            </span>
                        ) : item.messageKind === 'USER_INTERJECTION_CANCELLED' ? (
                            <span className="mb-1 block text-xs">
                                {translate('components.assistant.assistant.session.panel.cb493c8a')}
                            </span>
                        ) : null}
                        {item.messageKind === 'USER_INTERJECTION' ? (
                            <span className="mb-1 block text-xs">
                                {translate('components.assistant.assistant.session.panel.ad2145be')}
                            </span>
                        ) : null}
                        {props.canvasLayout && item.role === 'assistant' ? (
                            <AssistantConversationContent text={item.content} />
                        ) : (
                            <div className="whitespace-pre-wrap break-words text-sm leading-6">{item.content}</div>
                        )}
                    </article>
                ))}
            {run && !conversational ? (
                <section
                    className="flex flex-wrap items-center gap-2 text-xs"
                    aria-label={translate('components.assistant.assistant.session.panel.55366f94')}
                >
                    <span role="status">
                        {run.pauseReason
                            ? translate('components.assistant.assistant.session.panel.runStatusWithPause', {
                                  p0: runStatusText,
                                  p1: pauseLabel(run.pauseReason)
                              })
                            : runStatusText}
                    </span>
                    {run.allowedActions.includes('PAUSE') && !run.stopRequested ? (
                        <Button
                            size="small"
                            disabled={controlBlocked}
                            onClick={() => void session.store.control('pause')}
                        >
                            {translate('components.assistant.assistant.session.panel.6f3c308d')}
                        </Button>
                    ) : null}
                    {assistantCanResume(snapshot, contextBlocked) ? (
                        <Button
                            size="small"
                            disabled={mutationBlocked || !!session.pendingCommand}
                            loading={resuming}
                            aria-busy={resuming}
                            onClick={() => void resume()}
                        >
                            {translate('components.assistant.assistant.session.panel.372de698')}
                        </Button>
                    ) : null}
                    {!props.renderShell && run.allowedActions.includes('STOP') ? (
                        <Button
                            size="small"
                            disabled={controlBlocked || run.stopRequested === true}
                            onClick={() => {
                                if (!run.stopRequested) void session.store.control('stop')
                            }}
                        >
                            {run.stopRequested
                                ? translate('components.assistant.assistant.session.panel.4a0f720f')
                                : translate('components.assistant.assistant.session.panel.85e2e020')}
                        </Button>
                    ) : null}
                    {run.stopRequested &&
                    !['STOPPED', 'COMPLETED', 'SUCCEEDED', 'FAILED', 'CANCELLED'].includes(run.status) ? (
                        <p role="status" className="m-0 w-full leading-5">
                            {translate('components.assistant.assistant.session.panel.b6c4289b')}
                        </p>
                    ) : null}
                    {(props.resolveContext || props.prepareExistingContextRefresh || documentRefs.length > 0) &&
                    ['WAITING_APPROVAL', 'WAITING_INPUT', 'PAUSED'].includes(run.status) ? (
                        <Button
                            size="small"
                            disabled={mutationBlocked || !!session.pendingCommand}
                            loading={refreshingContext}
                            onClick={refreshContext}
                        >
                            {translate('components.assistant.assistant.session.panel.bab09194')}
                        </Button>
                    ) : null}
                    {!conversational && run.hasActiveTasks ? (
                        <p className="m-0 w-full leading-5 text-[var(--ant-color-text-secondary)]">
                            {translate('components.assistant.assistant.session.panel.fecd7ce4')}
                        </p>
                    ) : null}
                </section>
            ) : null}
            {!props.renderShell ? questionCard : null}
            {conversational ? (
                <div className="assistant-thread-approvals">{approvalCard}</div>
            ) : !props.renderShell ? (
                approvalCard
            ) : null}
            {!conversational &&
                snapshot?.tasks.map((task) => (
                    <AssistantTaskCard
                        key={'task:' + task.taskId}
                        task={task}
                        step={snapshot.steps.find(
                            (step) => step.stepId === task.stepId && step.mediaTaskId === task.taskId
                        )}
                        store={session.store}
                        busy={mutationBlocked}
                    />
                ))}
            {!conversational && props.renderShell && snapshot ? (
                <AssistantRunActivity snapshot={snapshot} onLocateTarget={locator?.resolve} />
            ) : null}
            {!conversational && snapshot ? (
                <AssistantStepHistory
                    key={'steps:' + snapshot.sessionId}
                    snapshot={snapshot}
                    store={session.store}
                    onLocateTarget={locator?.resolve}
                />
            ) : null}
            {!conversational && snapshot ? (
                <AssistantSourcesPanel
                    key={'sources:' + snapshot.sessionId}
                    store={session.store}
                    eventSeq={snapshot.lastEventSeq}
                    runIds={[
                        ...new Set(
                            [
                                snapshot.activeRun?.runId,
                                ...[...snapshot.messages].reverse().map((item) => item.runId)
                            ].filter((value): value is string => !!value)
                        )
                    ]}
                />
            ) : null}
            {!conversational && snapshot ? (
                <AssistantArtifactsPanel
                    key={'artifacts:' + snapshot.sessionId}
                    store={session.store}
                    runIds={[
                        ...new Set(
                            [
                                snapshot.activeRun?.runId,
                                ...[...snapshot.messages].reverse().map((item) => item.runId)
                            ].filter((value): value is string => !!value)
                        )
                    ]}
                    eventSeq={snapshot.lastEventSeq}
                    adoptionAdapter={props.adoptionAdapter}
                    seriesAdapter={props.seriesAdapter}
                    onLocateTarget={locator?.resolve}
                />
            ) : null}
            {props.threadFeedback || (feedbackInThread && !answeringQuestion) ? (
                <div className="assistant-thread-feedback">
                    {props.threadFeedback}
                    {feedbackInThread && !answeringQuestion ? (
                        <>
                            {composerFeedback}
                            {composerReferenceHint}
                            {composerRunHint}
                        </>
                    ) : null}
                </div>
            ) : null}
        </div>
    )
    const composer = (
        <div
            data-assistant-primary-action={exclusiveComposerActions ? (showComposerStop ? 'stop' : 'send') : undefined}
            data-assistant-composer-phase={canvasComposer?.phase}
            className={`assistant-composer${answeringQuestion ? ' assistant-composer--question' : ''} flex shrink-0 flex-col gap-2 border-t border-[var(--ant-color-border-secondary)] p-3`}
        >
            {answeringQuestion ? questionCard : null}
            {answeringQuestion && localError ? (
                <p role="alert" className="m-0 text-xs leading-5 text-[var(--ant-color-error)]">
                    {localError}
                </p>
            ) : null}
            {!answeringQuestion ? (
                <>
                    <div className="assistant-composer-content">
                        {props.renderShell && !answeringQuestion ? questionCard : null}
                        {props.renderShell && !conversational ? approvalCard : null}
                        {!directAttachments && sourceImport ? (
                            <Modal
                                title={translate('components.assistant.assistant.session.panel.beb5de95')}
                                open={referenceOpen}
                                onCancel={() => setReferenceOpen(false)}
                                footer={null}
                                destroyOnHidden={false}
                            >
                                <AssistantSourceImportPanel
                                    key={sourceImport.key}
                                    store={sourceImport.store}
                                    sessionId={sourceImport.sessionId}
                                    actorId={sourceImport.actorId}
                                    disabled={mutationBlocked}
                                    active={referenceOpen}
                                    selectionActivation={referenceSelectionActivation}
                                    onSelection={(refs) => {
                                        composerRevision.current += 1
                                        setDocumentRefs(refs)
                                    }}
                                />
                            </Modal>
                        ) : null}
                        {!draft.transitioning && queued.items.length ? (
                            <details className="assistant-message-queue" open>
                                <summary>
                                    {translate('components.assistant.assistant.session.panel.89c00bd5', {
                                        p0: queued.items.length ?? ''
                                    })}
                                </summary>
                                <ul>
                                    {queued.items.map((item) => (
                                        <li key={item.id}>
                                            <p>{item.text}</p>
                                            {item.contextRefs?.length ? (
                                                <ul
                                                    className="assistant-message-queue-references"
                                                    aria-label={translate(
                                                        'components.assistant.assistant.session.panel.44844b9e'
                                                    )}
                                                >
                                                    {item.contextRefs.map((ref, index) => (
                                                        <li key={index}>
                                                            {ref.label ||
                                                                translate(
                                                                    'components.assistant.assistant.session.panel.4442b9ca'
                                                                )}
                                                        </li>
                                                    ))}
                                                </ul>
                                            ) : null}
                                            <div>
                                                <span>
                                                    {item.commandId
                                                        ? translate(
                                                              'components.assistant.assistant.session.panel.7be3c7d2'
                                                          )
                                                        : item.contextRefs?.length
                                                          ? interjecting
                                                              ? translate(
                                                                    'components.assistant.assistant.session.panel.775fe8fd'
                                                                )
                                                              : translate(
                                                                    'components.assistant.assistant.session.panel.60415ba9'
                                                                )
                                                          : translate(
                                                                'components.assistant.assistant.session.panel.20bf09c2'
                                                            )}
                                                </span>
                                                {hint(
                                                    <Button
                                                        aria-label={
                                                            item.commandId
                                                                ? translate(
                                                                      'components.assistant.assistant.session.panel.ab9a6ff0'
                                                                  )
                                                                : item.contextRefs?.length
                                                                  ? translate(
                                                                        'components.assistant.assistant.session.panel.d9bf92a1'
                                                                    )
                                                                  : translate(
                                                                        'components.assistant.assistant.session.panel.f58df95f'
                                                                    )
                                                        }
                                                        icon={<ArrowUpOutlined />}
                                                        disabled={
                                                            mutationBlocked ||
                                                            !!session.pendingCommand ||
                                                            (!item.body &&
                                                                (!canSend ||
                                                                    (interjecting && !!item.contextRefs?.length))) ||
                                                            !!props.messageDisabledReason
                                                        }
                                                        onClick={() => void guideQueued(item.id)}
                                                    />,
                                                    item.commandId
                                                        ? translate(
                                                              'components.assistant.assistant.session.panel.e1ba057b'
                                                          )
                                                        : item.contextRefs?.length
                                                          ? translate(
                                                                'components.assistant.assistant.session.panel.da11ac91'
                                                            )
                                                          : translate(
                                                                'components.assistant.assistant.session.panel.c6780050'
                                                            )
                                                )}
                                                {hint(
                                                    <Button
                                                        aria-label={translate(
                                                            'components.assistant.assistant.session.panel.c3129cb0'
                                                        )}
                                                        icon={<DeleteOutlined />}
                                                        disabled={!!item.commandId || composerPolicy.editorDisabled}
                                                        onClick={() => {
                                                            try {
                                                                queue.remove(item.id)
                                                            } catch (cause) {
                                                                setLocalError(assistantErrorMessage(cause))
                                                            }
                                                        }}
                                                    />,
                                                    item.commandId
                                                        ? translate(
                                                              'components.assistant.assistant.session.panel.415d6049'
                                                          )
                                                        : translate(
                                                              'components.assistant.assistant.session.panel.a737fbc0'
                                                          )
                                                )}
                                            </div>
                                        </li>
                                    ))}
                                </ul>
                            </details>
                        ) : null}
                        {!feedbackInThread ? composerFeedback : null}
                        {!draft.transitioning
                            ? typeof props.contextSlot === 'function'
                                ? props.contextSlot({
                                      disabled: conversational
                                          ? composerPolicy.editorDisabled
                                          : mutationBlocked || !!session.pendingCommand,
                                      interjecting,
                                      documentRefs,
                                      removeDocument
                                  })
                                : props.contextSlot
                            : null}
                        {!feedbackInThread ? composerReferenceHint : null}
                        {!conversational && props.resolveContext ? (
                            <label className="flex min-h-9 items-center gap-2 text-xs">
                                <input
                                    type="checkbox"
                                    checked={includeContext && !interjecting}
                                    disabled={interjecting || mutationBlocked || props.requiredContext === true}
                                    onChange={(event) => setIncludeContext(event.target.checked)}
                                />
                                {props.contextLabel ||
                                    translate('components.assistant.assistant.session.panel.2724366f')}
                            </label>
                        ) : null}
                        {!feedbackInThread ? composerRunHint : null}
                        <label className="sr-only" htmlFor={composerId}>
                            {translate('components.assistant.assistant.session.panel.9c68a42a')}
                        </label>
                        {props.renderMessageEditor ? (
                            <AssistantMessageEditorSlot
                                render={props.renderMessageEditor}
                                view={{
                                    id: composerId,
                                    value: text,
                                    disabled: composerPolicy.editorDisabled,
                                    active: canvasComposer?.active ?? primaryIsStop,
                                    idle: canvasComposer
                                        ? canvasComposer.idle &&
                                          !hasComposerReferences &&
                                          !queued.items.length &&
                                          !referenceOpen
                                        : undefined,
                                    placeholder:
                                        exclusiveComposerActions && showComposerStop
                                            ? translate('components.assistant.assistant.session.panel.a68a889a')
                                            : composerPolicy.queueing || interjecting
                                              ? queueInterjection || composerPolicy.queueing
                                                  ? translate('components.assistant.assistant.session.panel.91e2d957')
                                                  : translate('components.assistant.assistant.session.panel.d87e9251')
                                              : (props.composerPlaceholder ??
                                                translate('components.assistant.assistant.session.panel.c8c064ee')),
                                    onChange: editComposer,
                                    onSubmit: submitComposer
                                }}
                            />
                        ) : (
                            <textarea
                                id={composerId}
                                maxLength={100000}
                                rows={conversational ? 2 : 3}
                                value={text}
                                disabled={composerPolicy.editorDisabled}
                                placeholder={
                                    exclusiveComposerActions && showComposerStop
                                        ? translate('components.assistant.assistant.session.panel.a68a889a')
                                        : composerPolicy.queueing || interjecting
                                          ? queueInterjection || composerPolicy.queueing
                                              ? translate('components.assistant.assistant.session.panel.91e2d957')
                                              : translate('components.assistant.assistant.session.panel.d87e9251')
                                          : (props.composerPlaceholder ??
                                            translate('components.assistant.assistant.session.panel.7aacb37e'))
                                }
                                onChange={(event) => editComposer(event.target.value)}
                                onKeyDown={(event) => {
                                    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
                                        event.preventDefault()
                                        submitComposer()
                                    }
                                }}
                                className="assistant-field w-full min-w-0 resize-y rounded-xl border border-[var(--ant-color-border-secondary)] bg-transparent px-3 py-2 text-sm leading-6"
                            />
                        )}
                    </div>
                    <div className="assistant-composer-tools">
                        {directAttachments ? (
                            sourceImport ? (
                                <AssistantSourceImportPanel
                                    key={sourceImport.key}
                                    store={sourceImport.store}
                                    sessionId={sourceImport.sessionId}
                                    actorId={sourceImport.actorId}
                                    disabled={mutationBlocked || !!session.pendingCommand || documentRefs.length >= 20}
                                    direct
                                    onAttach={addDocument}
                                    onBusyChange={setUploadingDocument}
                                />
                            ) : (
                                <button
                                    type="button"
                                    className="assistant-source-import-trigger"
                                    aria-label={translate('components.assistant.assistant.session.panel.9fe19171')}
                                    disabled
                                >
                                    <PaperClipOutlined aria-hidden />
                                </button>
                            )
                        ) : props.attachmentTools ? (
                            typeof props.attachmentTools === 'function' ? (
                                props.attachmentTools({
                                    disabled:
                                        mutationBlocked ||
                                        !!session.pendingCommand ||
                                        (!!props.initialization && !snapshot),
                                    openDocuments: openReferenceDocuments
                                })
                            ) : (
                                props.attachmentTools
                            )
                        ) : sourceImport ? (
                            hint(
                                <Button
                                    aria-label={translate('components.assistant.assistant.session.panel.09d41c77')}
                                    icon={<PlusOutlined />}
                                    disabled={mutationBlocked}
                                    onClick={openReferenceDocuments}
                                />
                            )
                        ) : null}
                        {typeof props.composerTools === 'function'
                            ? props.composerTools({
                                  disabled: mutationBlocked || !!session.pendingCommand,
                                  skillLocked,
                                  selectedSkillCode: skillLocked
                                      ? run?.selectedSkillCode || ''
                                      : props.selectedSkillCode || '',
                                  prepareSwitch: session.store.prepareContextRefresh,
                                  changeExecutionPreference
                              })
                            : props.composerTools}
                        <div className="assistant-composer-primary-actions">
                            {showComposerSend
                                ? hint(
                                      <Button
                                          aria-label={
                                              composerPolicy.queueing || queueInterjection
                                                  ? translate('components.assistant.assistant.session.panel.711069ea')
                                                  : interjecting
                                                    ? translate('components.assistant.assistant.session.panel.28ec9cd0')
                                                    : translate('components.assistant.assistant.session.panel.9c68a42a')
                                          }
                                          className={
                                              props.presentation === 'canvas'
                                                  ? 'assistant-composer-glyph-button'
                                                  : undefined
                                          }
                                          type="primary"
                                          loading={sending && !composerPolicy.queueing}
                                          disabled={
                                              composerPolicy.submitDisabled ||
                                              uploadingDocument ||
                                              !text.trim() ||
                                              text.length > 100000
                                          }
                                          onClick={submitComposer}
                                      >
                                          {props.composerSendIcon?.(Boolean(text.trim())) ??
                                              (props.presentation === 'canvas' ? (
                                                  <ComposerSendGlyph empty={!text.trim()} />
                                              ) : props.renderShell ? (
                                                  '↑'
                                              ) : interjecting ? (
                                                  translate('components.assistant.assistant.session.panel.28ec9cd0')
                                              ) : (
                                                  translate('components.assistant.assistant.session.panel.b5b2542d')
                                              ))}
                                      </Button>,
                                      awaitingMessageSync
                                          ? translate('components.assistant.assistant.session.panel.58cfac8f')
                                          : props.messageDisabledReason ||
                                                props.disabledReason ||
                                                (!text.trim()
                                                    ? translate('components.assistant.assistant.session.panel.1772821f')
                                                    : undefined)
                                  )
                                : null}
                            {showComposerStop
                                ? hint(
                                      <Button
                                          aria-label={
                                              run?.stopRequested
                                                  ? translate('components.assistant.assistant.session.panel.4a0f720f')
                                                  : translate('components.assistant.assistant.session.panel.85e2e020')
                                          }
                                          className={`assistant-composer-stop${props.presentation === 'canvas' ? ' assistant-composer-glyph-button' : ''}`}
                                          disabled={
                                              controlBlocked ||
                                              run?.stopRequested === true ||
                                              !run?.allowedActions.includes('STOP')
                                          }
                                          onClick={() => {
                                              if (run?.allowedActions.includes('STOP') && !run.stopRequested)
                                                  void session.store.control('stop')
                                          }}
                                      >
                                          {props.composerStopIcon ??
                                              (props.presentation === 'canvas' ? (
                                                  <ComposerSendGlyph stop />
                                              ) : (
                                                  <span className="assistant-stop-glyph" aria-hidden />
                                              ))}
                                      </Button>,
                                      session.queuedControl
                                          ? translate('components.assistant.assistant.session.panel.48a8affa')
                                          : run?.stopRequested
                                            ? translate('components.assistant.assistant.session.panel.4b230cf0')
                                            : !run?.allowedActions.includes('STOP')
                                              ? run
                                                  ? translate('components.assistant.assistant.session.panel.68a71a2d')
                                                  : translate('components.assistant.assistant.session.panel.f5a9e1af')
                                              : translate('components.assistant.assistant.session.panel.85e2e020')
                                  )
                                : null}
                        </div>
                    </div>
                </>
            ) : null}
        </div>
    )
    const insertComposerPrompt = (prompt: string) => {
        if (composerPolicy.editorDisabled || answeringQuestion) return
        const next = text.trimEnd().endsWith(prompt) ? text : text.trim() ? `${text}\n\n${prompt}` : prompt
        if (next.length > 100000) {
            setLocalError(translate('components.assistant.assistant.session.panel.6def995a'))
            return
        }
        editComposer(next)
        requestAnimationFrame(() => {
            const editor = document.getElementById(composerId)
            if (editor instanceof HTMLTextAreaElement && !editor.disabled) {
                editor.focus({preventScroll: true})
                editor.setSelectionRange(next.length, next.length)
            }
        })
    }
    const scopeKey = displaySnapshot?.sessionId || snapshot?.sessionId || 'new'
    const updateToken = [
        scopeKey,
        displaySnapshot?.lastEventSeq,
        displaySnapshot?.messages.length,
        session.reasoning?.startedAt,
        session.reasoning?.text.length,
        session.liveReply?.startedAt,
        session.liveReply?.text.length,
        pendingInSession?.clientRequestId,
        pendingInSession?.status
    ].join(':')
    const content = props.renderShell ? (
        props.renderShell({
            store: session.store,
            mutationBlocked,
            snapshot,
            displaySnapshot,
            errorPresentation: session.errorPresentation,
            loading:
                draft.transitioning ||
                session.loading ||
                Boolean(props.initialization?.enabled && !session.capabilities && !session.error),
            error: session.error,
            retry: () => {
                if (props.initialization && !snapshot) openedToken.current = null
                void session.store.retryRead()
            },
            hasConversation: Boolean(displaySnapshot?.messages.length || run || pendingPrompt),
            updateToken,
            picker,
            newSession: () => {
                void newSession()
            },
            prepareSwitch: session.store.prepareContextRefresh,
            thread,
            composer,
            composerDisabled: draft.transitioning || composerPolicy.editorDisabled || answeringQuestion,
            insertComposerPrompt
        })
    ) : props.canvasLayout ? (
        <>
            {toolbar}
            <AgentConversationViewport
                className="agent-conversation-panel__messages"
                scopeKey={scopeKey}
                updateToken={updateToken}
                initialLoading={session.loading && !displaySnapshot}
                followContentResize
                revealHistory={false}
            >
                {thread}
            </AgentConversationViewport>
            <StudioCanvasAssistantLatest sessionId={scopeKey} />
            {composer}
        </>
    ) : (
        <>
            {toolbar}
            {thread}
            {composer}
        </>
    )
    return (
        <div
            data-assistant-session-id={snapshot?.sessionId}
            data-assistant-run-id={run?.runId}
            className={`assistant-panel${conversational ? ' assistant-panel--conversational' : ''}${props.canvasLayout ? ' assistant-panel--canvas-layout' : ''} flex h-full min-h-0 min-w-0 flex-col text-[var(--ant-color-text)]`}
        >
            {content}
        </div>
    )
}
