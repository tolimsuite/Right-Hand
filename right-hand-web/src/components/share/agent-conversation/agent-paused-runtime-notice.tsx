'use client'

import {useTranslation} from '@/locales'
import {CaretRightOutlined, StopOutlined} from '@ant-design/icons'
import './agent-paused-runtime-notice-styles'

export function AgentPausedRuntimeNotice({
    onResume,
    onStop,
    disabled = false
}: {
    onResume: () => void
    onStop?: () => void
    disabled?: boolean
}) {
    const translate = useTranslation()
    return (
        <section className="agent-paused-runtime-notice" role="status">
            <div className="agent-paused-runtime-notice__copy">
                <strong>{translate('components.share.agent.conversation.agent.paused.runtime.notice.75a08ba4')}</strong>
                <p>{translate('components.share.agent.conversation.agent.paused.runtime.notice.1e3e207d')}</p>
            </div>
            <div className="agent-paused-runtime-notice__actions">
                {onStop ? (
                    <button
                        type="button"
                        className="agent-paused-runtime-notice__stop"
                        disabled={disabled}
                        onClick={onStop}
                    >
                        <StopOutlined aria-hidden />
                        <span>
                            {translate('components.share.agent.conversation.agent.paused.runtime.notice.803bdf43')}
                        </span>
                    </button>
                ) : null}
                <button
                    type="button"
                    className="agent-paused-runtime-notice__resume"
                    disabled={disabled}
                    onClick={onResume}
                >
                    <CaretRightOutlined aria-hidden />
                    <span>{translate('components.share.agent.conversation.agent.paused.runtime.notice.090a6e5e')}</span>
                </button>
            </div>
        </section>
    )
}

export default AgentPausedRuntimeNotice
