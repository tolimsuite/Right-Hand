'use client'

import { useCallback, useContext, useEffect, useEffectEvent, useLayoutEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { StudioCanvasPopoverCloseContext } from './studio-canvas-popover-context'
import { Popover, type PopoverProps } from 'antd'
import type { TooltipRef } from 'antd/es/tooltip'
import { registerStudioComposerPopupAlign } from '@/utils/studio/studio-composer-popup-align'
import { STUDIO_COMPOSER_POPUP_GAP } from '@/utils/studio/studio-composer-popup-container'
import { useStudioComposerPopupLayout } from '@/hooks/studio/use-studio-composer-popup-layout'
import { StudioOverlayActiveContext, useStudioEscapeLayer } from '@/hooks/studio/use-studio-escape-layer'
import './studio-canvas-popover.css'

export const STUDIO_CANVAS_POPOVER_MOTION = 'studio-canvas-popover-in'

export function StudioCanvasPopover({
  motion,
  onOpenChange,
  nodePlacement = false,
  surface = 'container',
  placement,
  align,
  autoAdjustOverflow,
  content,
  classNames,
  ...props
}: PopoverProps & { nodePlacement?: boolean; surface?: 'container' | 'content' }) {
  const active = useContext(StudioOverlayActiveContext)
  const popoverRef = useRef<TooltipRef>(null)
  const [uncontrolledOpen, setUncontrolledOpen] = useState(props.defaultOpen ?? false)
  const requestedOpen = props.open ?? uncontrolledOpen
  const visible = active && requestedOpen
  const changeOpen = useCallback((next: boolean) => {
    if (props.open === undefined) setUncontrolledOpen(next)
    onOpenChange?.(next)
  }, [props.open, onOpenChange])
  const close = useCallback(() => changeOpen(false), [changeOpen])
  const hasClickTrigger = (Array.isArray(props.trigger) ? props.trigger : [props.trigger])
    .some(trigger => trigger === 'click' || trigger === 'contextMenu' || trigger === 'focus')
  useStudioEscapeLayer(visible && hasClickTrigger, close, {
    trigger: () => popoverRef.current?.nativeElement as HTMLElement | undefined
  })
  useLayoutEffect(() => {
    if (!active && requestedOpen) close()
  }, [active, close, requestedOpen])
  const closeOnHide = useEffectEvent(() => {
    if (requestedOpen) close()
  })
  useLayoutEffect(() => () => closeOnHide(), [])
  const [contentElement, setContentElement] = useState<HTMLDivElement | null>(null)
  const nodeSide = useStudioComposerPopupLayout(popoverRef, contentElement, visible && nodePlacement)
  const [homeScope, setHomeScope] = useState(false)
  const fitViewport = homeScope ? autoAdjustOverflow !== false : autoAdjustOverflow === true
  const popupMotion = useMemo<NonNullable<PopoverProps['motion']>>(() => ({
    ...motion,
    motionName: STUDIO_CANVAS_POPOVER_MOTION,
    motionDeadline: (motion as { motionDeadline?: number } | undefined)?.motionDeadline ?? 280
  } as NonNullable<PopoverProps['motion']>), [motion])

  useLayoutEffect(() => {
    if (!visible) return
    const trigger = popoverRef.current?.nativeElement
    if (trigger) setHomeScope(Boolean(trigger.closest('[data-home-theme]')))
  }, [visible])

  useEffect(() => {
    if (!visible || nodePlacement) return
    return registerStudioComposerPopupAlign(() => {
      popoverRef.current?.forceAlign()
    })
  }, [visible, nodePlacement])

  const wrapContent = (value: ReactNode) => (
    <StudioCanvasPopoverCloseContext.Provider value={close}>
      {nodePlacement
        ? <div ref={setContentElement} className="studio-composer-popup-fit studio-canvas-popover-scroll">{value}</div>
        : value}
    </StudioCanvasPopoverCloseContext.Provider>
  )

  return (
    <Popover
      {...props}
      classNames={(info) => {
        const names = typeof classNames === 'function' ? classNames(info) : classNames
        return { ...names, root: ['studio-canvas-popover-motion', surface === 'content' && 'studio-canvas-popover--content-surface', names?.root].filter(Boolean).join(' ') }
      }}
      open={visible}
      content={typeof content === 'function'
        ? () => wrapContent(content())
        : wrapContent(content)}
      ref={popoverRef}
      placement={nodePlacement ? nodeSide : placement}
      align={nodePlacement ? {
        ...align,
        htmlRegion: 'visible',
        offset: [0, nodeSide === 'topLeft' ? -STUDIO_COMPOSER_POPUP_GAP : STUDIO_COMPOSER_POPUP_GAP],
        overflow: { adjustX: true, shiftX: true, adjustY: false, shiftY: false }
      } : fitViewport
        ? {
          htmlRegion: 'visible',
          offset: [0, 0],
          ...align,
          overflow: { adjustX: true, adjustY: true, shiftX: true, shiftY: true, ...align?.overflow }
        }
        : align}
      autoAdjustOverflow={nodePlacement ? false : autoAdjustOverflow}
      onOpenChange={changeOpen}
      motion={popupMotion}
    />
  )
}
