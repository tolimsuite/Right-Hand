'use client'

import {useTranslation} from '@/locales'
import {flowPopoverDuration} from '@/utils/v10-motion'

import {type CSSProperties, useEffect, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import {useCreateEditorPortalStyle} from '@/components/share/viewport/create-editor-viewport'
import {readCreateEditorElementScale} from '@/utils/create-editor-viewport'
import {CheckCircleFilled, DownOutlined, UpOutlined} from '@ant-design/icons'
import {ModelFreeBadge} from '@/components/share/billing/model-free-badge'
import {ModelBillingRules} from '@/components/share/billing/model-billing-rules'
import {shouldShowModelFreeBadge} from '@/utils/model-free-status'
import type {ModelOption} from '@/types/model-agent-options'
import {resolveSelectedModelOption} from '@/utils/extract-agent-model-selection'
import './model-select-dropdown-styles'

export type {ModelOption}

interface Props {
    value: ModelOption
    options: ModelOption[]
    expanded: boolean
    onToggle?: () => void
    onSelect?: (model: ModelOption) => void
    onClose?: () => void
}

const ESTIMATED_MENU_MIN = 280

const DROPDOWN_DURATION_MS = 200

function nextFrame(cb: () => void) {
    requestAnimationFrame(() => {
        requestAnimationFrame(cb)
    })
}

export function ModelSelectDropdown({value: suppliedValue, options, expanded, onToggle, onSelect, onClose}: Props) {
    const translate = useTranslation()
    const value = resolveSelectedModelOption(options, suppliedValue.id, suppliedValue)
    const hasSelectedModel = Boolean(String(value.id || '').trim())

    const editorPortalStyle = useCreateEditorPortalStyle()
    const rootRef = useRef<HTMLDivElement | null>(null)
    const triggerRef = useRef<HTMLDivElement | null>(null)
    const optionsListRef = useRef<HTMLDivElement | null>(null)
    const [openUpward, setOpenUpward] = useState(false)
    const [menuMaxHeightPx, setMenuMaxHeightPx] = useState(500)
    const [readyToShowList, setReadyToShowList] = useState(false)
    const [panelFixedStyle, setPanelFixedStyle] = useState<Record<string, string>>({})

    const expandedRef = useRef(expanded)
    const docMouseDownHandlerRef = useRef<((e: MouseEvent) => void) | null>(null)

    const [rendered, setRendered] = useState(false)
    const [transitionClass, setTransitionClass] = useState('')
    const renderedRef = useRef(false)
    const transitionTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

    const optionsListStyle: CSSProperties = {
        ...editorPortalStyle,
        ...(panelFixedStyle as CSSProperties),
        maxHeight: `${menuMaxHeightPx}px`
    }

    function updateDropdownPlacement() {
        if (!expandedRef.current || !triggerRef.current) return

        const rect = triggerRef.current.getBoundingClientRect()
        const scale = readCreateEditorElementScale(triggerRef.current)
        const gap = 8 * scale
        const spaceBelow = window.innerHeight - rect.bottom - gap
        const spaceAbove = rect.top - gap

        let upward = false
        if (spaceBelow >= ESTIMATED_MENU_MIN * scale) {
            upward = false
        } else if (spaceAbove >= ESTIMATED_MENU_MIN * scale) {
            upward = true
        } else {
            upward = spaceAbove > spaceBelow
        }

        setOpenUpward(upward)
        const avail = upward ? spaceAbove : spaceBelow
        setMenuMaxHeightPx(Math.max(0, Math.min(500 * scale, Math.floor(avail))))

        const minW = 360 * scale
        const widthPx = Math.min(Math.max(rect.width, minW), Math.min(520 * scale, window.innerWidth - 24))
        let leftPx = rect.left
        leftPx = Math.max(12, Math.min(leftPx, window.innerWidth - widthPx - 12))

        const z = '5000'

        if (!upward) {
            setPanelFixedStyle({
                position: 'fixed',
                left: `${leftPx}px`,
                top: `${rect.bottom + gap}px`,
                width: `${widthPx}px`,
                zIndex: z
            })
        } else {
            setPanelFixedStyle({
                position: 'fixed',
                left: `${leftPx}px`,
                bottom: `${window.innerHeight - rect.top + gap}px`,
                width: `${widthPx}px`,
                zIndex: z
            })
        }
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
            const el = rootRef.current
            const listEl = optionsListRef.current
            if (!el || !expandedRef.current) return
            const target = e.target as Node | null
            if (target && (el.contains(target) || (listEl && listEl.contains(target)))) return
            onCloseRef.current?.()
        }
        document.addEventListener('mousedown', docMouseDownHandlerRef.current, true)
    }

    const onCloseRef = useRef(onClose)
    onCloseRef.current = onClose

    useEffect(() => {
        expandedRef.current = expanded
        if (expanded) {
            setReadyToShowList(false)
            unbindClickOutside()
            let cancelled = false
            requestAnimationFrame(() => {
                if (cancelled) return
                updateDropdownPlacement()
                setReadyToShowList(true)
                requestAnimationFrame(() => {
                    if (cancelled) return
                    bindClickOutside()
                })
            })
            return () => {
                cancelled = true
            }
        }
        setReadyToShowList(false)
        unbindClickOutside()
        return undefined
    }, [expanded])

    const visible = expanded && readyToShowList
    useEffect(() => {
        if (transitionTimerRef.current) {
            clearTimeout(transitionTimerRef.current)
            transitionTimerRef.current = null
        }

        if (visible) {
            renderedRef.current = true
            setRendered(true)
            setTransitionClass('dropdown-enter-from dropdown-enter-active')
            nextFrame(() => {
                setTransitionClass('dropdown-enter-active')
                transitionTimerRef.current = setTimeout(() => {
                    transitionTimerRef.current = null
                    setTransitionClass('')
                }, flowPopoverDuration(DROPDOWN_DURATION_MS))
            })
            return
        }

        if (!renderedRef.current) return
        setTransitionClass('dropdown-leave-active dropdown-leave-to')
        transitionTimerRef.current = setTimeout(() => {
            transitionTimerRef.current = null
            renderedRef.current = false
            setRendered(false)
            setTransitionClass('')
            setOpenUpward(false)
            setPanelFixedStyle({})
        }, flowPopoverDuration(DROPDOWN_DURATION_MS))
    }, [visible])

    useEffect(() => {
        const onViewportChange = () => {
            if (expandedRef.current) {
                updateDropdownPlacement()
            }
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
        'selected-model',
        expanded ? 'expanded' : '',
        expanded && !openUpward ? 'is-open-down' : '',
        expanded && openUpward ? 'is-open-up' : ''
    ]
        .filter(Boolean)
        .join(' ')

    const panelClass = [
        'options-list',
        'model-select-dropdown-portal',
        !openUpward ? 'is-open-down' : 'is-open-up',
        transitionClass
    ]
        .filter(Boolean)
        .join(' ')

    return (
        <div ref={rootRef} className="model-select-dropdown">
            <div ref={triggerRef} className={triggerClass} onClick={() => onToggle?.()}>
                <div className="model-preview">
                    {hasSelectedModel ? (
                        <div className="model-icon-wrapper">
                            {value.icon ? (
                                <img src={value.icon} alt={value.name} className="model-icon" />
                            ) : (
                                <div
                                    className="model-icon placeholder"
                                    style={{background: value.iconBg || 'var(--ant-green-5)'}}
                                >
                                    {value.name?.slice(0, 1) || '?'}
                                </div>
                            )}
                        </div>
                    ) : null}
                    <div className="model-info">
                        <div className="model-name-row">
                            <div className={hasSelectedModel ? 'model-name' : 'model-name is-placeholder'}>
                                {value.name || translate('components.steps.model.select.dropdown.5fbcbf3f')}
                            </div>
                            {shouldShowModelFreeBadge(value) ? <ModelFreeBadge /> : null}
                        </div>
                    </div>
                </div>
                {!expanded ? <DownOutlined className="expand-icon" /> : <UpOutlined className="expand-icon" />}
            </div>

            {rendered && typeof document !== 'undefined'
                ? createPortal(
                      <div ref={optionsListRef} className={panelClass} style={optionsListStyle}>
                          {options.map((option) => (
                              <div
                                  key={option.id}
                                  className={value.id === option.id ? 'option-item selected' : 'option-item'}
                                  onClick={() => onSelect?.(option)}
                              >
                                  <div className="option-left">
                                      <div className="model-icon-wrapper">
                                          {option.icon ? (
                                              <img src={option.icon} alt={option.name} className="model-icon" />
                                          ) : (
                                              <div
                                                  className="model-icon placeholder"
                                                  style={{background: option.iconBg || 'var(--ant-green-5)'}}
                                              >
                                                  {option.name?.slice(0, 1) || '?'}
                                              </div>
                                          )}
                                      </div>
                                  </div>
                                  <div className="option-right">
                                      <div className="option-header">
                                          <div className="option-name-row">
                                              <span className="option-name">{option.name}</span>
                                              {shouldShowModelFreeBadge(option) ? <ModelFreeBadge /> : null}
                                              {option.tag ? (
                                                  <span className={`option-tag ${option.tagType || 'default'}`}>
                                                      {option.tag}
                                                  </span>
                                              ) : null}
                                          </div>
                                          {value.id === option.id ? <CheckCircleFilled className="check-icon" /> : null}
                                      </div>
                                      {option.desc || option.supportsAudio ? (
                                          <div className="option-meta-row">
                                              {option.desc ? <div className="option-desc">{option.desc}</div> : null}
                                              {option.supportsAudio ? (
                                                  <span
                                                      className="option-capability option-capability--audio"
                                                      title={translate(
                                                          'components.steps.model.select.dropdown.7fe82045'
                                                      )}
                                                  >
                                                      <span className="option-capability__waves" aria-hidden="true">
                                                          <i />
                                                          <i />
                                                          <i />
                                                      </span>
                                                      {translate('components.steps.model.select.dropdown.c3eb66eb')}
                                                  </span>
                                              ) : null}
                                          </div>
                                      ) : null}
                                      {option.prices && option.prices.length > 0 ? (
                                          <div className="option-prices">
                                              {option.prices.map((price, index) => (
                                                  <span key={index} className="price-item">
                                                      {translate('components.steps.model.select.dropdown.404d47ae', {
                                                          p0: price.resolution ?? '',
                                                          p1: price.cost ?? ''
                                                      })}
                                                  </span>
                                              ))}
                                          </div>
                                      ) : null}
                                      <ModelBillingRules billing={option.billing} />
                                  </div>
                              </div>
                          ))}
                      </div>,
                      document.body
                  )
                : null}
        </div>
    )
}

export default ModelSelectDropdown
