'use client'

import {useTranslation} from '@/locales'
import {nodeVisualElement} from '@/utils/studio/node-visual-bounds'

import {usePanelReplacement} from '@/hooks/studio/use-panel-presence'
import {EditorSourceGuard} from './editor-source-guard'
import {editorSessionKey} from '@/utils/studio/editor-source'

import {
    canvasAssistantPointerSelection,
    publishCanvasAssistantReferenceSelection
} from '@/utils/studio/canvas-assistant-reference-selection'

import {deleteReason} from '@/utils/studio/delete-policy'

import {useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react'
import {message, Modal} from 'antd'
import {CloseOutlined, SelectOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {
    Background,
    BackgroundVariant,
    type Connection,
    ConnectionMode,
    type EdgeMouseHandler,
    type EdgeTypes,
    type FinalConnectionState,
    MiniMap,
    type NodeChange,
    NodeChangeset,
    type NodeMouseHandler,
    type NodeTypes,
    type OnConnectEnd,
    type OnConnectStart,
    type OnMove,
    type OnMoveEnd,
    type OnNodeDrag,
    PanOnScrollMode,
    type ProOptions,
    ReactFlow,
    ReactFlowProvider,
    type SelectionDragHandler,
    SelectionMode,
    useReactFlow,
    useReactFlowStoreApi,
    type Viewport,
    type XYPosition
} from '@xyflow/react'
import {STUDIO_NODE_META, STUDIO_TEMPLATES} from '@/utils/studio/catalog'
import {resolveStudioCanvasTemplate, type StudioCanvasEmptyShortcutAction} from '@/utils/studio/canvas-empty-guide'
import {useUiStore} from '@/stores/canvas/ui'
import {filterSmartEditPersistentChanges} from '@/stores/canvas/smart-edit'
import {useGridStoryboardDragStore} from '@/stores/canvas/grid-storyboard-drag'
import type {CanvasNode, FlowEdge, FlowNode, Group, NodeKind} from '@/types'
import {filterFlowCanvasVisibleNodes} from '@/utils/studio/flow-canvas-projection'
import {canvasEdgeColor} from './edge/edge-color'
import {CanvasControls} from './chrome/canvas-controls'
import {CanvasLabels} from './node/node-labels'
import {CanvasEmptyGuide} from './chrome/canvas-empty-guide'
import {CanvasToolbar} from './chrome/canvas-toolbar'
import {GroupCard} from './group/group-card'
import {EnergyConnectionLine, EnergyEdge} from './edge/energy-edge'
import {EdgeAnimationProvider, useEdgeAnimationViewport} from './edge/edge-animation-layer'
import {PendingConnectionLine} from './edge/pending-connection-line'
import {SelectionConnection, type SelectionConnectionHandle} from './edge/selection-connection'
import {
    CONNECTION_HANDLE_OUTSET_PX,
    CONNECTION_HANDLE_SIZE_PX,
    CONNECTION_HANDLE_ZONE_PX,
    CONNECTION_RADIUS_PX
} from '@/utils/studio/connection-handle'
import {OverlayActiveContext} from '@/hooks/studio/use-escape-layer'
import {NodeAgentDock, type NodeAgentDockHandle} from './node/node-agent-dock'
import {useAudioEditor} from '@/stores/canvas/audio-editor'
import {NodeCard} from './node/node-card'
import {NodeContextMenu} from './node/node-context-menu'
import {PaneContextMenu} from './chrome/pane-context-menu'
import {SelectionToolbar, type SelectionToolbarHandle} from './chrome/selection-toolbar'
import {GroupToolbar, type GroupToolbarHandle} from './group/group-toolbar'
import {NodeMediaToolbar, type NodeMediaToolbarHandle} from './node/node-media-toolbar'
import {NodeEmptyNextSteps, type NodeEmptyNextStepsHandle} from './node/node-empty-next-steps'
import {TextEditingToolbar, type TextEditingToolbarHandle} from './node/text/text-editing-toolbar'
import {GridStoryboardToolbar, type GridStoryboardToolbarHandle} from './node/grid-storyboard/grid-storyboard-toolbar'
import {ImageEditDock, type ImageEditDockHandle} from './node/image/image-edit-dock'
import {VideoEditDock, type VideoEditDockHandle} from './node/video/video-edit-dock'
import {VideoClipDock, type VideoClipDockHandle} from './node/video/video-clip-dock'
import {TouchEditDock, type TouchEditDockHandle} from './node/touch-edit/touch-edit-dock'
import {LayerSplitChrome, type LayerSplitChromeHandle} from './node/image/layer-split/layer-split-chrome'
import {CanvasLayerSplitRecovery} from './node/image/layer-split/canvas-layer-split-recovery'
import {LayerComposeChrome, type LayerComposeChromeHandle} from './node/image/layer-split/layer-compose-chrome'
import {isGridStoryboardNode} from '@/utils/studio/image-node'
import {findGroupBySelection, resolveSelectionChrome} from '@/utils/studio/selection-chrome'
import {
    type AgentDockRect,
    measureNodesInCanvas,
    NODE_AGENT_DOCK_GAP_PX,
    NODE_AGENT_DOCK_RESTING_HEIGHT_PX
} from '@/utils/studio/node-agent-dock-layout'
import {centerNodeAtPoint} from '@/utils/studio/node-placement'
import {measureImageEditBoundsInCanvas, measureNodePreviewInCanvas} from '@/utils/studio/image-mask-overlay-layout'
import {
    isEmptyAspectNode,
    NODE_DEFAULT_DIMENSIONS,
    nodeDimensions,
    nodeLod,
    type NodeLod,
    shouldUseCanvasLod
} from '@/utils/studio/node-lod'
import {selectionRectFromWorldNode} from '@/utils/studio/node-media-toolbar'
import {requestTextEditorFocus} from '@/utils/studio/text-editor-events'
import {createFlowNodeProjector} from '@/utils/studio/prepare-flow-nodes'
import {revokeObjectUrl} from '@/utils/object-url'
import {beginOperationRun, isOperationRunCurrent} from '@/utils/studio/operation-run'
import {apiErrorMessage} from '@/utils/api-error'
import {CanvasLodLayer, type CanvasLodLayerHandle} from './canvas-lod-layer'
import {FreeDotGrid, type FreeDotGridHandle} from './grid/free-dot-grid'
import {cancelOverlayFrame, scheduleOverlayFrame} from '@/utils/studio/schedule-overlay-frame'
import {realignComposerPopups} from '@/utils/studio/composer-popup-align'
import {defaultZoneByKind} from '@/utils/studio/node-kind'
import {isPaneAddableKind} from '@/utils/studio/pane-menu'
import {
    CANVAS_PAN_KEY,
    CANVAS_SELECTION_KEY,
    CANVAS_ZOOM_KEY,
    resolveCanvasShortcut
} from '@/utils/studio/canvas-shortcuts'
import {
    allowedConnectionKinds,
    connectedVideoDisabledReason,
    manualNodeConnectionDisabledReason
} from '@/utils/studio/library-link'
import {createConnectionTargetMotion} from '@/utils/studio/connection-target-motion'
import {type AlignmentRect, boundsOfRects, findAlignment} from '@/utils/studio/alignment'
import {referencePickDisabledReason} from '@/utils/studio/reference-picker'
import {createRecommendationEdges} from '@/utils/studio/flow-recommendations'
import {isNodeConnected, isNodeEmptyActionTarget} from '@/utils/studio/node-empty-actions'
import {useStudioStoryScriptAgent} from '@/components/studio/studio-story-script-agent-provider'
import {
    canvasWorldNodes,
    centerNodeForTool,
    findNodeAtCanvasPosition,
    focusCanvasNodeInViewport
} from '@/utils/studio/canvas-focus'
import {
    canvasDropKindToNodeKind,
    canvasFileImportBlockedReason,
    importCanvasDropFile,
    isCanvasExternalFileDrag,
    resolveCanvasDropFileKind
} from '@/utils/studio/canvas-file-drop'
import {getMaskOverlay} from '@/utils/studio/mask-overlay-registry'
import {undoTouchEditSession} from '@/utils/studio/touch-edit-session-model'
import {redoLayerSplitSession, undoLayerSplitSession} from '@/utils/studio/layer-split'
import {
    redoVideoSubtitleSelection,
    resetVideoSubtitleSelection,
    undoVideoSubtitleSelection
} from '@/utils/studio/video-subtitle-selection'
import {CANVAS_MAX_ZOOM, CANVAS_MIN_ZOOM, useCanvasWheelZoom} from '@/hooks/studio/use-canvas-wheel-zoom'
import {setMediaViewportMoving} from '@/hooks/studio/use-media-in-view'
import {useTheme} from '@/styles/antd-style'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {
    gridStoryboardContainsCanvasPoint,
    resolveGridStoryboardReturnTarget
} from '@/utils/studio/grid-storyboard-transfer'

const nodeTypes: NodeTypes = {
    node: NodeCard,
    group: GroupCard
}
const edgeTypes: EdgeTypes = {
    energy: EnergyEdge
}
const proOptions: ProOptions = {hideAttribution: true}

interface FloatingMenuState {
    client: XYPosition
    flow: XYPosition
    sourceId?: string
    connectionRole?: 'source' | 'target'
    anchorClient?: XYPosition
    mode: 'full' | 'add-only'
}

interface ContextMenuState {
    client: XYPosition
    nodeId: string
}

const FREE_CANVAS_CULLING_THRESHOLD = 64
const EMPTY_FLOW_NODES: FlowNode[] = []
const EMPTY_FLOW_EDGES: FlowEdge[] = []

function CanvasInner({
    onSave,
    readOnly = false
}: {
    onSave?: () => void | Promise<void> | undefined
    readOnly?: boolean
}) {
    const translate = useTranslation()
    const {isDarkMode} = useTheme()
    const canvasRuntime = useCanvasProjectRuntime()
    const nodes = useUiStore((state) => state.nodes)
    const edges = useUiStore((state) => state.edges)
    const groups = useUiStore((state) => state.groups)
    const viewport = useUiStore((state) => state.viewport)
    const nodeFilter = useUiStore((state) => state.nodeFilter)
    const edgeKind = useUiStore((state) => state.edgeKind)
    const canvasTool = useUiStore((state) => state.canvasTool)
    const miniMapOpen = useUiStore((state) => state.miniMapOpen)
    const hideEdges = useUiStore((state) => state.hideEdges)
    const gridSnapEnabled = useUiStore((state) => state.gridSnapEnabled)
    const canvasMode = useUiStore((state) => state.canvasMode)
    const chromeScope = useUiStore((state) => state.scopeKey)
    const referencePicker = useUiStore((state) => state.referencePicker)
    const selectedNodeIds = useUiStore((state) => state.selectedNodeIds)
    const imageEditSession = useUiStore((state) => state.imageEditSession)
    const emotionChromeKey = useUiStore((state) => {
        const session = state.emotionSession
        return session ? `${session.id}:${session.phase}:${session.manualMode}:${session.detectionStatus}` : ''
    })
    const videoEditSession = useUiStore((state) => state.videoEditSession)
    const videoClipSession = useUiStore((state) => state.videoClipSession)
    const touchEditSession = useUiStore((state) => state.touchEditSession)
    const layerSplitSession = useUiStore((state) => state.layerSplitSession)
    const activeNodeId = useUiStore((state) => state.activeNodeId)
    const layerComposeActive = Boolean(
        !layerSplitSession &&
        activeNodeId &&
        (() => {
            const active = nodes.find((item) => item.id === activeNodeId)
            return active?.data.imagePurpose === 'layer_separation' && Boolean(active.data.layerSeparation)
        })()
    )
    const expandZoomLocked =
        imageEditSession?.mode === 'expand' ||
        imageEditSession?.mode === 'erase' ||
        imageEditSession?.mode === 'repaint' ||
        imageEditSession?.mode === 'grid' ||
        Boolean(videoEditSession) ||
        Boolean(videoClipSession) ||
        Boolean(touchEditSession) ||
        Boolean(layerSplitSession) ||
        layerComposeActive
    const historyPast = useUiStore((state) => state.historyPast)
    const saveStatus = useUiStore((state) => state.saveStatus)
    const addNode = useUiStore((state) => state.addNode)
    const addConnection = useUiStore((state) => state.addUserConnection)
    const addUserNode = useUiStore((state) => state.addUserNode)
    const onNodesChange = useUiStore((state) => state.applyNodeChanges)
    const commitNodePositions = useUiStore((state) => state.commitNodePositions)
    const onEdgesChange = useUiStore((state) => state.applyEdgeChanges)
    const beginGraphTransaction = useUiStore((state) => state.beginGraphTransaction)
    const commitGraphTransaction = useUiStore((state) => state.commitGraphTransaction)
    const insertNodeIntoGridStoryboard = useUiStore((state) => state.insertNodeIntoGridStoryboard)
    const selectNodes = useUiStore((state) => state.selectNodes)
    const cancelReferencePick = useUiStore((state) => state.cancelReferencePick)
    const completeReferencePick = useUiStore((state) => state.completeReferencePick)
    const clearSelection = useUiStore((state) => state.clearSelection)
    const duplicateNodes = useUiStore((state) => state.duplicateNodes)
    const deleteNodes = useUiStore((state) => state.deleteNodes)
    const deleteEdges = useUiStore((state) => state.deleteEdges)
    const undo = useUiStore((state) => state.undo)
    const redo = useUiStore((state) => state.redo)
    const setEdgeKind = useUiStore((state) => state.setEdgeKind)
    const setViewport = useUiStore((state) => state.setViewport)
    const applyTemplate = useUiStore((state) => state.applyTemplate)
    const setRightCollapsed = useUiStore((state) => state.setRightCollapsed)
    const flowAgent = useStudioStoryScriptAgent()?.agent
    const moveGroup = useUiStore((state) => state.moveGroup)
    const {
        screenToFlowPosition,
        getViewport,
        getInternalNode,
        fitBounds,
        setCenter,
        zoomIn,
        zoomOut,
        setViewport: setFlowViewport
    } = useReactFlow()
    const revealAgentDockBelow = useCallback(
        (nodeId: string, offset: number) => {
            const initial = getViewport()
            window.requestAnimationFrame(() => {
                const state = useUiStore.getState()
                const current = getViewport()
                if (
                    state.scopeKey !== chromeScope ||
                    state.activeNodeId !== nodeId ||
                    current.x !== initial.x ||
                    current.y !== initial.y ||
                    current.zoom !== initial.zoom
                )
                    return
                const duration = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 180
                void setFlowViewport({...current, y: current.y - Math.ceil(offset)}, {duration})
            })
        },
        [chromeScope, getViewport, setFlowViewport]
    )
    const canvasRef = useRef<HTMLDivElement>(null)
    const {connectionStore, optionsStore, viewportStore} = useReactFlowStoreApi()
    useLayoutEffect(() => {
        const canvas = canvasRef.current
        if (!canvas) return
        canvas.style.setProperty('--connection-handle-size', `${CONNECTION_HANDLE_SIZE_PX}px`)
        canvas.style.setProperty('--connection-handle-outset', `${CONNECTION_HANDLE_OUTSET_PX}px`)
        canvas.style.setProperty('--connection-handle-zone', `${CONNECTION_HANDLE_ZONE_PX}px`)

        function applyZoom(zoom: number) {
            canvas?.style.setProperty('--connection-inverse-zoom', String(1 / zoom))
        }

        applyZoom(viewportStore.getState().transform[2])
        return viewportStore.subscribe((state, prev) => {
            if (state.transform[2] !== prev.transform[2]) applyZoom(state.transform[2])
        })
    }, [viewportStore, canvasMode])
    const connectionMotionRef = useRef<ReturnType<typeof createConnectionTargetMotion> | null>(null)
    const fileInputRef = useRef<HTMLInputElement>(null)
    const uploadFlowRef = useRef<XYPosition>({x: 80, y: 80})
    const fileImportsRef = useRef(new Set<string>())
    const canvasRectRef = useRef<ReturnType<typeof rectFromDom> | null>(null)
    const agentDockRef = useRef<NodeAgentDockHandle>(null)
    const audioEditorKey = useAudioEditor((state) =>
        state.session ? `${state.session.scopeKey}:${state.session.sourceNodeId}:${state.session.operation}` : ''
    )
    const selectionConnectionRef = useRef<SelectionConnectionHandle>(null)
    const selectionToolbarRef = useRef<SelectionToolbarHandle>(null)
    const groupToolbarRef = useRef<GroupToolbarHandle>(null)
    const mediaToolbarRef = useRef<NodeMediaToolbarHandle>(null)
    const reserveMediaToolbarBounds = useCallback((nodeId: string, rect: AgentDockRect | null) => {
        agentDockRef.current?.reserveAbove(nodeId, rect)
    }, [])
    const emptyNextStepsRef = useRef<NodeEmptyNextStepsHandle>(null)
    const textEditingToolbarRef = useRef<TextEditingToolbarHandle>(null)
    const gridStoryboardToolbarRef = useRef<GridStoryboardToolbarHandle>(null)
    const imageEditDockRef = useRef<ImageEditDockHandle>(null)
    const videoEditDockRef = useRef<VideoEditDockHandle>(null)
    const videoClipDockRef = useRef<VideoClipDockHandle>(null)
    const touchEditDockRef = useRef<TouchEditDockHandle>(null)
    const layerSplitChromeRef = useRef<LayerSplitChromeHandle>(null)
    const layerComposeChromeRef = useRef<LayerComposeChromeHandle>(null)
    const draggingRef = useRef(false)
    const boxSelectingRef = useRef(false)
    const marqueeSelectedNodeIdsRef = useRef<Set<string>>(new Set())
    const resizingRef = useRef(false)
    const dragOverlayNodesRef = useRef<FlowNode[] | null>(null)
    const overlayFrameRef = useRef<number | null>(null)
    const emptyActionsLeaveTimerRef = useRef<number | null>(null)
    const emptyActionsPointerRef = useRef({x: 0, y: 0})
    const setEdgeViewportMoving = useEdgeAnimationViewport()
    const lodLayerRef = useRef<CanvasLodLayerHandle>(null)
    const dotGridRef = useRef<FreeDotGridHandle>(null)
    const wheelViewportRef = useRef<Viewport | null>(null)
    const initialLodActive = canvasMode === 'flow' && shouldUseCanvasLod(nodes.length, viewport.zoom)
    const initialReactLod = canvasMode === 'free' ? 'full' : nodeLod(viewport.zoom)
    const reactLodRef = useRef<NodeLod>(initialReactLod)
    const liveViewportRef = useRef(viewport)
    const copiedNodeIdsRef = useRef<string[]>([])
    const snappedWorldPositionsRef = useRef<Array<{id: string; position: XYPosition}> | null>(null)
    const alignmentCandidatesRef = useRef<AlignmentRect[]>([])
    const [floatingMenu, setFloatingMenu] = useState<FloatingMenuState | null>(null)
    const [contextMenu, setContextMenu] = useState<ContextMenuState | null>(null)
    const [lodActive, setLodActive] = useState(initialLodActive)
    const [reactLod, setReactLod] = useState<NodeLod>(initialReactLod)
    const [spacePanning, setSpacePanning] = useState(false)
    const [boxSelecting, setBoxSelecting] = useState(false)
    const [canPaste, setCanPaste] = useState(false)
    const [hoveredNodeId, setHoveredNodeId] = useState<string | null>(null)
    const [hoveredEmptyActionNodeId, setHoveredEmptyActionNodeId] = useState<string | null>(null)
    const [revealedEmptyActionNodeId, setRevealedEmptyActionNodeId] = useState<string | null>(null)
    const [alignmentGuides, setAlignmentGuides] = useState<{
        vertical: number[]
        horizontal: number[]
    } | null>(null)
    const [activeTextEditorId, setActiveTextEditorId] = useState<string | null>(null)
    const highlightRefNodeId = nodes.find((node) => node.id === activeNodeId)?.data.highlightRefNodeId

    useEffect(
        () => () => {
            if (emptyActionsLeaveTimerRef.current !== null) {
                window.clearTimeout(emptyActionsLeaveTimerRef.current)
            }
        },
        []
    )

    useEffect(() => {
        if (!canvasRef.current) return
        const motion = createConnectionTargetMotion(canvasRef.current)
        connectionMotionRef.current = motion
        return () => {
            motion.stop()
            connectionMotionRef.current = null
        }
    }, [])

    const flowVisibleNodes = useMemo(
        () => (canvasMode === 'flow' ? filterFlowCanvasVisibleNodes(nodes) : nodes),
        [nodes, canvasMode]
    )

    const cullFreeCanvas = canvasMode === 'free' && nodes.length > FREE_CANVAS_CULLING_THRESHOLD
    const projectFlowNodes = useMemo(() => createFlowNodeProjector(cullFreeCanvas), [cullFreeCanvas])
    const {nodes: preparedNodes, visibleNodeIds} = useMemo(
        () => projectFlowNodes(flowVisibleNodes, groups, nodeFilter, reactLod, highlightRefNodeId, selectedNodeIds),
        [flowVisibleNodes, groups, highlightRefNodeId, nodeFilter, projectFlowNodes, reactLod, selectedNodeIds]
    )
    const [visibleNodes, setVisibleNodes] = useState<FlowNode[]>(preparedNodes)
    const previousProjectionRef = useRef(preparedNodes)
    const accessSafeNodes = useMemo(
        () =>
            readOnly
                ? visibleNodes.map((node) => ({
                      ...node,
                      draggable: false,
                      connectable: false,
                      deletable: false
                  }))
                : visibleNodes,
        [readOnly, visibleNodes]
    )

    useEffect(() => {
        if (draggingRef.current || boxSelectingRef.current || resizingRef.current) return
        const previousProjection = new Map(previousProjectionRef.current.map((node) => [node.id, node]))
        previousProjectionRef.current = preparedNodes
        setVisibleNodes((current) => {
            if (canvasMode !== 'free') return preparedNodes
            const previous = new Map(current.map((node) => [node.id, node]))
            return preparedNodes.map((node) => {
                const live = previous.get(node.id)
                if (!live?.measured || live.type !== node.type) return node
                if (
                    previousProjection.get(node.id) === node &&
                    live.selected === node.selected &&
                    live.position.x === node.position.x &&
                    live.position.y === node.position.y
                )
                    return live
                return {...node, measured: live.measured, handles: live.handles ?? node.handles}
            })
        })
    }, [preparedNodes, canvasMode])

    useEffect(() => {
        const onGroupResize = (event: Event) => {
            const detail = (
                event as CustomEvent<{
                    active?: boolean
                    groupId?: string
                    frame?: {position: {x: number; y: number}; width: number; height: number}
                }>
            ).detail
            const active = Boolean(detail?.active)
            resizingRef.current = active
            if (!active || !detail?.groupId || !detail.frame) return
            const {groupId, frame} = detail
            setVisibleNodes((current) =>
                current.map((node) => {
                    if (node.id !== groupId || node.type !== 'group') return node
                    return {
                        ...node,
                        position: frame.position,
                        width: frame.width,
                        height: frame.height,
                        style: {...node.style, width: frame.width, height: frame.height}
                    }
                })
            )
        }
        window.addEventListener('canvas:group-resize', onGroupResize)
        return () => window.removeEventListener('canvas:group-resize', onGroupResize)
    }, [])

    const overviewNodes = useMemo(() => canvasWorldNodes(nodes, groups), [groups, nodes])
    const updateCanvasOverview = useCallback(
        (viewport: Viewport) => {
            setLodActive(canvasMode === 'flow' && shouldUseCanvasLod(nodes.length, viewport.zoom))
        },
        [nodes.length, canvasMode]
    )

    useEffect(() => {
        updateCanvasOverview(liveViewportRef.current)
    }, [updateCanvasOverview])

    const visibleEdges = useMemo(() => {
        const focusedIds = highlightRefNodeId ? [...new Set([...selectedNodeIds, highlightRefNodeId])] : selectedNodeIds
        return prepareVisibleEdges(edges, visibleNodeIds, focusedIds, canvasMode === 'free')
    }, [edges, highlightRefNodeId, selectedNodeIds, canvasMode, visibleNodeIds])
    const recommendationEdges = useMemo(
        () =>
            createRecommendationEdges({
                sourceId: canvasMode === 'flow' ? hoveredNodeId : null,
                nodes: preparedNodes.filter(
                    (node): node is CanvasNode => node.type === 'node' && visibleNodeIds.has(node.id)
                ),
                edges
            }),
        [edges, hoveredNodeId, preparedNodes, canvasMode, visibleNodeIds]
    )
    const renderedEdges = useMemo(() => {
        if (hideEdges) return []
        return recommendationEdges.length ? [...visibleEdges, ...recommendationEdges] : visibleEdges
    }, [hideEdges, recommendationEdges, visibleEdges])
    const readonlySafeEdges = useMemo(
        () =>
            readOnly ? renderedEdges.map((edge) => ({...edge, deletable: false, reconnectable: false})) : renderedEdges,
        [readOnly, renderedEdges]
    )

    const selectedBusinessNodes = useMemo(() => {
        const selected = new Set(selectedNodeIds)
        return nodes.filter((node) => selected.has(node.id))
    }, [nodes, selectedNodeIds])
    const selectedGroup = useMemo(() => findGroupBySelection(groups, selectedNodeIds), [groups, selectedNodeIds])
    const agentDockAnchorNodeId =
        selectedBusinessNodes.length === 1 && selectedBusinessNodes[0].id === activeNodeId ? activeNodeId : null
    const selfWritingTextSelected =
        selectedBusinessNodes.length === 1 &&
        selectedBusinessNodes[0].data.kind === 'text' &&
        Boolean(selectedBusinessNodes[0].data.textEditingEnabled)
    const emptyActionNode = useMemo(() => {
        if (canvasMode !== 'free' || readOnly || lodActive) return undefined
        const hovered = nodes.find((node) => node.id === hoveredEmptyActionNodeId)
        if (hovered && isNodeEmptyActionTarget(hovered.data, isNodeConnected(edges, hovered.id))) return hovered
        if (selectedBusinessNodes.length !== 1 || selectedBusinessNodes[0].id !== revealedEmptyActionNodeId) {
            return undefined
        }
        const selected = selectedBusinessNodes[0]
        return isNodeEmptyActionTarget(selected.data, isNodeConnected(edges, selected.id)) ? selected : undefined
    }, [
        edges,
        hoveredEmptyActionNodeId,
        lodActive,
        nodes,
        readOnly,
        revealedEmptyActionNodeId,
        selectedBusinessNodes,
        canvasMode
    ])
    const selectionChrome = useMemo(
        () =>
            resolveSelectionChrome({
                selectedNodeIds,
                nodes,
                groups,
                chromeLocked: Boolean(
                    boxSelecting ||
                    imageEditSession ||
                    videoEditSession ||
                    videoClipSession ||
                    touchEditSession ||
                    layerSplitSession ||
                    layerComposeActive
                )
            }),
        [
            boxSelecting,
            groups,
            imageEditSession,
            layerComposeActive,
            layerSplitSession,
            nodes,
            selectedNodeIds,
            touchEditSession,
            videoClipSession,
            videoEditSession
        ]
    )

    const singleNodeChromeId = !readOnly && selectionChrome === 'singleNode' ? (selectedNodeIds[0] ?? null) : null
    const composerChromeId = singleNodeChromeId && !selfWritingTextSelected ? agentDockAnchorNodeId : null
    const textChromeId = singleNodeChromeId === activeTextEditorId ? singleNodeChromeId : null
    const animateChrome = !readOnly && canvasMode === 'free'
    const composerChrome = usePanelReplacement(composerChromeId, composerChromeId, chromeScope, animateChrome)
    const mediaChrome = usePanelReplacement(singleNodeChromeId, singleNodeChromeId, chromeScope, animateChrome)
    const textChrome = usePanelReplacement(textChromeId, textChromeId, chromeScope, animateChrome)
    const emptyStepsChrome = usePanelReplacement(
        emptyActionNode ?? null,
        emptyActionNode?.id ?? null,
        chromeScope,
        animateChrome
    )

    const focusNodeInViewport = useCallback(
        (node: CanvasNode) => {
            void focusCanvasNodeInViewport(fitBounds, node, groups)
        },
        [fitBounds, groups]
    )

    useEffect(() => {
        const focusNode = (event: Event) => {
            const detail = (event as CustomEvent<{nodeId?: string; purpose?: 'tool'}>).detail
            const current = useUiStore.getState()
            const node = current.nodes.find((item) => item.id === detail?.nodeId)
            if (!node) return
            if (current.canvasMode === 'free' && detail?.purpose === 'tool') {
                void centerNodeForTool(setCenter, node, current.groups)
            } else {
                focusNodeInViewport(node)
            }
        }
        window.addEventListener('canvas:focus-node', focusNode)
        return () => window.removeEventListener('canvas:focus-node', focusNode)
    }, [focusNodeInViewport, setCenter])

    const updateScreenOverlays = useCallback(() => {
        const canvas = canvasRef.current
        if (!canvas) return
        const viewportRect = canvasRectRef.current ?? rectFromDom(canvas.getBoundingClientRect())
        const currentViewport = getViewport()
        const toCanvas = (position: XYPosition): XYPosition => ({
            x: currentViewport.x + position.x * currentViewport.zoom,
            y: currentViewport.y + position.y * currentViewport.zoom
        })
        const toScreen = (position: XYPosition): XYPosition => ({
            x: viewportRect.left + currentViewport.x + position.x * currentViewport.zoom,
            y: viewportRect.top + currentViewport.y + position.y * currentViewport.zoom
        })
        const draggedPositionById = new Map(
            toWorldPositions(dragOverlayNodesRef.current ?? [], groups).map((item) => [item.id, item.position])
        )
        const editNode = imageEditSession
            ? nodes.find((item) => item.id === imageEditSession.nodeId)
            : videoEditSession
              ? nodes.find((item) => item.id === videoEditSession.nodeId)
              : videoClipSession
                ? nodes.find((item) => item.id === videoClipSession.nodeId)
                : touchEditSession
                  ? nodes.find((item) => item.id === touchEditSession.nodeId)
                  : layerSplitSession
                    ? nodes.find((item) => item.id === layerSplitSession.nodeId)
                    : layerComposeActive && activeNodeId
                      ? nodes.find((item) => item.id === activeNodeId)
                      : undefined
        const baseOverlayNodes = draggedPositionById.size
            ? selectedBusinessNodes.map((node) => {
                  const position = draggedPositionById.get(node.id)
                  return position ? {...node, position} : node
              })
            : selectedBusinessNodes
        const overlayNodes =
            editNode && !baseOverlayNodes.some((item) => item.id === editNode.id)
                ? [...baseOverlayNodes, editNode]
                : baseOverlayNodes.length
                  ? baseOverlayNodes
                  : editNode
                    ? [editNode]
                    : []
        const measuredSelection = measureNodesInCanvas(
            canvas,
            overlayNodes.map((node) => node.id)
        )
        const expandedGalleryNodeIds = new Set(
            overlayNodes
                .filter(({id}) =>
                    canvas.querySelector(
                        '.react-flow__node[data-id="' +
                            CSS.escape(id) +
                            '"] .node-card--image-gallery:not(.is-gallery-collapsed)'
                    )
                )
                .map(({id}) => id)
        )
        const measuredGroup = selectedGroup ? measureNodesInCanvas(canvas, [selectedGroup.id]) : null
        const editSelection = editNode
            ? (measureNodesInCanvas(canvas, [editNode.id]) ??
              (() => {
                  const size = nodeDimensions(editNode)
                  const canvasTopLeft = toCanvas(editNode.position)
                  const canvasBottomRight = toCanvas({
                      x: editNode.position.x + size.width,
                      y: editNode.position.y + size.height
                  })
                  return {
                      left: canvasTopLeft.x,
                      top: canvasTopLeft.y,
                      right: canvasBottomRight.x,
                      bottom: canvasBottomRight.y,
                      width: canvasBottomRight.x - canvasTopLeft.x,
                      height: canvasBottomRight.y - canvasTopLeft.y
                  }
              })())
            : null
        const fallbackSelection = (() => {
            if (!overlayNodes.length) return null
            const left = Math.min(...overlayNodes.map((node) => node.position.x))
            const top = Math.min(...overlayNodes.map((node) => node.position.y))
            const right = Math.max(...overlayNodes.map((node) => node.position.x + nodeDimensions(node).width))
            const bottom = Math.max(...overlayNodes.map((node) => node.position.y + nodeDimensions(node).height))
            const canvasTopLeft = toCanvas({x: left, y: top})
            const canvasBottomRight = toCanvas({x: right, y: bottom})
            return {
                left: canvasTopLeft.x,
                top: canvasTopLeft.y,
                right: canvasBottomRight.x,
                bottom: canvasBottomRight.y,
                width: canvasBottomRight.x - canvasTopLeft.x,
                height: canvasBottomRight.y - canvasTopLeft.y
            }
        })()
        const selectionInCanvas = measuredSelection ?? fallbackSelection
        if (selectionInCanvas) selectionConnectionRef.current?.reposition(selectionInCanvas)
        const activeOverlayNode = agentDockAnchorNodeId
            ? (overlayNodes.find((node) => node.id === agentDockAnchorNodeId) ??
              nodes.find((node) => node.id === agentDockAnchorNodeId))
            : undefined
        const measuredEmptyAspect =
            activeOverlayNode &&
            overlayNodes.length === 1 &&
            overlayNodes[0].id === activeOverlayNode.id &&
            isEmptyAspectNode(activeOverlayNode.data)
                ? measuredSelection
                : null
        const agentSelectionInCanvas = activeOverlayNode
            ? (measuredEmptyAspect ??
              (expandedGalleryNodeIds.has(activeOverlayNode.id)
                  ? measureNodesInCanvas(canvas, [activeOverlayNode.id])
                  : null) ??
              (() => {
                  const size = nodeDimensions(activeOverlayNode)
                  const topLeft = toCanvas(activeOverlayNode.position)
                  const bottomRight = toCanvas({
                      x: activeOverlayNode.position.x + size.width,
                      y: activeOverlayNode.position.y + size.height
                  })
                  return {
                      left: topLeft.x,
                      top: topLeft.y,
                      right: bottomRight.x,
                      bottom: bottomRight.y,
                      width: bottomRight.x - topLeft.x,
                      height: bottomRight.y - topLeft.y
                  }
              })())
            : null
        const emptyActionSelection = emptyActionNode
            ? (() => {
                  const size = nodeDimensions(emptyActionNode)
                  const position = draggedPositionById.get(emptyActionNode.id) ?? emptyActionNode.position
                  const topLeft = toCanvas(position)
                  const bottomRight = toCanvas({
                      x: position.x + size.width,
                      y: position.y + size.height
                  })
                  return {
                      left: topLeft.x,
                      top: topLeft.y,
                      right: bottomRight.x,
                      bottom: bottomRight.y,
                      width: bottomRight.x - topLeft.x,
                      height: bottomRight.y - topLeft.y
                  }
              })()
            : null
        if (emptyActionSelection && emptyNextStepsRef.current) {
            emptyNextStepsRef.current.reposition(emptyActionSelection, {
                left: 0,
                top: 0,
                right: viewportRect.width,
                bottom: viewportRect.height,
                width: viewportRect.width,
                height: viewportRect.height
            })
        }
        if (agentDockAnchorNodeId && agentSelectionInCanvas && agentDockRef.current) {
            agentDockRef.current.reposition(agentDockAnchorNodeId, agentSelectionInCanvas, {
                left: 0,
                top: 0,
                right: viewportRect.width,
                bottom: viewportRect.height,
                width: viewportRect.width,
                height: viewportRect.height
            })
        }
        if (mediaToolbarRef.current && selectedNodeIds.length === 1) {
            const mediaToolbarNodeId = selectedNodeIds[0]
            const mediaToolbarNode =
                overlayNodes.find((item) => item.id === mediaToolbarNodeId) ??
                nodes.find((item) => item.id === mediaToolbarNodeId)
            if (mediaToolbarNode) {
                mediaToolbarRef.current.reposition(
                    mediaToolbarNodeId,
                    (expandedGalleryNodeIds.has(mediaToolbarNodeId)
                        ? measureNodesInCanvas(canvas, [mediaToolbarNodeId])
                        : null) ?? selectionRectFromWorldNode(mediaToolbarNode, toCanvas),
                    {
                        left: 0,
                        top: 0,
                        right: viewportRect.width,
                        bottom: viewportRect.height,
                        width: viewportRect.width,
                        height: viewportRect.height
                    }
                )
            }
        }
        if (selectionInCanvas && textEditingToolbarRef.current) {
            textEditingToolbarRef.current.reposition(selectionInCanvas, {
                left: 0,
                top: 0,
                right: viewportRect.width,
                bottom: viewportRect.height,
                width: viewportRect.width,
                height: viewportRect.height
            })
        }
        if (selectionInCanvas && gridStoryboardToolbarRef.current) {
            gridStoryboardToolbarRef.current.reposition(selectionInCanvas, {
                left: 0,
                top: 0,
                right: viewportRect.width,
                bottom: viewportRect.height,
                width: viewportRect.width,
                height: viewportRect.height
            })
        }
        if (editSelection && imageEditDockRef.current) {
            const previewRect =
                imageEditSession && editNode ? (measureNodePreviewInCanvas(canvas, editNode.id) ?? editSelection) : null
            const editBounds = editNode
                ? (measureImageEditBoundsInCanvas(canvas, editNode.id) ?? editSelection)
                : editSelection
            imageEditDockRef.current.reposition(
                editBounds,
                {
                    left: 0,
                    top: 0,
                    right: viewportRect.width,
                    bottom: viewportRect.height,
                    width: viewportRect.width,
                    height: viewportRect.height
                },
                previewRect
            )
        }
        if (editSelection && videoEditDockRef.current && videoEditSession) {
            const previewRect = editNode ? measureNodePreviewInCanvas(canvas, editNode.id) : null
            videoEditDockRef.current.reposition(
                editSelection,
                {
                    left: 0,
                    top: 0,
                    right: viewportRect.width,
                    bottom: viewportRect.height,
                    width: viewportRect.width,
                    height: viewportRect.height
                },
                previewRect
            )
        }
        if (editSelection && videoClipDockRef.current && videoClipSession) {
            videoClipDockRef.current.reposition(
                editSelection,
                {
                    left: 0,
                    top: 0,
                    right: viewportRect.width,
                    bottom: viewportRect.height,
                    width: viewportRect.width,
                    height: viewportRect.height
                },
                editNode ? measureNodePreviewInCanvas(canvas, editNode.id) : null
            )
        }
        if (editSelection && touchEditDockRef.current && touchEditSession) {
            const previewRect = editNode ? measureNodePreviewInCanvas(canvas, editNode.id) : null
            touchEditDockRef.current.reposition(
                editSelection,
                {
                    left: 0,
                    top: 0,
                    right: viewportRect.width,
                    bottom: viewportRect.height,
                    width: viewportRect.width,
                    height: viewportRect.height
                },
                previewRect
            )
        }
        if (editSelection && layerSplitChromeRef.current && layerSplitSession) {
            const previewRect = editNode ? measureNodePreviewInCanvas(canvas, editNode.id) : null
            layerSplitChromeRef.current.reposition(
                editSelection,
                {
                    left: 0,
                    top: 0,
                    right: viewportRect.width,
                    bottom: viewportRect.height,
                    width: viewportRect.width,
                    height: viewportRect.height
                },
                previewRect
            )
        }
        if (editSelection && layerComposeChromeRef.current && layerComposeActive) {
            const previewRect = editNode ? measureNodePreviewInCanvas(canvas, editNode.id) : null
            layerComposeChromeRef.current.reposition(
                editSelection,
                {
                    left: 0,
                    top: 0,
                    right: viewportRect.width,
                    bottom: viewportRect.height,
                    width: viewportRect.width,
                    height: viewportRect.height
                },
                previewRect
            )
        }
        if (overlayNodes.length >= 2 && (selectionToolbarRef.current || groupToolbarRef.current)) {
            const repositionToolbar = (toolbar: {
                reposition: (a: typeof viewportRect, b: typeof viewportRect) => void
            }) => {
                if (measuredSelection) {
                    toolbar.reposition(
                        {
                            left: viewportRect.left + measuredSelection.left,
                            top: viewportRect.top + measuredSelection.top,
                            right: viewportRect.left + measuredSelection.right,
                            bottom: viewportRect.top + measuredSelection.bottom,
                            width: measuredSelection.width,
                            height: measuredSelection.height
                        },
                        viewportRect
                    )
                } else if (fallbackSelection) {
                    const left = Math.min(...overlayNodes.map((node) => node.position.x))
                    const top = Math.min(...overlayNodes.map((node) => node.position.y))
                    const right = Math.max(...overlayNodes.map((node) => node.position.x + nodeDimensions(node).width))
                    const bottom = Math.max(
                        ...overlayNodes.map((node) => node.position.y + nodeDimensions(node).height)
                    )
                    const screenTopLeft = toScreen({x: left, y: top})
                    const screenBottomRight = toScreen({x: right, y: bottom})
                    toolbar.reposition(
                        {
                            left: screenTopLeft.x,
                            top: screenTopLeft.y,
                            right: screenBottomRight.x,
                            bottom: screenBottomRight.y,
                            width: screenBottomRight.x - screenTopLeft.x,
                            height: screenBottomRight.y - screenTopLeft.y
                        },
                        viewportRect
                    )
                }
            }
            if (selectionToolbarRef.current) repositionToolbar(selectionToolbarRef.current)
            if (groupToolbarRef.current) {
                if (measuredGroup) {
                    groupToolbarRef.current.reposition(
                        {
                            left: viewportRect.left + measuredGroup.left,
                            top: viewportRect.top + measuredGroup.top,
                            right: viewportRect.left + measuredGroup.right,
                            bottom: viewportRect.top + measuredGroup.bottom,
                            width: measuredGroup.width,
                            height: measuredGroup.height
                        },
                        viewportRect
                    )
                } else {
                    repositionToolbar(groupToolbarRef.current)
                }
            }
        }
        if (!draggingRef.current) dragOverlayNodesRef.current = null
        realignComposerPopups()
    }, [
        activeNodeId,
        agentDockAnchorNodeId,
        emptyActionNode,
        getViewport,
        groups,
        imageEditSession,
        layerComposeActive,
        layerSplitSession,
        nodes,
        selectedBusinessNodes,
        selectedGroup,
        selectedNodeIds,
        touchEditSession,
        videoClipSession,
        videoEditSession
    ])

    const updateScreenOverlaysRef = useRef(updateScreenOverlays)
    useLayoutEffect(() => {
        updateScreenOverlaysRef.current = updateScreenOverlays
    }, [updateScreenOverlays])
    const scheduleOverlayUpdate = useCallback(() => {
        scheduleOverlayFrame(overlayFrameRef, () => updateScreenOverlaysRef.current())
    }, [])

    useEffect(() => {
        scheduleOverlayUpdate()
    }, [
        audioEditorKey,
        emotionChromeKey,
        imageEditSession?.mode,
        imageEditSession?.nodeId,
        imageEditSession?.sourceIdentity,
        imageEditSession?.rect.x,
        imageEditSession?.rect.y,
        imageEditSession?.rect.w,
        imageEditSession?.rect.h,
        videoEditSession?.mode,
        videoEditSession?.nodeId,
        videoEditSession?.sourceIdentity,
        videoEditSession?.regions.length,
        videoClipSession?.nodeId,
        videoClipSession?.sourceIdentity,
        videoClipSession?.range.startSeconds,
        videoClipSession?.range.endSeconds,
        touchEditSession?.nodeId,
        touchEditSession?.sourceIdentity,
        layerSplitSession?.sourceIdentity,
        touchEditSession?.draft?.id,
        touchEditSession?.menuPhase,
        selectionChrome,
        emptyActionNode?.id,
        selectedNodeIds,
        activeTextEditorId,
        scheduleOverlayUpdate
    ])

    useLayoutEffect(() => {
        const canvas = canvasRef.current
        const refreshCanvasRect = () => {
            if (canvas) canvasRectRef.current = rectFromDom(canvas.getBoundingClientRect())
            scheduleOverlayUpdate()
        }
        const observer = canvas && typeof ResizeObserver !== 'undefined' ? new ResizeObserver(refreshCanvasRect) : null
        if (canvas) observer?.observe(canvas)
        refreshCanvasRect()
        window.addEventListener('resize', refreshCanvasRect)
        return () => {
            observer?.disconnect()
            window.removeEventListener('resize', refreshCanvasRect)
            cancelOverlayFrame(overlayFrameRef)
        }
    }, [scheduleOverlayUpdate])

    useEffect(() => {
        const updateActiveTextEditor = (event: Event) => {
            const nodeId = (event as CustomEvent<{nodeId?: string | null}>).detail?.nodeId
            setActiveTextEditorId(nodeId || null)
        }
        window.addEventListener('canvas:text-editing-change', updateActiveTextEditor)
        return () => window.removeEventListener('canvas:text-editing-change', updateActiveTextEditor)
    }, [])

    const selectedNodeSizeKey = useMemo(
        () =>
            selectedBusinessNodes
                .map((node) => {
                    const media = node.data.mediaUrl ?? ''
                    const summary = (node.data.resultSummary ?? '').slice(0, 48)
                    return `${node.id}:${node.data.kind}:${node.data.status}:${media}:${summary}`
                })
                .join('|'),
        [selectedBusinessNodes]
    )

    useLayoutEffect(() => {
        const canvas = canvasRef.current
        const resizeTargetIds = selectedGroup ? [selectedGroup.id] : selectedBusinessNodes.map((node) => node.id)
        if (!canvas || !resizeTargetIds.length || typeof ResizeObserver === 'undefined') {
            scheduleOverlayUpdate()
            return
        }
        const observer = new ResizeObserver(() => scheduleOverlayUpdate())
        for (const nodeId of resizeTargetIds) {
            const safeId =
                typeof CSS !== 'undefined' && typeof CSS.escape === 'function'
                    ? CSS.escape(nodeId)
                    : nodeId.replace(/\\/g, '\\\\').replace(/"/g, '\\"')
            const element = canvas.querySelector(`.react-flow__node[data-id="${safeId}"]`)
            if (element instanceof HTMLElement) {
                observer.observe(element)
                const visual = nodeVisualElement(element)
                if (visual !== element) observer.observe(visual)
            }
        }
        scheduleOverlayUpdate()
        return () => observer.disconnect()
    }, [scheduleOverlayUpdate, selectedBusinessNodes, selectedGroup, selectedNodeSizeKey])

    useEffect(() => {
        if (!floatingMenu) return
        const closeOnScroll = () => setFloatingMenu(null)
        window.addEventListener('wheel', closeOnScroll, {capture: true, passive: true})
        return () => window.removeEventListener('wheel', closeOnScroll, {capture: true})
    }, [floatingMenu])

    const closeMenus = useCallback(() => {
        setFloatingMenu(null)
        setContextMenu(null)
    }, [])

    const handleConnect = useCallback(
        (connection: Connection) => {
            if (readOnly) return
            const reason = addConnection(connection, edgeKind)
            if (reason) {
                message.warning(reason)
                return
            }
            setFloatingMenu(null)
        },
        [addConnection, edgeKind, readOnly]
    )

    const connectSelection = useCallback((sources: readonly string[], target: string) => {
        const state = useUiStore.getState()
        const reason = state.addUserConnections(sources, target)
        if (reason) message.warning(reason)
    }, [])

    const startSelectionConnectionMotion = useCallback((sources: readonly string[]) => {
        connectionMotionRef.current?.start(sources)
    }, [])

    const resolveOverviewConnectionTarget = useCallback(
        (point: XYPosition) => lodLayerRef.current?.connectionTargetAt(point) ?? null,
        []
    )

    const stopSelectionConnectionMotion = useCallback(() => {
        connectionMotionRef.current?.stop()
    }, [])

    const isValidConnection = useCallback(
        (connection: Pick<Connection, 'source' | 'target'>) => {
            if (readOnly || !connection.source || connection.source === connection.target) return false
            const state = useUiStore.getState()
            const source = state.nodes.find((node) => node.id === connection.source)
            const target = state.nodes.find((node) => node.id === connection.target)
            return Boolean(source && target && !manualNodeConnectionDisabledReason(source, target, state))
        },
        [readOnly]
    )

    const handleConnectStart: OnConnectStart = useCallback(
        (_event, params) => {
            if (canvasMode === 'free' && !readOnly) connectionMotionRef.current?.start(params.nodeId)
        },
        [readOnly, canvasMode]
    )

    const handleConnectEnd: OnConnectEnd = useCallback(
        (event, state) => {
            connectionMotionRef.current?.stop()
            if (readOnly) return
            if (state.isValid || !state.fromNode) return
            const from = nodes.find((node) => node.id === state.fromNode!.id)
            if (!from) return
            const fromTarget = state.fromHandle?.type === 'target'
            const client = pointerFromEvent(event, state)
            const flow = screenToFlowPosition(client)
            const hit =
                nodes.find((node) => node.id === state.toNode?.id) ?? findNodeAtCanvasPosition(nodes, groups, flow)
            if (hit && hit.id !== state.fromNode.id) {
                const source = fromTarget ? hit : from
                const target = fromTarget ? from : hit
                handleConnect({
                    source: source.id,
                    target: target.id,
                    sourceHandle: null,
                    targetHandle: null
                })
                setContextMenu(null)
                return
            }
            if (!allowedConnectionKinds(from.data.kind, fromTarget ? 'target' : 'source', canvasMode).length) {
                message.info(translate('components.canvas.canvas.75b87ba4'))
                return
            }
            const canvasRect = canvasRef.current?.getBoundingClientRect()
            setFloatingMenu({
                client,
                flow,
                sourceId: state.fromNode.id,
                connectionRole: fromTarget ? 'target' : 'source',
                anchorClient: canvasRect ? {x: client.x - canvasRect.left, y: client.y - canvasRect.top} : client,
                mode: 'add-only'
            })
            setContextMenu(null)
        },
        [groups, handleConnect, nodes, readOnly, screenToFlowPosition, canvasMode, translate]
    )

    const importCanvasFile = useCallback(
        (file: File, position: XYPosition) => {
            const scopeKey = useUiStore.getState().scopeKey
            const dropKind = resolveCanvasDropFileKind(file)
            if (readOnly || canvasMode === 'flow' || !dropKind || canvasFileImportBlockedReason(canvasRuntime)) return
            const key = JSON.stringify([scopeKey, file.name, file.size, file.lastModified, file.type])
            if (fileImportsRef.current.has(key)) return
            try {
                const payload = importCanvasDropFile(
                    file,
                    canvasRuntime ? (target, mediaType) => canvasRuntime.uploadResource(target, mediaType) : undefined
                )
                if (!payload) return
                const {localPreviewUrl, finalizeUpload, ...nodeData} = payload
                const kind = canvasDropKindToNodeKind(dropKind)
                const nodeId = addNode(kind, position, {...nodeData, zoneId: defaultZoneByKind(kind)})
                const runId = beginOperationRun(scopeKey, [nodeId])
                if (!runId) {
                    if (localPreviewUrl) revokeObjectUrl(localPreviewUrl)
                    return
                }
                fileImportsRef.current.add(key)
                const current = () =>
                    isOperationRunCurrent(scopeKey, runId, [nodeId]) &&
                    useUiStore
                        .getState()
                        .nodes.some(
                            (node) =>
                                node.id === nodeId &&
                                node.data.mediaUrl === nodeData.mediaUrl &&
                                node.data.documentContent === nodeData.documentContent
                        )
                void (async () => {
                    let resultReady = false
                    try {
                        const uploaded = await finalizeUpload()
                        if (!current()) return
                        useUiStore.getState().updateNodeData(nodeId, {
                            ...uploaded,
                            status: 'success',
                            canvasTransient: false,
                            operationRunId: undefined,
                            errorMessage: undefined,
                            resultSummary: file.name
                        })
                        resultReady = true
                        if (canvasRuntime) await canvasRuntime.saveNow()
                    } catch (error: unknown) {
                        if (!isOperationRunCurrent(scopeKey, runId, [nodeId]) && !resultReady) return
                        if (useUiStore.getState().scopeKey !== scopeKey) return
                        const detail = apiErrorMessage(error, translate('components.canvas.canvas.7a53b930'))
                        if (!resultReady && current())
                            useUiStore.getState().updateNodeData(nodeId, {
                                status: 'failed',
                                mediaUrl: undefined,
                                operationRunId: undefined,
                                errorMessage: detail,
                                resultSummary: detail
                            })
                        message.error(
                            resultReady ? translate('components.canvas.canvas.0e5ccce7', {p0: detail ?? ''}) : detail
                        )
                    } finally {
                        const store = useUiStore.getState()
                        const target =
                            store.scopeKey === scopeKey ? store.nodes.find((node) => node.id === nodeId) : undefined
                        if (
                            !resultReady &&
                            target?.data.operationRunId === runId &&
                            target.data.status === 'generating'
                        ) {
                            const hasReplacement =
                                !!target.data.documentContent?.trim() ||
                                (!!target.data.mediaUrl && target.data.mediaUrl !== localPreviewUrl)
                            store.updateNodeData(nodeId, {
                                operationRunId: undefined,
                                status: hasReplacement ? 'success' : 'failed',
                                ...(hasReplacement
                                    ? {canvasTransient: false, errorMessage: undefined}
                                    : {
                                          mediaUrl: undefined,
                                          errorMessage: translate('components.canvas.canvas.daedde09')
                                      })
                            })
                        }
                        fileImportsRef.current.delete(key)
                        if (localPreviewUrl) revokeObjectUrl(localPreviewUrl)
                    }
                })()
            } catch (error: unknown) {
                message.error(
                    apiErrorMessage(error, translate('components.canvas.canvas.e71f5159', {p0: file.name ?? ''}))
                )
            }
        },
        [addNode, canvasRuntime, readOnly, canvasMode, translate]
    )

    useEffect(() => {
        const canvas = canvasRef.current
        if (!canvas) return
        const canImport = !readOnly && canvasMode === 'free'
        const acceptFileDrag = (event: DragEvent) => {
            if (!isCanvasExternalFileDrag(event.dataTransfer?.types)) return
            event.preventDefault()
            if (!event.dataTransfer) return
            try {
                event.dataTransfer.dropEffect = canImport ? 'copy' : 'none'
            } catch {}
        }
        const importDroppedFiles = (event: DragEvent) => {
            if (!isCanvasExternalFileDrag(event.dataTransfer?.types)) return
            event.preventDefault()
            event.stopPropagation()
            if (!canImport) return
            const files = [...(event.dataTransfer?.files ?? [])].filter((file) => resolveCanvasDropFileKind(file))
            if (!files.length) {
                message.info(translate('components.canvas.canvas.d48d89ae'))
                return
            }
            const blocked = canvasFileImportBlockedReason(canvasRuntime)
            if (blocked) {
                message.warning(blocked)
                return
            }
            const origin = screenToFlowPosition({x: event.clientX, y: event.clientY})
            files.forEach((file, index) => importCanvasFile(file, {x: origin.x + index * 36, y: origin.y + index * 28}))
        }
        canvas.addEventListener('dragenter', acceptFileDrag, true)
        canvas.addEventListener('dragover', acceptFileDrag, true)
        canvas.addEventListener('drop', importDroppedFiles, true)
        return () => {
            canvas.removeEventListener('dragenter', acceptFileDrag, true)
            canvas.removeEventListener('dragover', acceptFileDrag, true)
            canvas.removeEventListener('drop', importDroppedFiles, true)
        }
    }, [canvasRuntime, importCanvasFile, readOnly, screenToFlowPosition, canvasMode])

    const createMenuNode = (kind: NodeKind) => {
        if (readOnly) return
        if (!floatingMenu) return
        if (!isPaneAddableKind(kind)) return
        if (canvasMode === 'flow') {
            message.info(translate('components.canvas.canvas.80b526ae'))
            return
        }
        const state = useUiStore.getState()
        const anchor = state.nodes.find((node) => node.id === floatingMenu.sourceId)
        const endpoint = {data: {kind}}
        const reason =
            anchor &&
            (floatingMenu.connectionRole === 'target'
                ? manualNodeConnectionDisabledReason(endpoint, anchor, state)
                : manualNodeConnectionDisabledReason(anchor, endpoint, state))
        if (floatingMenu.sourceId && (!anchor || reason)) {
            if (reason) message.warning(reason)
            setFloatingMenu(null)
            return
        }
        addUserNode(
            kind,
            floatingMenu.flow,
            {
                title: STUDIO_NODE_META[kind].label,
                zoneId: defaultZoneByKind(kind)
            },
            floatingMenu.sourceId
                ? {
                      nodeId: floatingMenu.sourceId,
                      role: floatingMenu.connectionRole ?? 'source',
                      kind: edgeKind
                  }
                : undefined
        )
        setFloatingMenu(null)
    }

    const openPaneMenu = useCallback(
        (
            client: XYPosition,
            mode: 'full' | 'add-only',
            sourceId?: string,
            connectionRole: 'source' | 'target' = 'source'
        ) => {
            if (readOnly) return
            const anchor = useUiStore.getState().nodes.find((node) => node.id === sourceId)
            if (sourceId && (!anchor || !allowedConnectionKinds(anchor.data.kind, connectionRole, canvasMode).length)) {
                if (anchor?.data.kind === 'voice') message.info(translate('components.canvas.canvas.75b87ba4'))
                return
            }
            const rect = canvasRef.current?.getBoundingClientRect()
            setFloatingMenu({
                client,
                flow: screenToFlowPosition(client),
                sourceId,
                connectionRole: sourceId ? connectionRole : undefined,
                anchorClient: sourceId && rect ? {x: client.x - rect.left, y: client.y - rect.top} : undefined,
                mode
            })
            setContextMenu(null)
        },
        [readOnly, screenToFlowPosition, canvasMode, translate]
    )

    useEffect(() => {
        const openConnectedMenu = (event: Event) => {
            const detail = (
                event as CustomEvent<{
                    nodeId?: string
                    side?: 'source' | 'target'
                    clientX?: number
                    clientY?: number
                }>
            ).detail
            if (!detail?.nodeId || !detail.side) return
            openPaneMenu(
                {
                    x: Number(detail.clientX) || 0,
                    y: Number(detail.clientY) || 0
                },
                'add-only',
                detail.nodeId,
                detail.side
            )
        }
        window.addEventListener('canvas:open-connected-node-menu', openConnectedMenu)
        return () => window.removeEventListener('canvas:open-connected-node-menu', openConnectedMenu)
    }, [openPaneMenu])

    const handleCanvasDoubleClick = useCallback(
        (event: React.MouseEvent<HTMLDivElement>) => {
            if (!(event.target instanceof HTMLElement) || !event.target.closest('.react-flow__pane')) return
            event.preventDefault()
            if (readOnly) return
            if (lodActive) {
                const hit = findNodeAtCanvasPosition(
                    nodes,
                    groups,
                    screenToFlowPosition({x: event.clientX, y: event.clientY})
                )
                if (hit) {
                    selectNodes([hit.id])
                    if (canvasMode === 'free')
                        publishCanvasAssistantReferenceSelection(useUiStore.getState().scopeKey, [hit.id])
                    focusNodeInViewport(hit)
                    return
                }
            }
            if (canvasMode === 'flow') return
            openPaneMenu({x: event.clientX, y: event.clientY}, 'add-only')
        },
        [
            focusNodeInViewport,
            groups,
            lodActive,
            nodes,
            openPaneMenu,
            readOnly,
            screenToFlowPosition,
            selectNodes,
            canvasMode
        ]
    )

    const handlePaneContextMenu = useCallback(
        (event: MouseEvent | React.MouseEvent<Element>) => {
            event.preventDefault()
            if (readOnly) return
            openPaneMenu({x: event.clientX, y: event.clientY}, 'full')
        },
        [openPaneMenu, readOnly]
    )

    const handleUploadRequest = useCallback(() => {
        if (readOnly) return
        if (canvasMode === 'flow') {
            message.info(translate('components.canvas.canvas.c9c17608'))
            return
        }
        if (floatingMenu) uploadFlowRef.current = floatingMenu.flow
        fileInputRef.current?.click()
    }, [floatingMenu, readOnly, canvasMode, translate])

    const handleUpload = useCallback(
        (file: File | undefined) => {
            if (!file) return
            const blocked = canvasFileImportBlockedReason(canvasRuntime)
            if (blocked) {
                message.warning(blocked)
                return
            }
            importCanvasFile(file, {...uploadFlowRef.current})
        },
        [canvasRuntime, importCanvasFile]
    )

    const handleSave = useCallback(async () => {
        if (readOnly) return
        try {
            await onSave?.()
        } catch (error: unknown) {
            const failed = useUiStore.getState()
            message.error(failed.saveError || apiErrorMessage(error, translate('components.canvas.canvas.2c46efe3')))
            return
        }
        const saved = useUiStore.getState()
        message.open({
            type: saved.saveStatus === 'error' ? 'error' : 'success',
            content:
                saved.saveStatus === 'error'
                    ? saved.saveError || translate('components.canvas.canvas.bf2ff699')
                    : translate('components.canvas.canvas.3301b8f9')
        })
    }, [onSave, readOnly, translate])

    const handleOpenChatPanel = useCallback(() => {
        if (readOnly) return
        setRightCollapsed(false)
    }, [readOnly, setRightCollapsed])
    const handleEmptyGuideCanvasMenu = useCallback(
        (client: XYPosition, mode: 'full' | 'add-only') => {
            if (readOnly) return
            if (mode === 'add-only' && canvasMode === 'flow') return
            openPaneMenu(client, mode)
        },
        [openPaneMenu, readOnly, canvasMode]
    )

    const handleEmptyShortcut = useCallback(
        (action: StudioCanvasEmptyShortcutAction) => {
            if (readOnly) return
            if (action.type === 'open-chat' || action.type === 'open-flow-step') {
                setRightCollapsed(false)
                if (action.type === 'open-chat' && action.hint) {
                    void flowAgent?.selectMatchingSkill(action.hint)
                }
                return
            }
            if (action.type === 'apply-template') {
                const template = resolveStudioCanvasTemplate(STUDIO_TEMPLATES, action.templateId)
                if (template) applyTemplate(template)
                return
            }
            const rect = canvasRef.current?.getBoundingClientRect()
            const size = NODE_DEFAULT_DIMENSIONS[action.kind]
            const zoom = getViewport().zoom || 1
            const origin = rect
                ? centerNodeAtPoint(
                      screenToFlowPosition({x: rect.left + rect.width / 2, y: rect.top + rect.height / 2}),
                      size,
                      (NODE_AGENT_DOCK_GAP_PX + NODE_AGENT_DOCK_RESTING_HEIGHT_PX) / zoom
                  )
                : {x: 120, y: 120}
            addNode(action.kind, origin, {
                title: action.title,
                zoneId: defaultZoneByKind(action.kind),
                ...(action.imagePurpose ? {imagePurpose: action.imagePurpose} : {})
            })
        },
        [addNode, applyTemplate, flowAgent, getViewport, readOnly, screenToFlowPosition, setRightCollapsed]
    )

    const showFlowEmptyGuide = canvasMode === 'flow' && !flowVisibleNodes.length
    const showFreeEmptyGuide = canvasMode === 'free' && !nodes.length

    const handleNodeContextMenu: NodeMouseHandler<FlowNode> = useCallback(
        (event, node) => {
            if (readOnly) return
            if (node.type !== 'node') return
            event.preventDefault()
            selectNodes([node.id])
            setContextMenu({
                client: {x: event.clientX, y: event.clientY},
                nodeId: node.id
            })
            setFloatingMenu(null)
        },
        [readOnly, selectNodes]
    )

    const deleteUserNodes = useCallback(
        async (ids: string[]) => {
            try {
                if (canvasRuntime) await canvasRuntime.deleteNodes(ids)
                else deleteNodes(ids)
            } catch (error: unknown) {
                message.error(apiErrorMessage(error, translate('components.canvas.canvas.bf68deef')))
                throw error
            }
        },
        [canvasRuntime, deleteNodes, translate]
    )

    const confirmDelete = useCallback(
        (ids: string[]) => {
            if (readOnly) return
            const removableIds = ids.filter(
                (id) => !useUiStore.getState().nodes.find((node) => node.id === id)?.data.flowBinding
            )
            if (!removableIds.length) {
                message.info(translate('components.canvas.canvas.067ffa71'))
                return
            }
            const snapshot = useUiStore.getState()
            const reason = deleteReason(
                snapshot.nodes.filter((node) => removableIds.includes(node.id)),
                snapshot.tasks
            )
            if (!reason && snapshot.canvasMode === 'free') {
                void deleteUserNodes(removableIds).catch(() => undefined)
                return
            }
            Modal.confirm({
                title: translate('components.canvas.canvas.870a71c1', {p0: removableIds.length ?? ''}),
                content: translate('components.canvas.canvas.553478af', {p0: reason ?? ''}),
                okText: translate('components.canvas.canvas.274c0925'),
                cancelText: translate('components.canvas.canvas.000894d0'),
                okButtonProps: {danger: true},
                className: 'create-flow-modal',
                onOk: () => deleteUserNodes(removableIds)
            })
        },
        [deleteUserNodes, readOnly, translate]
    )

    const duplicateCanvasNodes = useCallback(
        (ids: string[]) => {
            if (canvasRuntime) {
                void canvasRuntime
                    .copyNodes(ids)
                    .catch((error: unknown) =>
                        message.error(apiErrorMessage(error, translate('components.canvas.canvas.75827e4f')))
                    )
            } else {
                duplicateNodes(ids)
            }
        },
        [canvasRuntime, duplicateNodes, translate]
    )

    const undoCanvas = useCallback(() => {
        if (canvasRuntime) {
            void canvasRuntime
                .undoLast()
                .catch((error: unknown) =>
                    message.error(apiErrorMessage(error, translate('components.canvas.canvas.b3b3bbf6')))
                )
        } else {
            undo()
        }
    }, [canvasRuntime, undo, translate])

    const handleKeyDown = useCallback(
        (event: React.KeyboardEvent<HTMLDivElement>) => {
            if (isEditableTarget(event.target)) return
            const action = resolveCanvasShortcut(event)
            if (action === 'temporary-pan') {
                event.preventDefault()
                setSpacePanning(true)
                return
            }
            if (action === 'dismiss') {
                closeMenus()
                if (referencePicker) {
                    cancelReferencePick()
                    return
                }
                clearSelection()
                return
            }
            if (readOnly) return
            const command = event.ctrlKey || event.metaKey
            if (action === 'undo' || action === 'redo') {
                event.preventDefault()
                const wantRedo = action === 'redo'
                const ui = useUiStore.getState()
                const maskSession = ui.imageEditSession
                if (maskSession && (maskSession.mode === 'erase' || maskSession.mode === 'repaint')) {
                    const mask = getMaskOverlay(maskSession.nodeId)
                    if (mask) {
                        if (wantRedo) mask.redo()
                        else mask.undo()
                    }
                    return
                }
                if (ui.videoEditSession?.mode === 'region') {
                    ui.patchVideoEditSession(
                        wantRedo
                            ? redoVideoSubtitleSelection(ui.videoEditSession)
                            : undoVideoSubtitleSelection(ui.videoEditSession)
                    )
                    return
                }
                if (ui.touchEditSession) {
                    if (!wantRedo) {
                        const next = undoTouchEditSession(ui.touchEditSession)
                        ui.patchTouchEditSession(next)
                    }
                    return
                }
                if (ui.layerSplitSession) {
                    const next = wantRedo
                        ? redoLayerSplitSession(ui.layerSplitSession)
                        : undoLayerSplitSession(ui.layerSplitSession)
                    ui.patchLayerSplitSession(next)
                    return
                }
                if (canvasRuntime) {
                    if (wantRedo) message.info(translate('components.canvas.canvas.98935d1b'))
                    else undoCanvas()
                } else if (wantRedo) redo()
                else undo()
                return
            }
            if (command && event.key === 'Backspace') {
                const ui = useUiStore.getState()
                if (ui.videoEditSession?.mode === 'region') {
                    event.preventDefault()
                    ui.patchVideoEditSession(resetVideoSubtitleSelection(ui.videoEditSession))
                    return
                }
            }
            if (action === 'copy') {
                const copyableIds = selectedNodeIds.filter(
                    (id) => !nodes.find((node) => node.id === id)?.data.flowBinding
                )
                copiedNodeIdsRef.current = copyableIds
                setCanPaste(copyableIds.length > 0)
                return
            }
            if (action === 'paste' || action === 'duplicate') {
                event.preventDefault()
                duplicateCanvasNodes(action === 'duplicate' ? selectedNodeIds : copiedNodeIdsRef.current)
                return
            }
            if (action === 'delete' && selectedNodeIds.length) {
                event.preventDefault()
                confirmDelete(selectedNodeIds)
                return
            }
            if (!expandZoomLocked && (action === 'zoom-in' || action === 'zoom-out')) {
                event.preventDefault()
                if (action === 'zoom-in') void zoomIn({duration: 120})
                else void zoomOut({duration: 120})
                return
            }
            if (action === 'edge-flow' || action === 'edge-reference' || action === 'edge-sequence') {
                setEdgeKind(action === 'edge-flow' ? 'flow' : action === 'edge-reference' ? 'reference' : 'sequence')
            }
        },
        [
            cancelReferencePick,
            canvasRuntime,
            clearSelection,
            closeMenus,
            confirmDelete,
            duplicateCanvasNodes,
            expandZoomLocked,
            nodes,
            readOnly,
            redo,
            referencePicker,
            selectedNodeIds,
            setEdgeKind,
            undo,
            undoCanvas,
            zoomIn,
            zoomOut,
            translate
        ]
    )

    const contextNode = contextMenu ? nodes.find((node) => node.id === contextMenu.nodeId) : undefined
    const handleNodesChange = useCallback(
        (changeset: NodeChangeset<FlowNode>) => {
            const changes = changeset.toArray()
            if (!changes.length) return
            const effectiveChanges = readOnly ? changes.filter((change) => change.type === 'select') : changes
            if (!effectiveChanges.length) return

            const groupIds = new Set(groups.map((group) => group.id))
            for (const change of effectiveChanges) {
                if (change.type !== 'dimensions' || !('id' in change) || !groupIds.has(change.id)) continue
                if (change.resizing) resizingRef.current = true
            }

            const measuredHandles = new Map<string, FlowNode['handles']>()
            if (cullFreeCanvas) {
                for (const change of effectiveChanges) {
                    if (change.type !== 'dimensions') continue
                    const handles = getInternalNode(change.id)?.internals.handleBounds
                    if (handles) measuredHandles.set(change.id, [...(handles.source ?? []), ...(handles.target ?? [])])
                }
            }
            setVisibleNodes((current) => {
                const next = new NodeChangeset(effectiveChanges).applyTo(current)
                if (!measuredHandles.size) return next
                return next.map((node) =>
                    measuredHandles.has(node.id)
                        ? {
                              ...node,
                              handles: measuredHandles.get(node.id)
                          }
                        : node
                )
            })
            const persistentChanges = filterSmartEditPersistentChanges(
                effectiveChanges,
                useUiStore.getState().scopeKey
            ).filter((change) => change.type !== 'dimensions')

            if (boxSelectingRef.current) {
                const canvasNodeIds = new Set(nodes.map((node) => node.id))
                for (const change of effectiveChanges) {
                    if (change.type !== 'select' || !canvasNodeIds.has(change.id)) continue
                    if (change.selected) marqueeSelectedNodeIdsRef.current.add(change.id)
                    else marqueeSelectedNodeIdsRef.current.delete(change.id)
                }
                const nonSelectSemantic = persistentChanges.filter(
                    (change) =>
                        change.type !== 'position' &&
                        change.type !== 'select' &&
                        'id' in change &&
                        canvasNodeIds.has(change.id)
                ) as NodeChange<CanvasNode>[]
                if (nonSelectSemantic.length) onNodesChange(new NodeChangeset(nonSelectSemantic))
                return
            }

            const semanticChanges = persistentChanges.filter(
                (change) => change.type !== 'position' && 'id' in change && nodes.some((node) => node.id === change.id)
            ) as NodeChange<CanvasNode>[]
            if (semanticChanges.length) {
                onNodesChange(new NodeChangeset(semanticChanges))
                scheduleOverlayUpdate()
            }
        },
        [cullFreeCanvas, getInternalNode, groups, nodes, onNodesChange, readOnly, scheduleOverlayUpdate]
    )

    const handleSelectionStart = useCallback(() => {
        boxSelectingRef.current = true
        marqueeSelectedNodeIdsRef.current.clear()
        setBoxSelecting(true)
    }, [])

    const handleSelectionEnd = useCallback(() => {
        const ids = [...marqueeSelectedNodeIdsRef.current]
        boxSelectingRef.current = false
        setBoxSelecting(false)
        selectNodes(ids)
        scheduleOverlayUpdate()
    }, [scheduleOverlayUpdate, selectNodes])

    const prepareAlignmentCandidates = useCallback(
        (draggedFlowNodes: FlowNode[]) => {
            snappedWorldPositionsRef.current = null
            setAlignmentGuides((current) => (current == null ? current : null))
            if (!gridSnapEnabled || draggedFlowNodes.some((node) => node.type !== 'node')) {
                alignmentCandidatesRef.current = []
                return
            }
            const draggedIds = new Set(draggedFlowNodes.map((node) => node.id))
            const draggedBusinessNodes = nodes.filter((node) => draggedIds.has(node.id))
            if (!draggedBusinessNodes.length) {
                alignmentCandidatesRef.current = []
                return
            }
            alignmentCandidatesRef.current = nodes
                .filter((node) => !draggedIds.has(node.id))
                .map((node) => {
                    const size = nodeDimensions(node)
                    return {
                        id: node.id,
                        x: node.position.x,
                        y: node.position.y,
                        width: size.width,
                        height: size.height
                    }
                })
        },
        [gridSnapEnabled, nodes]
    )

    const applyAlignment = useCallback(
        (draggedFlowNodes: FlowNode[]) => {
            if (!gridSnapEnabled || !draggedFlowNodes.length || !alignmentCandidatesRef.current.length) {
                snappedWorldPositionsRef.current = null
                setAlignmentGuides((current) => (current == null ? current : null))
                return draggedFlowNodes
            }
            const draggedIds = new Set(draggedFlowNodes.map((node) => node.id))
            const draggedBusinessNodes = nodes.filter((node) => draggedIds.has(node.id))
            const worldPositions = toWorldPositions(draggedFlowNodes, groups)
            const worldById = new Map(worldPositions.map((item) => [item.id, item.position]))
            const movingBounds = boundsOfRects(
                draggedBusinessNodes.flatMap((node): AlignmentRect[] => {
                    const position = worldById.get(node.id)
                    if (!position) return []
                    const size = nodeDimensions(node)
                    return [{id: node.id, x: position.x, y: position.y, width: size.width, height: size.height}]
                })
            )
            if (!movingBounds) return draggedFlowNodes

            const currentViewport = getViewport()
            const match = findAlignment(
                movingBounds,
                alignmentCandidatesRef.current,
                8 / Math.max(currentViewport.zoom, 0.05)
            )
            const guides =
                !match.verticalGuides.length && !match.horizontalGuides.length
                    ? null
                    : {vertical: match.verticalGuides, horizontal: match.horizontalGuides}
            setAlignmentGuides((current) => (sameAlignmentGuides(current, guides) ? current : guides))

            const snappedWorldPositions = worldPositions.map((item) => ({
                id: item.id,
                position: {x: item.position.x + match.dx, y: item.position.y + match.dy}
            }))
            snappedWorldPositionsRef.current = snappedWorldPositions
            if (!match.dx && !match.dy) return draggedFlowNodes

            const snappedFlowNodes = draggedFlowNodes.map((node) => ({
                ...node,
                position: {x: node.position.x + match.dx, y: node.position.y + match.dy}
            }))
            const snappedById = new Map(snappedFlowNodes.map((node) => [node.id, node.position]))
            setVisibleNodes((current) => {
                let changed = false
                const next = current.map((node) => {
                    const position = snappedById.get(node.id)
                    if (!position) return node
                    if (node.position.x === position.x && node.position.y === position.y) return node
                    changed = true
                    return {...node, position}
                })
                return changed ? next : current
            })
            return snappedFlowNodes
        },
        [getViewport, gridSnapEnabled, groups, nodes]
    )

    const clearAlignmentGuides = useCallback(() => {
        setAlignmentGuides((current) => (current == null ? current : null))
    }, [])

    const handleNodeDragStart: OnNodeDrag<FlowNode> = useCallback(
        (_, node, draggedNodes) => {
            draggingRef.current = true
            prepareAlignmentCandidates(draggedNodes.length ? draggedNodes : [node])
            canvasRef.current?.classList.add('canvas--dragging-nodes')
            beginGraphTransaction()
            const finalDraggedNodes = draggedNodes.length ? draggedNodes : [node]
            const businessNode =
                finalDraggedNodes.length === 1 ? nodes.find((item) => item.id === finalDraggedNodes[0].id) : undefined
            if (businessNode?.data.gridStoryboardOrigin) {
                useGridStoryboardDragStore.getState().beginReturn(businessNode.id)
            } else {
                useGridStoryboardDragStore.getState().clear()
            }
        },
        [beginGraphTransaction, nodes, prepareAlignmentCandidates]
    )
    const handleNodeDrag: OnNodeDrag<FlowNode> = useCallback(
        (event, node, draggedNodes) => {
            const returningNodeId = useGridStoryboardDragStore.getState().returningNodeId
            const returningNode = returningNodeId ? nodes.find((item) => item.id === returningNodeId) : undefined
            if (returningNode?.data.gridStoryboardOrigin && 'clientX' in event && 'clientY' in event) {
                const point = screenToFlowPosition({x: event.clientX, y: event.clientY})
                const target = resolveGridStoryboardReturnTarget(
                    nodes,
                    returningNode.data.gridStoryboardOrigin.gridNodeId,
                    point
                )
                useGridStoryboardDragStore.getState().setDropTarget(target)
                dragOverlayNodesRef.current = draggedNodes.length ? draggedNodes : [node]
                scheduleOverlayUpdate()
                return
            }
            dragOverlayNodesRef.current = applyAlignment(draggedNodes.length ? draggedNodes : [node])
            scheduleOverlayUpdate()
        },
        [applyAlignment, nodes, scheduleOverlayUpdate, screenToFlowPosition]
    )
    const handleNodeDragStop: OnNodeDrag<FlowNode> = useCallback(
        (event, node, draggedNodes) => {
            draggingRef.current = false
            const finalDraggedNodes = draggedNodes.length ? draggedNodes : [node]
            dragOverlayNodesRef.current = finalDraggedNodes
            canvasRef.current?.classList.remove('canvas--dragging-nodes')
            clearAlignmentGuides()
            alignmentCandidatesRef.current = []
            const returnState = useGridStoryboardDragStore.getState()
            const returningNode = returnState.returningNodeId
                ? nodes.find((item) => item.id === returnState.returningNodeId)
                : undefined
            const returnPoint =
                returningNode?.data.gridStoryboardOrigin && 'clientX' in event && 'clientY' in event
                    ? screenToFlowPosition({x: event.clientX, y: event.clientY})
                    : null
            const originGridNode = returningNode?.data.gridStoryboardOrigin
                ? nodes.find((item) => item.id === returningNode.data.gridStoryboardOrigin?.gridNodeId)
                : undefined
            const returnTarget =
                returningNode?.data.gridStoryboardOrigin && returnPoint
                    ? resolveGridStoryboardReturnTarget(
                          nodes,
                          returningNode.data.gridStoryboardOrigin.gridNodeId,
                          returnPoint
                      )
                    : null
            const returnInsideGrid = Boolean(
                originGridNode && returnPoint && gridStoryboardContainsCanvasPoint(originGridNode, returnPoint)
            )
            returnState.clear()
            if (returningNode && returnTarget) {
                snappedWorldPositionsRef.current = null
                if (returnTarget.occupied) {
                    commitGraphTransaction()
                    setVisibleNodes(preparedNodes)
                    scheduleOverlayUpdate()
                    message.warning(translate('components.canvas.canvas.2dec88a3'))
                    return
                }
                if (insertNodeIntoGridStoryboard(returningNode.id, returnTarget)) {
                    scheduleOverlayUpdate()
                    message.success(translate('components.canvas.canvas.672e5cfb'))
                    return
                }
            }
            if (returningNode && returnInsideGrid) {
                snappedWorldPositionsRef.current = null
                commitGraphTransaction()
                setVisibleNodes(preparedNodes)
                scheduleOverlayUpdate()
                message.warning(translate('components.canvas.canvas.78859069'))
                return
            }
            if (node.type === 'group') {
                snappedWorldPositionsRef.current = null
                moveGroup(node.id, node.position)
                scheduleOverlayUpdate()
                return
            }
            commitNodePositions(snappedWorldPositionsRef.current ?? toWorldPositions(finalDraggedNodes, groups))
            snappedWorldPositionsRef.current = null
            scheduleOverlayUpdate()
        },
        [
            clearAlignmentGuides,
            commitGraphTransaction,
            commitNodePositions,
            groups,
            insertNodeIntoGridStoryboard,
            moveGroup,
            nodes,
            preparedNodes,
            scheduleOverlayUpdate,
            screenToFlowPosition,
            translate
        ]
    )
    const handleSelectionDragStart: SelectionDragHandler<FlowNode> = useCallback(
        (_, draggedNodes) => {
            draggingRef.current = true
            prepareAlignmentCandidates(draggedNodes)
            canvasRef.current?.classList.add('canvas--dragging-nodes')
            beginGraphTransaction()
        },
        [beginGraphTransaction, prepareAlignmentCandidates]
    )
    const handleSelectionDrag: SelectionDragHandler<FlowNode> = useCallback(
        (_, draggedNodes) => {
            dragOverlayNodesRef.current = applyAlignment(draggedNodes)
            scheduleOverlayUpdate()
        },
        [applyAlignment, scheduleOverlayUpdate]
    )
    const handleSelectionDragStop: SelectionDragHandler<FlowNode> = useCallback(
        (_, draggedNodes) => {
            draggingRef.current = false
            dragOverlayNodesRef.current = draggedNodes
            canvasRef.current?.classList.remove('canvas--dragging-nodes')
            clearAlignmentGuides()
            alignmentCandidatesRef.current = []
            commitNodePositions(snappedWorldPositionsRef.current ?? toWorldPositions(draggedNodes, groups))
            snappedWorldPositionsRef.current = null
            scheduleOverlayUpdate()
        },
        [clearAlignmentGuides, commitNodePositions, groups, scheduleOverlayUpdate]
    )
    const handleEdgeContextMenu: EdgeMouseHandler<FlowEdge> = useCallback(
        (event, edge) => {
            event.preventDefault()
            if (readOnly) return
            Modal.confirm({
                title: translate('components.canvas.canvas.7d7dae10'),
                content: translate('components.canvas.canvas.fa6e33fc'),
                okText: translate('components.canvas.canvas.274c0925'),
                cancelText: translate('components.canvas.canvas.000894d0'),
                className: 'create-flow-modal',
                onOk: () => deleteEdges([edge.id])
            })
        },
        [deleteEdges, readOnly, translate]
    )
    const handlePaneClick = useCallback(() => {
        closeMenus()
        setRevealedEmptyActionNodeId(null)
        clearSelection()
        if (canvasMode === 'free') publishCanvasAssistantReferenceSelection(useUiStore.getState().scopeKey, [])
    }, [clearSelection, closeMenus, canvasMode])
    const setViewportMoving = useCallback(
        (moving: boolean) => {
            const canvas = canvasRef.current
            if (canvasMode !== 'free' || !canvas) return
            canvas.classList.toggle('is-viewport-moving', moving)
            setMediaViewportMoving(canvas, moving)
            setEdgeViewportMoving?.(moving)
        },
        [setEdgeViewportMoving, canvasMode]
    )
    const handleMoveStart = useCallback(() => {
        closeMenus()
        setViewportMoving(true)
    }, [closeMenus, setViewportMoving])
    const handleMoveEnd: OnMoveEnd = useCallback(
        (_, nextViewport) => {
            if (wheelViewportRef.current) return
            liveViewportRef.current = nextViewport
            updateCanvasOverview(nextViewport)
            setViewportMoving(false)
            setViewport(nextViewport)
            lodLayerRef.current?.draw(nextViewport)
            scheduleOverlayUpdate()
        },
        [scheduleOverlayUpdate, setViewport, setViewportMoving, updateCanvasOverview]
    )
    const hasTrackedOverlays = Boolean(
        selectedNodeIds.length ||
        emptyActionNode ||
        imageEditSession ||
        videoEditSession ||
        videoClipSession ||
        touchEditSession ||
        layerSplitSession ||
        layerComposeActive
    )
    const handleMove: OnMove = useCallback(
        (_, nextViewport) => {
            if (wheelViewportRef.current) return
            liveViewportRef.current = nextViewport
            lodLayerRef.current?.draw(nextViewport)
            if (canvasMode === 'flow') {
                updateCanvasOverview(nextViewport)
                const nextReactLod = nodeLod(nextViewport.zoom)
                if (nextReactLod !== reactLodRef.current) {
                    reactLodRef.current = nextReactLod
                    setReactLod(nextReactLod)
                }
            }
            if (hasTrackedOverlays) scheduleOverlayUpdate()
        },
        [hasTrackedOverlays, scheduleOverlayUpdate, canvasMode, updateCanvasOverview]
    )
    const setWheelZoomIntent = useCallback(
        (pressed: boolean) => {
            setEdgeViewportMoving?.(pressed)
        },
        [setEdgeViewportMoving]
    )
    const startWheelZoom = useCallback(() => {
        handleMoveStart()
        wheelViewportRef.current = getViewport()
    }, [getViewport, handleMoveStart])
    const previewWheelZoom = useCallback((next: Viewport | null) => {
        wheelViewportRef.current = next
        dotGridRef.current?.previewViewport(next)
    }, [])
    const commitWheelZoom = useCallback(
        (next: Viewport) => {
            liveViewportRef.current = next
            setViewport(next)
            setViewportMoving(false)
            scheduleOverlayUpdate()
        },
        [scheduleOverlayUpdate, setViewport, setViewportMoving]
    )
    const canStartWheelZoom = useCallback(() => {
        const options = optionsStore.getState()
        const connection = connectionStore.getState().connection
        return Boolean(
            options.panZoom &&
            !options.userSelectionActive &&
            !connection.inProgress &&
            !draggingRef.current &&
            !resizingRef.current
        )
    }, [connectionStore, optionsStore])
    const cancelWheelZoom = useCallback(() => {
        wheelViewportRef.current = null
        setViewportMoving(false)
        scheduleOverlayUpdate()
    }, [scheduleOverlayUpdate, setViewportMoving])
    useCanvasWheelZoom({
        canvas: canvasRef,
        enabled:
            canvasMode === 'free' &&
            !expandZoomLocked &&
            !referencePicker &&
            !imageEditSession &&
            !videoEditSession &&
            !videoClipSession &&
            !touchEditSession &&
            !layerSplitSession &&
            !layerComposeActive,
        getViewport,
        setViewport: setFlowViewport,
        canStart: canStartWheelZoom,
        onIntent: setWheelZoomIntent,
        onStart: startWheelZoom,
        onPreview: previewWheelZoom,
        onCommit: commitWheelZoom,
        onCancel: cancelWheelZoom
    })

    const handleNodeClick: NodeMouseHandler<FlowNode> = useCallback(
        (event, node) => {
            if (readOnly) {
                selectNodes([node.id])
                return
            }
            closeMenus()
            setRevealedEmptyActionNodeId(
                node.type === 'node' && isNodeEmptyActionTarget(node.data, isNodeConnected(edges, node.id))
                    ? node.id
                    : null
            )
            if (referencePicker && node.type === 'node') {
                event.preventDefault()
                const target = nodes.find((item) => item.id === referencePicker.targetNodeId)
                const candidate = nodes.find((item) => item.id === node.id)
                if (!target || !candidate) return
                const disabledReason =
                    referencePickDisabledReason(target, candidate) ||
                    connectedVideoDisabledReason(candidate, target, useUiStore.getState())
                if (disabledReason) {
                    message.info(disabledReason)
                    return
                }
                completeReferencePick(node.id)
                return
            }
            if (node.type === 'group') {
                event.preventDefault()
                const group = groups.find((item) => item.id === node.id)
                if (group) selectNodes(group.childIds)
                return
            }
            const nextSelectedIds = canvasAssistantPointerSelection(selectedNodeIds, node.id, event.shiftKey)
            if (canvasMode === 'free' && node.type === 'node')
                publishCanvasAssistantReferenceSelection(useUiStore.getState().scopeKey, nextSelectedIds)
            selectNodes(nextSelectedIds)
        },
        [
            closeMenus,
            completeReferencePick,
            edges,
            groups,
            nodes,
            readOnly,
            referencePicker,
            selectNodes,
            selectedNodeIds,
            canvasMode
        ]
    )
    const handleNodeDoubleClick: NodeMouseHandler<FlowNode> = useCallback(
        (event, node) => {
            if (node.type !== 'node') return
            event.preventDefault()
            event.stopPropagation()
            closeMenus()
            selectNodes([node.id])
            focusNodeInViewport(node)
            if (!readOnly && node.data.kind === 'text' && node.data.textEditingEnabled) {
                window.requestAnimationFrame(() => requestTextEditorFocus(node.id))
            }
        },
        [closeMenus, focusNodeInViewport, readOnly, selectNodes]
    )
    const handleNodeMouseEnter: NodeMouseHandler<FlowNode> = useCallback(
        (_, node) => {
            setHoveredNodeId(node.type === 'node' ? node.id : null)
            if (emptyActionsLeaveTimerRef.current !== null) {
                window.clearTimeout(emptyActionsLeaveTimerRef.current)
                emptyActionsLeaveTimerRef.current = null
            }
            setHoveredEmptyActionNodeId(
                node.type === 'node' && isNodeEmptyActionTarget(node.data, isNodeConnected(edges, node.id))
                    ? node.id
                    : null
            )
        },
        [edges]
    )
    const isPointerOverEmptyActionsTarget = useCallback((nodeId: string) => {
        const {x, y} = emptyActionsPointerRef.current
        if (emptyNextStepsRef.current?.containsPoint(x, y)) return true
        const hit = document.elementFromPoint(x, y)
        if (!(hit instanceof Element)) return false
        if (hit.closest('.node-empty-next-steps')) return true
        const safeId =
            typeof CSS !== 'undefined' && typeof CSS.escape === 'function'
                ? CSS.escape(nodeId)
                : nodeId.replace(/\\/g, '\\\\').replace(/"/g, '\\"')
        return Boolean(hit.closest(`.react-flow__node[data-id="${safeId}"]`))
    }, [])
    const scheduleReleaseEmptyActions = useCallback(
        (nodeId: string | null) => {
            if (emptyActionsLeaveTimerRef.current !== null) window.clearTimeout(emptyActionsLeaveTimerRef.current)
            emptyActionsLeaveTimerRef.current = window.setTimeout(() => {
                emptyActionsLeaveTimerRef.current = null
                if (nodeId && isPointerOverEmptyActionsTarget(nodeId)) return
                setHoveredEmptyActionNodeId((current) => {
                    if (nodeId && current !== nodeId) return current
                    return null
                })
            }, 160)
        },
        [isPointerOverEmptyActionsTarget]
    )
    const handleNodeMouseLeave: NodeMouseHandler<FlowNode> = useCallback(
        (event, node) => {
            emptyActionsPointerRef.current = {x: event.clientX, y: event.clientY}
            setHoveredNodeId((current) => (current === node.id ? null : current))
            scheduleReleaseEmptyActions(node.id)
        },
        [scheduleReleaseEmptyActions]
    )
    const keepEmptyActionsOpen = useCallback(() => {
        if (emptyActionsLeaveTimerRef.current === null) return
        window.clearTimeout(emptyActionsLeaveTimerRef.current)
        emptyActionsLeaveTimerRef.current = null
    }, [])
    const releaseEmptyActions = useCallback(() => {
        scheduleReleaseEmptyActions(hoveredEmptyActionNodeId)
    }, [hoveredEmptyActionNodeId, scheduleReleaseEmptyActions])

    useEffect(() => {
        if (!hoveredEmptyActionNodeId) return
        const trackPointer = (event: PointerEvent) => {
            emptyActionsPointerRef.current = {x: event.clientX, y: event.clientY}
            if (isPointerOverEmptyActionsTarget(hoveredEmptyActionNodeId)) keepEmptyActionsOpen()
            else if (emptyActionsLeaveTimerRef.current === null) scheduleReleaseEmptyActions(hoveredEmptyActionNodeId)
        }
        window.addEventListener('pointermove', trackPointer, {passive: true})
        return () => window.removeEventListener('pointermove', trackPointer)
    }, [hoveredEmptyActionNodeId, isPointerOverEmptyActionsTarget, keepEmptyActionsOpen, scheduleReleaseEmptyActions])
    const copyNodeForPaste = useCallback(
        (nodeId: string) => {
            const node = useUiStore.getState().nodes.find((item) => item.id === nodeId)
            if (node?.data.flowBinding) {
                message.info(translate('components.canvas.canvas.44b30347'))
                closeMenus()
                return
            }
            copiedNodeIdsRef.current = [nodeId]
            setCanPaste(true)
            closeMenus()
            message.success(translate('components.canvas.canvas.e549e739'))
        },
        [closeMenus, translate]
    )
    const copyNodeToSystemClipboard = useCallback(
        async (node: CanvasNode) => {
            if (node.data.flowBinding) {
                message.info(translate('components.canvas.canvas.0dd4dc08'))
                closeMenus()
                return
            }
            try {
                if (!navigator.clipboard?.writeText) throw new Error('clipboard unavailable')
                await navigator.clipboard.writeText(
                    JSON.stringify(
                        {
                            type: 'node',
                            kind: node.data.kind,
                            title: node.data.title,
                            prompt: node.data.prompt,
                            documentContent: node.data.documentContent,
                            mediaUrl: node.data.mediaUrl
                        },
                        null,
                        2
                    )
                )
                message.success(translate('components.canvas.canvas.8ebdf98b'))
            } catch {
                message.error(translate('components.canvas.canvas.17fa1cfe'))
            } finally {
                closeMenus()
            }
        },
        [closeMenus, translate]
    )
    const currentViewport = getViewport()
    const showOverview =
        canvasMode === 'flow' &&
        lodActive &&
        !referencePicker &&
        !imageEditSession &&
        !videoEditSession &&
        !videoClipSession &&
        !touchEditSession &&
        !layerSplitSession &&
        !layerComposeActive
    const canvas = (
        <div
            ref={canvasRef}
            data-guide="canvas"
            className={`canvas${canvasMode === 'free' ? ' canvas--free' : ''}${expandZoomLocked ? ' is-zoom-locked' : ''}`}
            role="region"
            aria-label={
                canvasMode === 'flow'
                    ? translate('components.canvas.canvas.6e415cce')
                    : translate('components.canvas.canvas.59de1f2a')
            }
            tabIndex={0}
            onKeyDown={handleKeyDown}
            onKeyUp={(event) => {
                if (event.code === 'Space') setSpacePanning(false)
            }}
            onBlur={() => setSpacePanning(false)}
            onDoubleClick={readOnly ? undefined : handleCanvasDoubleClick}
        >
            {!readOnly ? <CanvasToolbar /> : null}
            {canvasMode === 'flow' && <CanvasControls readOnly={readOnly} />}
            {!readOnly && <CanvasLabels />}
            {referencePicker ? (
                <div className="reference-picker-banner" role="status">
                    <span>
                        <StudioChromeIcon name="reference" fallback={<SelectOutlined />} />
                        {referencePicker.targetKind === 'frame_breakdown'
                            ? translate('components.canvas.canvas.6c195e9e')
                            : translate('components.canvas.canvas.7bccfeca')}
                    </span>
                    <button type="button" onClick={cancelReferencePick}>
                        {translate('components.canvas.canvas.9ea53084')}
                    </button>
                    <button
                        type="button"
                        aria-label={
                            referencePicker.targetKind === 'frame_breakdown'
                                ? translate('components.canvas.canvas.d220a41b')
                                : translate('components.canvas.canvas.054f4236')
                        }
                        onClick={cancelReferencePick}
                    >
                        <CloseOutlined />
                    </button>
                </div>
            ) : null}
            <ReactFlow<FlowNode, FlowEdge>
                nodes={showOverview ? EMPTY_FLOW_NODES : accessSafeNodes}
                edges={showOverview || referencePicker ? EMPTY_FLOW_EDGES : readonlySafeEdges}
                nodeTypes={nodeTypes}
                edgeTypes={edgeTypes}
                connectionLineComponent={EnergyConnectionLine}
                defaultViewport={viewport}
                fitView={readOnly}
                minZoom={CANVAS_MIN_ZOOM}
                maxZoom={CANVAS_MAX_ZOOM}
                zoomOnScroll={false}
                zoomOnPinch={!expandZoomLocked}
                panOnScroll
                panOnScrollMode={PanOnScrollMode.Vertical}
                zoomActivationKeyCode={expandZoomLocked ? null : CANVAS_ZOOM_KEY}
                zoomOnDoubleClick={false}
                nodeDragThreshold={4}
                connectionMode={ConnectionMode.Strict}
                connectionRadius={CONNECTION_RADIUS_PX}
                nodesDraggable={!readOnly && !expandZoomLocked}
                nodesConnectable={!readOnly && !expandZoomLocked}
                edgesReconnectable={!readOnly && !expandZoomLocked}
                onNodesChange={handleNodesChange}
                onEdgesChange={readOnly ? undefined : onEdgesChange}
                onConnect={readOnly ? undefined : handleConnect}
                isValidConnection={isValidConnection}
                onConnectStart={readOnly ? undefined : handleConnectStart}
                onConnectEnd={readOnly ? undefined : handleConnectEnd}
                onNodeClick={handleNodeClick}
                onNodeDoubleClick={handleNodeDoubleClick}
                onNodeMouseEnter={readOnly ? undefined : handleNodeMouseEnter}
                onNodeMouseLeave={readOnly ? undefined : handleNodeMouseLeave}
                onNodeDragStart={readOnly ? undefined : handleNodeDragStart}
                onNodeDrag={readOnly ? undefined : handleNodeDrag}
                onNodeDragStop={readOnly ? undefined : handleNodeDragStop}
                onSelectionDragStart={readOnly ? undefined : handleSelectionDragStart}
                onSelectionDrag={readOnly ? undefined : handleSelectionDrag}
                onSelectionDragStop={readOnly ? undefined : handleSelectionDragStop}
                onSelectionStart={handleSelectionStart}
                onSelectionEnd={handleSelectionEnd}
                onNodeContextMenu={readOnly ? undefined : handleNodeContextMenu}
                onEdgeContextMenu={readOnly ? undefined : handleEdgeContextMenu}
                onPaneContextMenu={readOnly ? undefined : handlePaneContextMenu}
                onPaneClick={handlePaneClick}
                onMoveStart={handleMoveStart}
                onMove={handleMove}
                onMoveEnd={handleMoveEnd}
                deleteKeyCode={null}
                selectionKeyCode={CANVAS_SELECTION_KEY}
                selectionOnDrag={canvasTool === 'select' && !spacePanning}
                panOnDrag={readOnly || canvasTool === 'pan' || spacePanning ? true : [1]}
                panActivationKeyCode={CANVAS_PAN_KEY}
                noDragClassName="nodrag"
                noPanClassName="nopan"
                noWheelClassName="nowheel"
                selectionMode={SelectionMode.Partial}
                onlyRenderVisibleElements={!videoClipSession && canvasMode === 'flow'}
                forceColorMode={isDarkMode ? 'dark' : 'light'}
                proOptions={proOptions}
            >
                {canvasMode === 'free' ? (
                    <FreeDotGrid ref={dotGridRef} animate={!readOnly} />
                ) : (
                    <Background
                        color="var(--ant-color-border-secondary)"
                        gap={24}
                        size={1.6}
                        variant={BackgroundVariant.Dots}
                        patternClassName="canvas-grid-dot"
                    />
                )}
                {miniMapOpen && nodes.length <= 500 ? (
                    <MiniMap
                        className="canvas-minimap"
                        pannable={!expandZoomLocked}
                        zoomable={!expandZoomLocked}
                        nodeColor="var(--ant-color-primary-border)"
                        maskColor="var(--ant-color-fill)"
                    />
                ) : null}
            </ReactFlow>
            {alignmentGuides ? (
                <div className="alignment-guides" aria-hidden="true">
                    {alignmentGuides.vertical.map((guide) => (
                        <i
                            key={`vertical:${guide}`}
                            className="alignment-guides__vertical"
                            style={{left: currentViewport.x + guide * currentViewport.zoom}}
                        />
                    ))}
                    {alignmentGuides.horizontal.map((guide) => (
                        <i
                            key={`horizontal:${guide}`}
                            className="alignment-guides__horizontal"
                            style={{top: currentViewport.y + guide * currentViewport.zoom}}
                        />
                    ))}
                </div>
            ) : null}
            {showOverview ? (
                <CanvasLodLayer
                    ref={lodLayerRef}
                    nodes={overviewNodes}
                    edges={hideEdges ? [] : edges}
                    viewport={liveViewportRef.current}
                    selectedNodeIds={selectedNodeIds}
                    tool={spacePanning ? 'pan' : canvasTool}
                    onSelect={selectNodes}
                    onFocusNode={focusNodeInViewport}
                />
            ) : null}

            {!readOnly && (showFlowEmptyGuide || showFreeEmptyGuide) ? (
                <CanvasEmptyGuide
                    mode={canvasMode}
                    onOpenChat={handleOpenChatPanel}
                    onShortcut={handleEmptyShortcut}
                    onCanvasMenu={readOnly ? undefined : handleEmptyGuideCanvasMenu}
                />
            ) : null}
            {!readOnly ? (
                <input
                    ref={fileInputRef}
                    hidden
                    type="file"
                    accept="image/jpeg,image/png,image/webp,video/mp4,video/webm,audio/*,.txt,.md,.markdown"
                    onChange={(event) => {
                        handleUpload(event.target.files?.[0])
                        event.target.value = ''
                    }}
                />
            ) : null}

            {!readOnly && floatingMenu ? (
                <PaneContextMenu
                    boundsRef={canvasRef}
                    key={`${floatingMenu.mode}:${floatingMenu.client.x}:${floatingMenu.client.y}`}
                    client={floatingMenu.client}
                    canPaste={canPaste}
                    canUndo={canvasRuntime ? canvasRuntime.undoAvailable : historyPast.length > 0}
                    saving={saveStatus === 'saving'}
                    sourceKind={nodes.find((node) => node.id === floatingMenu.sourceId)?.data.kind}
                    connectionRole={floatingMenu.connectionRole}
                    platform={typeof navigator !== 'undefined' && /Mac/i.test(navigator.platform) ? 'mac' : 'win'}
                    mode={floatingMenu.mode}
                    canvasMode={canvasMode}
                    onAdd={createMenuNode}
                    onPaste={() => duplicateCanvasNodes(copiedNodeIdsRef.current)}
                    onUndo={undoCanvas}
                    onUpload={handleUploadRequest}
                    onSave={() => void handleSave()}
                    onClose={() => setFloatingMenu(null)}
                />
            ) : null}

            {!readOnly && floatingMenu?.sourceId && floatingMenu.anchorClient ? (
                <PendingConnectionLine
                    nodeId={floatingMenu.sourceId}
                    side={floatingMenu.connectionRole ?? 'source'}
                    end={floatingMenu.anchorClient}
                />
            ) : null}

            {!readOnly && contextMenu && contextNode ? (
                <NodeContextMenu
                    boundsRef={canvasRef}
                    nodeId={contextNode.id}
                    client={contextMenu.client}
                    canPaste={canPaste && !contextNode.data.flowBinding}
                    locked={Boolean(contextNode.data.flowBinding)}
                    variant={isGridStoryboardNode(contextNode.data) ? 'grid_storyboard' : 'default'}
                    onCopy={() => copyNodeForPaste(contextNode.id)}
                    onDuplicate={() => {
                        closeMenus()
                        duplicateCanvasNodes([contextNode.id])
                    }}
                    onPaste={() => {
                        closeMenus()
                        duplicateCanvasNodes(copiedNodeIdsRef.current)
                    }}
                    onDelete={() => {
                        closeMenus()
                        confirmDelete([contextNode.id])
                    }}
                    onCopyToClipboard={() => void copyNodeToSystemClipboard(contextNode)}
                />
            ) : null}

            {emptyStepsChrome.map(({key, value: node, exiting}) => (
                <NodeEmptyNextSteps
                    key={key}
                    ref={exiting ? null : emptyNextStepsRef}
                    nodeId={node.id}
                    kind={node.data.kind}
                    exiting={exiting}
                    onPointerEnter={(event) => {
                        emptyActionsPointerRef.current = {x: event.clientX, y: event.clientY}
                        keepEmptyActionsOpen()
                    }}
                    onPointerLeave={(event) => {
                        emptyActionsPointerRef.current = {x: event.clientX, y: event.clientY}
                        releaseEmptyActions()
                    }}
                />
            ))}

            {composerChrome.map(({key, exiting}) => (
                <OverlayActiveContext.Provider key={key} value={!exiting}>
                    <NodeAgentDock
                        nodeId={key}
                        exiting={exiting}
                        revealBelow={revealAgentDockBelow}
                        ref={exiting ? null : agentDockRef}
                    />
                </OverlayActiveContext.Provider>
            ))}
            {mediaChrome.map(({key, exiting}) => (
                <OverlayActiveContext.Provider key={key} value={!exiting}>
                    <NodeMediaToolbar
                        nodeId={key}
                        exiting={exiting}
                        ref={exiting ? null : mediaToolbarRef}
                        onBoundsChange={exiting ? undefined : reserveMediaToolbarBounds}
                    />
                </OverlayActiveContext.Provider>
            ))}
            {textChrome.map(({key, exiting}) => (
                <TextEditingToolbar
                    key={key}
                    nodeId={key}
                    exiting={exiting}
                    ref={exiting ? null : textEditingToolbarRef}
                />
            ))}
            {!readOnly && selectionChrome === 'gridStoryboard' ? (
                <GridStoryboardToolbar ref={gridStoryboardToolbarRef} />
            ) : null}
            {!readOnly && imageEditSession ? (
                <ImageEditDock key={editorSessionKey(imageEditSession)} ref={imageEditDockRef} />
            ) : null}
            {!readOnly && videoEditSession ? (
                <VideoEditDock key={editorSessionKey(videoEditSession)} ref={videoEditDockRef} />
            ) : null}
            {!readOnly && videoClipSession ? (
                <VideoClipDock key={editorSessionKey(videoClipSession)} ref={videoClipDockRef} />
            ) : null}
            {!readOnly && touchEditSession ? (
                <TouchEditDock key={editorSessionKey(touchEditSession)} ref={touchEditDockRef} />
            ) : null}
            {!readOnly && layerSplitSession ? (
                <LayerSplitChrome key={editorSessionKey(layerSplitSession)} ref={layerSplitChromeRef} />
            ) : null}
            {!readOnly && layerComposeActive ? <LayerComposeChrome ref={layerComposeChromeRef} /> : null}
            {!readOnly ? <EditorSourceGuard /> : null}
            {canvasMode === 'free' &&
            !readOnly &&
            !expandZoomLocked &&
            (selectionChrome === 'multiSelect' || selectionChrome === 'group') ? (
                <SelectionConnection
                    key={JSON.stringify(selectedNodeIds)}
                    ref={selectionConnectionRef}
                    sources={selectedNodeIds}
                    onConnect={connectSelection}
                    resolveOverviewTarget={showOverview ? resolveOverviewConnectionTarget : undefined}
                    onDragStart={startSelectionConnectionMotion}
                    onDragEnd={stopSelectionConnectionMotion}
                />
            ) : null}
            {!readOnly && selectionChrome === 'multiSelect' ? <SelectionToolbar ref={selectionToolbarRef} /> : null}
            {!readOnly ? <GroupToolbar ref={groupToolbarRef} visible={selectionChrome === 'group'} /> : null}
        </div>
    )

    if (canvasMode === 'flow') return canvas

    return (
        <div className="free-canvas-layout">
            {canvas}
            <div className="free-canvas-layout__dock">
                <CanvasControls readOnly={readOnly} />
            </div>
        </div>
    )
}

export function Canvas({
    onSave,
    readOnly = false
}: {
    onSave?: () => void | Promise<void> | undefined
    readOnly?: boolean
}) {
    useTranslation()
    return (
        <ReactFlowProvider>
            <EdgeAnimationProvider>
                <CanvasInner onSave={onSave} readOnly={readOnly} />
            </EdgeAnimationProvider>
            {!readOnly ? <CanvasLayerSplitRecovery /> : null}
        </ReactFlowProvider>
    )
}

function pointerFromEvent(event: MouseEvent | TouchEvent, state: FinalConnectionState): XYPosition {
    if ('changedTouches' in event && event.changedTouches[0]) {
        return {x: event.changedTouches[0].clientX, y: event.changedTouches[0].clientY}
    }
    if ('clientX' in event) return {x: event.clientX, y: event.clientY}
    return state.pointer ?? {x: 0, y: 0}
}

function isEditableTarget(target: EventTarget | null): boolean {
    if (!(target instanceof HTMLElement)) return false
    return Boolean(target.closest('input, textarea, select, [contenteditable="true"]'))
}

function toWorldPositions(flowNodes: FlowNode[], groups: Group[]): Array<{id: string; position: XYPosition}> {
    const groupById = new Map(groups.map((group) => [group.id, group]))
    return flowNodes.flatMap((node) => {
        if (node.type !== 'node') return []
        const group = node.parentId ? groupById.get(node.parentId) : undefined
        return [
            {
                id: node.id,
                position: group
                    ? {x: group.position.x + node.position.x, y: group.position.y + node.position.y}
                    : node.position
            }
        ]
    })
}

function rectFromDom(rect: DOMRect): {
    left: number
    top: number
    right: number
    bottom: number
    width: number
    height: number
} {
    return {
        left: rect.left,
        top: rect.top,
        right: rect.right,
        bottom: rect.bottom,
        width: rect.width,
        height: rect.height
    }
}

function sameAlignmentGuides(
    current: {vertical: number[]; horizontal: number[]} | null,
    next: {vertical: number[]; horizontal: number[]} | null
): boolean {
    if (current === next) return true
    if (!current || !next) return false
    return (
        current.vertical.length === next.vertical.length &&
        current.horizontal.length === next.horizontal.length &&
        current.vertical.every((guide, index) => guide === next.vertical[index]) &&
        current.horizontal.every((guide, index) => guide === next.horizontal[index])
    )
}

export function prepareVisibleEdges(
    edges: FlowEdge[],
    visibleNodeIds: ReadonlySet<string>,
    selectedNodeIds: string[],
    useFreeCanvasEdgeTheme = false
): FlowEdge[] {
    const focusedIds = new Set(selectedNodeIds)

    return edges
        .filter((edge) => visibleNodeIds.has(edge.source) && visibleNodeIds.has(edge.target))
        .map((edge) => {
            const kind = edge.data?.kind ?? 'flow'
            const color = useFreeCanvasEdgeTheme ? 'var(--ant-color-border)' : canvasEdgeColor(kind)
            const related = focusedIds.has(edge.source) || focusedIds.has(edge.target)
            const muted = focusedIds.size > 0 && !related
            const energized = Boolean(edge.animated) || related
            const markerEnd =
                typeof edge.markerEnd === 'object' && edge.markerEnd ? {...edge.markerEnd, color} : edge.markerEnd
            return {
                ...edge,
                type: 'energy',
                animated: false,
                label: related ? edge.data?.label : undefined,
                className: [
                    edge.className,
                    related ? 'edge--related' : '',
                    energized ? 'edge--energy' : '',
                    muted ? 'edge--muted' : ''
                ]
                    .filter(Boolean)
                    .join(' '),
                data: {
                    ...edge.data,
                    kind: edge.data?.kind ?? 'flow',
                    label: edge.data?.label ?? '',
                    energy: energized
                },
                markerEnd,
                style: {
                    ...edge.style,
                    stroke: color,
                    strokeDasharray: 'none',
                    strokeWidth: related ? 2 : 1.35,
                    opacity: muted ? 0.24 : 0.78
                }
            }
        })
}
