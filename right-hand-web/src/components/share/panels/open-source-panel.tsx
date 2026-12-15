'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {CopyOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {type CSSProperties, forwardRef, useEffect, useImperativeHandle, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import './open-source-panel-styles'
import {getPortalRoot} from '@/utils/portal-root'

export interface FloatingPanelHandle {
    floatingRoot: HTMLElement | null
}

interface OpenSourcePanelProps {
    open: boolean
    floatingStyle?: Record<string, string>
    giteeUrl?: string
    gitUrl?: string
}

const POP_DURATION_MS = 180

function nextFrame(cb: () => void) {
    requestAnimationFrame(() => {
        requestAnimationFrame(cb)
    })
}

async function copyUrl(url: string) {
    if (!url) return
    try {
        await navigator.clipboard.writeText(url)
        message.success(translateGlobal('components.share.panels.open.source.panel.b975768e'))
    } catch {
        message.error(translateGlobal('components.share.panels.open.source.panel.d84a4a0c'))
    }
}

const OpenSourcePanel = forwardRef<FloatingPanelHandle, OpenSourcePanelProps>(
    function OpenSourcePanel({open, floatingStyle, giteeUrl, gitUrl}, ref) {
        const translate = useTranslation()
        const floatingRootRef = useRef<HTMLDivElement | null>(null)
        const [rendered, setRendered] = useState(false)
        const [transitionClass, setTransitionClass] = useState('')
        const renderedRef = useRef(false)
        const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

        useImperativeHandle(
            ref,
            () => ({
                get floatingRoot() {
                    return floatingRootRef.current
                }
            }),
            []
        )

        useEffect(() => {
            if (timerRef.current) {
                clearTimeout(timerRef.current)
                timerRef.current = null
            }

            if (open) {
                renderedRef.current = true
                setRendered(true)
                setTransitionClass('open-source-panel-pop-enter-from open-source-panel-pop-enter-active')
                nextFrame(() => {
                    setTransitionClass('open-source-panel-pop-enter-active')
                    timerRef.current = setTimeout(() => {
                        timerRef.current = null
                        setTransitionClass('')
                    }, POP_DURATION_MS)
                })
                return
            }

            if (!renderedRef.current) return
            setTransitionClass('open-source-panel-pop-leave-active open-source-panel-pop-leave-to')
            timerRef.current = setTimeout(() => {
                timerRef.current = null
                renderedRef.current = false
                setRendered(false)
                setTransitionClass('')
            }, POP_DURATION_MS)
        }, [open])

        useEffect(() => {
            return () => {
                if (timerRef.current) clearTimeout(timerRef.current)
            }
        }, [])

        if (!rendered || typeof document === 'undefined') return null
        const portalRoot = getPortalRoot()
        if (!portalRoot) return null

        return createPortal(
            <div
                ref={floatingRootRef}
                className={transitionClass ? `open-source-panel ${transitionClass}` : 'open-source-panel'}
                style={floatingStyle as CSSProperties}
                role="dialog"
                aria-label={translate('components.share.panels.open.source.panel.26b34438')}
            >
                <h3 className="open-source-panel__title">{translate('components.share.panels.open.source.panel.26b34438')}</h3>

                {giteeUrl ? (
                    <div className="open-source-panel__field">
                        <div
                            className="open-source-panel__label">{translate('components.share.panels.open.source.panel.5b2428e9')}</div>
                        <div className="open-source-panel__input">
                            <a
                                className="open-source-panel__link"
                                href={giteeUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                title={giteeUrl}
                            >
                                {giteeUrl}
                            </a>
                            <button
                                type="button"
                                className="open-source-panel__copy"
                                aria-label={translate('components.share.panels.open.source.panel.2293b2be')}
                                onClick={() => copyUrl(giteeUrl)}
                            >
                                <CopyOutlined/>
                            </button>
                        </div>
                    </div>
                ) : null}

                {gitUrl ? (
                    <div className="open-source-panel__field">
                        <div
                            className="open-source-panel__label">{translate('components.share.panels.open.source.panel.3f400efd')}</div>
                        <div className="open-source-panel__input">
                            <a
                                className="open-source-panel__link"
                                href={gitUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                title={gitUrl}
                            >
                                {gitUrl}
                            </a>
                            <button
                                type="button"
                                className="open-source-panel__copy"
                                aria-label={translate('components.share.panels.open.source.panel.370d85a6')}
                                onClick={() => copyUrl(gitUrl)}
                            >
                                <CopyOutlined/>
                            </button>
                        </div>
                    </div>
                ) : null}
            </div>,
            portalRoot
        )
    }
)

export default OpenSourcePanel
