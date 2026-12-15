import {translate as translateGlobal} from '@/locales'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator';

const storageMessageKeys: Readonly<Record<string, string>> = {
    DOCUMENT_HISTORY_LIMIT: 'components.supporting.previz.error.document_history_limit',
    DOCUMENT_QUOTA_EXCEEDED: 'components.supporting.previz.error.document_quota_exceeded',
    WORKSPACE_STORAGE_QUOTA_EXCEEDED: 'components.supporting.previz.error.workspace_storage_quota_exceeded',
    WORKSPACE_STORAGE_COUNT_EXCEEDED: 'components.supporting.previz.error.workspace_storage_count_exceeded',
};

export function previzErrorMessage(error: unknown): string {
    const message = assistantErrorMessage(error)
    const key = storageMessageKeys[message]
    return key ? translateGlobal(key) : message
}
