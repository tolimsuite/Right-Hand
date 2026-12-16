'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {BulbOutlined, InfoCircleOutlined} from '@ant-design/icons'
import type {AssistantMessage, AssistantSessionSnapshot} from '@/types/assistant-api'
import {AgentThinkingProcess} from '@/components/share/agent-conversation/agent-thinking-process'
import {markdownToStoryScriptEditorHtml} from '@/utils/html-plain'
import {canvasAssistantActivity} from '@/utils/studio/canvas-assistant-presentation'

function ConversationMessage({item}: {item: AssistantMessage}) {
    const translate = useTranslation()
    if (item.role === 'system')
        return (
            <details className="canvas-assistant-system">
                <summary>
                    <InfoCircleOutlined aria-hidden />
                    {translate('components.studio.shell.studio.canvas.assistant.messages.422e7570')}
                </summary>
                <p>{item.content}</p>
            </details>
        )
    const note =
        item.messageKind === 'USER_INTERJECTION_PENDING'
            ? translate('components.studio.shell.studio.canvas.assistant.messages.60daf250')
            : item.messageKind === 'USER_INTERJECTION_CANCELLED'
              ? translate('components.studio.shell.studio.canvas.assistant.messages.165715a1')
              : item.messageKind === 'USER_INTERJECTION'
                ? translate('components.studio.shell.studio.canvas.assistant.messages.976148ca')
                : ''
    return (
        <article
            className={`assistant-message canvas-assistant-message is-${item.role}`}
            aria-label={
                item.role === 'user'
                    ? translate('components.studio.shell.studio.canvas.assistant.messages.d46d0f2b')
                    : translate('components.studio.shell.studio.canvas.assistant.messages.e6c595c6')
            }
        >
            {item.role === 'assistant' ? (
                <div className="canvas-assistant-message__author">
                    <span>
                        <BulbOutlined aria-hidden />
                    </span>
                    {translate('components.studio.shell.studio.canvas.assistant.messages.b0cee48d')}
                </div>
            ) : null}
            {note ? <small className="canvas-assistant-message__note">{note}</small> : null}
            {item.role === 'assistant' ? (
                <div
                    className="canvas-assistant-prose"
                    dangerouslySetInnerHTML={{__html: markdownToStoryScriptEditorHtml(item.content)}}
                />
            ) : (
                <p>{item.content}</p>
            )}
        </article>
    )
}

function ConversationActivity({snapshot, phaseKey}: {snapshot: AssistantSessionSnapshot; phaseKey?: string}) {
    const translate = useTranslation()
    const activity = canvasAssistantActivity(snapshot)
    const live = activity?.kind === 'thinking'
    const [timing, setTiming] = useState<{phaseKey?: string; started: number; completed?: number} | null>(null)
    useEffect(() => {
        if (live)
            setTiming((current) =>
                current?.completed || !current || current.phaseKey !== phaseKey
                    ? {
                          phaseKey,
                          started: Date.now()
                      }
                    : current
            )
        else setTiming((current) => (current && !current.completed ? {...current, completed: Date.now()} : current))
    }, [live, phaseKey])
    return (
        <>
            {live || timing ? (
                <div
                    className="canvas-assistant-thinking"
                    role={live ? 'status' : undefined}
                    aria-label={
                        live
                            ? translate('components.studio.shell.studio.canvas.assistant.messages.d2a92450')
                            : translate('components.studio.shell.studio.canvas.assistant.messages.54d7802e')
                    }
                >
                    <AgentThinkingProcess
                        live={live}
                        startedAt={timing?.started}
                        completedAt={timing?.completed}
                        steps={
                            live
                                ? [
                                      {
                                          id: 'assistant-thinking',
                                          kind: 'analyze',
                                          label:
                                              activity?.label ||
                                              translate(
                                                  'components.studio.shell.studio.canvas.assistant.messages.021eb8ae'
                                              ),
                                          status: 'active'
                                      }
                                  ]
                                : []
                        }
                    />
                </div>
            ) : null}
        </>
    )
}

function ConversationGroup({items, snapshot}: {items: AssistantMessage[]; snapshot?: AssistantSessionSnapshot}) {
    useTranslation()
    const live = snapshot && canvasAssistantActivity(snapshot)?.kind === 'thinking'
    const phaseKey = live
        ? snapshot.steps.find(
              (step) =>
                  ['PREPARING', 'READY', 'SUBMITTING', 'INFLIGHT', 'RUNNING', 'WAITING_TASK', 'WAITING_SKILL'].includes(
                      step.status
                  ) &&
                  (step.stepKind === 'MAIN_AGENT' || step.operationKind === 'ASSISTANT_DECISION')
          )?.stepId || snapshot.activeRun?.status
        : undefined
    const latestSeq = items.at(-1)?.seq || 0
    const [position, setPosition] = useState({phaseKey, afterSeq: latestSeq})
    const afterSeq = phaseKey && phaseKey !== position.phaseKey ? latestSeq : position.afterSeq
    if (position.phaseKey !== phaseKey) setPosition({phaseKey, afterSeq})
    return (
        <div className="canvas-assistant-message-group">
            {items
                .filter((item) => item.seq <= afterSeq)
                .map((item) => (
                    <ConversationMessage key={item.id} item={item} />
                ))}
            {snapshot ? <ConversationActivity snapshot={snapshot} phaseKey={phaseKey} /> : null}
            {items
                .filter((item) => item.seq > afterSeq)
                .map((item) => (
                    <ConversationMessage key={item.id} item={item} />
                ))}
        </div>
    )
}

export function StudioCanvasAssistantMessages({
    snapshot,
    pendingPrompt,
    pendingState = 'sending'
}: {
    snapshot: AssistantSessionSnapshot
    pendingPrompt?: string
    pendingState?: 'sending' | 'accepted' | 'unknown'
}) {
    const translate = useTranslation()
    const runId = snapshot.activeRun?.runId
    const activity = canvasAssistantActivity(snapshot)
    const groups: Array<{key: string; runId?: string; items: AssistantMessage[]}> = []
    for (const item of snapshot.messages) {
        const group = groups.at(-1)
        if (item.runId && group?.runId === item.runId) group.items.push(item)
        else groups.push({key: item.id, runId: item.runId, items: [item]})
    }
    const activeGroup = [...groups].reverse().find((group) => group.runId === runId && Boolean(runId))
    const pendingLabel =
        pendingState === 'accepted'
            ? translate('components.studio.shell.studio.canvas.assistant.messages.f0e3b7a4')
            : pendingState === 'unknown'
              ? translate('components.studio.shell.studio.canvas.assistant.messages.dbc52774')
              : translate('components.studio.shell.studio.canvas.assistant.messages.0fb4c584')
    return (
        <>
            {groups.map((group) => (
                <ConversationGroup
                    key={snapshot.sessionId + ':' + group.key}
                    items={group.items}
                    snapshot={group === activeGroup ? snapshot : undefined}
                />
            ))}
            {pendingPrompt ? (
                <article
                    className="assistant-message canvas-assistant-message is-user is-pending"
                    aria-label={
                        pendingState === 'sending'
                            ? translate('components.studio.shell.studio.canvas.assistant.messages.bb0d1128')
                            : translate('components.studio.shell.studio.canvas.assistant.messages.ebece383')
                    }
                >
                    <p>{pendingPrompt}</p>
                    <small>{pendingLabel}</small>
                </article>
            ) : null}
            {runId && !activeGroup ? (
                <ConversationActivity key={snapshot.sessionId + ':' + runId} snapshot={snapshot} />
            ) : null}
            {activity &&
            activity.kind !== 'thinking' &&
            snapshot.activeRun?.status !== 'WAITING_APPROVAL' &&
            !(
                snapshot.activeRun?.status === 'WAITING_INPUT' &&
                ['OPEN', 'DRAFTING', 'SUSPENDED'].includes(snapshot.inputRequest?.status || '')
            ) ? (
                <div
                    className={`canvas-assistant-activity is-${activity.kind}`}
                    role={activity.kind === 'error' ? 'alert' : 'status'}
                >
                    <span className="canvas-assistant-activity__dot" aria-hidden />
                    <div>
                        <strong>{activity.label}</strong>
                        <p>{activity.detail}</p>
                    </div>
                </div>
            ) : null}
        </>
    )
}
