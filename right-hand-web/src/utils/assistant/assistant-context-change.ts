import {assistantErrorCode, assistantErrorMessage} from './assistant-request-coordinator'

const contextChangeCodes = new Set([
    'ASSISTANT_CONTEXT_STALE',
    'CREATIVE_CONTEXT_INVALID',
    'TOOL_PREPARATION_REFERENCE_CONTEXT_INVALID'
])

export function assistantContextChangeText(message: string | null | undefined): boolean {
    if (typeof message !== 'string') return false
    return /上下文已变更|\bcontext\s+(?:has\s+)?changed\b|\bcontext\s+(?:is\s+)?stale\b|\bstale\s+context\b/i.test(message)
}

export function assistantContextChangeSignal(error: unknown): boolean {
    return contextChangeCodes.has(assistantErrorCode(error)) || assistantContextChangeText(assistantErrorMessage(error))
}
