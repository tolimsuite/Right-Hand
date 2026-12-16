'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, type ReactNode, useEffect, useMemo, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import {useCreateEditorPortalStyle} from '@/components/share/viewport/create-editor-viewport'
import {readCreateEditorElementScale} from '@/utils/create-editor-viewport'
import {Alert} from 'antd'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import type {BillingQuoteRequest} from '@/types/business-api'
import type {AgentOption} from '@/types/model-agent-options'
import {agentList} from '@/utils/business-api'
import {useCreationStore} from '@/stores/canvas/creation'
import {buildAgentListScopeParams} from '@/utils/create-flow-project-context'
import {agentOptionsFromGroup, CHARACTER_CARD_IMAGE_AGENT_BIZ_CATEGORY} from '@/utils/extract-agent-biz'
import './setting-card-image-popover-styles'

interface Props {
    imageIndex?: number
    isSupported?: boolean
    isWhiteBaseReady?: boolean
    disabled?: boolean
    generating?: boolean
    billingImageId?: number
    onSelect?: (payload: {agentCode?: string; imageIndex: number}) => void
    children?: ReactNode
}

const ESTIMATED_PANEL_MIN = 220
const GAP = 8

const FADE_DURATION_MS = 150

function SettingCardAgentQuote({imageId, agentCode}: {imageId?: number; agentCode: string}) {
    const request = useMemo<BillingQuoteRequest | null>(
        () =>
            imageId && agentCode
                ? {
                      quoteType: 'FORM_CARD_IMAGE',
                      payload: {imageIds: [imageId], agentCode}
                  }
                : null,
        [agentCode, imageId]
    )
    const result = useBillingQuote(request, {debounceMs: 120})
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

export function SettingCardImagePopover({
    imageIndex = 0,
    isSupported = false,
    isWhiteBaseReady = false,
    disabled = false,
    generating = false,
    billingImageId,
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
    const [agentOptions, setAgentOptions] = useState<AgentOption[]>([])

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

    async function loadOptions() {
        setLoading(true)
        try {
            const groups = await agentList({
                bizCategoryCodes: [CHARACTER_CARD_IMAGE_AGENT_BIZ_CATEGORY],
                ...buildAgentListScopeParams(useCreationStore.getState())
            })
            setAgentOptions(agentOptionsFromGroup(groups, CHARACTER_CARD_IMAGE_AGENT_BIZ_CATEGORY))
        } catch {
            setAgentOptions([])
        } finally {
            setLoading(false)
        }
    }

    function pickAgent(opt: AgentOption) {
        if (generating) return
        const agentCode = String(opt?.id || '').trim()
        if (!agentCode) return
        onSelect?.({agentCode, imageIndex})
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
        if (open) {
            setReadyToShowPanel(false)
            unbindClickOutside()
            if (isSupported && isWhiteBaseReady) {
                void loadOptions()
            }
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
            setTransitionClass('setting-card-fade-enter-from setting-card-fade-enter-active')
            nextFrame(() => {
                setTransitionClass('setting-card-fade-enter-active')
                transitionTimerRef.current = setTimeout(() => {
                    transitionTimerRef.current = null
                    setTransitionClass('')
                }, FADE_DURATION_MS)
            })
            return
        }

        if (!renderedRef.current) return
        setTransitionClass('setting-card-fade-leave-active setting-card-fade-leave-to')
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

    const panelClass = ['setting-card-panel', !openUpward ? 'is-open-down' : 'is-open-up', transitionClass]
        .filter(Boolean)
        .join(' ')

    return (
        <div ref={rootRef} className="setting-card-popover-root">
            <div
                ref={triggerRef}
                className={disabled ? 'setting-card-popover-trigger is-disabled' : 'setting-card-popover-trigger'}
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
                          aria-label={translate('components.steps.setting.card.image.popover.c9f66d66')}
                      >
                          {!isSupported ? (
                              <Alert
                                  type="info"
                                  showIcon
                                  message={translate('components.steps.setting.card.image.popover.b0b969c1')}
                                  className="setting-card-alert"
                              />
                          ) : !isWhiteBaseReady ? (
                              <Alert
                                  type="warning"
                                  showIcon
                                  message={translate('components.steps.setting.card.image.popover.0ca9563c')}
                                  className="setting-card-alert"
                              />
                          ) : loading ? (
                              <div className="setting-card-empty">
                                  {translate('components.steps.setting.card.image.popover.f54539fd')}
                              </div>
                          ) : (
                              <div className="setting-card-scroll">
                                  {agentOptions.length ? (
                                      <>
                                          <p className="setting-card-section-label">
                                              {translate('components.steps.setting.card.image.popover.45f4b94d')}
                                          </p>
                                          <div className="setting-card-list">
                                              {agentOptions.map((opt) => (
                                                  <button
                                                      key={`agent-${opt.id}`}
                                                      type="button"
                                                      className="setting-card-item"
                                                      role="menuitem"
                                                      disabled={generating}
                                                      onClick={(e) => {
                                                          e.stopPropagation()
                                                          pickAgent(opt)
                                                      }}
                                                  >
                                                      <div
                                                          className="setting-card-thumb setting-card-thumb--agent"
                                                          aria-hidden="true"
                                                      >
                                                          {opt.thumbnail ? (
                                                              <ShimmerImage
                                                                  src={opt.thumbnail}
                                                                  alt={opt.name}
                                                                  imgClass="setting-card-thumb__img"
                                                                  wrapperClass="setting-card-thumb__shimmer"
                                                                  objectFit="cover"
                                                                  revealDirection="fade"
                                                                  minShimmerMs={280}
                                                              />
                                                          ) : (
                                                              <span className="setting-card-thumb__letter">
                                                                  {(opt.name || '?').slice(0, 1)}
                                                              </span>
                                                          )}
                                                      </div>
                                                      <div className="setting-card-body">
                                                          <div className="setting-card-title-row">
                                                              <span className="setting-card-title">{opt.name}</span>
                                                              <span className="setting-card-tag">
                                                                  {translate(
                                                                      'components.steps.setting.card.image.popover.45f4b94d'
                                                                  )}
                                                              </span>
                                                          </div>
                                                          {opt.desc ? (
                                                              <p className="setting-card-desc">{opt.desc}</p>
                                                          ) : null}
                                                          <SettingCardAgentQuote
                                                              imageId={billingImageId}
                                                              agentCode={String(opt.id || '').trim()}
                                                          />
                                                      </div>
                                                  </button>
                                              ))}
                                          </div>
                                      </>
                                  ) : (
                                      <div className="setting-card-empty">
                                          {translate('components.steps.setting.card.image.popover.849fca95')}
                                      </div>
                                  )}
                              </div>
                          )}
                      </div>,
                      document.body
                  )
                : null}
        </div>
    )
}

export default SettingCardImagePopover
