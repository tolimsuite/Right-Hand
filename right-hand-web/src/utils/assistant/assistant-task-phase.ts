import {translate as translateGlobal} from '@/locales'
import type {AssistantTask} from '@/types/assistant-api'

export function assistantTaskPhase(task: AssistantTask): string | undefined {
    if (['SUCCEEDED', 'FAILED', 'CANCELLED', 'CANCELED', 'COMPLETED'].includes(task.status)) return undefined
    return (
        {
            QUEUED: translateGlobal('components.supporting.utils.assistant.assistant.task.phase.0eddabe7'),
            STARTING: translateGlobal('components.supporting.utils.assistant.assistant.task.phase.3049de59'),
            GENERATING: translateGlobal('components.supporting.utils.assistant.assistant.task.phase.4b97f3c8'),
            RECONCILING: translateGlobal('components.supporting.utils.assistant.assistant.task.phase.87443e05')
        } as Record<string, string>
    )[task.eta?.phase || '']
}
