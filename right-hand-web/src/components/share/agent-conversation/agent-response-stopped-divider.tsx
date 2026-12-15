'use client'


import {useTranslation} from '@/locales'

export interface AgentResponseStoppedDividerProps {
    label?: string
    className?: string
}

export function AgentResponseStoppedDivider({
                                                label,
                                                className = ''
                                            }: AgentResponseStoppedDividerProps) {
    const translate = useTranslation()
    const resolvedLabel =
        label ??
        translate('components.share.agent.conversation.agent.response.stopped.divider.c441e324')
    return (
        <div
            className={`agent-response-stopped-divider${className ? ` ${className}` : ''}`}
            role="status"
            aria-label={resolvedLabel}
        >
            <span className="agent-response-stopped-divider__label">{resolvedLabel}</span>
        </div>
    )
}

export default AgentResponseStoppedDivider
