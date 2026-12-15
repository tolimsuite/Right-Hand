import {assistantErrorCode, assistantErrorMessage} from './assistant-request-coordinator'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

const contextChangeCodes = new Set([
    'ASSISTANT_CONTEXT_STALE',
    'CREATIVE_CONTEXT_INVALID',
    'TOOL_PREPARATION_REFERENCE_CONTEXT_INVALID'
])

export function assistantContextChangeText(message: string | null | undefined): boolean {
    if (typeof message !== 'string') return false
    return matchesLocalizedPattern(message, 'components.utils.match.assistant_context_change', 'i')
}

export function assistantContextChangeSignal(error: unknown): boolean {
    return contextChangeCodes.has(assistantErrorCode(error)) || assistantContextChangeText(assistantErrorMessage(error))
}
