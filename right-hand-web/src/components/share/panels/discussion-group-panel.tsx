'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, forwardRef, useEffect, useImperativeHandle, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import type {FloatingPanelHandle} from '@/components/share/panels/open-source-panel'
import {getPortalRoot} from '@/utils/portal-root'
import './discussion-group-panel-styles'

export type {FloatingPanelHandle}

interface DiscussionGroupPanelProps {
    open: boolean
    floatingStyle?: Record<string, string>
    qrImageUrl?: string
}

const POP_DURATION_MS = 180

function nextFrame(cb: () => void) {
    requestAnimationFrame(() => {
        requestAnimationFrame(cb)
    })
}

const DiscussionGroupPanel = forwardRef<FloatingPanelHandle, DiscussionGroupPanelProps>(
    function DiscussionGroupPanel({open, floatingStyle, qrImageUrl}, ref) {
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
                setTransitionClass(
                    'discussion-group-panel-pop-enter-from discussion-group-panel-pop-enter-active'
                )
                nextFrame(() => {
                    setTransitionClass('discussion-group-panel-pop-enter-active')
                    timerRef.current = setTimeout(() => {
                        timerRef.current = null
                        setTransitionClass('')
                    }, POP_DURATION_MS)
                })
                return
            }

            if (!renderedRef.current) return
            setTransitionClass('discussion-group-panel-pop-leave-active discussion-group-panel-pop-leave-to')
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
                className={
                    transitionClass ? `discussion-group-panel ${transitionClass}` : 'discussion-group-panel'
                }
                style={floatingStyle as CSSProperties}
                role="dialog"
                aria-label={translate('components.share.panels.discussion.group.panel.de1e65a8')}
            >
                <div className="discussion-group-panel__qrcode">
                    {qrImageUrl ? (
                        <img className="discussion-group-panel__qrcode-img" src={qrImageUrl}
                             alt={translate('components.share.panels.discussion.group.panel.a738776e')}/>
                    ) : (
                        <div
                            className="discussion-group-panel__qrcode-img discussion-group-panel__qrcode-img--placeholder"/>
                    )}
                    <p className="discussion-group-panel__hint">{translate('components.share.panels.discussion.group.panel.065168ce')}</p>
                </div>
            </div>,
            portalRoot
        )
    }
)

export default DiscussionGroupPanel
