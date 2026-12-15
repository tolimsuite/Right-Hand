'use client'

import {AgentThinkingProcess} from '@/components/share/agent-conversation/agent-thinking-process'
import type {AgentThinkingStep} from '@/utils/agent-thinking-steps'

export interface AgentThinkingPreviewProps {
    reasoning?: string
    steps?: AgentThinkingStep[]
    live: boolean
    startedAt?: string
    completedAt?: string
    className?: string
    liveLabel?: string
    detailsLabel?: string
}

export function AgentThinkingPreview({
                                         reasoning = '',
                                         steps,
                                         live,
                                         startedAt,
                                         completedAt,
                                         className = ''
                                     }: AgentThinkingPreviewProps) {
    return (
        <AgentThinkingProcess
            reasoning={reasoning}
            steps={steps}
            live={live}
            startedAt={startedAt}
            completedAt={completedAt}
            className={className}
        />
    )
}

export default AgentThinkingPreview
