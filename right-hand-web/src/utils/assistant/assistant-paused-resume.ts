import {translate as translateGlobal} from '@/locales'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'

export function assistantOperationFailedPause(snapshot: AssistantSessionSnapshot | null): boolean {
    return (
        snapshot?.activeRun?.status === 'PAUSED' &&
        ['OPERATION_FAILED', 'OPERATION_PREPARATION_REJECTED'].includes(snapshot.activeRun.pauseReason || '')
    )
}

export function assistantCanResume(snapshot: AssistantSessionSnapshot | null, contextBlocked = false): boolean {
    if (!snapshot) return false
    const run = snapshot.activeRun
    return (
        !!run &&
        run.status === 'PAUSED' &&
        run.allowedActions.includes('RESUME') &&
        !run.stopRequested &&
        snapshot.inputRequest?.status !== 'SUSPENDED' &&
        !contextBlocked
    )
}

export function assistantResumeCopy(nextAction?: string): string {
    return nextAction === 'REPLANNING_REQUIRED'
        ? translateGlobal('components.supporting.utils.assistant.assistant.paused.resume.7e7d39be')
        : nextAction === 'CONTINUE_AGENT_REQUIRED'
          ? translateGlobal('components.supporting.utils.assistant.assistant.paused.resume.c7ee5e3d')
          : translateGlobal('components.supporting.utils.assistant.assistant.paused.resume.40b73fb4')
}

export function assistantResumeStillCurrent(
    rendered: AssistantSessionSnapshot | null,
    latest: {
        snapshot: AssistantSessionSnapshot | null
        writable: boolean
        busy: boolean
        pendingCommand: unknown
    },
    contextBlocked = false
): boolean {
    const run = rendered?.activeRun,
        current = latest.snapshot?.activeRun
    return (
        !!run &&
        !!current &&
        latest.snapshot?.sessionId === rendered?.sessionId &&
        current.runId === run.runId &&
        current.stateRevision === run.stateRevision &&
        latest.writable &&
        !latest.busy &&
        !latest.pendingCommand &&
        assistantCanResume(latest.snapshot, contextBlocked)
    )
}
