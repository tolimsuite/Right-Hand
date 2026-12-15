export interface AgentReasoningPreview {
    text: string
    truncated: boolean
}

export function resolveAgentReasoningPreview(
    reasoning: string,
    _live?: boolean,
    _maxLiveCharacters?: number
): AgentReasoningPreview {
    return {
        text: String(reasoning || ''),
        truncated: false
    }
}
