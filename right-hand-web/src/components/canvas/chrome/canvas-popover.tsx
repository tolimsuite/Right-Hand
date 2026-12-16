'use client'

import {
    type ReactNode,
    useCallback,
    useContext,
    useEffect,
    useEffectEvent,
    useLayoutEffect,
    useMemo,
    useRef,
    useState
} from 'react'
import {CanvasPopoverCloseContext} from './canvas-popover-context'
import {Popover, type PopoverProps} from 'antd'
import type {TooltipRef} from 'antd/es/tooltip'
import {registerComposerPopupAlign} from '@/utils/studio/composer-popup-align'
import {COMPOSER_POPUP_GAP} from '@/utils/studio/composer-popup-container'
import {useComposerPopupLayout} from '@/hooks/studio/use-composer-popup-layout'
import {OverlayActiveContext, useEscapeLayer} from '@/hooks/studio/use-escape-layer'
import './canvas-popover-styles'

export const CANVAS_POPOVER_MOTION = 'canvas-popover-in'

export function CanvasPopover({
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
}: PopoverProps & {nodePlacement?: boolean; surface?: 'container' | 'content'}) {
    const active = useContext(OverlayActiveContext)
    const popoverRef = useRef<TooltipRef>(null)
    const [uncontrolledOpen, setUncontrolledOpen] = useState(props.defaultOpen ?? false)
    const requestedOpen = props.open ?? uncontrolledOpen
    const visible = active && requestedOpen
    const changeOpen = useCallback(
        (next: boolean) => {
            if (props.open === undefined) setUncontrolledOpen(next)
            onOpenChange?.(next)
        },
        [props.open, onOpenChange]
    )
    const close = useCallback(() => changeOpen(false), [changeOpen])
    const hasClickTrigger = (Array.isArray(props.trigger) ? props.trigger : [props.trigger]).some(
        (trigger) => trigger === 'click' || trigger === 'contextMenu' || trigger === 'focus'
    )
    useEscapeLayer(visible && hasClickTrigger, close, {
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
    const nodeSide = useComposerPopupLayout(popoverRef, contentElement, visible && nodePlacement)
    const [homeScope, setHomeScope] = useState(false)
    const fitViewport = homeScope ? autoAdjustOverflow !== false : autoAdjustOverflow === true
    const popupMotion = useMemo<NonNullable<PopoverProps['motion']>>(
        () =>
            ({
                ...motion,
                motionName: CANVAS_POPOVER_MOTION,
                motionDeadline: (motion as {motionDeadline?: number} | undefined)?.motionDeadline ?? 280
            }) as NonNullable<PopoverProps['motion']>,
        [motion]
    )

    useLayoutEffect(() => {
        if (!visible) return
        const trigger = popoverRef.current?.nativeElement
        if (trigger) setHomeScope(Boolean(trigger.closest('[data-home-theme]')))
    }, [visible])

    useEffect(() => {
        if (!visible || nodePlacement) return
        return registerComposerPopupAlign(() => {
            popoverRef.current?.forceAlign()
        })
    }, [visible, nodePlacement])

    const wrapContent = (value: ReactNode) => (
        <CanvasPopoverCloseContext.Provider value={close}>
            {nodePlacement ? (
                <div ref={setContentElement} className="composer-popup-fit canvas-popover-scroll">
                    {value}
                </div>
            ) : (
                value
            )}
        </CanvasPopoverCloseContext.Provider>
    )

    return (
        <Popover
            {...props}
            classNames={(info) => {
                const names = typeof classNames === 'function' ? classNames(info) : classNames
                return {
                    ...names,
                    root: [
                        'canvas-popover-motion',
                        surface === 'content' && 'canvas-popover--content-surface',
                        names?.root
                    ]
                        .filter(Boolean)
                        .join(' ')
                }
            }}
            open={visible}
            content={typeof content === 'function' ? () => wrapContent(content()) : wrapContent(content)}
            ref={popoverRef}
            placement={nodePlacement ? nodeSide : placement}
            align={
                nodePlacement
                    ? {
                          ...align,
                          htmlRegion: 'visible',
                          offset: [0, nodeSide === 'topLeft' ? -COMPOSER_POPUP_GAP : COMPOSER_POPUP_GAP],
                          overflow: {adjustX: true, shiftX: true, adjustY: false, shiftY: false}
                      }
                    : fitViewport
                      ? {
                            htmlRegion: 'visible',
                            offset: [0, 0],
                            ...align,
                            overflow: {adjustX: true, adjustY: true, shiftX: true, shiftY: true, ...align?.overflow}
                        }
                      : align
            }
            autoAdjustOverflow={nodePlacement ? false : autoAdjustOverflow}
            onOpenChange={changeOpen}
            motion={popupMotion}
        />
    )
}
