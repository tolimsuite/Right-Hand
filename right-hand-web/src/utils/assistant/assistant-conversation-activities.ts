import {translate as translateGlobal} from '@/locales'
import type {AssistantActivity, AssistantMessage, AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantRealtimeReasoning} from './assistant-realtime'
import {assistantActivityKey} from './assistant-activities'
import {
    assistantConversationActivity,
    assistantConversationLatestStepFailed,
    assistantConversationOperationFailed,
    assistantConversationStepDisplay,
    assistantConversationTerminal
} from './assistant-conversation-presentation'

export interface AssistantActivityRow {
    key: string
    label: string
    state: 'active' | 'waiting' | 'complete' | 'failed'
    spinning: boolean
    runTerminal?: boolean
}

export interface AssistantActivityBlock {
    runId: string
    rows: AssistantActivityRow[]
    summaries: AssistantRealtimeReasoning[]
    label: string
    live: boolean
    pendingHighlight: boolean
    state: AssistantActivityRow['state']
    beforeMessageId?: string
    afterMessageId?: string
}

export function assistantConversationDetailRows(rows: AssistantActivityRow[], title: string): AssistantActivityRow[] {
    const heading = title.trim()
    return rows.filter((row) => row.label.trim() !== heading)
}

export function assistantConversationFailureReasons(
    steps: ReadonlyArray<{
        status: string
        safeMessage?: string
        stepId?: string
        stepKind?: string
        operationKind?: string
        mediaTaskId?: string
    }>,
    tasks: ReadonlyArray<{status: string; errorMessage?: string; taskId?: string; stepId?: string}>,
    title: string,
    preferStepFailure = false
): string[] {
    const heading = title.trim()
    const reasons: string[] = []
    const push = (value?: string) => {
        const text = value?.trim()
        if (!text || text === heading || reasons.includes(text)) return
        reasons.push(text)
    }
    for (const step of steps) {
        if (['FAILED', 'FAILED_PRETASK'].includes(step.status)) push(step.safeMessage)
    }
    for (const task of tasks) {
        if (!['FAILED', 'FAILED_PRETASK'].includes(task.status)) continue
        const explained =
            preferStepFailure &&
            steps.some(
                (step) =>
                    ['FAILED', 'FAILED_PRETASK'].includes(step.status) &&
                    (step.stepKind === 'MAIN_AGENT' || step.operationKind === 'ASSISTANT_DECISION') &&
                    Boolean(step.safeMessage?.trim()) &&
                    step.safeMessage?.trim() !== heading &&
                    (task.stepId
                        ? step.stepId === task.stepId &&
                          (!task.taskId || !step.mediaTaskId || step.mediaTaskId === task.taskId)
                        : Boolean(task.taskId && step.mediaTaskId === task.taskId))
            )
        if (!explained) push(task.errorMessage)
    }
    return reasons
}

export function assistantConversationActiveFailureReasons(
    snapshot: AssistantSessionSnapshot,
    runId: string,
    title: string
): string[] {
    const run = snapshot.activeRun
    if (
        !run ||
        run.runId !== runId ||
        (!['FAILED', 'FAILED_PRETASK', 'SUCCEEDED', 'COMPLETED'].includes(run.status) &&
            !assistantConversationOperationFailed(snapshot))
    )
        return []
    return assistantConversationFailureReasons(snapshot.steps, snapshot.tasks, title)
}

export function assistantConversationPendingHighlight(snapshot: AssistantSessionSnapshot, runId: string): boolean {
    const run = snapshot.activeRun
    if (!run || run.runId !== runId || run.stopRequested) return false
    if (run.status === 'WAITING_INPUT') return true
    if (run.status !== 'WAITING_APPROVAL' || run.nextAction === 'REPLANNING_REQUIRED') return false
    return !(run.nextAction === 'CONTINUE_AGENT_REQUIRED' && assistantConversationLatestStepFailed(snapshot))
}

const held = new Set(['WAITING_INPUT', 'WAITING_APPROVAL', 'PAUSED', 'PAUSING', 'STOPPING', 'RECONCILING'])
const terminalKinds = new Set(['COMPLETED', 'FAILED', 'STOPPED'])

function isRunTerminalActivity(activity: AssistantActivity): boolean {
    return (
        terminalKinds.has(activity.activityKind) &&
        activity.stepKind === 'MAIN_AGENT' &&
        !activity.outerStepId &&
        !activity.innerStepId &&
        !activity.skillRunId &&
        !activity.streamId
    )
}

function activityRow(activity: AssistantActivity, live: boolean): AssistantActivityRow {
    const terminal = terminalKinds.has(activity.activityKind) || assistantConversationTerminal(activity.status || '')
    const failed = activity.activityKind === 'FAILED' || ['FAILED', 'FAILED_PRETASK'].includes(activity.status || '')
    const waiting =
        ['USER_APPROVAL_REQUIRED', 'QUOTE_READY', 'TOOL_RECONCILING', 'STOPPED'].includes(activity.activityKind) ||
        ['PAUSED', 'PAUSING', 'UNKNOWN', 'RECONCILING', 'QUEUED', 'STOPPING'].includes(activity.status || '')
    return {
        key: assistantActivityKey(activity),
        label: activity.safeSummary,
        state: failed ? 'failed' : waiting || (!terminal && !live) ? 'waiting' : terminal ? 'complete' : 'active',
        spinning: live && !terminal && !waiting,
        runTerminal: isRunTerminalActivity(activity)
    }
}

export function assistantConversationActivityBlocks(
    snapshot: AssistantSessionSnapshot,
    messages: AssistantMessage[],
    transient: AssistantActivity[] = [],
    summaries: AssistantRealtimeReasoning[] = []
): AssistantActivityBlock[] {
    const run = snapshot.activeRun
    const runs = new Map<string, AssistantActivity[]>()
    for (const activity of [...(snapshot.activities || []), ...transient]) {
        const values = runs.get(activity.runId) || []
        values.push(activity)
        runs.set(activity.runId, values)
    }
    if (run && !runs.has(run.runId)) runs.set(run.runId, [])
    const publicSummaries = summaries.filter(
        (summary) => summary.reasoningKind === 'PUBLIC_SUMMARY' && summary.text.trim()
    )
    for (const summary of publicSummaries) if (!runs.has(summary.runId)) runs.set(summary.runId, [])
    return [...runs]
        .map(([runId, activities]) => {
            const ownRun = run?.runId === runId ? run : undefined
            const live =
                !!ownRun &&
                !assistantConversationTerminal(ownRun.status) &&
                !held.has(ownRun.status) &&
                !ownRun.stopRequested
            const rows = new Map<string, AssistantActivityRow>()
            const mainSteps = new Set<string>()
            if (ownRun)
                for (const step of snapshot.steps) {
                    const main = step.stepKind === 'MAIN_AGENT' || step.operationKind === 'ASSISTANT_DECISION'
                    if (main) mainSteps.add(step.stepId)
                    const key = main ? `${runId}:main` : `${runId}:step:${step.stepId}`
                    const display = assistantConversationStepDisplay(step, snapshot.tasks, ownRun)
                    rows.set(key, {
                        key,
                        ...display,
                        ...(main
                            ? {
                                  label: display.spinning
                                      ? translateGlobal(
                                            'components.supporting.utils.assistant.assistant.conversation.activities.a4991cd5'
                                        )
                                      : display.state === 'complete'
                                        ? translateGlobal(
                                              'components.supporting.utils.assistant.assistant.conversation.activities.17869046'
                                          )
                                        : display.label
                              }
                            : {})
                    })
                }
            const merged = new Map<string, AssistantActivity>()
            for (const activity of activities) {
                const key =
                    activity.stepKind === 'MAIN_AGENT' || (activity.outerStepId && mainSteps.has(activity.outerStepId))
                        ? `${runId}:main`
                        : assistantActivityKey(activity)
                const previous = merged.get(key)
                if (previous && isRunTerminalActivity(previous) && !isRunTerminalActivity(activity)) continue
                if (
                    previous &&
                    terminalKinds.has(previous.activityKind) &&
                    !terminalKinds.has(activity.activityKind) &&
                    previous.outerStepId === activity.outerStepId
                )
                    continue
                if (
                    previous &&
                    previous.sourceEventSeq !== undefined &&
                    activity.sourceEventSeq !== undefined &&
                    previous.sourceEventSeq > activity.sourceEventSeq
                )
                    continue
                merged.set(key, activity)
            }
            for (const [key, activity] of merged) {
                const step =
                    ownRun && activity.outerStepId
                        ? snapshot.steps.find((item) => item.stepId === activity.outerStepId)
                        : undefined
                if (
                    step &&
                    (assistantConversationTerminal(step.status) || step.status === 'DECISION_READY') &&
                    !terminalKinds.has(activity.activityKind)
                )
                    continue
                rows.set(key, {...activityRow(activity, live), key})
            }
            const main = rows.get(`${runId}:main`)
            if (main && main.state === 'complete' && !main.runTerminal && rows.size > 1) rows.delete(`${runId}:main`)
            const values = [...rows.values()]
            const runTerminal = values.find((row) => row.runTerminal)
            const fallback = ownRun ? assistantConversationActivity(snapshot) : undefined
            const last = values.at(-1)
            const failed =
                (!!ownRun && assistantConversationOperationFailed(snapshot)) ||
                ownRun?.status === 'FAILED' ||
                runTerminal?.state === 'failed' ||
                (!ownRun && last?.state === 'failed')
            const state = runTerminal
                ? runTerminal.state
                : failed
                  ? 'failed'
                  : live
                    ? 'active'
                    : ownRun &&
                        (held.has(ownRun.status) ||
                            ownRun.stopRequested ||
                            ['STOPPED', 'CANCELLED'].includes(ownRun.status))
                      ? 'waiting'
                      : ownRun && assistantConversationTerminal(ownRun.status)
                        ? 'complete'
                        : last?.state || 'waiting'
            const label =
                runTerminal?.label ||
                (ownRun && !live
                    ? fallback!.label
                    : values.filter((row) => row.spinning).at(-1)?.label ||
                      last?.label ||
                      fallback?.label ||
                      translateGlobal(
                          'components.supporting.utils.assistant.assistant.conversation.activities.3f067ff0'
                      ))
            const ownMessages = messages.filter((message) => message.runId === runId)
            const reply = ownMessages.find((message) => message.role === 'assistant')
            const user = ownMessages.filter((message) => message.role === 'user').at(-1)
            return {
                runId,
                rows: values,
                summaries: publicSummaries.filter((summary) => summary.runId === runId),
                label,
                live,
                state,
                pendingHighlight: assistantConversationPendingHighlight(snapshot, runId),
                beforeMessageId: reply?.id,
                afterMessageId: reply ? undefined : user?.id
            }
        })
        .filter((block) => block.rows.length || block.summaries.length || block.runId === run?.runId)
}
