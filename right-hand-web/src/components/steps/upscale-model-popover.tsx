'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, type ReactNode, useEffect, useMemo, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import {useCreateEditorPortalStyle} from '@/components/share/viewport/create-editor-viewport'
import {readCreateEditorElementScale} from '@/utils/create-editor-viewport'
import {userModelListByFuncCodes} from '@/utils/business-api'
import {AI_MODEL_FUNC_CODE} from '@/utils/ai-model-func-codes'
import {modelsFromListByFuncGroups} from '@/utils/model-list-by-func-batch'
import {resolveUpscaleResolutionFromModel} from '@/utils/model-capability'
import {shouldShowModelFreeBadge} from '@/utils/model-free-status'
import type {BillingQuoteRequest, ModelBillingDetailVO, UserModelListItem} from '@/types/business-api'
import {BillingQuoteHint} from "@/components/share/billing/billing-quote-hint"
import {ModelBillingRules} from "@/components/share/billing/model-billing-rules"
import {ModelFreeBadge} from "@/components/share/billing/model-free-badge"
import {useBillingQuote} from '@/hooks/use-billing-quote'
import './upscale-model-popover-styles'

export interface UpscaleModelOption {
    id: string
    name: string
    icon?: string
    iconBg?: string
    desc?: string
    resolution: string
    resolutionLabel?: string
    isFree?: boolean
    billing?: ModelBillingDetailVO | null
}

export type UpscaleBillingTarget =
    | { kind: 'storyboard'; genRecordId: number }
    | { kind: 'form'; imageId: number }

interface Props {
    imageIndex?: number
    disabled?: boolean
    generating?: boolean
    resolutionFormat?: 'lower' | 'upper'
    prefetchedModels?: UserModelListItem[] | null
    billingTarget?: UpscaleBillingTarget
    onSelect?: (payload: { modelCode: string; resolution: string; imageIndex: number }) => void
    children?: ReactNode
}

const ESTIMATED_PANEL_MIN = 200
const GAP = 8

const FADE_DURATION_MS = 150

function UpscaleOptionQuote({
                                target,
                                option
                            }: {
    target?: UpscaleBillingTarget
    option: UpscaleModelOption
}) {
    const request = useMemo<BillingQuoteRequest | null>(() => {
        if (!target) return null
        return target.kind === 'storyboard'
            ? {
                quoteType: 'STORYBOARD_IMAGE_UPSCALE',
                payload: {
                    genRecordId: target.genRecordId,
                    modelCode: option.id,
                    resolution: option.resolution
                }
            }
            : {
                quoteType: 'FORM_IMAGE_UPSCALE',
                payload: {
                    imageId: target.imageId,
                    modelCode: option.id,
                    resolution: option.resolution
                }
            }
    }, [option.id, option.resolution, target])
    const result = useBillingQuote(request, {debounceMs: 320})
    return (
        <BillingQuoteHint
            quote={result.quote}
            loading={result.loading}
            error={result.error}
            active={Boolean(request)}
        />
    )
}

function nextFrame(cb: () => void) {
    requestAnimationFrame(() => {
        requestAnimationFrame(cb)
    })
}

function normalizeSizeCode(raw: string): string {
    const t = String(raw || '').trim()
    if (!t) return ''
    if (/^\d+k$/i.test(t)) return t.toLowerCase()
    return t.toLowerCase()
}

function formatResolutionLabel(raw: string): string {
    const normalized = normalizeSizeCode(raw) || '2k'
    return /^\d+k$/i.test(normalized) ? normalized.toUpperCase() : normalized
}

export function UpscaleModelPopover({
                                        imageIndex = 0,
                                        disabled = false,
                                        generating = false,
                                        resolutionFormat = 'lower',
                                        prefetchedModels = null,
                                        billingTarget,
                                        onSelect,
                                        children
                                    }: Props) {
    const translate = useTranslation()
    const editorPortalStyle = useCreateEditorPortalStyle()
    const rootRef = useRef<HTMLDivElement | null>(null)
    const triggerRef = useRef<HTMLDivElement | null>(null)
    const panelRef = useRef<HTMLDivElement | null>(null)
    const [open, setOpen] = useState(false)
    const [openUpward, setOpenUpward] = useState(false)
    const [readyToShowPanel, setReadyToShowPanel] = useState(false)
    const [panelFixedStyle, setPanelFixedStyle] = useState<Record<string, string>>({})
    const [loading, setLoading] = useState(false)
    const [modelOptions, setModelOptions] = useState<UpscaleModelOption[]>([])
    const [billingPreviewModelCode, setBillingPreviewModelCode] = useState('')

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
        if (!value) setBillingPreviewModelCode('')
    }

    function mapModelRow(item: UserModelListItem): UpscaleModelOption | null {
        const code = String(item.modelCode || '').trim()
        if (!code) return null
        const resolution = resolveUpscaleResolutionFromModel(item, resolutionFormat)
        const rawSize = String(
            item.defaultSizeCode ||
            (item.capability as { defaultSize?: string } | null | undefined)?.defaultSize ||
            resolution
        ).trim()
        return {
            id: code,
            name: item.modelName || code,
            icon: String(item.providerLogo || '').trim() || undefined,
            iconBg: 'var(--ant-blue-5)',
            desc: '',
            resolution,
            resolutionLabel: formatResolutionLabel(rawSize || resolution),
            isFree: item.isFree === true,
            billing: item.billing
        }
    }

    function applyModelRows(models: UserModelListItem[]) {
        setModelOptions(
            (Array.isArray(models) ? models : [])
                .map(mapModelRow)
                .filter((m): m is UpscaleModelOption => Boolean(m))
        )
    }

    async function loadOptions() {
        const prefetched = prefetchedModels
        if (Array.isArray(prefetched) && prefetched.length > 0) {
            applyModelRows(prefetched)
            return
        }

        setLoading(true)
        try {
            const groups = await userModelListByFuncCodes([AI_MODEL_FUNC_CODE.IMAGE_UPSCALE])
            const models = modelsFromListByFuncGroups(groups, AI_MODEL_FUNC_CODE.IMAGE_UPSCALE)
            applyModelRows(models)
        } catch {
            setModelOptions([])
        } finally {
            setLoading(false)
        }
    }

    function pick(opt: UpscaleModelOption) {
        if (generating) return
        const modelCode = String(opt.id || '').trim()
        if (!modelCode) return
        onSelect?.({
            modelCode,
            resolution: opt.resolution,
            imageIndex
        })
        setOpenBoth(false)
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
        if (disabled) return
        setOpenBoth(!openRef.current)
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
        if (openRef.current) void loadOptions()
    }, [prefetchedModels])

    useEffect(() => {
        if (open) {
            setReadyToShowPanel(false)
            unbindClickOutside()
            void loadOptions()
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
            setTransitionClass('upscale-model-fade-enter-from upscale-model-fade-enter-active')
            nextFrame(() => {
                setTransitionClass('upscale-model-fade-enter-active')
                transitionTimerRef.current = setTimeout(() => {
                    transitionTimerRef.current = null
                    setTransitionClass('')
                }, FADE_DURATION_MS)
            })
            return
        }

        if (!renderedRef.current) return
        setTransitionClass('upscale-model-fade-leave-active upscale-model-fade-leave-to')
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
        'upscale-model-panel',
        !openUpward ? 'is-open-down' : 'is-open-up',
        transitionClass
    ]
        .filter(Boolean)
        .join(' ')
    const billingPreviewOption = useMemo(
        () =>
            modelOptions.find((option) => option.id === billingPreviewModelCode) ?? null,
        [billingPreviewModelCode, modelOptions]
    )

    return (
        <div ref={rootRef} className="upscale-model-popover-root">
            <div
                ref={triggerRef}
                className={
                    disabled
                        ? 'upscale-model-popover-trigger is-disabled'
                        : 'upscale-model-popover-trigger'
                }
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
                        aria-label={translate('components.steps.upscale.model.popover.1fe26cce')}
                    >
                        {loading ? (
                            <div
                                className="upscale-model-empty">{translate('components.steps.upscale.model.popover.f54539fd')}</div>
                        ) : modelOptions.length ? (
                            <div className="upscale-model-list">
                                {modelOptions.map((opt) => (
                                    <button
                                        key={`upscale-${opt.id}`}
                                        type="button"
                                        className="upscale-model-item"
                                        role="menuitem"
                                        disabled={generating}
                                        onMouseEnter={() => setBillingPreviewModelCode(opt.id)}
                                        onFocus={() => setBillingPreviewModelCode(opt.id)}
                                        onClick={(e) => {
                                            e.stopPropagation()
                                            pick(opt)
                                        }}
                                    >
                                        <div className="upscale-model-thumb" aria-hidden="true">
                                            {opt.icon ? (
                                                <img src={opt.icon} alt={opt.name}
                                                     className="upscale-model-thumb__img"/>
                                            ) : (
                                                <span className="upscale-model-thumb__letter">
                            {(opt.name || '?').slice(0, 1)}
                          </span>
                                            )}
                                        </div>
                                        <div className="upscale-model-body">
                                            <div className="upscale-model-title-row">
                                                <span className="upscale-model-title">{opt.name}</span>
                                                {shouldShowModelFreeBadge(opt) ? <ModelFreeBadge/> : null}
                                                {opt.resolutionLabel ? (
                                                    <span className="upscale-model-tag">{opt.resolutionLabel}</span>
                                                ) : null}
                                            </div>
                                            {opt.desc ? <p className="upscale-model-desc">{opt.desc}</p> : null}
                                        </div>
                                    </button>
                                ))}
                            </div>
                        ) : (
                            <div
                                className="upscale-model-empty">{translate('components.steps.upscale.model.popover.8c11d505')}</div>
                        )}
                        {billingPreviewOption ? (
                            <div className="upscale-model-billing-preview" aria-live="polite">
                                <div className="upscale-model-billing-preview__name">
                                    {translate('components.steps.upscale.model.popover.f5f79cd4', {p0: (billingPreviewOption.name) ?? ''})}</div>
                                <ModelBillingRules billing={billingPreviewOption.billing} maxRules={2}/>
                                <UpscaleOptionQuote target={billingTarget} option={billingPreviewOption}/>
                            </div>
                        ) : null}
                    </div>,
                    document.body
                )
                : null}
        </div>
    )
}

export default UpscaleModelPopover
