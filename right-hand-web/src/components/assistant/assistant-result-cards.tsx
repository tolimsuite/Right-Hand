'use client'

import {useTranslation} from '@/locales'
import {assistantTaskPhase} from '@/utils/assistant/assistant-task-phase'

import {AssistantTaskEta} from './assistant-task-eta'
import type {AssistantBudget, AssistantRunStep, AssistantTask} from '@/types/assistant-api'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {assistantExecutionStatus} from '@/utils/assistant/assistant-execution'

export function AssistantBudgetCard({budget}: {budget: AssistantBudget}) {
    const translate = useTranslation()
    return (
        <section
            className="assistant-card assistant-card-compact rounded-lg border border-[var(--ant-color-border-secondary)] p-3 text-xs leading-6"
            aria-label={translate('components.assistant.assistant.result.cards.f4b3a67b')}
        >
            <div>
                {translate('components.assistant.assistant.result.cards.cfde5faa', {
                    p0: budget.cap ?? '',
                    p1: budget.unit ?? ''
                })}
            </div>
            <div>
                {translate('components.assistant.assistant.result.cards.fcfa8757', {
                    p0: budget.settledAmount ?? '',
                    p1: budget.reservedAmount ?? ''
                })}
            </div>
            <div>{translate('components.assistant.assistant.result.cards.1d3eeb00', {p0: budget.status ?? ''})}</div>
        </section>
    )
}

export function AssistantTaskCard({
    task,
    step
}: {
    task: AssistantTask
    step?: AssistantRunStep
    store: AssistantSessionStore
    busy: boolean
}) {
    const translate = useTranslation()
    const decision = Boolean(
        step &&
        step.stepId === task.stepId &&
        step.mediaTaskId === task.taskId &&
        (step.stepKind === 'MAIN_AGENT' || step.operationKind === 'ASSISTANT_DECISION')
    )
    const mediaLabels: Record<string, string> = {
        TEXT: translate('components.assistant.assistant.result.cards.c05bd4a8'),
        IMAGE: translate('components.assistant.assistant.result.cards.6e18e986'),
        VIDEO: translate('components.assistant.assistant.result.cards.e8651a35'),
        AUDIO: translate('components.assistant.assistant.result.cards.dc5a75bc'),
        MUSIC: translate('components.assistant.assistant.result.cards.3d4304f2')
    }
    const billingLabels: Record<string, string> = {
        INIT: translate('components.assistant.assistant.result.cards.d55d84db'),
        PENDING: translate('components.assistant.assistant.result.cards.2ef3dca5'),
        RESERVED: translate('components.assistant.assistant.result.cards.01a4b5f5'),
        FROZEN: translate('components.assistant.assistant.result.cards.cd5e4ee7'),
        PRE_CHARGED: translate('components.assistant.assistant.result.cards.27a883cd'),
        SETTLING: translate('components.assistant.assistant.result.cards.3afc107c'),
        REFUNDING: translate('components.assistant.assistant.result.cards.c7db3dda'),
        SUCCESS: translate('components.assistant.assistant.result.cards.617794cb'),
        SETTLED: translate('components.assistant.assistant.result.cards.617794cb'),
        CHARGED: translate('components.assistant.assistant.result.cards.09918d4e'),
        REFUNDED: translate('components.assistant.assistant.result.cards.f1d588fd'),
        RELEASED: translate('components.assistant.assistant.result.cards.afaa807f'),
        FREE: translate('components.assistant.assistant.result.cards.b91597c5'),
        FAILED: translate('components.assistant.assistant.result.cards.6d27c7f7')
    }
    const status = assistantTaskPhase(task) || assistantExecutionStatus(task.status)
    const progressText =
        task.progressSource === 'LOCAL_QUEUE' && ['PENDING', 'QUEUED'].includes(task.status)
            ? translate('components.assistant.assistant.result.cards.progressLocal', {p0: status})
            : task.progressSource === 'PROVIDER' && !['SUCCEEDED', 'FAILED', 'CANCELLED'].includes(task.status)
              ? translate('components.assistant.assistant.result.cards.progressProvider', {p0: status})
              : status
    return (
        <section
            className="assistant-card assistant-card-compact flex flex-col gap-2 rounded-xl border border-[var(--ant-color-border-secondary)] p-3"
            aria-label={translate('components.assistant.assistant.result.cards.f4432273')}
        >
            <strong className="text-sm">
                {decision
                    ? translate('components.assistant.assistant.result.cards.c3cc061a')
                    : mediaLabels[task.mediaType || ''] ||
                      translate('components.assistant.assistant.result.cards.a2eab831')}
            </strong>
            <span className="text-xs">{progressText}</span>
            <AssistantTaskEta task={task} />
            {decision && task.status === 'SUCCEEDED' ? (
                <p className="text-xs">{translate('components.assistant.assistant.result.cards.6c39cb42')}</p>
            ) : null}
            {task.modelCode ? (
                <span className="text-xs">
                    {translate('components.assistant.assistant.result.cards.89e657a7', {p0: task.modelCode ?? ''})}
                </span>
            ) : null}
            {task.billingStatus ? (
                <span className="text-xs">
                    {translate('components.assistant.assistant.result.cards.91b7e716', {
                        p0:
                            (billingLabels[task.billingStatus] ||
                                translate('components.assistant.assistant.result.cards.c9b941ba')) ??
                            ''
                    })}
                </span>
            ) : null}
            {!['SUCCEEDED', 'FAILED', 'CANCELLED'].includes(task.status) && !task.allowedActions?.length ? (
                <p className="text-xs">{translate('components.assistant.assistant.result.cards.8973a9ee')}</p>
            ) : null}
        </section>
    )
}
