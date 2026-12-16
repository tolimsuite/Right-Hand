'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useState, useSyncExternalStore} from 'react'
import {Button} from 'antd'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {AssistantStepHistoryStore} from '@/utils/assistant/assistant-step-history'
import {
    assistantExecutionStatus,
    assistantOperationTitle,
    assistantSavedArtifactCount
} from '@/utils/assistant/assistant-execution'
import type {AssistantEffectHandler} from '@/types/assistant-effects'
import {AssistantEffectAction} from './assistant-effect-action'

export function AssistantStepHistory({
    snapshot,
    store,
    onLocateTarget
}: {
    snapshot: AssistantSessionSnapshot
    store: AssistantSessionStore
    onLocateTarget?: AssistantEffectHandler
}) {
    const translate = useTranslation()
    const runIds = [
        ...new Set(
            [snapshot.activeRun?.runId, ...[...snapshot.messages].reverse().map((item) => item.runId)].filter(
                (id): id is string => !!id
            )
        )
    ]
    const [selected, setSelected] = useState('')
    const runId = runIds.includes(selected) ? selected : runIds[0]
    if (!runId) return null
    return (
        <section
            aria-label={translate('components.assistant.assistant.step.history.8522d18b')}
            className="flex flex-col gap-2"
        >
            {runIds.length > 1 ? (
                <details>
                    <summary className="cursor-pointer text-xs">
                        {translate('components.assistant.assistant.step.history.4224c232')}
                    </summary>
                    <div className="flex flex-wrap gap-2">
                        {runIds.map((id, index) => (
                            <Button
                                key={id}
                                size="small"
                                type={id === runId ? 'primary' : 'default'}
                                onClick={() => setSelected(id)}
                            >
                                {index === 0
                                    ? translate('components.assistant.assistant.step.history.677b9201')
                                    : translate('components.assistant.assistant.step.history.historyRound', {
                                          p0: index
                                      })}
                            </Button>
                        ))}
                    </div>
                </details>
            ) : null}
            <StepList
                key={snapshot.sessionId + ':' + runId}
                snapshot={snapshot}
                store={store}
                runId={runId}
                onLocateTarget={onLocateTarget}
            />
        </section>
    )
}

function StepList({
    snapshot,
    store,
    runId,
    onLocateTarget
}: {
    snapshot: AssistantSessionSnapshot
    store: AssistantSessionStore
    runId: string
    onLocateTarget?: AssistantEffectHandler
}) {
    const translate = useTranslation()
    const history = useMemo(
        () => new AssistantStepHistoryStore(store.api, snapshot.sessionId, runId),
        [store, snapshot.sessionId, runId]
    )
    const state = useSyncExternalStore(history.subscribe, history.getSnapshot, history.getSnapshot)
    useEffect(() => {
        history.activate()
        return history.dispose
    }, [history])
    useEffect(() => {
        history.observe(snapshot)
    }, [history, snapshot])
    return (
        <details
            onToggle={(event) => {
                if (event.currentTarget.open && !history.getSnapshot().loaded) void history.refresh()
            }}
        >
            <summary className="cursor-pointer text-xs">
                {state.items.length
                    ? translate('components.assistant.assistant.step.history.summaryWithCount', {
                          p0: state.items.length
                      })
                    : translate('components.assistant.assistant.step.history.summary')}
            </summary>
            <div className="mt-2 flex flex-col gap-2">
                <p className="text-xs">{translate('components.assistant.assistant.step.history.17c94a24')}</p>
                {state.runStatus ? (
                    <p role="status" className="text-xs">
                        {translate('components.assistant.assistant.step.history.67598fe9', {
                            p0: assistantExecutionStatus(state.runStatus) ?? ''
                        })}
                    </p>
                ) : null}
                <p className="text-xs">{translate('components.assistant.assistant.step.history.9a1aba40')}</p>
                <Button size="small" loading={state.loading} onClick={() => void history.refresh()}>
                    {translate('components.assistant.assistant.step.history.e571671d')}
                </Button>
                {state.error ? (
                    <p role="alert" className="text-xs">
                        {state.error}
                    </p>
                ) : null}
                <ol className="list-inside list-decimal space-y-3 text-xs leading-6">
                    {state.items.map((step) => {
                        const savedArtifactCount = assistantSavedArtifactCount(step.outputArtifactRefs)
                        return (
                            <li key={step.stepId}>
                                {translate('components.assistant.assistant.step.history.1ad14661', {
                                    p0: assistantOperationTitle(step.operationKind || step.stepKind) ?? '',
                                    p1: assistantExecutionStatus(step.status) ?? '',
                                    p2: step.attemptNo ?? ''
                                })}
                                {step.toolCode ? (
                                    <span className="block">
                                        {translate('components.assistant.assistant.step.history.ea0c2824', {
                                            p0: step.toolCode ?? ''
                                        })}
                                    </span>
                                ) : null}
                                {state.runStatus === 'STOPPED' &&
                                step.status === 'PREPARING' &&
                                step.providerAcceptanceState === 'NOT_SUBMITTED' &&
                                !step.mediaTaskId &&
                                !step.approvalId ? (
                                    <p role="status">
                                        {translate('components.assistant.assistant.step.history.a0e3355f')}
                                    </p>
                                ) : null}
                                {step.providerAcceptanceState === 'UNKNOWN' ? (
                                    <p role="status">
                                        {translate('components.assistant.assistant.step.history.4edac630')}
                                    </p>
                                ) : null}
                                {step.safeMessage ? <p role="alert">{step.safeMessage}</p> : null}
                                {savedArtifactCount ? (
                                    <span className="block">
                                        {translate('components.assistant.assistant.step.history.57991aaa', {
                                            p0: savedArtifactCount ?? ''
                                        })}
                                    </span>
                                ) : null}
                                {step.effects?.map((effect) => (
                                    <AssistantEffectAction
                                        key={effect.effectId}
                                        effect={effect}
                                        onLocateTarget={onLocateTarget}
                                    />
                                ))}
                            </li>
                        )
                    })}
                </ol>
                {state.loaded && !state.items.length ? (
                    <p className="text-xs">{translate('components.assistant.assistant.step.history.ceb4b5c9')}</p>
                ) : null}
                {state.nextCursor ? (
                    <Button size="small" loading={state.loading} onClick={() => void history.more()}>
                        {translate('components.assistant.assistant.step.history.3aca72ac')}
                    </Button>
                ) : null}
            </div>
        </details>
    )
}
