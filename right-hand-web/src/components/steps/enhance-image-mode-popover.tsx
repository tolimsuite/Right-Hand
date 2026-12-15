'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, type ReactNode, useEffect, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import {useCreateEditorPortalStyle} from '@/components/share/viewport/create-editor-viewport'
import {readCreateEditorElementScale} from '@/utils/create-editor-viewport'
import coinIcon from '@/assets/img/home/starlightCoin.svg'
import type {EnhanceImageMode} from '@/types/enhance-image-mode'
import {assetUrl} from '@/utils/asset-url'
import './enhance-image-mode-popover-styles'

interface Props {
    imageIndex?: number
    modes?: EnhanceImageMode[]
    onSelect?: (payload: { mode: EnhanceImageMode; imageIndex: number }) => void
    children?: ReactNode
}

const ESTIMATED_PANEL_MIN = 200
const GAP = 8

const ALL_OPTIONS: Array<{
    mode: EnhanceImageMode
    title: string
    coins: number
    desc: string
}> = [
    {
        mode: 'redraw_ultra',
        title: 'components.steps.enhance.image.mode.popover.893b5734',
        coins: 16,
        desc: 'components.steps.enhance.image.mode.popover.ada40744'
    },
    {
        mode: 'lossless_upscale',
        title: 'components.steps.enhance.image.mode.popover.367cf042',
        coins: 2,
        desc: 'components.steps.enhance.image.mode.popover.16f6dfb8'
    }
]

const DEFAULT_MODES: EnhanceImageMode[] = ['redraw_ultra', 'lossless_upscale']

const FADE_DURATION_MS = 150

function nextFrame(cb: () => void) {
    requestAnimationFrame(() => {
        requestAnimationFrame(cb)
    })
}

export function EnhanceImageModePopover({
                                            imageIndex = 0,
                                            modes = DEFAULT_MODES,
                                            onSelect,
                                            children
                                        }: Props) {
    const translate = useTranslation()
    const allowed = new Set(modes)
    const visibleOptions = ALL_OPTIONS.filter((opt) => allowed.has(opt.mode)).map((opt) => ({
        ...opt,
        title: translate(opt.title),
        desc: translate(opt.desc)
    }))

    const editorPortalStyle = useCreateEditorPortalStyle()
    const rootRef = useRef<HTMLDivElement | null>(null)
    const triggerRef = useRef<HTMLDivElement | null>(null)
    const panelRef = useRef<HTMLDivElement | null>(null)
    const [open, setOpen] = useState(false)
    const [openUpward, setOpenUpward] = useState(false)
    const [readyToShowPanel, setReadyToShowPanel] = useState(false)
    const [panelFixedStyle, setPanelFixedStyle] = useState<Record<string, string>>({})

    const openRef = useRef(false)
    const docMouseDownHandlerRef = useRef<((e: MouseEvent) => void) | null>(null)

    const [rendered, setRendered] = useState(false)
    const [transitionClass, setTransitionClass] = useState('')
    const renderedRef = useRef(false)
    const transitionTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

    const panelStyle: CSSProperties = {...panelFixedStyle, ...editorPortalStyle}

    function setOpenBoth(value: boolean) {
        openRef.current = value
        setOpen(value)
    }

    function updatePlacement() {
        if (!openRef.current || !triggerRef.current) return

        const rect = triggerRef.current.getBoundingClientRect()
        const scale = readCreateEditorElementScale(triggerRef.current)
        const gap = GAP * scale
        const spaceBelow = window.innerHeight - rect.bottom - gap
        const spaceAbove = rect.top - gap

        let upward = false
        if (spaceBelow >= ESTIMATED_PANEL_MIN * scale) {
            upward = false
        } else if (spaceAbove >= ESTIMATED_PANEL_MIN * scale) {
            upward = true
        } else {
            upward = spaceAbove > spaceBelow
        }

        setOpenUpward(upward)

        const minW = 320 * scale
        const widthPx = Math.min(Math.max(rect.width, minW), Math.min(420 * scale, window.innerWidth - 24))
        const maxHeight = Math.max(0, (upward ? spaceAbove : spaceBelow) - 12)
        let leftPx = rect.left
        leftPx = Math.max(12, Math.min(leftPx, window.innerWidth - widthPx - 12))

        const z = '5500'

        if (!upward) {
            setPanelFixedStyle({
                position: 'fixed',
                left: `${leftPx}px`,
                top: `${rect.bottom + gap}px`,
                maxHeight: `${maxHeight}px`,
                width: `${widthPx}px`,
                zIndex: z
            })
        } else {
            setPanelFixedStyle({
                position: 'fixed',
                left: `${leftPx}px`,
                bottom: `${window.innerHeight - rect.top + gap}px`,
                maxHeight: `${maxHeight}px`,
                width: `${widthPx}px`,
                zIndex: z
            })
        }
    }

    function toggle() {
        setOpenBoth(!openRef.current)
    }

    function pick(mode: EnhanceImageMode) {
        onSelect?.({mode, imageIndex})
        setOpenBoth(false)
    }

    function unbindClickOutside() {
        if (docMouseDownHandlerRef.current) {
            document.removeEventListener('mousedown', docMouseDownHandlerRef.current, true)
            docMouseDownHandlerRef.current = null
        }
    }

    function bindClickOutside() {
        unbindClickOutside()
        docMouseDownHandlerRef.current = (e: MouseEvent) => {
            const root = rootRef.current
            const panel = panelRef.current
            if (!openRef.current || !root) return
            const target = e.target as Node | null
            if (!target) return
            if (root.contains(target) || (panel && panel.contains(target))) return
            setOpenBoth(false)
        }
        document.addEventListener('mousedown', docMouseDownHandlerRef.current, true)
    }

    useEffect(() => {
        if (open) {
            setReadyToShowPanel(false)
            unbindClickOutside()
            let cancelled = false
            requestAnimationFrame(() => {
                if (cancelled) return
                updatePlacement()
                setReadyToShowPanel(true)
                requestAnimationFrame(() => {
                    if (cancelled) return
                    bindClickOutside()
                })
            })
            return () => {
                cancelled = true
            }
        }
        setReadyToShowPanel(false)
        unbindClickOutside()
        return undefined
    }, [open])

    useEffect(() => {
        if (openRef.current) updatePlacement()

    }, [imageIndex])

    const visible = open && readyToShowPanel
    useEffect(() => {
        if (transitionTimerRef.current) {
            clearTimeout(transitionTimerRef.current)
            transitionTimerRef.current = null
        }

        if (visible) {
            renderedRef.current = true
            setRendered(true)
            setTransitionClass('enhance-mode-fade-enter-from enhance-mode-fade-enter-active')
            nextFrame(() => {
                setTransitionClass('enhance-mode-fade-enter-active')
                transitionTimerRef.current = setTimeout(() => {
                    transitionTimerRef.current = null
                    setTransitionClass('')
                }, FADE_DURATION_MS)
            })
            return
        }

        if (!renderedRef.current) return
        setTransitionClass('enhance-mode-fade-leave-active enhance-mode-fade-leave-to')
        transitionTimerRef.current = setTimeout(() => {
            transitionTimerRef.current = null
            renderedRef.current = false
            setRendered(false)
            setTransitionClass('')
            setOpenUpward(false)
            setPanelFixedStyle({})
        }, FADE_DURATION_MS)
    }, [visible])

    useEffect(() => {
        const onViewportChange = () => {
            if (openRef.current) updatePlacement()
        }
        window.addEventListener('resize', onViewportChange)
        window.addEventListener('scroll', onViewportChange, true)
        return () => {
            unbindClickOutside()
            window.removeEventListener('resize', onViewportChange)
            window.removeEventListener('scroll', onViewportChange, true)
            if (transitionTimerRef.current) clearTimeout(transitionTimerRef.current)
        }

    }, [])

    const panelClass = [
        'enhance-mode-panel',
        !openUpward ? 'is-open-down' : 'is-open-up',
        transitionClass
    ]
        .filter(Boolean)
        .join(' ')

    return (
        <div ref={rootRef} className="enhance-mode-popover-root">
            <div
                ref={triggerRef}
                className="enhance-mode-popover-trigger"
                onClick={(e) => {
                    e.stopPropagation()
                    toggle()
                }}
            >
                {children}
            </div>

            {rendered && typeof document !== 'undefined'
                ? createPortal(
                    <div
                        ref={panelRef}
                        className={panelClass}
                        style={panelStyle}
                        role="menu"
                        aria-label={translate('components.steps.enhance.image.mode.popover.3e003c1b')}
                    >
                        {visibleOptions.map((opt) => (
                            <button
                                key={opt.mode}
                                type="button"
                                className="enhance-mode-item"
                                role="menuitem"
                                onClick={(e) => {
                                    e.stopPropagation()
                                    pick(opt.mode)
                                }}
                            >
                                <div
                                    className={`enhance-mode-thumb enhance-mode-thumb--${opt.mode}`}
                                    aria-hidden="true"
                                >
                                    <span className="enhance-mode-thumb__half enhance-mode-thumb__half--before"/>
                                    <span className="enhance-mode-thumb__divider"/>
                                    <span className="enhance-mode-thumb__half enhance-mode-thumb__half--after"/>
                                </div>
                                <div className="enhance-mode-body">
                                    <div className="enhance-mode-title-row">
                                        <span className="enhance-mode-title">{opt.title}</span>
                                        <span className="enhance-mode-cost">
                        {translate('components.steps.enhance.image.mode.popover.35cfca25')}<img src={assetUrl(coinIcon)}
                                                                                                alt=""
                                                                                                className="enhance-mode-coin"/>
                                            {translate('components.steps.enhance.image.mode.popover.3ff59ade', {p0: (opt.coins) ?? ''})}</span>
                                    </div>
                                    <p className="enhance-mode-desc">{opt.desc}</p>
                                </div>
                            </button>
                        ))}
                    </div>,
                    document.body
                )
                : null}
        </div>
    )
}

export default EnhanceImageModePopover
