'use client'

import {useTranslation} from '@/locales'
import {flowPopoverDuration} from '@/utils/v10-motion'

import {type CSSProperties, useEffect, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import {useCreateEditorPortalStyle} from '@/components/share/viewport/create-editor-viewport'
import {readCreateEditorElementScale} from '@/utils/create-editor-viewport'
import {RightOutlined} from '@ant-design/icons'
import {PromptReferenceImage} from './prompt-reference-image'
import {toLayoutPx} from '@/utils/viewport-zoom'
import {localizePromptLabel, promptOptionLabel, type SettingSelectOption} from '@/hooks/use-prompt-dictionary'
import './setting-select-field-styles'

export type {SettingSelectOption}

interface Props {
    modelValue: { key: string; value: string } | null
    options: SettingSelectOption[]
    placeholder?: string
    panelTitle: string
    open: boolean
    onModelValueChange?: (value: { key: string; value: string }) => void
    onOpenChange?: (value: boolean) => void
}

const PANEL_WIDTH = 520
const PANEL_HEIGHT = 460
const GAP = 8
const PANEL_Z_INDEX = '12000'

const FADE_DURATION_MS = 150

function nextFrame(cb: () => void) {
    requestAnimationFrame(() => {
        requestAnimationFrame(cb)
    })
}

export function SettingSelectField({
                                       modelValue,
                                       options,
                                       placeholder: placeholderProp,
                                       panelTitle,
                                       open,
                                       onModelValueChange,
                                       onOpenChange
                                   }: Props) {
    const translate = useTranslation()
    const placeholder = placeholderProp ?? translate('components.steps.setting.select.field.fef740f5')
    const editorPortalStyle = useCreateEditorPortalStyle()
    const rootRef = useRef<HTMLDivElement | null>(null)
    const triggerRef = useRef<HTMLButtonElement | null>(null)
    const panelRef = useRef<HTMLDivElement | null>(null)
    const [readyToShowPanel, setReadyToShowPanel] = useState(false)
    const [panelFixedStyle, setPanelFixedStyle] = useState<Record<string, string>>({})

    const openRef = useRef(open)
    const docMouseDownHandlerRef = useRef<((e: MouseEvent) => void) | null>(null)
    const onOpenChangeRef = useRef(onOpenChange)
    onOpenChangeRef.current = onOpenChange

    const [rendered, setRendered] = useState(false)
    const [transitionClass, setTransitionClass] = useState('')
    const renderedRef = useRef(false)
    const transitionTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

    const panelStyle: CSSProperties = {...panelFixedStyle, ...editorPortalStyle}

    const selectedOption = modelValue
        ? options.find((option) => option.key === modelValue.key || option.value === modelValue.value)
        : undefined
    const triggerLabel = !options.length
        ? translate('components.steps.setting.select.field.89d9ae34')
        : modelValue
            ? selectedOption
                ? promptOptionLabel(selectedOption, translate)
                : localizePromptLabel(modelValue.value, translate)
            : placeholder

    function updatePlacement() {
        if (!openRef.current || !triggerRef.current) return

        const rect = triggerRef.current.getBoundingClientRect()
        const scale = readCreateEditorElementScale(triggerRef.current)
        const gap = GAP * scale
        const panelW = Math.min(PANEL_WIDTH * scale, window.innerWidth - 24)
        const panelH = Math.min(PANEL_HEIGHT * scale, window.innerHeight * 0.85)

        let leftPx = rect.right + gap
        if (leftPx + panelW > window.innerWidth - 12) {
            leftPx = rect.left - panelW - gap
        }
        leftPx = Math.max(12, Math.min(leftPx, window.innerWidth - panelW - 12))

        let topPx = rect.top
        topPx = Math.max(12, Math.min(topPx, window.innerHeight - panelH - 12))

        setPanelFixedStyle({
            position: 'fixed',
            left: `${toLayoutPx(leftPx)}px`,
            top: `${toLayoutPx(topPx)}px`,
            width: `${toLayoutPx(panelW)}px`,
            height: `${toLayoutPx(panelH)}px`,
            zIndex: PANEL_Z_INDEX
        })
    }

    function onTriggerClick() {
        if (!options.length) return
        onOpenChange?.(!open)
    }

    const onSelect = (opt: { key: string; value: string }) => {
        onModelValueChange?.({key: opt.key, value: opt.value})
        onOpenChange?.(false)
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
            onOpenChangeRef.current?.(false)
        }
        document.addEventListener('mousedown', docMouseDownHandlerRef.current, true)
    }

    useEffect(() => {
        openRef.current = open
        if (open && options.length) {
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

    const visible = open && options.length > 0 && readyToShowPanel
    useEffect(() => {
        if (transitionTimerRef.current) {
            clearTimeout(transitionTimerRef.current)
            transitionTimerRef.current = null
        }

        if (visible) {
            renderedRef.current = true
            setRendered(true)
            setTransitionClass('setting-select-fade-enter-from setting-select-fade-enter-active')
            nextFrame(() => {
                setTransitionClass('setting-select-fade-enter-active')
                transitionTimerRef.current = setTimeout(() => {
                    transitionTimerRef.current = null
                    setTransitionClass('')
                }, flowPopoverDuration(FADE_DURATION_MS))
            })
            return
        }

        if (!renderedRef.current) return
        setTransitionClass('setting-select-fade-leave-active setting-select-fade-leave-to')
        transitionTimerRef.current = setTimeout(() => {
            transitionTimerRef.current = null
            renderedRef.current = false
            setRendered(false)
            setTransitionClass('')
            setPanelFixedStyle({})
        }, flowPopoverDuration(FADE_DURATION_MS))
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

    const triggerClass = [
        'setting-select',
        open ? 'active' : '',
        !options.length ? 'is-empty' : ''
    ]
        .filter(Boolean)
        .join(' ')

    return (
        <div ref={rootRef} className="setting-select-field">
            <button
                ref={triggerRef}
                type="button"
                disabled={!options.length}
                className={triggerClass}
                aria-expanded={open}
                aria-haspopup="dialog"
                onClick={(e) => {
                    e.stopPropagation()
                    onTriggerClick()
                }}
            >
                <span>{triggerLabel}</span>
                <RightOutlined/>
            </button>

            {rendered && typeof document !== 'undefined'
                ? createPortal(
                    <div
                        ref={panelRef}
                        className={
                            transitionClass
                                ? `setting-select-panel-fixed ${transitionClass}`
                                : 'setting-select-panel-fixed'
                        }
                        style={panelStyle}
                        role="dialog"
                        aria-label={panelTitle}
                    >
                        <div className="setting-select-panel">
                            <div className="setting-select-panel-title">{panelTitle}</div>
                            <div className="setting-select-grid">
                                {options.map((opt) => {
                                    const label = promptOptionLabel(opt, translate)
                                    return (
                                        <button
                                            type="button"
                                            key={opt.key}
                                            aria-pressed={modelValue?.key === opt.key}
                                            className={
                                                modelValue?.key === opt.key
                                                    ? 'setting-select-option is-selected'
                                                    : 'setting-select-option'
                                            }
                                            onClick={() => onSelect(opt)}
                                        >
                                            <div className="setting-select-option-thumb">
                                                {opt.image ? (
                                                    <PromptReferenceImage key={`${opt.key}-${opt.image}`}
                                                                          src={opt.image} label={label}/>
                                                ) : opt.key === 'none' ? (
                                                    <span className="option-icon-none">／</span>
                                                ) : (
                                                    <span className="option-icon-placeholder">
                              {(label || '').charAt(0)}
                            </span>
                                                )}
                                            </div>
                                            <span className="setting-select-option-label">{label}</span>
                                        </button>
                                    )
                                })}
                            </div>
                        </div>
                    </div>,
                    document.body
                )
                : null}
        </div>
    )
}

export default SettingSelectField
