'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {ArrowDownOutlined, DownOutlined} from '@ant-design/icons'

export function StudioCanvasAssistantLatest({
    sessionId,
    onJumpToLatest
}: {
    sessionId: string
    onJumpToLatest?: () => void
}) {
    const translate = useTranslation()
    const host = useRef<HTMLDivElement>(null)
    const [visible, setVisible] = useState(false)
    useEffect(() => {
        const viewport = host.current
            ?.closest('.canvas-assistant-panel')
            ?.querySelector<HTMLElement>('.agent-conversation-viewport')
        if (!viewport) return
        const update = () => setVisible(viewport.scrollHeight - viewport.scrollTop - viewport.clientHeight > 96)
        viewport.addEventListener('scroll', update, {passive: true})
        const observer = new ResizeObserver(update)
        observer.observe(viewport)
        const content = viewport.querySelector('.agent-conversation-viewport__content')
        if (content) observer.observe(content)
        update()
        return () => {
            viewport.removeEventListener('scroll', update)
            observer.disconnect()
        }
    }, [sessionId])
    return (
        <div
            ref={host}
            className={onJumpToLatest ? 'canvas-assistant-latest-anchor is-compact' : 'canvas-assistant-latest-anchor'}
        >
            {visible ? (
                <button
                    type="button"
                    aria-label={translate('components.studio.shell.studio.canvas.assistant.latest.3a705b27')}
                    title={translate('components.studio.shell.studio.canvas.assistant.latest.3a705b27')}
                    onClick={() => {
                        if (onJumpToLatest) {
                            onJumpToLatest()
                            return
                        }
                        const viewport = host.current
                            ?.closest('.canvas-assistant-panel')
                            ?.querySelector<HTMLElement>('.agent-conversation-viewport')
                        viewport?.scrollTo({top: viewport.scrollHeight, behavior: 'auto'})
                    }}
                >
                    {onJumpToLatest ? <DownOutlined aria-hidden /> : <ArrowDownOutlined aria-hidden />}
                </button>
            ) : null}
        </div>
    )
}
