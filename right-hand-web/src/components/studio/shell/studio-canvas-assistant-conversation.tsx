'use client'

import {useTranslation} from '@/locales'
import type {AssistantConversationView} from '@/components/assistant/assistant-session-panel'
import {StudioCanvasAssistantMessages} from './studio-canvas-assistant-messages'
import {StudioCanvasAssistantQuestion} from './studio-canvas-assistant-question'
import {StudioCanvasAssistantDecision} from './studio-canvas-assistant-decision'
import {StudioCanvasAssistantAction} from './studio-canvas-assistant-turn'

export function StudioCanvasAssistantConversation(view: AssistantConversationView) {
    const translate = useTranslation()
    const {snapshot, store, busy} = view
    const run = snapshot.activeRun
    const input = snapshot.inputRequest
    const showQuestion = input && ['OPEN', 'DRAFTING', 'SUSPENDED'].includes(input.status) && !run?.stopRequested
    return (
        <>
            <StudioCanvasAssistantMessages
                snapshot={snapshot}
                pendingPrompt={view.pendingPrompt}
                pendingState={view.pendingState}
            />
            {showQuestion ? (
                <StudioCanvasAssistantQuestion
                    key={input.requestId + ':' + input.schemaDigest}
                    input={input}
                    store={store}
                    busy={busy}
                />
            ) : null}
            {run?.allowedActions.includes('RESUME') && !run.stopRequested && !showQuestion ? (
                <div className="canvas-assistant-actions">
                    <StudioCanvasAssistantAction
                        primary
                        disabled={busy}
                        reason={
                            busy
                                ? translate('components.studio.shell.studio.canvas.assistant.conversation.0e32be4a')
                                : undefined
                        }
                        onClick={() => void store.control('resume')}
                    >
                        {translate('components.studio.shell.studio.canvas.assistant.conversation.4dbb61af')}
                    </StudioCanvasAssistantAction>
                </div>
            ) : null}
            <StudioCanvasAssistantDecision
                snapshot={snapshot}
                capabilities={view.capabilities}
                store={store}
                busy={busy}
                executionPreference={view.executionPreference}
                onBudgetMode={view.onBudgetMode}
                records={
                    <>
                        <div className="canvas-assistant-actions">
                            {run?.allowedActions.includes('PAUSE') && !run.stopRequested ? (
                                <StudioCanvasAssistantAction
                                    disabled={busy}
                                    reason={
                                        busy
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.conversation.9a26614e'
                                              )
                                            : undefined
                                    }
                                    onClick={() => void store.control('pause')}
                                >
                                    {translate('components.studio.shell.studio.canvas.assistant.conversation.ee774c4d')}
                                </StudioCanvasAssistantAction>
                            ) : null}
                            {view.canRefreshContext ? (
                                <StudioCanvasAssistantAction
                                    disabled={busy || view.refreshingContext}
                                    reason={
                                        busy || view.refreshingContext
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.assistant.conversation.ab6e1e0a'
                                              )
                                            : undefined
                                    }
                                    onClick={view.refreshContext}
                                >
                                    {translate('components.studio.shell.studio.canvas.assistant.conversation.bab09194')}
                                </StudioCanvasAssistantAction>
                            ) : null}
                        </div>
                        {view.records}
                    </>
                }
            />
        </>
    )
}
