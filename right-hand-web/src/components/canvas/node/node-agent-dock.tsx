'use client'

import {useTranslation} from '@/locales'
import {revealCanvasChrome} from '../chrome/canvas-chrome-motion'

import {
    forwardRef,
    type KeyboardEvent,
    memo,
    type PointerEvent as ReactPointerEvent,
    useCallback,
    useEffect,
    useImperativeHandle,
    useLayoutEffect,
    useMemo,
    useRef,
    useState
} from 'react'
import {useReactFlowStoreApi} from '@xyflow/react'
import {useUiStore} from '@/stores/canvas/ui'
import {
    type AgentDockRect,
    NODE_AGENT_DOCK_RESTING_HEIGHT_PX,
    nodeDockRevealOffset,
    placeCenteredNodeComposer,
    placeExpandedNodeAgentDock,
    placeNodeAgentDock,
    placeNodeCreationDock,
    placeVisibleNodeAgentDock,
    resolveNodeAgentDockSize,
    resolveNodeAgentDockViewportLayout
} from '@/utils/studio/node-agent-dock-layout'
import {isEmptyAspectNode, nodeDimensions} from '@/utils/studio/node-lod'
import {realignComposerPopups} from '@/utils/studio/composer-popup-align'
import {StudioNodeComposer} from '@/components/studio/composer/studio-node-composer'
import {StudioComposerPresentationContext} from '@/components/studio/composer/studio-composer-presentation-context'
import {StudioImageHdPanel} from '@/components/studio/composer/studio-image-hd-panel'
import {StudioVideoHdPanel} from '@/components/studio/composer/studio-video-hd-panel'
import {StudioVideoDepthPanel} from '@/components/studio/composer/studio-video-depth-panel'
import {StudioAudioEditPanel} from '@/components/studio/composer/studio-audio-edit-panel'
import {useAudioEditor} from '@/stores/canvas/audio-editor'
import {useSmartEdit} from '@/stores/canvas/smart-edit'
import {StudioNodeImageEmotionDock} from '@/components/studio/composer/studio-node-image-emotion-dock'
import {StudioNodeImageLightingDock} from '@/components/studio/composer/studio-node-image-lighting-dock'
import {StudioNodeImageMultiAngleDock} from '@/components/studio/composer/studio-node-image-multi-angle-dock'
import {shouldHideNodeComposer} from '@/utils/studio/composer-availability'
import {useEscapeLayer} from '@/hooks/studio/use-escape-layer'
import {CanvasTooltip} from '../chrome/canvas-tooltip'
import '@/components/share/composer-send/home-composer-flow-styles'

export interface NodeAgentDockHandle {
    reserveAbove: (nodeId: string, rect: AgentDockRect | null) => void
    reposition: (nodeId: string, selectionRect: AgentDockRect, viewportRect: AgentDockRect) => void
}

export const NodeAgentDock = memo(
    forwardRef<
        NodeAgentDockHandle,
        {
            nodeId: string
            exiting: boolean
            revealBelow: (nodeId: string, offset: number) => void
        }
    >(function NodeAgentDock({nodeId, exiting, revealBelow}, ref) {
        const translate = useTranslation()
        const elementRef = useRef<HTMLDivElement>(null)
        const overlaysRef = useRef<HTMLDivElement>(null)
        const boxRef = useRef<HTMLDivElement>(null)
        const centeredSize = useRef<{key: string; width: number; height: number} | null>(null)
        const resize = useRef<{pointerId: number; x: number; y: number; width: number; height: number} | null>(null)
        const previousBox = useRef<{key: string; rect: DOMRect} | null>(null)
        const boxAnimation = useRef<Animation | null>(null)
        const wasCentered = useRef(false)
        const timelineSpaceRef = useRef<{element: HTMLElement; height: number} | null>(null)
        const reservedAboveRef = useRef<{nodeId: string; rect: AgentDockRect | null} | null>(null)
        const lastRectsRef = useRef<{
            nodeId: string
            selection: AgentDockRect
            viewport: AgentDockRect
        } | null>(null)
        const {viewportStore: flow} = useReactFlowStoreApi()
        const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
        const activeNodeIdRef = useRef(node?.id ?? null)
        activeNodeIdRef.current = node?.id ?? null
        const emotionSession = useUiStore((state) => state.emotionSession)
        const showEmotion = Boolean(node && emotionSession?.nodeId === node.id && emotionSession.phase === 'editing')
        const imageLightingNodeId = useUiStore((state) => state.imageLightingNodeId)
        const imageMultiAngleNodeId = useUiStore((state) => state.imageMultiAngleNodeId)
        const imageEditSession = useUiStore((state) => state.imageEditSession)
        const videoEditSession = useUiStore((state) => state.videoEditSession)
        const touchEditSession = useUiStore((state) => state.touchEditSession)
        const layerSplitSession = useUiStore((state) => state.layerSplitSession)
        const canvasMode = useUiStore((state) => state.canvasMode)
        const scopeKey = useUiStore((state) => state.scopeKey)
        const smartEditOpen = useSmartEdit((state) => state.scopeKey === scopeKey && Boolean(state.nodeId))
        const audioSession = useAudioEditor((state) => state.session)
        const sourceAudioEditor = Boolean(
            node &&
            audioSession?.sourceNodeId === node.id &&
            audioSession.scopeKey === scopeKey &&
            audioSession.sourceAudioUrl === node.data.mediaUrl
        )
        const audioEdit = sourceAudioEditor ? audioSession : node?.data.audioEdit
        const showAudio = Boolean(
            canvasMode === 'free' &&
            node?.data.kind === 'voice' &&
            audioEdit &&
            (sourceAudioEditor || !node.data.composerHidden)
        )
        const [flowing, setFlowing] = useState(false)
        const [expandOnly, setExpandOnly] = useState(false)
        const showLighting = Boolean(node && imageLightingNodeId === node.id && node.data.kind === 'image')
        const showMultiAngle = Boolean(node && imageMultiAngleNodeId === node.id && node.data.kind === 'image')
        const showHd = Boolean(
            node && node.data.kind === 'image' && node.data.imagePurpose === 'hd' && !node.data.mediaUrl
        )
        const showVideoHd = Boolean(
            node && node.data.kind === 'video' && node.data.videoPurpose === 'hd' && !node.data.mediaUrl
        )
        const showVideoDepth = Boolean(
            node && node.data.kind === 'video' && node.data.videoPurpose === 'depth_capture' && !node.data.mediaUrl
        )
        const dockMode = showEmotion
            ? 'emotion'
            : showAudio
              ? 'audio'
              : showVideoDepth
                ? 'videoDepth'
                : showMultiAngle
                  ? 'multiAngle'
                  : showLighting
                    ? 'lighting'
                    : showHd || showVideoHd
                      ? 'hd'
                      : 'composer'
        const hideComposer = Boolean(
            smartEditOpen ||
            node?.data.kind === 'style_library' ||
            shouldHideNodeComposer(node, dockMode, canvasMode) ||
            (emotionSession?.nodeId === node?.id && emotionSession?.phase === 'picking') ||
            (canvasMode === 'free' && node?.data.kind === 'voice' && Boolean(node.data.mediaUrl) && !showAudio) ||
            (node?.data.videoPurpose === 'depth_capture' && Boolean(node.data.mediaUrl)) ||
            (imageEditSession && imageEditSession.nodeId === node?.id) ||
            (videoEditSession && videoEditSession.nodeId === node?.id) ||
            (touchEditSession && touchEditSession.nodeId === node?.id) ||
            (layerSplitSession && layerSplitSession.nodeId === node?.id)
        )
        const presentationKey = JSON.stringify([scopeKey, node?.id, canvasMode, dockMode, hideComposer])
        const [presentation, setPresentation] = useState(() => ({
            key: presentationKey,
            centered: false,
            promptSettling: false
        }))
        if (presentation.key !== presentationKey)
            setPresentation({
                key: presentationKey,
                centered: false,
                promptSettling: false
            })
        const centerEnabled =
            canvasMode === 'free' && dockMode === 'composer' && !node?.data.flowBinding && !hideComposer
        const centered = centerEnabled && presentation.key === presentationKey && presentation.centered
        const activePresentation = useRef({key: presentationKey, centered})
        useLayoutEffect(() => {
            activePresentation.current = {key: presentationKey, centered}
        }, [centered, presentationKey])
        const setCentered = useCallback(
            (next: boolean) => {
                const active = activePresentation.current
                if (active.key !== presentationKey || active.centered === next) return
                const box = boxRef.current
                if (box && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
                    previousBox.current = {key: presentationKey, rect: box.getBoundingClientRect()}
                }
                setPresentation((current) =>
                    current.key === presentationKey
                        ? {key: presentationKey, centered: next, promptSettling: !next}
                        : current
                )
            },
            [presentationKey]
        )
        const toggleCentered = useCallback(() => setCentered(!centered), [centered, setCentered])
        const restore = useCallback(() => setCentered(false), [setCentered])
        useEscapeLayer(centered && !exiting, restore)
        const composerPresentation = useMemo(
            () =>
                centerEnabled
                    ? {
                          centered,
                          expandOnly: !centered && expandOnly,
                          toggleCentered,
                          restore,
                          getOverlayContainer: () => overlaysRef.current
                      }
                    : null,
            [centerEnabled, centered, expandOnly, restore, toggleCentered]
        )
        const dockLabel = showEmotion
            ? translate('components.canvas.node.node.agent.dock.2acb32b7')
            : showAudio
              ? translate('components.canvas.node.node.agent.dock.e46b8f1e')
              : showVideoDepth
                ? translate('components.canvas.node.node.agent.dock.488c7361')
                : showMultiAngle
                  ? translate('components.canvas.node.node.agent.dock.425ef81b')
                  : showLighting
                    ? translate('components.canvas.node.node.agent.dock.20deb78d')
                    : showHd || showVideoHd
                      ? showVideoHd
                          ? translate('components.canvas.node.node.agent.dock.cfd33c52')
                          : translate('components.canvas.node.node.agent.dock.a9b93b34')
                      : translate('components.canvas.node.node.agent.dock.df3e73ca')

        const applyPosition = useCallback(
            (nodeId: string, selectionRect: AgentDockRect, viewportRect: AgentDockRect) => {
                if (exiting || activeNodeIdRef.current !== nodeId) return
                lastRectsRef.current = {nodeId, selection: selectionRect, viewport: viewportRect}
                const element = elementRef.current
                if (!element) return
                const measured = element.getBoundingClientRect()
                const timeline = centerEnabled
                    ? element.querySelector<HTMLElement>('.video-operation-composer > .video-clip')
                    : null
                if (timelineSpaceRef.current?.element !== timeline) timelineSpaceRef.current = null
                const timelineHeight = timeline?.getBoundingClientRect().height ?? 0
                if (timeline && timelineHeight > 0) {
                    const gap = timeline.parentElement
                        ? Number.parseFloat(getComputedStyle(timeline.parentElement).rowGap) || 0
                        : 0
                    timelineSpaceRef.current = {element: timeline, height: timelineHeight + gap}
                }
                const companionHeight = timelineSpaceRef.current?.height ?? 0
                const size = resolveNodeAgentDockSize(measured, dockMode)
                const expanded = dockMode === 'composer' && Boolean(element.querySelector('.composer.is-expanded'))
                const reservedAbove = reservedAboveRef.current?.nodeId === nodeId ? reservedAboveRef.current.rect : null
                const position = centered
                    ? placeCenteredNodeComposer(
                          viewportRect,
                          centeredSize.current?.key === presentationKey ? centeredSize.current : undefined
                      )
                    : canvasMode === 'free'
                      ? dockMode === 'composer' || dockMode === 'hd' || dockMode === 'videoDepth'
                          ? placeNodeCreationDock(
                                selectionRect,
                                viewportRect,
                                expanded ? {...size, height: measured.height} : size,
                                {expanded, constrainAvailableHeight: dockMode === 'composer'}
                            )
                          : placeVisibleNodeAgentDock(selectionRect, viewportRect, size, reservedAbove)
                      : expanded
                        ? placeExpandedNodeAgentDock(selectionRect, viewportRect, measured)
                        : placeNodeAgentDock(selectionRect, viewportRect, size)
                element.style.left = `${position.left}px`
                element.style.top = `${position.top}px`
                element.style.width = `${position.width}px`
                if (centered) element.style.setProperty('--node-composer-centered-height', `${position.height}px`)
                else element.style.removeProperty('--node-composer-centered-height')
                const availableHeight =
                    'availableHeight' in position && typeof position.availableHeight === 'number'
                        ? position.availableHeight
                        : Math.max(
                              dockMode === 'composer' ? NODE_AGENT_DOCK_RESTING_HEIGHT_PX : 140,
                              viewportRect.bottom - position.top - 16
                          )
                element.style.setProperty('--node-agent-available-height', `${availableHeight}px`)
                const viewportLayout =
                    centerEnabled && !centered && 'availableHeight' in position
                        ? resolveNodeAgentDockViewportLayout(availableHeight, position.height, companionHeight)
                        : null
                const previousViewportLayout = element.dataset.viewportLayout
                if (viewportLayout) element.dataset.viewportLayout = viewportLayout
                else delete element.dataset.viewportLayout
                setExpandOnly(viewportLayout === 'expand-only')
                if (viewportLayout === 'expand-only' && previousViewportLayout !== viewportLayout) {
                    const activeElement = document.activeElement
                    if (
                        activeElement instanceof HTMLElement &&
                        (element.contains(activeElement) || overlaysRef.current?.contains(activeElement))
                    ) {
                        element
                            .querySelector<HTMLButtonElement>(
                                translate('components.canvas.node.node.agent.dock.b885d05a')
                            )
                            ?.focus({preventScroll: true})
                    }
                }
                const entering = element.dataset.anchorNodeId !== nodeId
                element.style.visibility = 'visible'
                element.style.pointerEvents = 'auto'
                element.dataset.anchorNodeId = nodeId
                element.dataset.placement = position.placement
                if (entering && canvasMode === 'free' && !centered) {
                    revealCanvasChrome(boxRef.current, position.placement)
                    if (centerEnabled) {
                        const offset = nodeDockRevealOffset(selectionRect, viewportRect)
                        if (offset > 0) revealBelow(nodeId, offset)
                    }
                }
                realignComposerPopups()
            },
            [centerEnabled, centered, dockMode, exiting, presentationKey, revealBelow, canvasMode, translate]
        )

        const emptyAspectHeight = node && isEmptyAspectNode(node.data) ? nodeDimensions(node).height : null
        const previousEmptyAspectHeight = useRef<number | null>(null)
        useLayoutEffect(() => {
            const previous = previousEmptyAspectHeight.current
            previousEmptyAspectHeight.current = emptyAspectHeight
            const rects = lastRectsRef.current
            if (
                previous == null ||
                emptyAspectHeight == null ||
                emptyAspectHeight <= previous ||
                !centerEnabled ||
                centered ||
                exiting ||
                rects?.nodeId !== nodeId
            )
                return
            const height = emptyAspectHeight * flow.getState().transform[2]
            const selection = {...rects.selection, height, bottom: rects.selection.top + height}
            const offset = nodeDockRevealOffset(selection, rects.viewport)
            if (offset > 0) revealBelow(nodeId, offset)
        }, [centerEnabled, centered, emptyAspectHeight, exiting, flow, nodeId, revealBelow])

        const resizeCentered = (width: number, height: number) => {
            const last = lastRectsRef.current
            if (!centered || !last || last.nodeId !== node?.id) return
            const size = placeCenteredNodeComposer(last.viewport, {width, height})
            centeredSize.current = {key: presentationKey, width: size.width, height: size.height}
            applyPosition(last.nodeId, last.selection, last.viewport)
        }

        const startResize = (event: ReactPointerEvent<HTMLButtonElement>) => {
            const dock = elementRef.current
            if (!dock || event.button !== 0 || !event.isPrimary) return
            event.preventDefault()
            boxAnimation.current?.finish()
            const {width, height} = dock.getBoundingClientRect()
            resize.current = {pointerId: event.pointerId, x: event.clientX, y: event.clientY, width, height}
            event.currentTarget.setPointerCapture(event.pointerId)
        }

        const moveResize = (event: ReactPointerEvent<HTMLButtonElement>) => {
            const start = resize.current
            if (start?.pointerId !== event.pointerId) return
            resizeCentered(start.width + 2 * (event.clientX - start.x), start.height + 2 * (event.clientY - start.y))
        }

        const stopResize = (event: ReactPointerEvent<HTMLButtonElement>) => {
            if (resize.current?.pointerId === event.pointerId) resize.current = null
        }

        const resizeWithKeyboard = (event: KeyboardEvent<HTMLButtonElement>) => {
            const dock = elementRef.current
            if (!dock || !['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(event.key)) return
            event.preventDefault()
            const {width, height} = dock.getBoundingClientRect()
            const step = event.shiftKey ? 32 : 12
            resizeCentered(
                width + (event.key === 'ArrowRight' ? step : event.key === 'ArrowLeft' ? -step : 0),
                height + (event.key === 'ArrowDown' ? step : event.key === 'ArrowUp' ? -step : 0)
            )
        }

        useImperativeHandle(
            ref,
            () => ({
                reserveAbove(nodeId, rect) {
                    reservedAboveRef.current = {nodeId, rect}
                    const last = lastRectsRef.current
                    if (last?.nodeId === nodeId) applyPosition(nodeId, last.selection, last.viewport)
                },
                reposition(nodeId, selectionRect, viewportRect) {
                    applyPosition(nodeId, selectionRect, viewportRect)
                }
            }),
            [applyPosition]
        )

        useLayoutEffect(() => {
            const element = elementRef.current
            if (!element) return
            if (element.dataset.anchorNodeId === node?.id) return
            lastRectsRef.current = null
            element.style.visibility = 'hidden'
            element.style.pointerEvents = 'none'
            delete element.dataset.anchorNodeId
        }, [node?.id])

        useLayoutEffect(() => {
            const element = elementRef.current
            if (centered || !element || typeof ResizeObserver === 'undefined') return
            const observer = new ResizeObserver(() => {
                const last = lastRectsRef.current
                if (!last) return
                applyPosition(last.nodeId, last.selection, last.viewport)
            })
            observer.observe(element)
            return () => observer.disconnect()
        }, [applyPosition, centered, hideComposer, node?.id])

        useLayoutEffect(() => {
            const last = lastRectsRef.current
            if (!last) return
            applyPosition(last.nodeId, last.selection, last.viewport)
        }, [applyPosition])

        useLayoutEffect(() => {
            const box = boxRef.current
            const dock = elementRef.current
            const previous = previousBox.current
            previousBox.current = null
            if (!box || !dock || previous?.key !== presentationKey || typeof box.animate !== 'function') return
            const from = previous.rect
            const to = box.getBoundingClientRect()
            if (!from.width || !from.height || !to.width || !to.height) return

            const animation = box.animate(
                [
                    {
                        transform: `translate(${from.left - to.left}px, ${from.top - to.top}px) scale(${from.width / to.width}, ${from.height / to.height})`
                    },
                    {transform: 'none'}
                ],
                {duration: centered ? 280 : 240, easing: 'cubic-bezier(.2, .75, .25, 1)'}
            )
            boxAnimation.current = animation
            dock.dataset.presentationMoving = 'true'
            const finish = () => {
                if (boxAnimation.current !== animation) return
                boxAnimation.current = null
                delete dock.dataset.presentationMoving
                realignComposerPopups()
            }
            animation.onfinish = finish
            return () => {
                animation.cancel()
                finish()
            }
        }, [centered, presentationKey])

        useLayoutEffect(() => {
            if (!presentation.promptSettling) return
            const frame = requestAnimationFrame(() => {
                setPresentation((current) => (current.promptSettling ? {...current, promptSettling: false} : current))
            })
            return () => cancelAnimationFrame(frame)
        }, [presentation.promptSettling])

        useLayoutEffect(() => {
            const element = elementRef.current
            if (exiting) return
            if (centered)
                element?.querySelector<HTMLElement>('[contenteditable="true"], textarea')?.focus({preventScroll: true})
            else if (
                wasCentered.current &&
                (element?.contains(document.activeElement) || document.activeElement === document.body)
            ) {
                element
                    ?.querySelector<HTMLElement>(translate('components.canvas.node.node.agent.dock.b885d05a'))
                    ?.focus({preventScroll: true})
            }
            wasCentered.current = centered
        }, [centered, exiting])

        useEffect(() => {
            if (!centered || hideComposer || exiting) return
            const outside = (event: PointerEvent) => {
                if (
                    !(event.target instanceof Node) ||
                    elementRef.current?.contains(event.target) ||
                    overlaysRef.current?.contains(event.target)
                )
                    return
                if (
                    event.target instanceof Element &&
                    (event.target.closest('.style-browser-shell') ||
                        event.target.closest('.ant-modal-wrap')?.querySelector('.style-browser-shell'))
                )
                    return
                restore()
            }
            document.addEventListener('pointerdown', outside, true)
            return () => document.removeEventListener('pointerdown', outside, true)
        }, [centered, exiting, hideComposer, restore])

        const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
            event.stopPropagation()
            if (!centered || event.defaultPrevented || event.nativeEvent.isComposing) return
            if (event.key !== 'Tab') return
            const selector =
                'button:not(:disabled), input:not(:disabled), textarea:not(:disabled), [contenteditable="true"], [tabindex]:not([tabindex="-1"])'
            const controls = [elementRef.current, overlaysRef.current]
                .flatMap((root) => (root ? Array.from(root.querySelectorAll<HTMLElement>(selector)) : []))
                .filter(
                    (element) =>
                        element.tabIndex >= 0 &&
                        element.getClientRects().length > 0 &&
                        getComputedStyle(element).visibility !== 'hidden'
                )
            const current = document.activeElement
            if (!controls.length) return
            if ((event.shiftKey && current === controls[0]) || (!event.shiftKey && current === controls.at(-1))) {
                event.preventDefault()
                ;(event.shiftKey ? controls.at(-1) : controls[0])?.focus()
            }
        }

        if (!node || hideComposer) return null
        return (
            <StudioComposerPresentationContext.Provider value={composerPresentation}>
                <div
                    ref={overlaysRef}
                    className="node-composer-overlays"
                    inert={exiting}
                    hidden={exiting}
                    data-node-composer-overlays={node.id}
                    onKeyDown={handleKeyDown}
                />
                {centerEnabled ? (
                    <div
                        className={`node-composer-backdrop${centered && !exiting ? ' is-visible' : ''}`}
                        aria-hidden="true"
                        onPointerDown={(event) => {
                            event.preventDefault()
                            event.stopPropagation()
                            restore()
                        }}
                    />
                ) : null}
                <div
                    ref={elementRef}
                    className={`node-agent-dock node-agent-dock--${canvasMode}${centered ? ' is-centered' : ''}${presentation.promptSettling ? ' is-prompt-settling' : ''}${showLighting ? ' node-agent-dock--lighting' : ''}${showMultiAngle ? ' node-agent-dock--multi-angle' : ''}${showHd || showVideoHd ? ' node-agent-dock--hd' : ''} nodrag nowheel`}
                    role={centered ? 'dialog' : 'form'}
                    aria-modal={(centered && !exiting) || undefined}
                    aria-hidden={exiting || undefined}
                    inert={exiting}
                    data-canvas-exiting={exiting ? '' : undefined}
                    aria-label={dockLabel}
                    style={{left: -9999, top: 0, visibility: 'hidden', pointerEvents: 'none'}}
                    onPointerDown={(event) => event.stopPropagation()}
                    onKeyDownCapture={(event) => {
                        if (
                            !centered ||
                            event.key !== 'Escape' ||
                            event.nativeEvent.isComposing ||
                            !(event.target instanceof HTMLElement) ||
                            !event.target.closest('[contenteditable="true"]')
                        )
                            return
                        const popupOpen = Array.from(
                            overlaysRef.current?.querySelectorAll<HTMLElement>(
                                '[role="dialog"], [role="menu"], .ant-popover, .ant-dropdown, .mention-panel'
                            ) ?? []
                        ).some(
                            (popup) =>
                                popup.getClientRects().length > 0 && getComputedStyle(popup).visibility !== 'hidden'
                        )
                        if (popupOpen) return
                        event.preventDefault()
                        event.stopPropagation()
                        restore()
                    }}
                    onKeyDown={handleKeyDown}
                >
                    <div
                        ref={boxRef}
                        className={`home-composer-flow home-composer-flow--dialog node-agent-dock__box${showEmotion ? ' node-agent-dock__box--emotion' : ''}${showAudio ? ' node-agent-dock__box--audio' : ''}${showLighting ? ' node-agent-dock__box--lighting' : ''}${showMultiAngle ? ' node-agent-dock__box--multi-angle' : ''}${showHd || showVideoHd ? ' node-agent-dock__box--hd' : ''}${flowing ? ' is-flowing' : ''}`}
                        onMouseEnter={() => setFlowing(true)}
                        onMouseLeave={() => setFlowing(false)}
                    >
                        {showEmotion && emotionSession ? (
                            <StudioNodeImageEmotionDock key={emotionSession.id} node={node} session={emotionSession} />
                        ) : showAudio && audioEdit ? (
                            <StudioAudioEditPanel node={node} edit={audioEdit} sourceEditor={sourceAudioEditor} />
                        ) : showVideoDepth ? (
                            <StudioVideoDepthPanel key={node.id} node={node} />
                        ) : showMultiAngle ? (
                            <StudioNodeImageMultiAngleDock key={node.id} node={node} />
                        ) : showLighting ? (
                            <StudioNodeImageLightingDock key={node.id} node={node} />
                        ) : showHd ? (
                            <StudioImageHdPanel key={node.id} node={node} />
                        ) : showVideoHd ? (
                            <StudioVideoHdPanel key={node.id} node={node} />
                        ) : (
                            <StudioNodeComposer key={node.id} node={node} />
                        )}
                    </div>
                    {centered ? (
                        <CanvasTooltip
                            title={translate('components.canvas.node.node.agent.dock.f30bc950')}
                            placement="top"
                        >
                            <span className="node-agent-dock__resize-trigger">
                                <button
                                    type="button"
                                    className="node-agent-dock__resize"
                                    aria-label={translate('components.canvas.node.node.agent.dock.c41f3e54')}
                                    onPointerDown={startResize}
                                    onPointerMove={moveResize}
                                    onPointerUp={stopResize}
                                    onPointerCancel={stopResize}
                                    onLostPointerCapture={stopResize}
                                    onKeyDown={resizeWithKeyboard}
                                />
                            </span>
                        </CanvasTooltip>
                    ) : null}
                </div>
            </StudioComposerPresentationContext.Provider>
        )
    })
)
