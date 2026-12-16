'use client'

import {useTranslation} from '@/locales'
import {
    type HTMLAttributes,
    type KeyboardEvent,
    type PointerEvent as ReactPointerEvent,
    type ReactNode,
    useEffect,
    useLayoutEffect,
    useRef,
    useState
} from 'react'
import {ExpandAltOutlined, PushpinOutlined} from '@ant-design/icons'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {
    clampStudioAgentDockedWidth,
    clampStudioAgentFloatingRect,
    defaultStudioAgentFloatingRect,
    moveStudioAgentFloatingRect,
    readStudioAgentPanelLayout,
    resizeStudioAgentFloatingRect,
    STUDIO_AGENT_PANEL_DEFAULT_DOCKED_WIDTH,
    STUDIO_AGENT_PANEL_MARGIN,
    type StudioAgentPanelEdge,
    type StudioAgentPanelLayout,
    type StudioAgentPanelMode,
    type StudioAgentPanelRect,
    type StudioAgentPanelViewport,
    studioAgentPanelViewportAboveDock,
    writeStudioAgentPanelLayout
} from '@/utils/studio/agent-panel-layout'

type HeaderProps = Omit<HTMLAttributes<HTMLElement>, 'children' | 'className'>

export interface StudioFreeAgentPanelRenderProps {
    mode: StudioAgentPanelMode
    headerProps: HeaderProps | undefined
    headerActions: ReactNode
}

interface StudioFreeAgentPanelProps {
    exiting: boolean
    children: (props: StudioFreeAgentPanelRenderProps) => ReactNode
}

type PointerInteraction = {
    kind: 'move' | 'resize' | 'dock-resize'
    pointerId: number
    startClientX: number
    startClientY: number
    startRect: StudioAgentPanelRect
    startDockedWidth: number
    edge?: StudioAgentPanelEdge
}

const RESIZE_EDGES: StudioAgentPanelEdge[] = [
    'left',
    'right',
    'top',
    'bottom',
    'top-left',
    'top-right',
    'bottom-left',
    'bottom-right'
]
const PANEL_MODE_TRANSITION_MS = 260

function readAgentPanelViewport(body: HTMLElement): StudioAgentPanelViewport {
    const rect = body.getBoundingClientRect()
    const dock = body.querySelector<HTMLElement>('.free-canvas-layout__dock')
    return studioAgentPanelViewportAboveDock(
        {
            width: body.clientWidth,
            height: body.clientHeight,
            left: rect.left,
            top: rect.top
        },
        dock?.getBoundingClientRect().height ?? 0,
        window.visualViewport
    )
}

function initialStudioAgentPanelLayout(): StudioAgentPanelLayout {
    const fallbackViewport = {width: 1440, height: 852}
    const fallback: StudioAgentPanelLayout = {
        mode: 'floating',
        dockedWidth: STUDIO_AGENT_PANEL_DEFAULT_DOCKED_WIDTH,
        floatingRect: defaultStudioAgentFloatingRect(fallbackViewport)
    }
    if (typeof document === 'undefined') return fallback
    const body = document.querySelector('.canvas-workspace__body')
    const viewport =
        body instanceof HTMLElement && body.clientWidth > 0 && body.clientHeight > 0
            ? readAgentPanelViewport(body)
            : {
                  width: window.innerWidth,
                  height: Math.max(1, window.innerHeight - 48)
              }
    return readStudioAgentPanelLayout(viewport)
}

function sameFloatingRect(current: StudioAgentPanelRect, next: StudioAgentPanelRect) {
    return (
        current.x === next.x && current.y === next.y && current.width === next.width && current.height === next.height
    )
}

function pointerTargetIsControl(target: EventTarget | null) {
    return target instanceof Element && Boolean(target.closest('button, a, input, textarea, select, [role="button"]'))
}

export function StudioFreeAgentPanel({exiting, children}: StudioFreeAgentPanelProps) {
    const translate = useTranslation()
    const panelRef = useRef<HTMLElement>(null)
    const interactionRef = useRef<PointerInteraction | null>(null)
    const modeTransitionOriginRef = useRef<DOMRect | null>(null)
    const modeTransitionAnimationRef = useRef<Animation | null>(null)
    const [restoredLayout] = useState(initialStudioAgentPanelLayout)
    const [layoutReady, setLayoutReady] = useState(true)
    const [mode, setMode] = useState<StudioAgentPanelMode>(restoredLayout.mode)
    const [dockedWidth, setDockedWidth] = useState(restoredLayout.dockedWidth)
    const [floatingRect, setFloatingRect] = useState<StudioAgentPanelRect>(restoredLayout.floatingRect)

    const readViewport = (): StudioAgentPanelViewport => {
        const body = panelRef.current?.closest('.canvas-workspace__body')
        if (body instanceof HTMLElement) return readAgentPanelViewport(body)
        return {
            width: typeof window === 'undefined' ? 1440 : window.innerWidth,
            height: typeof window === 'undefined' ? 852 : Math.max(1, window.innerHeight - 48)
        }
    }

    useLayoutEffect(() => {
        const restored = readStudioAgentPanelLayout(readViewport())
        setMode((current) => (current === restored.mode ? current : restored.mode))
        setDockedWidth((current) => (current === restored.dockedWidth ? current : restored.dockedWidth))
        setFloatingRect((current) =>
            sameFloatingRect(current, restored.floatingRect) ? current : restored.floatingRect
        )
        setLayoutReady(true)
    }, [])

    useEffect(() => {
        if (!layoutReady) return
        writeStudioAgentPanelLayout({mode, dockedWidth, floatingRect})
    }, [dockedWidth, floatingRect, layoutReady, mode])

    useLayoutEffect(() => {
        const origin = modeTransitionOriginRef.current
        modeTransitionOriginRef.current = null
        const panel = panelRef.current
        const surface = panel?.querySelector<HTMLElement>(':scope > .studio-right-panel__content')
        if (!origin || !panel || !surface || typeof surface.animate !== 'function') return
        if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return

        const target = panel.getBoundingClientRect()
        if (!target.width || !target.height) return
        modeTransitionAnimationRef.current?.cancel()
        const animation = surface.animate(
            [
                {
                    borderRadius: mode === 'floating' ? '0px' : '20px',
                    opacity: 0.94,
                    transform: `translate3d(${origin.left - target.left}px, ${origin.top - target.top}px, 0) scale(${origin.width / target.width}, ${origin.height / target.height})`,
                    transformOrigin: 'top left'
                },
                {
                    borderRadius: getComputedStyle(surface).borderRadius,
                    opacity: 1,
                    transform: 'translate3d(0, 0, 0) scale(1)',
                    transformOrigin: 'top left'
                }
            ],
            {
                duration: PANEL_MODE_TRANSITION_MS,
                easing: 'cubic-bezier(0.22, 0.8, 0.32, 1)'
            }
        )
        modeTransitionAnimationRef.current = animation
        animation.finished
            .catch(() => undefined)
            .finally(() => {
                if (modeTransitionAnimationRef.current === animation) modeTransitionAnimationRef.current = null
            })
        return () => animation.cancel()
    }, [mode])

    useEffect(() => () => modeTransitionAnimationRef.current?.cancel(), [])

    useLayoutEffect(() => {
        const panel = panelRef.current
        const body = panel?.closest('.canvas-workspace__body')
        if (!(body instanceof HTMLElement)) return
        const fitToViewport = () => {
            const viewport = readAgentPanelViewport(body)
            if (viewport.width <= 1 || viewport.height <= 1) return
            setDockedWidth((current) => clampStudioAgentDockedWidth(current, viewport.width))
            setFloatingRect((current) => clampStudioAgentFloatingRect(current, viewport))
        }
        fitToViewport()

        const visualViewport = window.visualViewport
        window.addEventListener('resize', fitToViewport)
        visualViewport?.addEventListener('resize', fitToViewport)
        visualViewport?.addEventListener('scroll', fitToViewport)
        if (typeof ResizeObserver === 'undefined') {
            return () => {
                window.removeEventListener('resize', fitToViewport)
                visualViewport?.removeEventListener('resize', fitToViewport)
                visualViewport?.removeEventListener('scroll', fitToViewport)
            }
        }
        const observer = new ResizeObserver(fitToViewport)
        observer.observe(body)
        if (panel) observer.observe(panel)
        const dock = body.querySelector('.free-canvas-layout__dock')
        if (dock instanceof HTMLElement) observer.observe(dock)
        return () => {
            observer.disconnect()
            window.removeEventListener('resize', fitToViewport)
            visualViewport?.removeEventListener('resize', fitToViewport)
            visualViewport?.removeEventListener('scroll', fitToViewport)
        }
    }, [])

    const updateInteraction = (event: ReactPointerEvent<HTMLElement>) => {
        const interaction = interactionRef.current
        if (!interaction || interaction.pointerId !== event.pointerId) return
        event.preventDefault()
        const dx = event.clientX - interaction.startClientX
        const dy = event.clientY - interaction.startClientY
        const viewport = readViewport()
        if (interaction.kind === 'move') {
            setFloatingRect(moveStudioAgentFloatingRect(interaction.startRect, dx, dy, viewport))
        } else if (interaction.kind === 'dock-resize') {
            setDockedWidth(clampStudioAgentDockedWidth(interaction.startDockedWidth - dx, viewport.width))
        } else if (interaction.edge) {
            setFloatingRect(resizeStudioAgentFloatingRect(interaction.startRect, interaction.edge, dx, dy, viewport))
        }
    }

    const finishInteraction = (event: ReactPointerEvent<HTMLElement>) => {
        if (interactionRef.current?.pointerId !== event.pointerId) return
        interactionRef.current = null
        try {
            event.currentTarget.releasePointerCapture(event.pointerId)
        } catch {}
    }

    const beginInteraction = (
        event: ReactPointerEvent<HTMLElement>,
        kind: PointerInteraction['kind'],
        edge?: StudioAgentPanelEdge
    ) => {
        if (event.button !== 0 || (kind === 'move' && pointerTargetIsControl(event.target))) return
        event.preventDefault()
        event.stopPropagation()
        interactionRef.current = {
            kind,
            edge,
            pointerId: event.pointerId,
            startClientX: event.clientX,
            startClientY: event.clientY,
            startRect: floatingRect,
            startDockedWidth: dockedWidth
        }
        try {
            event.currentTarget.setPointerCapture(event.pointerId)
        } catch {}
    }

    const moveByKeyboard = (event: KeyboardEvent<HTMLElement>) => {
        if (!['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(event.key)) return
        event.preventDefault()
        const step = event.shiftKey ? 48 : 16
        setFloatingRect((current) =>
            moveStudioAgentFloatingRect(
                current,
                event.key === 'ArrowLeft' ? -step : event.key === 'ArrowRight' ? step : 0,
                event.key === 'ArrowUp' ? -step : event.key === 'ArrowDown' ? step : 0,
                readViewport()
            )
        )
    }

    const resizeByKeyboard = (event: KeyboardEvent<HTMLElement>, edge: StudioAgentPanelEdge | 'dock') => {
        if (!['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(event.key)) return
        event.preventDefault()
        const step = event.shiftKey ? 48 : 16
        if (edge === 'dock') {
            const delta = event.key === 'ArrowLeft' ? step : event.key === 'ArrowRight' ? -step : 0
            if (delta) setDockedWidth((current) => clampStudioAgentDockedWidth(current + delta, readViewport().width))
            return
        }
        const dx = event.key === 'ArrowLeft' ? -step : event.key === 'ArrowRight' ? step : 0
        const dy = event.key === 'ArrowUp' ? -step : event.key === 'ArrowDown' ? step : 0
        setFloatingRect((current) => resizeStudioAgentFloatingRect(current, edge, dx, dy, readViewport()))
    }

    const switchMode = () => {
        const viewport = readViewport()
        modeTransitionOriginRef.current = panelRef.current?.getBoundingClientRect() ?? null
        if (mode === 'docked') {
            setFloatingRect((current) =>
                clampStudioAgentFloatingRect(
                    current.width > 0 ? current : defaultStudioAgentFloatingRect(viewport),
                    viewport
                )
            )
            setMode('floating')
        } else {
            setDockedWidth((current) => clampStudioAgentDockedWidth(current, viewport.width))
            setMode('docked')
        }
    }

    const headerProps: HeaderProps | undefined =
        mode === 'floating'
            ? {
                  tabIndex: 0,
                  role: 'group',
                  'aria-label': translate('components.studio.shell.studio.free.agent.panel.09335fc8'),
                  onPointerDown: (event) => beginInteraction(event, 'move'),
                  onPointerMove: updateInteraction,
                  onPointerUp: finishInteraction,
                  onPointerCancel: finishInteraction,
                  onKeyDown: moveByKeyboard
              }
            : undefined

    const headerActions = (
        <StudioCanvasTooltip
            title={
                mode === 'docked'
                    ? translate('components.studio.shell.studio.free.agent.panel.db904f12')
                    : translate('components.studio.shell.studio.free.agent.panel.6ba3807f')
            }
            placement="bottomRight"
        >
            <button
                type="button"
                className="studio-free-agent-panel__mode-toggle"
                aria-label={
                    mode === 'docked'
                        ? translate('components.studio.shell.studio.free.agent.panel.db904f12')
                        : translate('components.studio.shell.studio.free.agent.panel.6ba3807f')
                }
                onClick={switchMode}
            >
                {mode === 'docked' ? <ExpandAltOutlined /> : <PushpinOutlined />}
            </button>
        </StudioCanvasTooltip>
    )

    const panelContent = children({mode, headerProps, headerActions})

    return (
        <aside
            ref={panelRef}
            className={`studio-right-panel studio-right-panel--free studio-right-panel--${mode}${exiting ? ' is-exiting' : ''}`}
            style={
                mode === 'docked'
                    ? {width: dockedWidth}
                    : {
                          width: floatingRect.width,
                          height: floatingRect.height,
                          maxWidth: `calc(100% - ${floatingRect.x + STUDIO_AGENT_PANEL_MARGIN}px)`,
                          maxHeight: `calc(100% - ${floatingRect.y + STUDIO_AGENT_PANEL_MARGIN}px)`,
                          transform: `translate3d(${floatingRect.x}px, ${floatingRect.y}px, 0)`
                      }
            }
            data-guide="conversation"
            data-panel-mode={mode}
            aria-hidden={exiting}
            inert={exiting}
        >
            <div className="studio-right-panel__content">{panelContent}</div>
            {mode === 'docked' ? (
                <div
                    className="studio-free-agent-panel__resize-handle is-left is-docked"
                    role="separator"
                    tabIndex={0}
                    aria-label={translate('components.studio.shell.studio.free.agent.panel.4a476949')}
                    aria-orientation="vertical"
                    aria-valuenow={Math.round(dockedWidth)}
                    onPointerDown={(event) => beginInteraction(event, 'dock-resize')}
                    onPointerMove={updateInteraction}
                    onPointerUp={finishInteraction}
                    onPointerCancel={finishInteraction}
                    onKeyDown={(event) => resizeByKeyboard(event, 'dock')}
                />
            ) : (
                RESIZE_EDGES.map((edge) => {
                    const corner = edge.includes('-')
                    const widthEdge = edge === 'left' || edge === 'right'
                    return (
                        <div
                            key={edge}
                            className={`studio-free-agent-panel__resize-handle is-${edge}${corner ? ' is-corner' : ''}`}
                            role="separator"
                            tabIndex={0}
                            aria-label={
                                corner
                                    ? translate('components.studio.shell.studio.free.agent.panel.1483c788')
                                    : translate('components.studio.shell.studio.free.agent.panel.56d885bb', {
                                          p0:
                                              (widthEdge
                                                  ? translate(
                                                        'components.studio.shell.studio.free.agent.panel.5c8c3c3d'
                                                    )
                                                  : translate(
                                                        'components.studio.shell.studio.free.agent.panel.ace2af77'
                                                    )) ?? ''
                                      })
                            }
                            aria-orientation={corner ? undefined : widthEdge ? 'vertical' : 'horizontal'}
                            aria-valuenow={Math.round(widthEdge ? floatingRect.width : floatingRect.height)}
                            aria-valuetext={
                                corner
                                    ? `${Math.round(floatingRect.width)} × ${Math.round(floatingRect.height)}`
                                    : undefined
                            }
                            onPointerDown={(event) => beginInteraction(event, 'resize', edge)}
                            onPointerMove={updateInteraction}
                            onPointerUp={finishInteraction}
                            onPointerCancel={finishInteraction}
                            onKeyDown={(event) => resizeByKeyboard(event, edge)}
                        />
                    )
                })
            )}
        </aside>
    )
}
