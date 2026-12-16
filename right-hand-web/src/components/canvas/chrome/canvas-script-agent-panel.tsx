'use client'

import {useTranslation} from '@/locales'
import {ASSISTANT_HISTORY_MORE_KEY, assistantHistoryItems} from './assistant-history-menu'

import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'

import {useCallback, useEffect, useRef, useState} from 'react'
import {FileTextOutlined} from '@ant-design/icons'
import {Button} from 'antd'
import AgentConversationPanel from '@/components/share/agent-conversation/agent-conversation-panel'
import {AssistantSessionPanel} from '@/components/assistant/assistant-session-panel'
import {AssistantConfirmationSection} from '@/components/assistant/assistant-confirmation-section'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useCanvasAssistantIdentity} from '@/hooks/studio/use-canvas-assistant-identity'
import {useUiStore} from '@/stores/canvas/ui'
import {canvasAssistantTransport} from '@/utils/canvas/canvas-assistant-transport'
import {
    canvasAssistantSnapshotSignature,
    captureCanvasAssistantContext,
    prepareCanvasAssistantContextRefresh,
    resolveCanvasAssistantContext
} from '@/utils/studio/canvas-assistant-context'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import type {AssistantTargetRef} from '@/types/assistant-effects'
import {createCanvasAssistantEffectLocator} from '@/utils/studio/canvas-assistant-effects'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {getComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import '@/components/studio/composer/studio-composer-styles'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'
import type {EditorTextSelection} from '@/utils/quill/editor-text-selection'
import {CanvasDropdownPopover} from './canvas-dropdown-menu'
import {CanvasTooltip} from './canvas-tooltip'
import {
    canvasAssistantConnectionReason,
    StudioCanvasAssistantConnectionStatus
} from '@/components/studio/shell/studio-canvas-assistant-connection-status'
import {useCanvasAgentCollaborationDemand} from '@/hooks/studio/use-canvas-agent-collaboration-demand'
import {resolveScriptNodeText} from '@/utils/studio/script-node'
import '@/components/studio/shell/studio-canvas-conversation-styles'
import '@/components/studio/shell/studio-canvas-assistant-styles'
import '@/components/studio/shell/studio-canvas-assistant-interaction-styles'
import '@/components/studio/shell/studio-canvas-assistant-controls-styles'

export function CanvasScriptAgentPanel({
    nodeId,
    title,
    draft,
    baseline,
    references,
    draftBlocked,
    onTargetLocated
}: {
    nodeId: string
    title: string
    draft: string
    baseline: string
    references: EditorTextSelection[]
    draftBlocked: boolean
    onTargetLocated?: () => void
}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    useCanvasAgentCollaborationDemand()
    const identity = useCanvasAssistantIdentity()
    const runtimeRef = useRef(runtime)
    runtimeRef.current = runtime
    const scopeKey = useUiStore((state) => state.scopeKey)
    const [preference, setPreference] = useState<'MANUAL' | 'AUTO'>('MANUAL')
    const [historyOpen, setHistoryOpen] = useState(false)
    const [modeOpen, setModeOpen] = useState(false)
    const [refreshError, setRefreshError] = useState<string | null>(null)
    const dirtyRevision = useUiStore((state) => state.dirtyRevision)
    const [projectionSignature, setProjectionSignature] = useState('')
    const [refreshTick, setRefreshTick] = useState(0)
    const signature = useRef('')
    const alive = useRef(true)
    const targetLocatedRef = useRef(onTargetLocated)
    targetLocatedRef.current = onTargetLocated
    const refreshing = useRef(false)
    useEffect(() => {
        alive.current = true
        return () => {
            alive.current = false
        }
    }, [])
    const effectLocator = useRef<ReturnType<typeof createCanvasAssistantEffectLocator> | null>(null)
    useEffect(() => {
        const authIdentity = canvasAssistantTransport.identityKey()
        effectLocator.current = createCanvasAssistantEffectLocator(
            () => runtimeRef.current,
            scopeKey,
            () => alive.current && canvasAssistantTransport.identityKey() === authIdentity
        )
        return () => {
            effectLocator.current = null
        }
    }, [scopeKey, identity.identity])
    const locateTarget = useCallback(
        async (target: AssistantTargetRef, isCurrent: () => boolean) => {
            const locator = effectLocator.current
            if (!locator) throw new Error(translate('components.canvas.chrome.canvas.script.agent.panel.1e22f883'))
            await locator(target, isCurrent)
            if (alive.current && isCurrent() && effectLocator.current === locator) targetLocatedRef.current?.()
        },
        [translate]
    )
    const onSnapshot = useCallback(
        (snapshot: AssistantSessionSnapshot) => {
            if (!runtime || snapshot.nodeObjectId !== nodeId || useUiStore.getState().scopeKey !== scopeKey) return
            const changed = canvasAssistantSnapshotSignature(snapshot, String(runtime.project?.workspace.workspaceId))
            if (changed) setProjectionSignature(scopeKey + ':' + changed)
        },
        [runtime, nodeId, scopeKey]
    )
    useEffect(() => {
        if (
            !runtime ||
            !projectionSignature ||
            !projectionSignature.startsWith(scopeKey + ':') ||
            projectionSignature === signature.current ||
            refreshing.current ||
            dirtyRevision > 0
        )
            return
        signature.current = projectionSignature
        refreshing.current = true
        void runtime
            .refreshWorkspace()
            .catch((cause) => {
                if (alive.current && useUiStore.getState().scopeKey === scopeKey)
                    setRefreshError(assistantErrorMessage(cause))
            })
            .finally(() => {
                refreshing.current = false
                if (alive.current) setRefreshTick((value) => value + 1)
            })
    }, [runtime, projectionSignature, scopeKey, dirtyRevision, refreshTick])
    const prepareMessage = (text: string) => {
        const state = useUiStore.getState()
        const node = state.nodes.find((item) => item.id === nodeId)
        if (
            state.scopeKey !== scopeKey ||
            !node ||
            draftBlocked ||
            draft !== baseline ||
            resolveScriptNodeText(node.data) !== baseline
        )
            throw new Error(translate('components.canvas.chrome.canvas.script.agent.panel.f89472cf'))
        for (const selection of references) {
            if (
                selection.index < 0 ||
                selection.length < 1 ||
                draft.slice(selection.index, selection.index + selection.length) !== selection.text
            )
                throw new Error(translate('components.canvas.chrome.canvas.script.agent.panel.a8cc9e48'))
        }
        if (!references.length) return text
        return translate('components.canvas.chrome.canvas.script.agent.panel.149e5bd4', {
            p0: text,
            p1: title,
            p2: references
                .map((item, index) =>
                    translate('components.canvas.chrome.canvas.script.agent.panel.6647e273', {
                        p0: index + 1,
                        p1: item.index,
                        p2: item.index + item.length,
                        p3: item.text
                    })
                )
                .join('\n\n')
        })
    }
    if (!runtime?.project || !identity.actorId)
        return (
            <p role="status" className="p-4 text-sm">
                {identity.error || translate('components.canvas.chrome.canvas.script.agent.panel.51efff35')}
            </p>
        )
    const reason = !runtime.canEdit
        ? translate('components.canvas.chrome.canvas.script.agent.panel.05ac7534')
        : undefined
    const messageReason = draftBlocked
        ? translate('components.canvas.chrome.canvas.script.agent.panel.c794be69')
        : runtime.canEdit && !runtime.canMutate
          ? canvasAssistantConnectionReason(runtime.collaborationStatus, runtime.collaborationError)
          : undefined
    return (
        <AssistantSessionPanel
            presentation="canvas"
            scope={{
                moduleCode: 'SCREENWRITER',
                mode: 'ADAPT',
                workspaceId: String(runtime.project.workspace.workspaceId),
                nodeObjectId: nodeId
            }}
            conversational
            onLocateTarget={locateTarget}
            actorId={identity.actorId}
            transport={canvasAssistantTransport}
            disabledReason={reason}
            messageDisabledReason={messageReason}
            requiredContext
            renderMessageDisabledReason={(message) =>
                draftBlocked ? (
                    <p role="status" className="m-0 text-xs">
                        {message}
                    </p>
                ) : (
                    <StudioCanvasAssistantConnectionStatus
                        status={runtime.collaborationStatus}
                        error={runtime.collaborationError}
                        recovering={runtime.collaborationRecoverable}
                    />
                )
            }
            resolveContext={() => resolveCanvasAssistantContext(runtime, scopeKey, [nodeId], 'FIXED')}
            captureQueuedContext={() => captureCanvasAssistantContext(runtime, scopeKey, [nodeId])}
            prepareExistingContextRefresh={() => {
                if (draftBlocked)
                    return Promise.reject(
                        new Error(translate('components.canvas.chrome.canvas.script.agent.panel.e2eeece2'))
                    )
                return prepareCanvasAssistantContextRefresh(runtime, scopeKey)
            }}
            prepareMessage={async (text) => prepareMessage(text)}
            prepareQueuedMessage={prepareMessage}
            contextLabel={translate('components.canvas.chrome.canvas.script.agent.panel.0e509c17', {p0: title ?? ''})}
            onSnapshot={onSnapshot}
            executionPreference={preference}
            onExecutionPreferenceChange={setPreference}
            threadFeedback={
                refreshError ? (
                    <AssistantConfirmationSection
                        presentation="canvas"
                        label={translate('components.canvas.chrome.canvas.script.agent.panel.2df2263f')}
                        role="alert"
                        actions={
                            <Button
                                type="primary"
                                onClick={() => {
                                    void runtime
                                        .refreshWorkspace()
                                        .then(() => setRefreshError(null))
                                        .catch((cause) => setRefreshError(assistantErrorMessage(cause)))
                                }}
                            >
                                {translate('components.canvas.chrome.canvas.script.agent.panel.fe4a1cc0')}
                            </Button>
                        }
                    >
                        <p>{refreshError}</p>
                    </AssistantConfirmationSection>
                ) : null
            }
            contextSlot={
                <ul
                    className="canvas-assistant-references"
                    aria-label={translate('components.canvas.chrome.canvas.script.agent.panel.21de7315')}
                >
                    <li className="canvas-assistant-reference">
                        <CanvasTooltip
                            title={translate('components.canvas.chrome.canvas.script.agent.panel.911ca5a2', {
                                p0: title ?? ''
                            })}
                        >
                            <span className="canvas-assistant-reference__body">
                                <FileTextOutlined aria-hidden />
                                <span>{title}</span>
                            </span>
                        </CanvasTooltip>
                    </li>
                </ul>
            }
            renderDisabledHint={(control, disabledReason) =>
                disabledReason ? <CanvasTooltip title={disabledReason}>{control}</CanvasTooltip> : control
            }
            composerTools={({disabled, changeExecutionPreference}) => (
                <div className="canvas-agent-composer__tools">
                    <StudioComposerChip
                        label={translate('components.canvas.chrome.canvas.script.agent.panel.fc245c02')}
                        icon={<StudioIconGlyph name="assistantCraft" />}
                        arrow={false}
                        disabled
                    />
                    <CanvasDropdownPopover
                        items={[
                            {
                                key: 'MANUAL',
                                label: translate('components.canvas.chrome.canvas.script.agent.panel.a0dcd474'),
                                icon: <StudioIconGlyph name="manual" />
                            },
                            {
                                key: 'AUTO',
                                label: translate('components.canvas.chrome.canvas.script.agent.panel.1a663c93'),
                                icon: <StudioIconGlyph name="auto" />
                            }
                        ]}
                        activeKey={preference}
                        open={modeOpen}
                        onOpenChange={setModeOpen}
                        placement="topLeft"
                        getPopupContainer={getComposerPopupContainer}
                        ariaLabel={translate('components.canvas.chrome.canvas.script.agent.panel.579fb8d8')}
                        onSelect={(key) => {
                            if (key === 'AUTO' || key === 'MANUAL') void changeExecutionPreference(key)
                        }}
                        trigger={
                            <CanvasTooltip
                                title={
                                    preference === 'AUTO'
                                        ? translate('components.canvas.chrome.canvas.script.agent.panel.2e5bbca1')
                                        : translate('components.canvas.chrome.canvas.script.agent.panel.5feb4028')
                                }
                            >
                                <StudioComposerChip
                                    disabled={disabled}
                                    label={
                                        preference === 'AUTO'
                                            ? translate('components.canvas.chrome.canvas.script.agent.panel.2e5bbca1')
                                            : translate('components.canvas.chrome.canvas.script.agent.panel.5feb4028')
                                    }
                                    icon={<StudioIconGlyph name={preference === 'AUTO' ? 'auto' : 'manual'} />}
                                    arrow={false}
                                    className="canvas-agent-tool-select"
                                    active={modeOpen}
                                    aria-label={translate(
                                        'components.canvas.chrome.canvas.script.agent.panel.579fb8d8'
                                    )}
                                    aria-haspopup="menu"
                                    aria-expanded={modeOpen}
                                />
                            </CanvasTooltip>
                        }
                    />
                </div>
            )}
            renderShell={(view) => (
                <AgentConversationPanel
                    className="canvas-agent-panel canvas-assistant-panel"
                    title={
                        view.displaySnapshot?.title ||
                        view.snapshot?.title ||
                        translate('components.canvas.chrome.canvas.script.agent.panel.fc245c02')
                    }
                    showBrandOrb={false}
                    followContentResize
                    scopeKey={view.displaySnapshot?.sessionId || view.snapshot?.sessionId || nodeId}
                    updateToken={
                        (view.displaySnapshot?.sessionId || view.snapshot?.sessionId || 'new') + ':' + view.updateToken
                    }
                    initialLoading={view.loading && !view.hasConversation}
                    headerActions={
                        <div className="canvas-agent-header">
                            <CanvasTooltip
                                title={translate('components.canvas.chrome.canvas.script.agent.panel.15410133')}
                            >
                                <button
                                    type="button"
                                    aria-label={translate(
                                        'components.canvas.chrome.canvas.script.agent.panel.15410133'
                                    )}
                                    disabled={view.picker.disabled}
                                    onClick={view.newSession}
                                >
                                    <StudioIconGlyph name="newChat" />
                                </button>
                            </CanvasTooltip>
                            <CanvasDropdownPopover
                                items={assistantHistoryItems(view.picker, <StudioIconGlyph name="history" />)}
                                activeKey={view.picker.value}
                                open={historyOpen}
                                onOpenChange={setHistoryOpen}
                                onSelect={(key) => {
                                    if (key === ASSISTANT_HISTORY_MORE_KEY) view.picker.onLoadMore?.()
                                    else view.picker.onChange(key)
                                }}
                                ariaLabel={translate('components.canvas.chrome.canvas.script.agent.panel.ed1fa1c9')}
                                trigger={
                                    <CanvasTooltip
                                        title={translate('components.canvas.chrome.canvas.script.agent.panel.a85df328')}
                                    >
                                        <button
                                            type="button"
                                            aria-label={translate(
                                                'components.canvas.chrome.canvas.script.agent.panel.ed1fa1c9'
                                            )}
                                            disabled={
                                                view.picker.disabled ||
                                                (!view.picker.options.length && !view.picker.hasMore)
                                            }
                                        >
                                            <StudioIconGlyph name="history" />
                                        </button>
                                    </CanvasTooltip>
                                }
                            />
                        </div>
                    }
                    composer={view.composer}
                >
                    {view.thread}
                </AgentConversationPanel>
            )}
        />
    )
}
