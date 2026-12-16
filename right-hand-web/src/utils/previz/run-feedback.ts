import {translate as translateGlobal} from '@/locales'
import type {AssistantSessionSnapshot} from '@/types/assistant-api'
import {
    assistantConversationPreparingAutomatically,
    assistantConversationReconciliationLabel,
    assistantConversationTerminal
} from '@/utils/assistant/assistant-conversation-presentation'

export function previzRunFeedback(
    snapshot?: AssistantSessionSnapshot | null,
    guidanceOnly = false
): {
    busy: boolean
    label?: string
} {
    const run = snapshot?.activeRun
    if (!run) return {busy: false}
    const settled: Record<string, string> = {
        SUCCEEDED: translateGlobal('components.supporting.utils.previz.run.feedback.4040e2e7'),
        COMPLETED: translateGlobal('components.supporting.utils.previz.run.feedback.4040e2e7'),
        FAILED: translateGlobal('components.supporting.utils.previz.run.feedback.10764221'),
        STOPPED: translateGlobal('components.supporting.utils.previz.run.feedback.1d475096'),
        CANCELLED: translateGlobal('components.supporting.utils.previz.run.feedback.6ae2c76b'),
        CANCELED: translateGlobal('components.supporting.utils.previz.run.feedback.6ae2c76b')
    }
    if (settled[run.status]) return {busy: false, label: settled[run.status]}
    if (run.stopRequested)
        return {
            busy: true,
            label: translateGlobal('components.supporting.utils.previz.run.feedback.f3ea632c')
        }
    const reconciling = snapshot?.steps.findLast(
        (item) =>
            !assistantConversationTerminal(item.status) &&
            (item.status === 'RECONCILING' || item.providerAcceptanceState === 'UNKNOWN')
    )
    if (run.status === 'RECONCILING' || reconciling)
        return {
            busy: true,
            label: assistantConversationReconciliationLabel(reconciling ?? snapshot?.steps.at(-1))
        }
    if (run.status === 'PAUSING')
        return {
            busy: true,
            label: translateGlobal('components.supporting.utils.previz.run.feedback.1b8ec9e3')
        }
    if (run.status === 'STOPPING')
        return {
            busy: true,
            label: translateGlobal('components.supporting.utils.previz.run.feedback.f3ea632c')
        }
    if (assistantConversationPreparingAutomatically(run))
        return {
            busy: true,
            label: guidanceOnly
                ? translateGlobal('components.supporting.utils.previz.run.feedback.6c3749df')
                : translateGlobal('components.supporting.utils.previz.run.feedback.3d7fcb32')
        }
    if (guidanceOnly && run.status === 'WAITING_APPROVAL' && !run.automaticTextExecution) {
        return {busy: false, label: translateGlobal('components.supporting.utils.previz.run.feedback.51371978')}
    }
    if (['WAITING_APPROVAL', 'WAITING_USER', 'WAITING_INPUT', 'PAUSED'].includes(run.status))
        return {
            busy: false,
            label:
                run.status === 'PAUSED'
                    ? translateGlobal('components.supporting.utils.previz.run.feedback.f41de9f6')
                    : translateGlobal('components.supporting.utils.previz.run.feedback.213e4286')
        }
    const step = snapshot?.steps.findLast((item) =>
        ['RUNNING', 'EXECUTING', 'SUBMITTING', 'QUEUED', 'WAITING_PROVIDER'].includes(item.status)
    )
    if (step?.status === 'QUEUED')
        return {
            busy: true,
            label: translateGlobal('components.supporting.utils.previz.run.feedback.df963872')
        }
    const label =
        step?.toolCode === 'studio.previz.build'
            ? translateGlobal('components.supporting.utils.previz.run.feedback.0607e913')
            : step?.toolCode?.includes('preview')
              ? translateGlobal('components.supporting.utils.previz.run.feedback.742504da')
              : step?.toolCode?.startsWith('studio.previz.source')
                ? translateGlobal('components.supporting.utils.previz.run.feedback.006538ab')
                : guidanceOnly
                  ? translateGlobal('components.supporting.utils.previz.run.feedback.716ae9a8')
                  : translateGlobal('components.supporting.utils.previz.run.feedback.d75c01e5')
    return {busy: true, label}
}
