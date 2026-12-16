'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, type ReactNode, useEffect, useRef} from 'react'
import {AudioOutlined, CloseOutlined} from '@ant-design/icons'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import './studio-composer-voice-styles'

export function StudioComposerVoiceInput({
    visible,
    active,
    state,
    level,
    disabledReason,
    onStart,
    onStop,
    leading,
    trailing
}: {
    visible: boolean
    active: boolean
    state: 'idle' | 'requesting' | 'connecting' | 'listening'
    level: number
    disabledReason: string
    onStart: () => void
    onStop: () => void
    leading?: ReactNode
    trailing?: ReactNode
}) {
    const translate = useTranslation()
    const trigger = useRef<HTMLButtonElement>(null)
    const close = useRef<HTMLButtonElement>(null)
    const wasActive = useRef(false)
    useEffect(() => {
        const restore = wasActive.current
        const frame = requestAnimationFrame(() => {
            if (active) close.current?.focus({preventScroll: true})
            else if (restore) trigger.current?.focus({preventScroll: true})
        })
        wasActive.current = active
        return () => cancelAnimationFrame(frame)
    }, [active])
    if (!visible)
        return (
            <>
                {leading}
                {trailing}
            </>
        )
    const status =
        state === 'requesting'
            ? translate('components.studio.composer.studio.composer.voice.input.719b36a0')
            : state === 'connecting'
              ? translate('components.studio.composer.studio.composer.voice.input.00eb3f88')
              : translate('components.studio.composer.studio.composer.voice.input.d39648c2')
    return (
        <div
            className={`studio-composer-voice${active ? ' is-active' : ''}`}
            onKeyDown={(event) => {
                if (active && event.key === 'Escape') {
                    event.preventDefault()
                    event.stopPropagation()
                    onStop()
                }
            }}
        >
            <div className="studio-composer-voice__normal" inert={active} aria-hidden={active}>
                {leading}
                <StudioCanvasTooltip
                    title={
                        disabledReason || translate('components.studio.composer.studio.composer.voice.input.20fc99fb')
                    }
                >
                    <button
                        ref={trigger}
                        type="button"
                        className="studio-composer-voice__trigger"
                        aria-label={translate('components.studio.composer.studio.composer.voice.input.20fc99fb')}
                        disabled={Boolean(disabledReason)}
                        onMouseDown={(event) => event.preventDefault()}
                        onClick={onStart}
                    >
                        <AudioOutlined />
                    </button>
                </StudioCanvasTooltip>
                {trailing}
            </div>
            <div className="studio-composer-voice__listening" inert={!active} aria-hidden={!active}>
                <StudioCanvasTooltip title={status}>
                    <span className="studio-composer-voice__mic">
                        <AudioOutlined />
                    </span>
                </StudioCanvasTooltip>
                <div className="studio-composer-voice__wave" aria-hidden="true">
                    {Array.from({length: 14}, (_, index) => (
                        <i
                            key={index}
                            style={
                                {
                                    '--voice-bar-scale': 0.12 + level * (0.45 + 0.55 * Math.sin((index + 1) * 1.7) ** 2)
                                } as CSSProperties
                            }
                        />
                    ))}
                </div>
                <span className="studio-composer-voice__sr" role="status">
                    {active ? status : ''}
                </span>
                <StudioCanvasTooltip
                    title={translate('components.studio.composer.studio.composer.voice.input.3e1e72ca')}
                >
                    <button
                        ref={close}
                        type="button"
                        className="studio-composer-voice__close"
                        aria-label={translate('components.studio.composer.studio.composer.voice.input.ba8ddafb')}
                        onClick={onStop}
                    >
                        <CloseOutlined />
                    </button>
                </StudioCanvasTooltip>
            </div>
        </div>
    )
}
