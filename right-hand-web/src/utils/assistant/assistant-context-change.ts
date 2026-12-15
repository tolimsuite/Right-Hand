import { assistantErrorCode, assistantErrorMessage } from './assistant-request-coordinator'

const contextChangeCodes = new Set([
  'ASSISTANT_CONTEXT_STALE',
  'CREATIVE_CONTEXT_INVALID',
  'TOOL_PREPARATION_REFERENCE_CONTEXT_INVALID'
])

export function assistantContextChangeText(message: string | null | undefined): boolean {
  return typeof message === 'string' && message.includes('上下文已变更')
}

export function assistantContextChangeSignal(error: unknown): boolean {
  return contextChangeCodes.has(assistantErrorCode(error)) || assistantContextChangeText(assistantErrorMessage(error))
}
