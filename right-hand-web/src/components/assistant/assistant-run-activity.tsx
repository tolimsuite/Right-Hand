'use client'

import {useTranslation} from '@/locales'
import {FileTextOutlined, LoadingOutlined, PictureOutlined, VideoCameraOutlined} from '@ant-design/icons'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantEffectHandler} from '@/types/assistant-effects'
import {AssistantEffectAction} from './assistant-effect-action'
import {assistantConversationStepDisplay} from '@/utils/assistant/assistant-conversation-presentation'

export function AssistantRunActivity({
    snapshot,
    onLocateTarget,
    showThinking = true
}: {
    snapshot: AssistantSessionSnapshot
    onLocateTarget?: AssistantEffectHandler
    showThinking?: boolean
}) {
    const translate = useTranslation()
    const run = snapshot.activeRun
    const thinking =
        showThinking &&
        !!run &&
        ['READY', 'RUNNING'].includes(run.status) &&
        ['ADVANCE_AGENT', 'WAIT_AGENT_TASK', 'APPLY_AGENT_DECISION'].includes(run.nextAction || '')
    const nodeSteps = snapshot.steps.filter((step) =>
        /^canvas\.node\.create_(text|image|video|audio|music)$/.test(step.toolCode || '')
    )
    if (!thinking && !nodeSteps.length) return null
    return (
        <div className="assistant-run-activity">
            {nodeSteps.map((step) => {
                const kind = step.toolCode?.split('_').at(-1)
                const label =
                    (
                        {
                            text: translate('components.assistant.assistant.run.activity.2a405997'),
                            image: translate('components.assistant.assistant.run.activity.1f7ddfb7'),
                            video: translate('components.assistant.assistant.run.activity.f0387568'),
                            audio: translate('components.assistant.assistant.run.activity.4ff8df03'),
                            music: translate('components.assistant.assistant.run.activity.7b9e8ccc')
                        } as Record<string, string>
                    )[kind || ''] || ''
                const completed = step.status === 'SUCCEEDED' || step.status === 'COMPLETED'
                const pending = ['PREPARING', 'READY', 'SUBMITTING', 'INFLIGHT', 'RUNNING'].includes(step.status)
                const stopped = ['STOPPED', 'CANCELLED', 'SKIPPED'].includes(step.status)
                const display = assistantConversationStepDisplay(step, snapshot.tasks, run)
                const status = completed
                    ? translate('components.assistant.assistant.run.activity.56e8794f')
                    : display.state === 'failed'
                      ? translate('components.assistant.assistant.run.activity.2af5dd42')
                      : stopped
                        ? translate('components.assistant.assistant.run.activity.459e5060')
                        : pending && display.spinning
                          ? translate('components.assistant.assistant.run.activity.827cac3f')
                          : pending
                            ? translate('components.assistant.assistant.run.activity.299b9ef9')
                            : translate('components.assistant.assistant.run.activity.87443e05')
                const title = translate('components.assistant.assistant.run.activity.nodeStatus', {
                    p0: label,
                    p1: status
                })
                return (
                    <div key={step.stepId} className="assistant-node-activity">
                        {kind === 'image' ? (
                            <PictureOutlined />
                        ) : kind === 'video' ? (
                            <VideoCameraOutlined />
                        ) : (
                            <FileTextOutlined />
                        )}
                        <span role="status">{title}</span>
                        {completed
                            ? step.effects.map((effect) => (
                                  <AssistantEffectAction
                                      key={effect.effectId}
                                      effect={effect}
                                      onLocateTarget={onLocateTarget}
                                  />
                              ))
                            : null}
                    </div>
                )
            })}
            {thinking ? (
                <p role="status" className="assistant-thinking-status">
                    <LoadingOutlined spin /> {translate('components.assistant.assistant.run.activity.cf088bc6')}
                </p>
            ) : null}
        </div>
    )
}
