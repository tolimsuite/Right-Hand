import {translate as translateGlobal} from '@/locales'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'

const TERMINAL = new Set(['COMPLETED', 'SUCCEEDED', 'FAILED', 'STOPPED', 'CANCELLED'])
const ACTIVE_STEP = new Set([
    'PREPARING',
    'READY',
    'SUBMITTING',
    'INFLIGHT',
    'RUNNING',
    'WAITING_TASK',
    'WAITING_SKILL'
])

export function canvasAssistantActivity(snapshot: AssistantSessionSnapshot) {
    const run = snapshot.activeRun
    if (!run) return null
    if (run.stopRequested && !TERMINAL.has(run.status))
        return {
            kind: 'notice',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.397ccca9'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.293f51e9')
        }
    if (run.status === 'PLANNING')
        return {
            kind: 'thinking',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.021eb8ae'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.24587ba3')
        }
    if (run.status === 'RUNNING') {
        const step = snapshot.steps.find((item) => ACTIVE_STEP.has(item.status))
        if (step?.stepKind === 'MAIN_AGENT' || step?.operationKind === 'ASSISTANT_DECISION') {
            const task = snapshot.tasks.find((item) => item.stepId === step.stepId || item.taskId === step.mediaTaskId)
            if (task?.status === 'QUEUED' || task?.status === 'PENDING')
                return {
                    kind: 'working',
                    label: translateGlobal('components.utils.studio.canvas.assistant.presentation.4e7fd76a'),
                    detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.bc9d2cf2')
                }
            return {
                kind: 'thinking',
                label: translateGlobal('components.utils.studio.canvas.assistant.presentation.021eb8ae'),
                detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.1b1bc605')
            }
        }
        return {
            kind: 'working',
            label: run.hasActiveTasks
                ? translateGlobal('components.utils.studio.canvas.assistant.presentation.5e10e876')
                : translateGlobal('components.utils.studio.canvas.assistant.presentation.832b3c0a'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.292091ed')
        }
    }
    if (run.status === 'READY')
        return {
            kind: 'working',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.3411e688'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.a2357fdf')
        }
    if (run.status === 'WAITING_INPUT')
        return {
            kind: 'notice',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.cfc1f48c'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.93046d36')
        }
    if (run.status === 'WAITING_APPROVAL')
        return {
            kind: 'notice',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.15aa153c'),
            detail:
                snapshot.plan?.status === 'PROPOSED'
                    ? translateGlobal('components.utils.studio.canvas.assistant.presentation.a5c383c3')
                    : translateGlobal('components.utils.studio.canvas.assistant.presentation.009b5956')
        }
    if (run.status === 'STOPPING')
        return {
            kind: 'notice',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.397ccca9'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.293f51e9')
        }
    if (run.status === 'PAUSING' || run.status === 'RECONCILING')
        return {
            kind: 'notice',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.e840171c'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.8261c8e6')
        }
    if (run.status === 'PAUSED')
        return {
            kind: 'notice',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.d3c24f55'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.b439fd1b')
        }
    if (run.status === 'FAILED')
        return {
            kind: 'error',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.f28e403b'),
            detail:
                snapshot.steps.find((item) => item.status === 'FAILED' && item.safeMessage)?.safeMessage ||
                translateGlobal('components.utils.studio.canvas.assistant.presentation.ab6622a2')
        }
    if (run.status === 'STOPPED' || run.status === 'CANCELLED')
        return {
            kind: 'notice',
            label: translateGlobal('components.utils.studio.canvas.assistant.presentation.731b6a54'),
            detail: translateGlobal('components.utils.studio.canvas.assistant.presentation.92f3525f')
        }
    return null
}
