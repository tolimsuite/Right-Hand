'use client'

import {translate as translateGlobal} from '@/locales'
import {type Connection, EdgeChangeset, NodeChangeset, type Viewport, type XYPosition} from '@xyflow/react'
import {create} from 'zustand'
import {guardReadOnlyActions} from '@/utils/studio/read-only'
import type {
    CanvasNode,
    CanvasTool,
    ChatMessage,
    ComposerRef,
    ConversationState,
    Diagnostic,
    DirectorSceneData,
    EdgeKind,
    EmotionSession,
    FlowEdge,
    FrameBreakdownSourceInput,
    Group,
    ImageEditSession,
    LayerSplitSession,
    Mode,
    NodeData,
    NodeKind,
    SavedAsset,
    Skill,
    Task,
    Template,
    TouchEditSession,
    VideoAudioTool,
    VideoClipSession,
    VideoEditSession,
    VideoSubtitleMode,
    WorkspaceData,
    WorkspaceSnapshot,
    Zone
} from '@/types'
import {createEmotionSession, patchEmotionSession} from '@/utils/studio/emotion-session'
import {editorSource} from '@/utils/studio/editor-source'
import {findLabel, nodeHasLabelContent} from '@/utils/studio/node-labels'
import {DEFAULT_STUDIO_ZONES, STUDIO_NODE_META, STUDIO_TEMPLATES} from '@/utils/studio/catalog'
import {isDirectorDefaultNodeTitle} from '@/utils/studio/director-compatibility'
import {
    applyTemplateToSnapshot,
    assignMediaSequenceTitles,
    createEdge,
    createId,
    createNode,
    diagnoseGraph,
    duplicateNodes,
    nextMediaTitle,
    repairDiagnostics
} from '@/utils/studio/graph'
import {
    groupNodes,
    moveGroup,
    recalculateGroups,
    reconcileGroupsForNodes,
    resizeGroup,
    setGroupColor,
    ungroupNodes
} from '@/utils/studio/group'
import {buildMergedGridStoryboardFromNodes} from '@/utils/studio/group-storyboard-bridge'
import {type Arrangement, arrangeNodes} from '@/utils/studio/selection-layout'
import {placeNodeBeside, placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {
    GRID_STORYBOARD_MAX_HEIGHT,
    GRID_STORYBOARD_MIN_HEIGHT,
    NODE_DEFAULT_DIMENSIONS,
    nodeDimensions
} from '@/utils/studio/node-lod'
import {videoAudioToolDefinition} from '@/utils/studio/video-audio-tool'
import {tidyCanvasNodes} from '@/utils/studio/canvas-tidy'
import {
    canConnectNodes,
    connectedVideoDisabledReason,
    manualNodeConnectionDisabledReason
} from '@/utils/studio/library-link'
import {composerRefNodeId, removeVideoReference, sourceKeyOfRef, upsertComposerRef} from '@/utils/studio/composer-refs'
import {
    applyConnectionReference,
    clearConnectionReference,
    type ReferencePromptDraft,
    removeComposerRefs
} from '@/utils/studio/connection-reference'
import {createEmptyTouchEditSession} from '@/utils/studio/touch-edit-session-model'
import {createEmptyLayerSplitSession} from '@/utils/studio/layer-split'
import {createVideoEditSession} from '@/utils/studio/video-subtitle-selection'
import {patchGeneratingEdges} from '@/utils/studio/generating-edges'
import {collectNodeBlobUrls} from '@/utils/studio/node-blob-urls'
import {revokeObjectUrls} from '@/utils/object-url'
import {
    nodeToComposerRef,
    referencePickDisabledReason,
    type ReferencePickerState,
    withVideoReference
} from '@/utils/studio/reference-picker'
import {normalizeFrameBreakdownDimensions} from '@/utils/studio/frame-breakdown'
import {DEFAULT_CONVERSATION} from '@/utils/studio/conversation'
import {mergeFlowBusinessForHistory} from '@/utils/studio/flow-workspace'
import {createDefaultDirectorScene} from '@/utils/studio/director-scene'
import {DIRECTOR_BATCH_SHOT_LIMIT} from '@/components/studio/director/director-batch-shots'
import type {StudioEmptyPresetId} from '@/utils/studio/node-empty-next-steps'
import {applyEmptyPreset, type EmptyPresetRoleOverrides} from '@/utils/studio/apply-empty-preset'
import {patchNodeAndReferences} from '@/utils/studio/node-reference-sync'
import {
    patchGridStoryboardCell,
    resolveGridStoryboardCellAspectRatio,
    resolveGridStoryboardCellCanvasSize,
    resolveGridStoryboardCellMediaKind,
    resolveGridStoryboardReferenceSource
} from '@/utils/studio/image-grid-storyboard'
import type {GridStoryboardDropTarget} from '@/utils/studio/grid-storyboard-transfer'
import {applySmartEditCommand} from '@/utils/studio/smart-edit-commands'
import {invalidateMissingSmartEditSources, pruneSmartEditDismissals} from '@/utils/studio/smart-edit-validation'
import {isSmartEditSourceCandidate, smartEditMediaClips} from '@/utils/studio/smart-edit'

type SaveStatus = 'idle' | 'saving' | 'saved' | 'error'
type NodeFilter = 'all' | 'rerun'

interface UiState {
    scopeKey: string
    canvasMode: Mode
    title: string
    nodes: CanvasNode[]
    edges: FlowEdge[]
    zones: Zone[]
    groups: Group[]
    viewport: Viewport
    tasks: Task[]
    messages: ChatMessage[]
    conversation: ConversationState
    savedAssets: SavedAsset[]
    directorScenes: Record<string, DirectorSceneData>
    personalTemplates: Template[]
    personalSkills: Skill[]
    reducedMotion: boolean
    hydrated: boolean
    loading: boolean
    loadError: string
    selectedNodeIds: string[]
    activeNodeId: string | null
    diagnostics: Diagnostic[]
    selectedDiagnosticIds: string[]
    nodeFilter: NodeFilter
    referencePicker: ReferencePickerState | null
    edgeKind: EdgeKind
    canvasTool: CanvasTool
    miniMapOpen: boolean
    hideEdges: boolean
    gridSnapEnabled: boolean
    leftCollapsed: boolean
    rightCollapsed: boolean
    directorOpenNodeId: string | null
    emotionSession: EmotionSession | null
    openEmotionSession: (nodeId: string) => void
    patchEmotionSession: (
        sessionId: string,
        patch: Partial<
            Pick<
                EmotionSession,
                'faces' | 'selectedFaceId' | 'phase' | 'manualMode' | 'detectionStatus' | 'quality' | 'count'
            >
        >
    ) => void
    closeEmotionSession: (sessionId?: string) => void
    imageLightingNodeId: string | null
    imageMultiAngleNodeId: string | null
    imageEditSession: ImageEditSession | null
    videoEditSession: VideoEditSession | null
    videoClipSession: VideoClipSession | null
    touchEditSession: TouchEditSession | null
    layerSplitSession: LayerSplitSession | null
    chatContextNodeIds: string[]
    dirtyRevision: number
    saveStatus: SaveStatus
    savedAt: string
    saveError: string
    historyPast: WorkspaceSnapshot[]
    historyFuture: WorkspaceSnapshot[]
    transactionBaseline: WorkspaceSnapshot | null
    readOnly: boolean
    beginLoad: (scopeKey: string, options?: {readOnly?: boolean}) => void
    hydrate: (workspace: WorkspaceData, options?: {reconcileInteraction?: boolean; readOnly?: boolean}) => void
    setCanvasMode: (mode: Mode) => void
    setTitle: (title: string, markDirty?: boolean) => void
    setLoadError: (message: string) => void
    addNode: (
        kind: NodeKind,
        position?: XYPosition,
        options?: Partial<NodeData>,
        connection?: {
            nodeId: string
            role: 'source' | 'target'
            kind?: EdgeKind
        }
    ) => string
    addUserNode: (...args: Parameters<UiState['addNode']>) => string | null
    applyEmptyPreset: (
        anchorNodeId: string,
        presetId: StudioEmptyPresetId,
        roleOverrides?: EmptyPresetRoleOverrides
    ) => string | null
    deriveAudioNodes: (sourceNodeId: string, options: Partial<NodeData>[], select?: boolean) => string[]
    deriveImageNode: (
        sourceNodeId: string,
        generationOptions: NonNullable<NodeData['generationOptions']>,
        imagePurpose: NodeData['imagePurpose'],
        label: string,
        prompt?: string
    ) => string | null
    deriveVideoAudioPair: (
        sourceNodeId: string,
        operation: VideoAudioTool
    ) => {videoNodeId: string; audioNodeId: string} | null
    addConnection: (connection: Connection, kind?: EdgeKind) => void
    addUserConnection: (connection: Connection, kind?: EdgeKind) => string | undefined
    addUserConnections: (sourceIds: readonly string[], targetId: string, kind?: EdgeKind) => string | undefined
    applyNodeChanges: (changes: NodeChangeset<CanvasNode>) => void
    commitNodePositions: (positions: Array<{id: string; position: XYPosition}>) => void
    applyEdgeChanges: (changes: EdgeChangeset<FlowEdge>) => void
    beginGraphTransaction: () => void
    commitGraphTransaction: () => void
    selectNodes: (ids: string[]) => void
    clearSelection: () => void
    deleteNodes: (ids: string[], validate?: (next: WorkspaceSnapshot) => void) => void
    deleteEdges: (ids: string[]) => void
    duplicateNodes: (ids?: string[]) => void
    arrangeNodes: (ids: string[], arrangement: Arrangement) => void
    tidyCanvas: () => void
    groupNodes: (ids: string[]) => void
    ungroupNodes: (ids: string[]) => void
    moveGroup: (groupId: string, position: XYPosition) => void
    resizeGroup: (groupId: string, frame: {position: XYPosition; width: number; height: number}) => void
    resizeNodeFrame: (nodeId: string, frame: {position: XYPosition; width: number; height: number}) => void
    mergeNodesToGridStoryboard: (ids: string[]) => string | null
    extractGridStoryboardCell: (gridNodeId: string, cellId: string, dropPoint: XYPosition) => string | null
    insertNodeIntoGridStoryboard: (nodeId: string, target: GridStoryboardDropTarget) => boolean
    convertGroupToGridStoryboard: (groupId: string) => string | null
    setGroupColor: (groupId: string, colorTag: string | null) => void
    saveNodesToAssets: (ids: string[]) => number
    attachNodesToChat: (ids: string[]) => void
    clearChatContext: () => void
    updateNodeData: (id: string, patch: Partial<NodeData>, recordHistory?: boolean) => void
    setFrameBreakdownSource: (
        targetNodeId: string,
        source: FrameBreakdownSourceInput,
        recordHistory?: boolean
    ) => boolean
    setNodeLabels: (ids: string[], color?: NodeData['labelColor']) => void
    applyTemplate: (template: Template, offset?: XYPosition) => void
    undo: () => void
    redo: () => void
    setViewport: (viewport: Viewport) => void
    setNodeFilter: (filter: NodeFilter) => void
    beginReferencePick: (targetNodeId: string) => void
    cancelReferencePick: () => void
    completeReferencePick: (sourceNodeId: string) => boolean
    removeComposerReference: (targetNodeId: string, ref: ComposerRef, draft: ReferencePromptDraft) => boolean
    setEdgeKind: (kind: EdgeKind) => void
    setCanvasTool: (tool: CanvasTool) => void
    setMiniMapOpen: (open: boolean) => void
    setHideEdges: (hide: boolean) => void
    setGridSnapEnabled: (enabled: boolean) => void
    setReducedMotion: (value: boolean) => void
    setLeftCollapsed: (value: boolean) => void
    setRightCollapsed: (value: boolean) => void
    openDirector: (nodeId: string) => void
    closeDirector: () => void
    openImageLighting: (nodeId: string) => void
    closeImageLighting: () => void
    openImageMultiAngle: (nodeId: string) => void
    closeImageMultiAngle: () => void
    openImageEditSession: (session: ImageEditSession) => void
    patchImageEditSession: (patch: Partial<ImageEditSession>) => void
    closeImageEditSession: (expected?: ImageEditSession | null) => void
    openVideoEditSession: (input: {nodeId: string; mode: VideoSubtitleMode}) => void
    patchVideoEditSession: (patch: Partial<VideoEditSession>) => void
    closeVideoEditSession: (expected?: VideoEditSession | null) => void
    openVideoClipSession: (input: VideoClipSession) => void
    patchVideoClipSession: (patch: Partial<VideoClipSession>) => void
    closeVideoClipSession: (expected?: VideoClipSession | null) => void
    openTouchEditSession: (input: {nodeId: string}) => void
    patchTouchEditSession: (patch: Partial<TouchEditSession>) => void
    closeTouchEditSession: (expected?: TouchEditSession | null) => void
    openLayerSplitSession: (input: {nodeId: string}) => void
    patchLayerSplitSession: (patch: Partial<LayerSplitSession>) => void
    closeLayerSplitSession: (expected?: LayerSplitSession | null) => void
    upsertTask: (task: Task) => void
    patchTask: (id: string, patch: Partial<Task>) => void
    removeTask: (id: string) => void
    addMessage: (message: Omit<ChatMessage, 'id' | 'createdAt'>) => string
    updateMessage: (id: string, patch: Partial<Omit<ChatMessage, 'id' | 'createdAt'>>) => void
    clearMessages: () => void
    setConversation: (conversation: ConversationState) => void
    runDiagnostics: () => Diagnostic[]
    setSelectedDiagnostics: (ids: string[]) => void
    repairSelectedDiagnostics: () => void
    setDirectorScene: (scene: DirectorSceneData) => void
    saveCurrentTemplate: (name: string) => void
    deletePersonalTemplate: (id: string) => void
    savePersonalSkill: (name: string, description: string) => void
    deletePersonalSkill: (id: string) => void
    addDirectorCapture: (sourceNodeId: string, mediaUrl: string, title?: string) => string
    addDirectorCaptures: (sourceNodeId: string, items: Array<{mediaUrl: string; title?: string}>) => string[]
    addDirectorTimelineOutput: (sourceNodeId: string, summary: string) => string
    addDirectorVideoOutput: (sourceNodeId: string, mediaUrl: string, resourceId?: string) => string
    markSaving: () => void
    markSaved: (savedAt: string, revision?: number) => void
    markSaveError: (message: string) => void
}

export function selectTasks(state: UiState): Task[] {
    return state.tasks
}

const emptyViewport: Viewport = {x: 38, y: 72, zoom: 1}

function cleanSnapshot(state: Pick<UiState, 'nodes' | 'edges' | 'zones' | 'groups'>): WorkspaceSnapshot {
    return {
        nodes: structuredClone(state.nodes).map((node) => ({
            ...node,
            selected: false,
            data: {...node.data, highlightRefNodeId: undefined}
        })),
        edges: structuredClone(state.edges).map((edge) => ({...edge, selected: false})),
        zones: structuredClone(state.zones),
        groups: structuredClone(state.groups)
    }
}

function snapshotEqual(a: WorkspaceSnapshot, b: WorkspaceSnapshot): boolean {
    if (
        a.nodes.length !== b.nodes.length ||
        a.edges.length !== b.edges.length ||
        a.zones.length !== b.zones.length ||
        a.groups.length !== b.groups.length
    )
        return false
    for (let index = 0; index < a.nodes.length; index += 1) {
        const left = a.nodes[index]
        const right = b.nodes[index]
        if (
            left.id !== right.id ||
            left.type !== right.type ||
            left.position.x !== right.position.x ||
            left.position.y !== right.position.y ||
            left.width !== right.width ||
            left.height !== right.height ||
            left.parentId !== right.parentId ||
            left.hidden !== right.hidden ||
            left.data.updatedAt !== right.data.updatedAt
        )
            return false
    }
    for (let index = 0; index < a.edges.length; index += 1) {
        const left = a.edges[index]
        const right = b.edges[index]
        if (
            left.id !== right.id ||
            left.source !== right.source ||
            left.target !== right.target ||
            left.sourceHandle !== right.sourceHandle ||
            left.targetHandle !== right.targetHandle ||
            left.data?.kind !== right.data?.kind ||
            left.data?.label !== right.data?.label
        )
            return false
    }
    return JSON.stringify(a.zones) === JSON.stringify(b.zones) && JSON.stringify(a.groups) === JSON.stringify(b.groups)
}

function historyLimit(snapshot: WorkspaceSnapshot): number {
    const count = snapshot.nodes.length
    if (count > 800) return 8
    if (count > 500) return 12
    if (count > 250) return 24
    return 50
}

function appendHistory(
    history: WorkspaceSnapshot[],
    snapshot: WorkspaceSnapshot,
    current: WorkspaceSnapshot
): WorkspaceSnapshot[] {
    return [...history, snapshot].slice(-historyLimit(current))
}

function withRecordedSnapshot(
    state: UiState,
    next: WorkspaceSnapshot,
    baseline = cleanSnapshot(state)
): Partial<UiState> {
    const recorded = {...next, nodes: pruneSmartEditDismissals(next.nodes, next.edges)}
    return {
        ...recorded,
        emotionSession: null,
        selectedNodeIds: [],
        activeNodeId: null,
        historyPast: appendHistory(state.historyPast, baseline, recorded),
        historyFuture: [],
        diagnostics: [],
        selectedDiagnosticIds: [],
        dirtyRevision: state.dirtyRevision + 1
    }
}

function planConnections(
    state: UiState,
    connections: readonly Connection[],
    kind: EdgeKind,
    manual: boolean
): {snapshot?: WorkspaceSnapshot; reason?: string} {
    const nodesById = new Map(state.nodes.map((node) => [node.id, node]))
    const changedNodes = new Map<string, CanvasNode>()
    let edges = state.edges
    const incomingByTarget = new Map<string, Set<string>>()
    for (const connection of connections) {
        const source = nodesById.get(connection.source)
        const target = nodesById.get(connection.target)
        if (!source || !target)
            return {
                reason:
                    manual && connections.length > 1
                        ? translateGlobal('components.supporting.stores.canvas.ui.587236e7')
                        : undefined
            }
        if (source.id === target.id)
            return {
                reason:
                    manual && connections.length > 1
                        ? translateGlobal('components.supporting.stores.canvas.ui.d1fba0d7')
                        : undefined
            }
        if (manual) {
            const reason = manualNodeConnectionDisabledReason(source, target, {
                canvasMode: state.canvasMode,
                nodes: state.nodes,
                edges
            })
            if (reason) return {reason}
        }
        if (!canConnectNodes(source.data.kind, target.data.kind)) return {}
        if (target.data.kind === 'smart_edit' && !isSmartEditSourceCandidate(target.id, source)) {
            return {
                reason:
                    manual && connections.length > 1
                        ? translateGlobal('components.supporting.stores.canvas.ui.5297276b')
                        : undefined
            }
        }

        let incoming = incomingByTarget.get(target.id)
        if (!incoming) {
            incoming = new Set(state.edges.filter((edge) => edge.target === target.id).map((edge) => edge.source))
            incomingByTarget.set(target.id, incoming)
        }
        const nextTargetData = applyConnectionReference(source, target)
        if (nextTargetData) {
            const updated = {...target, data: nextTargetData}
            nodesById.set(target.id, updated)
            changedNodes.set(target.id, updated)
        }
        if (!incoming.has(source.id)) {
            incoming.add(source.id)
            if (edges === state.edges) edges = [...edges]
            edges.push(
                createEdge(source.id, target.id, target.data.kind === 'smart_edit' ? 'reference' : kind, connection)
            )
        }
    }
    if (!changedNodes.size && edges === state.edges) return {}
    return {
        snapshot: {
            nodes: changedNodes.size ? state.nodes.map((node) => changedNodes.get(node.id) ?? node) : state.nodes,
            edges,
            zones: state.zones,
            groups: state.groups
        }
    }
}

export const useUiStore = create<UiState>((set, get) =>
    guardReadOnlyActions<UiState>(
        {
            readOnly: false,
            scopeKey: '',
            canvasMode: 'free',
            title: 'Right-Hand',
            nodes: [],
            edges: [],
            zones: [],
            groups: [],
            viewport: emptyViewport,
            tasks: [],
            messages: [],
            conversation: structuredClone(DEFAULT_CONVERSATION),
            savedAssets: [],
            directorScenes: {},
            personalTemplates: [],
            personalSkills: [],
            reducedMotion: false,
            hydrated: false,
            loading: true,
            loadError: '',
            selectedNodeIds: [],
            activeNodeId: null,
            diagnostics: [],
            selectedDiagnosticIds: [],
            nodeFilter: 'all',
            referencePicker: null,
            edgeKind: 'flow',
            canvasTool: 'select',
            miniMapOpen: false,
            hideEdges: false,
            gridSnapEnabled: true,
            leftCollapsed: true,
            rightCollapsed: true,
            directorOpenNodeId: null,
            imageLightingNodeId: null,
            emotionSession: null,
            imageMultiAngleNodeId: null,
            imageEditSession: null,
            videoEditSession: null,
            videoClipSession: null,
            touchEditSession: null,
            layerSplitSession: null,
            chatContextNodeIds: [],
            dirtyRevision: 0,
            saveStatus: 'idle',
            savedAt: '',
            saveError: '',
            historyPast: [],
            historyFuture: [],
            transactionBaseline: null,

            beginLoad: (scopeKey, options) =>
                set({
                    readOnly: options?.readOnly === true,
                    scopeKey,
                    canvasMode: 'free',
                    title: 'Right-Hand',
                    nodes: [],
                    edges: [],
                    zones: [],
                    groups: [],
                    tasks: [],
                    messages: [],
                    conversation: structuredClone(DEFAULT_CONVERSATION),
                    savedAssets: [],
                    directorScenes: {},
                    personalTemplates: [],
                    personalSkills: [],
                    hydrated: false,
                    loading: true,
                    loadError: '',
                    selectedNodeIds: [],
                    activeNodeId: null,
                    diagnostics: [],
                    selectedDiagnosticIds: [],
                    nodeFilter: 'all',
                    referencePicker: null,
                    historyPast: [],
                    historyFuture: [],
                    transactionBaseline: null,
                    directorOpenNodeId: null,
                    imageLightingNodeId: null,
                    emotionSession: null,
                    imageMultiAngleNodeId: null,
                    imageEditSession: null,
                    videoEditSession: null,
                    videoClipSession: null,
                    touchEditSession: null,
                    layerSplitSession: null,
                    chatContextNodeIds: [],
                    canvasTool: 'select',
                    miniMapOpen: false,
                    hideEdges: false,
                    gridSnapEnabled: true,
                    leftCollapsed: true,
                    rightCollapsed: true
                }),

            hydrate: (workspace, options) => {
                const previous = get()
                const readOnly = options?.readOnly ?? previous.readOnly
                const preserveConversationUi =
                    !readOnly &&
                    previous.hydrated &&
                    previous.scopeKey === workspace.scopeKey &&
                    previous.canvasMode === 'free' &&
                    (workspace.canvasMode ?? 'free') === 'free'
                const reconcileInteraction = options?.reconcileInteraction === true && preserveConversationUi
                const previousNodes = new Map(previous.nodes.map((node) => [node.id, node]))
                const availableNodes = new Map(workspace.nodes.map((node) => [node.id, node]))
                const retainsNode = (id: string | null | undefined) =>
                    Boolean(
                        reconcileInteraction &&
                        id &&
                        availableNodes.has(id) &&
                        availableNodes.get(id)?.data.kind === previousNodes.get(id)?.data.kind
                    )
                const retainSession = <T extends {nodeId: string}>(session: T | null): T | null =>
                    session && retainsNode(session.nodeId) ? session : null
                const availableSelectionIds = new Set([
                    ...availableNodes.keys(),
                    ...(workspace.groups ?? []).map((group) => group.id)
                ])
                const selectedNodeIds = reconcileInteraction
                    ? previous.selectedNodeIds.filter((id) => availableSelectionIds.has(id))
                    : []
                const selectedIds = new Set(selectedNodeIds)
                const localEditJobs = new Map(
                    previous.scopeKey === workspace.scopeKey
                        ? previous.nodes.flatMap((node) =>
                              node.data.kind === 'smart_edit' && node.data.smartEdit?.jobId
                                  ? [[node.id, node.data.smartEdit.jobId] as const]
                                  : []
                          )
                        : []
                )
                const nodes = assignMediaSequenceTitles(
                    workspace.nodes.map((node) => {
                        const jobId = localEditJobs.get(node.id)
                        const localOptions = retainsNode(node.id)
                            ? previousNodes.get(node.id)?.data.imageToolOptions
                            : undefined
                        const data = {
                            ...node.data,
                            ...(localOptions?.sourceNodeId === node.id ? {imageToolOptions: localOptions} : {}),
                            ...(node.data.kind === 'director' && isDirectorDefaultNodeTitle(node.data.title)
                                ? {title: translateGlobal('components.supporting.stores.canvas.ui.2c6bdb8a')}
                                : {}),
                            ...(jobId && node.data.smartEdit
                                ? {
                                      status: 'generating' as const,
                                      smartEdit: {...node.data.smartEdit, jobId}
                                  }
                                : {})
                        }
                        return {...node, ...(readOnly ? {hidden: false} : {}), selected: selectedIds.has(node.id), data}
                    })
                )
                const openDirector = preserveConversationUi
                    ? previous.nodes.find(
                          (node) => node.id === previous.directorOpenNodeId && node.data.kind === 'director'
                      )
                    : undefined
                const directorSceneId = openDirector?.data.directorSceneId
                const retainedDirector =
                    openDirector &&
                    directorSceneId &&
                    workspace.directorScenes[directorSceneId] &&
                    nodes.some((node) => node.id === openDirector.id && node.data.directorSceneId === directorSceneId)
                set({
                    scopeKey: workspace.scopeKey,
                    readOnly,
                    canvasMode: workspace.canvasMode ?? 'free',
                    title: workspace.title,
                    nodes,
                    edges: patchGeneratingEdges(workspace.edges, nodes),
                    zones: workspace.zones,
                    groups: workspace.groups ?? [],
                    viewport: reconcileInteraction
                        ? previous.viewport
                        : (workspace.viewport ??
                          (workspace.canvasMode === 'flow'
                              ? {
                                    ...emptyViewport,
                                    zoom: 0.78
                                }
                              : emptyViewport)),
                    tasks: workspace.tasks.filter(
                        (task) => task.resultKind !== 'director_space' && task.remoteTaskType !== 'director_space_gen'
                    ),
                    messages: localEditJobs.size ? previous.messages : workspace.messages,
                    conversation: workspace.conversation ?? structuredClone(DEFAULT_CONVERSATION),
                    savedAssets: workspace.savedAssets ?? [],
                    directorScenes: workspace.directorScenes,
                    personalTemplates: workspace.personalTemplates ?? [],
                    personalSkills: workspace.personalSkills ?? [],
                    reducedMotion: reconcileInteraction ? previous.reducedMotion : false,
                    hydrated: true,
                    loading: false,
                    loadError: '',
                    selectedNodeIds,
                    activeNodeId:
                        reconcileInteraction &&
                        previous.activeNodeId &&
                        availableSelectionIds.has(previous.activeNodeId)
                            ? previous.activeNodeId
                            : null,
                    diagnostics: [],
                    selectedDiagnosticIds: [],
                    nodeFilter: reconcileInteraction ? previous.nodeFilter : 'all',
                    referencePicker: retainsNode(previous.referencePicker?.targetNodeId)
                        ? previous.referencePicker
                        : null,
                    dirtyRevision: 0,
                    saveStatus: 'saved',
                    savedAt: workspace.savedAt,
                    saveError: '',
                    historyPast: [],
                    historyFuture: [],
                    transactionBaseline: null,
                    directorOpenNodeId: retainedDirector ? openDirector.id : null,
                    imageLightingNodeId: retainsNode(previous.imageLightingNodeId)
                        ? previous.imageLightingNodeId
                        : null,
                    emotionSession: retainSession(previous.emotionSession),
                    imageMultiAngleNodeId: retainsNode(previous.imageMultiAngleNodeId)
                        ? previous.imageMultiAngleNodeId
                        : null,
                    imageEditSession: retainSession(previous.imageEditSession),
                    videoEditSession: retainSession(previous.videoEditSession),
                    videoClipSession: retainSession(previous.videoClipSession),
                    touchEditSession: retainSession(previous.touchEditSession),
                    layerSplitSession: retainSession(previous.layerSplitSession),
                    chatContextNodeIds: preserveConversationUi
                        ? previous.chatContextNodeIds.filter((id) => nodes.some((node) => node.id === id))
                        : [],
                    canvasTool: reconcileInteraction ? previous.canvasTool : 'select',
                    miniMapOpen: reconcileInteraction ? previous.miniMapOpen : false,
                    hideEdges: reconcileInteraction ? previous.hideEdges : false,
                    gridSnapEnabled: reconcileInteraction ? previous.gridSnapEnabled : true,
                    leftCollapsed: reconcileInteraction ? previous.leftCollapsed : true,
                    rightCollapsed: preserveConversationUi ? previous.rightCollapsed : true
                })
            },

            setCanvasMode: (canvasMode) =>
                set((state) => ({
                    canvasMode,
                    emotionSession: null,
                    referencePicker: null,
                    nodeFilter: state.referencePicker?.previousNodeFilter ?? state.nodeFilter,
                    zones:
                        canvasMode === 'flow'
                            ? state.zones.length
                                ? state.zones
                                : structuredClone(DEFAULT_STUDIO_ZONES)
                            : [],
                    dirtyRevision: state.dirtyRevision + 1
                })),
            setLoadError: (message) => set({loading: false, loadError: message}),
            setTitle: (title, markDirty = true) =>
                set((state) => ({
                    title,
                    dirtyRevision: markDirty ? state.dirtyRevision + 1 : state.dirtyRevision
                })),

            addNode: (kind, position = {x: 80, y: 80}, options = {}, connection) => {
                let nodeOptions = options
                let pendingScene: DirectorSceneData | null = null
                if (kind === 'director' && !options.directorSceneId) {
                    const scene = createDefaultDirectorScene()
                    scene.name = translateGlobal('components.supporting.stores.canvas.ui.d4d0067b')
                    pendingScene = scene
                    nodeOptions = {
                        title: translateGlobal('components.supporting.stores.canvas.ui.2c6bdb8a'),
                        ...options,
                        directorSceneId: scene.id
                    }
                }
                const currentNodes = get().nodes
                const sequencedNodes =
                    kind === 'image' || kind === 'video' ? assignMediaSequenceTitles(currentNodes) : currentNodes
                if (
                    (kind === 'image' || kind === 'video') &&
                    (!nodeOptions.title || nodeOptions.title === STUDIO_NODE_META[kind].label)
                ) {
                    nodeOptions = {...nodeOptions, title: nextMediaTitle(kind, sequencedNodes)}
                }
                const draft = createNode(kind, position, nodeOptions)
                const size = nodeDimensions(draft)
                const occupied = sequencedNodes.map((item) => toNodeRect(item))
                const safePosition = placeNodeWithoutOverlap(position, size, occupied)
                let node =
                    safePosition.x === position.x && safePosition.y === position.y
                        ? draft
                        : {...draft, position: safePosition}
                const state = get()
                const neighbor = connection && state.nodes.find((item) => item.id === connection.nodeId)
                const source = neighbor && connection?.role === 'target' ? node : neighbor
                const target = neighbor && connection?.role === 'target' ? neighbor : node
                const connected = Boolean(
                    source &&
                    target &&
                    canConnectNodes(source.data.kind, target.data.kind) &&
                    (target.data.kind !== 'smart_edit' || isSmartEditSourceCandidate(target.id, source))
                )
                const targetData = connected && source && target ? applyConnectionReference(source, target) : null
                if (targetData && target?.id === node.id) node = {...node, data: targetData}
                const nextNodes = [
                    ...sequencedNodes.map((item) => {
                        if (targetData && item.id === target?.id) return {...item, data: targetData, selected: false}
                        return item.selected ? {...item, selected: false} : item
                    }),
                    {...node, selected: true}
                ]
                const nextEdges =
                    connected && source && target
                        ? [...state.edges, createEdge(source.id, target.id, connection?.kind ?? state.edgeKind)]
                        : state.edges
                set({
                    ...withRecordedSnapshot(state, {
                        nodes: nextNodes,
                        edges: nextEdges,
                        zones: state.zones,
                        groups: state.groups
                    }),
                    selectedNodeIds: [node.id],
                    activeNodeId: node.id,
                    chatContextNodeIds: [node.id]
                })
                if (pendingScene) get().setDirectorScene(pendingScene)
                return node.id
            },

            addUserNode: (kind, position, options, connection) => {
                const state = get()
                if (state.canvasMode !== 'free') return null
                const neighbor = connection && state.nodes.find((node) => node.id === connection.nodeId)
                if (connection) {
                    const endpoint = {data: {kind}}
                    if (
                        !neighbor ||
                        (connection.role === 'source'
                            ? manualNodeConnectionDisabledReason(neighbor, endpoint, state)
                            : manualNodeConnectionDisabledReason(endpoint, neighbor, state))
                    )
                        return null
                }
                const anchor =
                    neighbor ??
                    (position == null
                        ? (state.nodes.find((node) => node.id === state.activeNodeId) ?? state.nodes.at(-1))
                        : undefined)
                const alignedPosition = anchor
                    ? placeNodeBeside(
                          toNodeRect(anchor),
                          NODE_DEFAULT_DIMENSIONS[kind],
                          state.nodes.map(toNodeRect),
                          connection?.role === 'target' ? 'left' : 'right'
                      )
                    : position
                return get().addNode(kind, alignedPosition, options, connection)
            },

            applyEmptyPreset: (anchorNodeId, presetId, roleOverrides) => {
                const state = get()
                if (state.canvasMode !== 'free') return null
                const result = applyEmptyPreset({
                    snapshot: state,
                    anchorNodeId,
                    presetId,
                    roleOverrides
                })
                if (!result) return null
                set({
                    ...withRecordedSnapshot(state, result.snapshot),
                    selectedNodeIds: [result.selectedNodeId],
                    activeNodeId: result.selectedNodeId,
                    chatContextNodeIds: [result.selectedNodeId]
                })
                return result.selectedNodeId
            },

            deriveAudioNodes: (sourceNodeId, options, select = true) => {
                const state = get()
                const source = state.nodes.find((node) => node.id === sourceNodeId)
                if (
                    !source ||
                    source.data.flowBinding ||
                    !source.data.mediaUrl ||
                    !options.length ||
                    options.length > 16
                )
                    return []
                const occupied = state.nodes.map(toNodeRect)
                const nodes = options.map((data, index) => {
                    const desired = {
                        x: source.position.x + nodeDimensions(source).width + 70,
                        y: source.position.y + index * 150
                    }
                    const draft = createNode('voice', desired, {
                        ...data,
                        mediaKind: 'audio',
                        zoneId: source.data.zoneId
                    })
                    const size = nodeDimensions(draft)
                    const position = placeNodeWithoutOverlap(desired, size, occupied)
                    occupied.push({...position, ...size})
                    return {...draft, position, selected: select && index === 0}
                })
                set({
                    ...withRecordedSnapshot(state, {
                        nodes: [...state.nodes.map((node) => (select ? {...node, selected: false} : node)), ...nodes],
                        edges: [...state.edges, ...nodes.map((node) => createEdge(source.id, node.id, 'reference'))],
                        zones: state.zones,
                        groups: state.groups
                    }),
                    ...(select
                        ? {
                              selectedNodeIds: [nodes[0].id],
                              activeNodeId: nodes[0].id,
                              chatContextNodeIds: [nodes[0].id]
                          }
                        : {})
                })
                return nodes.map((node) => node.id)
            },

            deriveImageNode: (sourceNodeId, generationOptions, imagePurpose, label, prompt) => {
                const state = get()
                const source = state.nodes.find((node) => node.id === sourceNodeId)
                if (!source || source.data.kind !== 'image' || source.data.flowBinding) return null
                const siblingCount = state.edges.filter((edge) => edge.source === source.id).length
                const desired = {
                    x: source.position.x + 310,
                    y: source.position.y + siblingCount * 42
                }
                const draft = createNode('image', desired, {
                    title: `${source.data.title} · ${label}`,
                    subtitle: translateGlobal('components.supporting.stores.canvas.ui.d417a96d', {
                        p0: source.data.title ?? ''
                    }),
                    zoneId: source.data.zoneId,
                    status: 'queued',
                    prompt: prompt?.trim() || source.data.prompt,
                    imagePurpose,
                    model: source.data.model,
                    modelName: source.data.modelName,
                    modelCostCredits: source.data.modelCostCredits,
                    modelIsFree: source.data.modelIsFree,
                    composerHidden: true,
                    composerRefs: [nodeToComposerRef(source)],
                    generationOptions: structuredClone(generationOptions),
                    storyboardId: source.data.storyboardId,
                    mediaUrl: undefined,
                    resultSummary: undefined,
                    errorMessage: undefined
                })
                const size = nodeDimensions(draft)
                const occupied = state.nodes.map((item) => toNodeRect(item))
                const safePosition = placeNodeWithoutOverlap(desired, size, occupied)
                const derived = {...draft, position: safePosition}
                const nodes = [
                    ...state.nodes.map((node) =>
                        node.id === source.id ? {...source, selected: false} : {...node, selected: false}
                    ),
                    {...derived, selected: true}
                ]
                set({
                    ...withRecordedSnapshot(state, {
                        nodes,
                        edges: [...state.edges, createEdge(source.id, derived.id, 'reference')],
                        zones: state.zones,
                        groups: state.groups
                    }),
                    selectedNodeIds: [derived.id],
                    activeNodeId: derived.id,
                    chatContextNodeIds: [derived.id]
                })
                return derived.id
            },

            deriveVideoAudioPair: (sourceNodeId, operation) => {
                const state = get()
                const source = state.nodes.find((node) => node.id === sourceNodeId)
                const sourceVideoUrl = String(source?.data.mediaUrl || '').trim()
                if (!source || source.data.kind !== 'video' || source.data.flowBinding || !sourceVideoUrl) return null

                const definition = videoAudioToolDefinition(operation)
                const summary = translateGlobal('components.supporting.stores.canvas.ui.01afb0eb', {
                    p0: definition.label ?? ''
                })
                const groupId = createId('media-pair')
                const sourceRecordIdValue = Number(source.data.recordId ?? source.data.genRecordId)
                const sourceRecordId =
                    Number.isFinite(sourceRecordIdValue) && sourceRecordIdValue > 0 ? sourceRecordIdValue : undefined
                const occupied = state.nodes.map((node) => toNodeRect(node))
                const desiredVideoPosition = {
                    x: source.position.x + nodeDimensions(source).width + 70,
                    y: source.position.y
                }
                const videoDraft = createNode('video', desiredVideoPosition, {
                    title: `${source.data.title}-${definition.videoTitleSuffix}`,
                    subtitle: translateGlobal('components.supporting.stores.canvas.ui.d417a96d', {
                        p0: source.data.title ?? ''
                    }),
                    zoneId: source.data.zoneId,
                    status: 'generating',
                    mediaKind: 'video',
                    videoPurpose: definition.videoPurpose,
                    composerHidden: true,
                    storyboardId: source.data.storyboardId,
                    resultSummary: summary
                })
                const videoSize = nodeDimensions(videoDraft)
                const videoPosition = placeNodeWithoutOverlap(desiredVideoPosition, videoSize, occupied)
                const videoNode = {...videoDraft, position: videoPosition}
                occupied.push({...videoPosition, ...videoSize})

                const desiredAudioPosition = {x: videoPosition.x, y: videoPosition.y + videoSize.height + 42}
                const audioDraft = createNode('voice', desiredAudioPosition, {
                    title: `${source.data.title}-${definition.audioTitleSuffix}`,
                    subtitle: translateGlobal('components.supporting.stores.canvas.ui.d417a96d', {
                        p0: source.data.title ?? ''
                    }),
                    zoneId: source.data.zoneId,
                    status: 'generating',
                    mediaKind: 'audio',
                    composerHidden: true,
                    storyboardId: source.data.storyboardId,
                    resultSummary: summary
                })
                const audioSize = nodeDimensions({
                    ...audioDraft,
                    data: {
                        ...audioDraft.data,
                        mediaDerivation: {
                            groupId,
                            sourceNodeId: source.id,
                            sourceVideoUrl,
                            sourceRecordId,
                            operation,
                            outputRole: 'audio',
                            pairedNodeId: videoNode.id
                        }
                    }
                })
                const audioPosition = placeNodeWithoutOverlap(desiredAudioPosition, audioSize, occupied)
                const sharedDerivation = {groupId, sourceNodeId: source.id, sourceVideoUrl, sourceRecordId, operation}
                const derivedVideo = {
                    ...videoNode,
                    selected: true,
                    data: {
                        ...videoNode.data,
                        mediaDerivation: {
                            ...sharedDerivation,
                            outputRole: 'video' as const,
                            pairedNodeId: audioDraft.id
                        }
                    }
                }
                const derivedAudio = {
                    ...audioDraft,
                    position: audioPosition,
                    selected: true,
                    data: {
                        ...audioDraft.data,
                        mediaDerivation: {...sharedDerivation, outputRole: 'audio' as const, pairedNodeId: videoNode.id}
                    }
                }
                set({
                    ...withRecordedSnapshot(state, {
                        nodes: [...state.nodes.map((node) => ({...node, selected: false})), derivedVideo, derivedAudio],
                        edges: [
                            ...state.edges,
                            createEdge(source.id, derivedVideo.id, 'reference'),
                            createEdge(source.id, derivedAudio.id, 'reference')
                        ],
                        zones: state.zones,
                        groups: state.groups
                    }),
                    selectedNodeIds: [derivedVideo.id, derivedAudio.id],
                    activeNodeId: derivedAudio.id,
                    chatContextNodeIds: [derivedVideo.id, derivedAudio.id]
                })
                return {videoNodeId: derivedVideo.id, audioNodeId: derivedAudio.id}
            },

            addUserConnection: (connection, kind) => {
                const state = get()
                const {snapshot, reason} = planConnections(state, [connection], kind ?? state.edgeKind, true)
                if (snapshot) set(withRecordedSnapshot(state, snapshot))
                return reason
            },

            addUserConnections: (sourceIds, targetId, kind) => {
                const state = get()
                const connections = [...new Set(sourceIds)].map((source) => ({
                    source,
                    target: targetId,
                    sourceHandle: null,
                    targetHandle: null
                }))
                const {snapshot, reason} = planConnections(state, connections, kind ?? state.edgeKind, true)
                if (snapshot) set(withRecordedSnapshot(state, snapshot))
                return reason
            },

            addConnection: (connection, kind) => {
                const state = get()
                const {snapshot} = planConnections(state, [connection], kind ?? state.edgeKind, false)
                if (snapshot) set(withRecordedSnapshot(state, snapshot))
            },

            applyNodeChanges: (changeset) => {
                const changes = changeset.toArray()
                if (get().readOnly) {
                    const selected = new Set(get().selectedNodeIds)
                    for (const change of changes) {
                        if (change.type !== 'select') continue
                        if (change.selected) selected.add(change.id)
                        else selected.delete(change.id)
                    }
                    get().selectNodes([...selected])
                    return
                }
                if (!changes.length) return
                set((state) => {
                    const boundIds = new Set(state.nodes.flatMap((node) => (node.data.flowBinding ? [node.id] : [])))
                    const semanticChanges = changes.filter(
                        (change) => change.type !== 'position' && !(change.type === 'remove' && boundIds.has(change.id))
                    )
                    if (!semanticChanges.length) return state
                    const nodes = pruneSmartEditDismissals(
                        invalidateMissingSmartEditSources(new NodeChangeset(semanticChanges).applyTo(state.nodes)),
                        state.edges
                    )
                    const selectedNodeIds = nodes.filter((node) => node.selected).map((node) => node.id)
                    return {
                        nodes,
                        selectedNodeIds,
                        activeNodeId: selectedNodeIds.at(-1) ?? null,
                        chatContextNodeIds: selectedNodeIds,
                        emotionSession:
                            selectedNodeIds.length === 1 && selectedNodeIds[0] === state.emotionSession?.nodeId
                                ? state.emotionSession
                                : null
                    }
                })
            },

            commitNodePositions: (positions) => {
                if (!positions.length) return
                const state = get()
                const byId = new Map(positions.map((item) => [item.id, item.position]))
                const nodes = state.nodes.map((node) => {
                    const position = byId.get(node.id)
                    return position ? {...node, position} : node
                })
                const groups = recalculateGroups(nodes, state.groups)
                const baseline = state.transactionBaseline ?? cleanSnapshot(state)
                const next = {nodes, edges: state.edges, zones: state.zones, groups}
                if (snapshotEqual(baseline, next)) {
                    set({transactionBaseline: null})
                    return
                }
                set({
                    ...next,
                    transactionBaseline: null,
                    historyPast: appendHistory(state.historyPast, baseline, next),
                    historyFuture: [],
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            applyEdgeChanges: (changeset) => {
                const changes = changeset.toArray()
                const removedIds = changes.flatMap((change) => (change.type === 'remove' ? [change.id] : []))
                if (removedIds.length) get().deleteEdges(removedIds)
                const remaining = changes.filter((change) => change.type !== 'remove')
                if (!remaining.length) return
                set((state) => {
                    const edges = new EdgeChangeset(remaining).applyTo(state.edges)
                    return {edges, nodes: pruneSmartEditDismissals(state.nodes, edges)}
                })
            },

            beginGraphTransaction: () => {
                if (get().transactionBaseline) return
                set({transactionBaseline: cleanSnapshot(get())})
            },

            commitGraphTransaction: () => {
                const state = get()
                const baseline = state.transactionBaseline
                if (!baseline) return
                const current = cleanSnapshot(state)
                if (snapshotEqual(baseline, current)) {
                    set({transactionBaseline: null})
                    return
                }
                set({
                    transactionBaseline: null,
                    historyPast: appendHistory(state.historyPast, baseline, current),
                    historyFuture: []
                })
            },

            selectNodes: (ids) => {
                const selected = new Set(ids)
                set((state) => {
                    const activeNodeId = ids.at(-1) ?? null
                    const selectedIds = [...ids]
                    const idsUnchanged =
                        selectedIds.length === state.selectedNodeIds.length &&
                        selectedIds.every((id, index) => id === state.selectedNodeIds[index])
                    const contextUnchanged =
                        selectedIds.length === state.chatContextNodeIds.length &&
                        selectedIds.every((id, index) => id === state.chatContextNodeIds[index])
                    const nodesUnchanged = state.nodes.every((node) => Boolean(node.selected) === selected.has(node.id))
                    const sessionMismatch = Boolean(
                        (state.emotionSession && (state.emotionSession.nodeId !== activeNodeId || ids.length !== 1)) ||
                        (state.imageEditSession && state.imageEditSession.nodeId !== activeNodeId) ||
                        (state.videoEditSession && state.videoEditSession.nodeId !== activeNodeId) ||
                        (state.videoClipSession && state.videoClipSession.nodeId !== activeNodeId) ||
                        (state.touchEditSession && state.touchEditSession.nodeId !== activeNodeId) ||
                        (state.layerSplitSession && state.layerSplitSession.nodeId !== activeNodeId)
                    )
                    if (
                        idsUnchanged &&
                        nodesUnchanged &&
                        contextUnchanged &&
                        state.activeNodeId === activeNodeId &&
                        !sessionMismatch
                    ) {
                        return state
                    }
                    return {
                        nodes: state.nodes.map((node) => {
                            const isSelected = selected.has(node.id)
                            return Boolean(node.selected) === isSelected ? node : {...node, selected: isSelected}
                        }),
                        selectedNodeIds: selectedIds,
                        activeNodeId,
                        chatContextNodeIds: selectedIds,
                        emotionSession:
                            ids.length === 1 && state.emotionSession?.nodeId === activeNodeId
                                ? state.emotionSession
                                : null,
                        imageLightingNodeId:
                            activeNodeId && state.imageLightingNodeId === activeNodeId
                                ? state.imageLightingNodeId
                                : null,
                        imageMultiAngleNodeId:
                            activeNodeId && state.imageMultiAngleNodeId === activeNodeId
                                ? state.imageMultiAngleNodeId
                                : null,
                        imageEditSession:
                            activeNodeId && state.imageEditSession?.nodeId === activeNodeId
                                ? state.imageEditSession
                                : null,
                        videoEditSession:
                            activeNodeId && state.videoEditSession?.nodeId === activeNodeId
                                ? state.videoEditSession
                                : null,
                        videoClipSession:
                            activeNodeId && state.videoClipSession?.nodeId === activeNodeId
                                ? state.videoClipSession
                                : null,
                        touchEditSession:
                            activeNodeId && state.touchEditSession?.nodeId === activeNodeId
                                ? state.touchEditSession
                                : null,
                        layerSplitSession:
                            activeNodeId && state.layerSplitSession?.nodeId === activeNodeId
                                ? state.layerSplitSession
                                : null
                    }
                })
            },

            clearSelection: () => {
                set((state) => {
                    const hasSelection =
                        state.selectedNodeIds.length > 0 ||
                        state.activeNodeId !== null ||
                        state.chatContextNodeIds.length > 0 ||
                        state.nodes.some((node) => node.selected) ||
                        state.edges.some((edge) => edge.selected)
                    if (!hasSelection) return state
                    return {
                        nodes: state.nodes.map((node) => {
                            const clearHighlight = node.id === state.activeNodeId && node.data.highlightRefNodeId
                            if (!node.selected && !clearHighlight) return node
                            return {
                                ...node,
                                selected: false,
                                data: clearHighlight ? {...node.data, highlightRefNodeId: undefined} : node.data
                            }
                        }),
                        edges: state.edges.map((edge) => (edge.selected ? {...edge, selected: false} : edge)),
                        selectedNodeIds: [],
                        activeNodeId: null,
                        chatContextNodeIds: [],
                        imageLightingNodeId: null,
                        emotionSession: null,
                        imageMultiAngleNodeId: null,
                        imageEditSession: null,
                        videoEditSession: null,
                        videoClipSession: null,
                        touchEditSession: null,
                        layerSplitSession: null
                    }
                })
            },

            deleteNodes: (ids, validate) => {
                const state = get()
                if (state.readOnly) return
                const requestedIds = new Set(ids)
                const removedNodes = state.nodes.filter((node) => requestedIds.has(node.id) && !node.data.flowBinding)
                const removing = new Set(removedNodes.map((node) => node.id))
                if (!removing.size) return
                const stylesByTarget = new Map<string, CanvasNode[]>()
                if (state.canvasMode === 'free') {
                    const removedStyles = new Map(
                        removedNodes.filter((node) => node.data.kind === 'style_library').map((node) => [node.id, node])
                    )
                    if (removedStyles.size) {
                        for (const edge of state.edges) {
                            const source = removedStyles.get(edge.source)
                            if (!source) continue
                            const sources = stylesByTarget.get(edge.target) ?? []
                            sources.push(source)
                            stylesByTarget.set(edge.target, sources)
                        }
                    }
                }
                const remainingNodes = state.nodes
                    .filter((node) => !removing.has(node.id))
                    .map((node) => {
                        if (state.canvasMode === 'free') {
                            const data = removeComposerRefs(node.data, (ref) => {
                                const source = composerRefNodeId(ref)
                                return Boolean(source && removing.has(source))
                            })
                            if (data) node = {...node, data}
                            for (const source of stylesByTarget.get(node.id) ?? []) {
                                const next = clearConnectionReference(source, node)
                                if (next) node = {...node, data: next}
                            }
                        }
                        if (node.data.smartEdit) {
                            let smartEdit = node.data.smartEdit
                            for (const clip of smartEditMediaClips(smartEdit.timeline)) {
                                if (removing.has(clip.sourceNodeId))
                                    smartEdit = applySmartEditCommand(smartEdit, {
                                        type: 'markInvalid',
                                        clipId: clip.id,
                                        invalid: true
                                    })
                            }
                            if (smartEdit !== node.data.smartEdit) node = {...node, data: {...node.data, smartEdit}}
                        }
                        if (!node.data.storyboardAssets?.some((asset) => removing.has(asset.nodeId))) return node
                        return {
                            ...node,
                            data: {
                                ...node.data,
                                storyboardAssets: node.data.storyboardAssets.filter(
                                    (asset) => !removing.has(asset.nodeId)
                                ),
                                updatedAt: new Date().toISOString()
                            }
                        }
                    })
                const next = {
                    nodes: remainingNodes,
                    edges: state.edges.filter((edge) => !removing.has(edge.source) && !removing.has(edge.target)),
                    zones: state.zones,
                    groups: recalculateGroups(remainingNodes, state.groups)
                }
                validate?.(next)
                set({
                    ...withRecordedSnapshot(state, next),
                    emotionSession: removing.has(state.emotionSession?.nodeId ?? '') ? null : state.emotionSession,
                    videoEditSession:
                        state.videoEditSession && removing.has(state.videoEditSession.nodeId)
                            ? null
                            : state.videoEditSession,
                    videoClipSession:
                        state.videoClipSession && removing.has(state.videoClipSession.nodeId)
                            ? null
                            : state.videoClipSession
                })
                revokeObjectUrls(collectNodeBlobUrls(removedNodes))
            },

            deleteEdges: (ids) => {
                const state = get()
                if (state.readOnly) return
                const requested = new Set(ids)
                const removedEdges = state.edges.filter((edge) => requested.has(edge.id) && !edge.data?.flowManaged)
                if (!removedEdges.length) return
                const removedIds = new Set(removedEdges.map((edge) => edge.id))
                const edges = state.edges.filter((edge) => !removedIds.has(edge.id))
                const connected = new Set(edges.map((edge) => JSON.stringify([edge.source, edge.target])))
                const nodesById = new Map(state.nodes.map((node) => [node.id, node]))
                const updated = new Map<string, CanvasNode>()
                for (const edge of removedEdges) {
                    if (connected.has(JSON.stringify([edge.source, edge.target]))) continue
                    const source = nodesById.get(edge.source)
                    const target = updated.get(edge.target) ?? nodesById.get(edge.target)
                    if (!source || !target) continue
                    const data = clearConnectionReference(source, target, {
                        includeMentions: state.canvasMode === 'free'
                    })
                    if (data) updated.set(target.id, {...target, data})
                }
                const nodes = updated.size ? state.nodes.map((node) => updated.get(node.id) ?? node) : state.nodes
                set({
                    ...withRecordedSnapshot(state, {nodes, edges, zones: state.zones, groups: state.groups}),
                    selectedNodeIds: state.selectedNodeIds,
                    activeNodeId: state.activeNodeId,
                    chatContextNodeIds: state.chatContextNodeIds,
                    emotionSession: state.emotionSession
                })
            },

            duplicateNodes: (ids) => {
                const state = get()
                const requestedIds = ids?.length ? ids : state.selectedNodeIds
                const selectedIds = requestedIds.filter(
                    (id) => !state.nodes.find((node) => node.id === id)?.data.flowBinding
                )
                const copies = duplicateNodes(state.nodes, state.edges, selectedIds)
                if (!copies.nodes.length) return
                set(
                    withRecordedSnapshot(state, {
                        nodes: [...state.nodes.map((node) => ({...node, selected: false})), ...copies.nodes],
                        edges: [...state.edges, ...copies.edges],
                        zones: state.zones,
                        groups: state.groups
                    })
                )
                set({
                    selectedNodeIds: copies.newIds,
                    activeNodeId: copies.newIds.at(-1) ?? null,
                    chatContextNodeIds: copies.newIds
                })
            },

            arrangeNodes: (ids, arrangement) => {
                const state = get()
                const nodes = arrangeNodes(state.nodes, ids, arrangement)
                if (nodes === state.nodes) return
                const selected = new Set(ids)
                set(
                    withRecordedSnapshot(state, {
                        nodes: nodes.map((node) => ({...node, selected: selected.has(node.id)})),
                        edges: state.edges,
                        zones: state.zones,
                        groups: recalculateGroups(nodes, state.groups)
                    })
                )
                set({selectedNodeIds: ids, activeNodeId: ids.at(-1) ?? null, chatContextNodeIds: ids})
            },

            tidyCanvas: () => {
                const state = get()
                const nodes = tidyCanvasNodes(state.nodes, state.edges, state.canvasMode)
                if (nodes === state.nodes) return
                set(
                    withRecordedSnapshot(state, {
                        nodes,
                        edges: state.edges,
                        zones: state.zones,
                        groups: recalculateGroups(nodes, state.groups)
                    })
                )
            },

            groupNodes: (ids) => {
                const state = get()
                const result = groupNodes(state.nodes, state.groups, ids)
                if (!result.groupId) return
                set(
                    withRecordedSnapshot(state, {
                        nodes: result.nodes,
                        edges: state.edges,
                        zones: state.zones,
                        groups: result.groups
                    })
                )
                get().selectNodes(ids)
            },

            ungroupNodes: (ids) => {
                const state = get()
                const result = ungroupNodes(state.nodes, state.groups, ids)
                if (!result.removedGroupIds.length) return
                set(
                    withRecordedSnapshot(state, {
                        nodes: result.nodes,
                        edges: state.edges,
                        zones: state.zones,
                        groups: result.groups
                    })
                )
                const remaining = ids.filter((id) => result.nodes.some((node) => node.id === id))
                get().selectNodes(remaining)
            },

            moveGroup: (groupId, position) => {
                const state = get()
                const result = moveGroup(state.nodes, state.groups, groupId, position)
                const baseline = state.transactionBaseline ?? cleanSnapshot(state)
                const next = {
                    nodes: result.nodes,
                    edges: state.edges,
                    zones: state.zones,
                    groups: result.groups
                }
                if (snapshotEqual(baseline, next)) {
                    set({transactionBaseline: null})
                    return
                }
                set({
                    ...next,
                    transactionBaseline: null,
                    historyPast: appendHistory(state.historyPast, baseline, next),
                    historyFuture: [],
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            resizeGroup: (groupId, frame) => {
                const state = get()
                const groups = resizeGroup(state.nodes, state.groups, groupId, frame)
                const baseline = state.transactionBaseline ?? cleanSnapshot(state)
                const next = {nodes: state.nodes, edges: state.edges, zones: state.zones, groups}
                if (snapshotEqual(baseline, next)) {
                    set({transactionBaseline: null})
                    return
                }
                set({
                    ...next,
                    transactionBaseline: null,
                    historyPast: appendHistory(state.historyPast, baseline, next),
                    historyFuture: [],
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            resizeNodeFrame: (nodeId, frame) => {
                const state = get()
                const target = state.nodes.find((node) => node.id === nodeId)
                const resizable =
                    target &&
                    ((target.data.kind === 'text' && target.data.textEditingEnabled) ||
                        (target.data.kind === 'image' &&
                            target.data.imagePurpose === 'grid_storyboard' &&
                            target.data.gridStoryboard))
                if (!target || !resizable) return
                const requestedWidth = Number.isFinite(frame.width) ? frame.width : nodeDimensions(target).width
                const requestedHeight = Number.isFinite(frame.height) ? frame.height : nodeDimensions(target).height
                const gridStoryboard = target.data.kind === 'image' && target.data.imagePurpose === 'grid_storyboard'
                const width = Math.max(gridStoryboard ? 280 : 240, Math.min(960, requestedWidth))
                const height = Math.max(
                    gridStoryboard ? GRID_STORYBOARD_MIN_HEIGHT : 220,
                    Math.min(gridStoryboard ? GRID_STORYBOARD_MAX_HEIGHT : 900, requestedHeight)
                )
                const position = {
                    x: Number.isFinite(frame.position.x) ? frame.position.x : target.position.x,
                    y: Number.isFinite(frame.position.y) ? frame.position.y : target.position.y
                }
                const currentSize = nodeDimensions(target)
                if (
                    position.x === target.position.x &&
                    position.y === target.position.y &&
                    width === currentSize.width &&
                    height === currentSize.height
                ) {
                    set({transactionBaseline: null})
                    return
                }
                const now = new Date().toISOString()
                const nodes = state.nodes.map((node) =>
                    node.id === nodeId
                        ? {
                              ...node,
                              position,
                              data: {...node.data, displayWidth: width, displayHeight: height, updatedAt: now}
                          }
                        : node
                )
                const edges = patchGeneratingEdges(state.edges, nodes)
                const groups = recalculateGroups(nodes, state.groups)
                const baseline = state.transactionBaseline ?? cleanSnapshot(state)
                const next = {nodes, edges, zones: state.zones, groups}
                if (snapshotEqual(baseline, next)) {
                    set({transactionBaseline: null})
                    return
                }
                set({
                    ...next,
                    transactionBaseline: null,
                    historyPast: appendHistory(state.historyPast, baseline, next),
                    historyFuture: [],
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            mergeNodesToGridStoryboard: (ids) => {
                const state = get()
                const idSet = new Set(ids)
                const selected = state.nodes.filter((node) => idSet.has(node.id) && !node.data.flowBinding)
                const built = buildMergedGridStoryboardFromNodes(selected)
                if (!built) return null

                const removing = new Set(built.removeNodeIds)
                const removedNodes = state.nodes.filter((node) => removing.has(node.id))
                const remainingNodes = state.nodes
                    .filter((node) => !removing.has(node.id))
                    .map((node) => {
                        if (!node.data.storyboardAssets?.some((asset) => removing.has(asset.nodeId))) return node
                        return {
                            ...node,
                            data: {
                                ...node.data,
                                storyboardAssets: node.data.storyboardAssets.filter(
                                    (asset) => !removing.has(asset.nodeId)
                                ),
                                updatedAt: new Date().toISOString()
                            }
                        }
                    })
                const remainingEdges = state.edges.filter(
                    (edge) => !removing.has(edge.source) && !removing.has(edge.target)
                )
                const remainingGroups = state.groups
                    .map((group) => ({
                        ...group,
                        childIds: group.childIds.filter((id) => !removing.has(id))
                    }))
                    .filter((group) => group.childIds.length >= 2)

                const draft = createNode('image', built.position, {
                    title: built.title,
                    subtitle: translateGlobal('components.supporting.stores.canvas.ui.45d05220', {
                        p0: built.rows ?? '',
                        p1: built.columns ?? ''
                    }),
                    status: 'success',
                    mediaKind: 'image',
                    imagePurpose: 'grid_storyboard',
                    gridStoryboard: built.gridStoryboard,
                    prompt: '',
                    resultSummary: built.title
                })
                const size = nodeDimensions(draft)
                const occupied = remainingNodes.map((item) => toNodeRect(item))
                const safePosition = placeNodeWithoutOverlap(built.position, size, occupied)
                const newNode =
                    safePosition.x === built.position.x && safePosition.y === built.position.y
                        ? draft
                        : {...draft, position: safePosition}

                const nextNodes = [
                    ...remainingNodes.map((node) => ({
                        ...node,
                        selected: false,
                        data:
                            node.data.groupId && !remainingGroups.some((group) => group.id === node.data.groupId)
                                ? {...node.data, groupId: undefined}
                                : node.data
                    })),
                    {...newNode, selected: true}
                ]
                const clearedNodes = nextNodes.map((node) =>
                    node.data.groupId && !remainingGroups.some((group) => group.id === node.data.groupId)
                        ? {...node, data: {...node.data, groupId: undefined}}
                        : node
                )
                const reconciled = reconcileGroupsForNodes(clearedNodes, remainingGroups)

                set(
                    withRecordedSnapshot(state, {
                        nodes: reconciled.nodes,
                        edges: remainingEdges,
                        zones: state.zones,
                        groups: reconciled.groups
                    })
                )
                const retainedBlobUrls = new Set(
                    built.gridStoryboard.cells
                        .map((cell) => cell.mediaUrl)
                        .filter((url): url is string => Boolean(url?.startsWith('blob:')))
                )
                revokeObjectUrls(collectNodeBlobUrls(removedNodes).filter((url) => !retainedBlobUrls.has(url)))
                get().selectNodes([newNode.id])
                return newNode.id
            },

            extractGridStoryboardCell: (gridNodeId, cellId, dropPoint) => {
                const state = get()
                const gridNode = state.nodes.find((node) => node.id === gridNodeId)
                const storyboard = gridNode?.data.gridStoryboard
                const cell = storyboard?.cells.find((item) => item.id === cellId)
                if (!gridNode || !storyboard || !cell?.mediaUrl) return null

                const kind = resolveGridStoryboardCellMediaKind(cell)
                const mediaAspectRatio = resolveGridStoryboardCellAspectRatio(gridNode, cell, state.nodes)
                const canvasSize = resolveGridStoryboardCellCanvasSize(gridNode, cell, state.nodes)
                const referenceSource = resolveGridStoryboardReferenceSource(gridNode, state.nodes)
                const draft = createNode(kind, dropPoint, {
                    title: translateGlobal('components.supporting.stores.canvas.ui.feb33cb1', {
                        p0: cell.row + 1,
                        p1: cell.col + 1
                    }),
                    subtitle: translateGlobal('components.supporting.stores.canvas.ui.273fc086', {
                        p0: gridNode.data.title ?? ''
                    }),
                    zoneId: gridNode.data.zoneId,
                    status: 'success',
                    mediaKind: kind,
                    mediaUrl: cell.mediaUrl,
                    ...(cell.resourceId
                        ? {
                              canvasResourceIds: [cell.resourceId],
                              canvasPrimaryResourceId: cell.resourceId
                          }
                        : {}),
                    mediaAspectRatio,
                    gridStoryboardOrigin: {
                        gridNodeId,
                        cellId: cell.id,
                        sourceNodeId: referenceSource.id,
                        canvasWidth: canvasSize.width,
                        canvasHeight: canvasSize.height
                    },
                    ...(kind === 'image' ? {imagePurpose: 'storyboard' as const, composerHidden: true} : {}),
                    prompt: gridNode.data.prompt,
                    storyboardId: gridNode.data.storyboardId,
                    resultSummary: translateGlobal('components.supporting.stores.canvas.ui.97c0a5b7', {
                        p0: storyboard.rows,
                        p1: storyboard.columns,
                        p2: cell.row + 1,
                        p3: cell.col + 1
                    })
                })
                const size = nodeDimensions(draft)
                const desired = {x: dropPoint.x - size.width / 2, y: dropPoint.y - size.height / 2}
                const position = placeNodeWithoutOverlap(
                    desired,
                    size,
                    state.nodes.map((node) => toNodeRect(node))
                )
                const child = {...draft, position}
                const referencedData = applyConnectionReference(referenceSource, child)
                const nextChild = referencedData ? {...child, data: referencedData} : child
                const nextStoryboard = patchGridStoryboardCell(storyboard, cell.row, cell.col, {
                    mediaUrl: undefined,
                    resourceId: undefined,
                    mediaKind: undefined,
                    mediaAspectRatio: undefined,
                    canvasWidth: undefined,
                    canvasHeight: undefined,
                    status: 'empty'
                })
                const nextNodes = [
                    ...state.nodes.map((node) =>
                        node.id === gridNodeId
                            ? {
                                  ...node,
                                  data: {
                                      ...node.data,
                                      gridStoryboard: nextStoryboard,
                                      canvasResourceIds: nextStoryboard.cells.flatMap((item) =>
                                          item.resourceId ? [item.resourceId] : []
                                      ),
                                      updatedAt: new Date().toISOString()
                                  }
                              }
                            : node
                    ),
                    nextChild
                ]
                set(
                    withRecordedSnapshot(state, {
                        nodes: nextNodes,
                        edges: [...state.edges, createEdge(referenceSource.id, nextChild.id, 'reference')],
                        zones: state.zones,
                        groups: state.groups
                    })
                )
                get().selectNodes([nextChild.id])
                return nextChild.id
            },

            insertNodeIntoGridStoryboard: (nodeId, target) => {
                const state = get()
                const node = state.nodes.find((item) => item.id === nodeId)
                const gridNode = state.nodes.find((item) => item.id === target.gridNodeId)
                const storyboard = gridNode?.data.gridStoryboard
                const cell = storyboard?.cells.find((item) => item.row === target.row && item.col === target.col)
                if (
                    !node?.data.mediaUrl ||
                    !gridNode ||
                    !storyboard ||
                    !cell ||
                    cell.mediaUrl ||
                    target.occupied ||
                    node.data.gridStoryboardOrigin?.gridNodeId !== gridNode.id ||
                    (node.data.kind !== 'image' && node.data.kind !== 'video')
                )
                    return false

                const nextStoryboard = patchGridStoryboardCell(storyboard, target.row, target.col, {
                    mediaUrl: node.data.mediaUrl,
                    resourceId: node.data.canvasPrimaryResourceId || node.data.canvasResourceIds?.[0],
                    mediaKind: node.data.kind,
                    mediaAspectRatio: node.data.mediaAspectRatio,
                    canvasWidth: node.data.gridStoryboardOrigin.canvasWidth,
                    canvasHeight: node.data.gridStoryboardOrigin.canvasHeight,
                    title: node.data.title,
                    status: 'success'
                })
                const outgoingTargets = new Set(
                    state.edges.filter((edge) => edge.source === nodeId).map((edge) => edge.target)
                )
                const nextNodes = state.nodes
                    .filter((item) => item.id !== nodeId)
                    .map((item) => {
                        let data =
                            item.id === gridNode.id
                                ? {
                                      ...item.data,
                                      gridStoryboard: nextStoryboard,
                                      canvasResourceIds: nextStoryboard.cells.flatMap((cell) =>
                                          cell.resourceId ? [cell.resourceId] : []
                                      ),
                                      updatedAt: new Date().toISOString()
                                  }
                                : item.data
                        if (data.storyboardAssets?.some((asset) => asset.nodeId === nodeId)) {
                            data = {
                                ...data,
                                storyboardAssets: data.storyboardAssets.filter((asset) => asset.nodeId !== nodeId)
                            }
                        }
                        if (outgoingTargets.has(item.id))
                            data =
                                clearConnectionReference(
                                    node,
                                    {
                                        ...item,
                                        data
                                    },
                                    {includeMentions: true}
                                ) ?? data
                        return data === item.data ? item : {...item, data}
                    })
                const remainingGroups = state.groups
                    .map((group) => ({...group, childIds: group.childIds.filter((id) => id !== nodeId)}))
                    .filter((group) => group.childIds.length >= 2)
                const reconciled = reconcileGroupsForNodes(nextNodes, remainingGroups)
                const baseline = state.transactionBaseline ?? cleanSnapshot(state)
                set({
                    ...withRecordedSnapshot(
                        state,
                        {
                            nodes: reconciled.nodes,
                            edges: state.edges.filter((edge) => edge.source !== nodeId && edge.target !== nodeId),
                            zones: state.zones,
                            groups: reconciled.groups
                        },
                        baseline
                    ),
                    transactionBaseline: null
                })
                get().selectNodes([gridNode.id])
                return true
            },

            convertGroupToGridStoryboard: (groupId) => {
                const state = get()
                const group = state.groups.find((item) => item.id === groupId)
                if (!group) return null
                return get().mergeNodesToGridStoryboard(group.childIds)
            },

            setGroupColor: (groupId, colorTag) => {
                const state = get()
                if (!state.groups.some((group) => group.id === groupId)) return
                set(
                    withRecordedSnapshot(state, {
                        nodes: state.nodes,
                        edges: state.edges,
                        zones: state.zones,
                        groups: setGroupColor(state.groups, groupId, colorTag)
                    })
                )
            },

            saveNodesToAssets: (ids) => {
                const state = get()
                const selected = new Set(ids)
                const existing = new Set(state.savedAssets.map((asset) => asset.sourceNodeId))
                const now = new Date().toISOString()
                const additions: SavedAsset[] = state.nodes.flatMap((node) => {
                    if (!selected.has(node.id) || existing.has(node.id) || !node.data.mediaUrl || node.data.flowBinding)
                        return []
                    if (node.data.kind !== 'image' && node.data.kind !== 'video') return []
                    return [
                        {
                            id: createId('asset'),
                            sourceNodeId: node.id,
                            kind: node.data.kind,
                            title: node.data.title,
                            mediaUrl: node.data.mediaUrl,
                            mediaKind: node.data.mediaKind,
                            createdAt: now
                        }
                    ]
                })
                if (additions.length) {
                    set({
                        savedAssets: [...state.savedAssets, ...additions],
                        dirtyRevision: state.dirtyRevision + 1
                    })
                }
                return additions.length
            },

            attachNodesToChat: (ids) => get().selectNodes(ids),
            clearChatContext: () => set({chatContextNodeIds: []}),

            updateNodeData: (id, patch, recordHistory = false) => {
                const state = get()
                const patched = patchNodeAndReferences(state.nodes, id, patch)
                if (recordHistory) {
                    set({
                        ...withRecordedSnapshot(state, {
                            nodes: patched,
                            edges: patchGeneratingEdges(state.edges, patched),
                            zones: state.zones,
                            groups: state.groups
                        }),
                        selectedNodeIds: state.selectedNodeIds,
                        activeNodeId: state.activeNodeId
                    })
                    return
                }
                const nodes = pruneSmartEditDismissals(patched, state.edges)
                const next = {
                    nodes,
                    edges: patchGeneratingEdges(state.edges, nodes),
                    zones: state.zones,
                    groups: state.groups
                }
                const editedNode = nodes.find((node) => node.id === id)
                const emotionSourceChanged =
                    state.emotionSession?.nodeId === id &&
                    (editedNode?.data.mediaUrl !== state.emotionSession.sourceUrl || editedNode?.data.kind !== 'image')
                set({
                    ...next,
                    emotionSession: emotionSourceChanged ? null : state.emotionSession,
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            setFrameBreakdownSource: (targetNodeId, source, recordHistory = true) => {
                const state = get()
                const target = state.nodes.find((node) => node.id === targetNodeId)
                const mediaUrl = source.mediaUrl.trim()
                if (!target || target.data.kind !== 'frame_breakdown' || !mediaUrl) return false

                const previousSourceNodeId = target.data.frameBreakdown?.sourceNodeId
                const resourceIds = [...new Set((source.resourceIds ?? []).map(String).filter(Boolean))]
                const primaryResourceId = source.primaryResourceId ? String(source.primaryResourceId) : resourceIds[0]
                const updatedAt = new Date().toISOString()
                const nodes = state.nodes.map((node) =>
                    node.id !== targetNodeId
                        ? node
                        : {
                              ...node,
                              data: {
                                  ...node.data,
                                  mediaUrl,
                                  mediaKind: 'video' as const,
                                  status: 'success' as const,
                                  errorMessage: undefined,
                                  resultSummary: translateGlobal('components.supporting.stores.canvas.ui.a0d293fd', {
                                      p0: source.title ?? ''
                                  }),
                                  canvasResourceIds: resourceIds,
                                  canvasPrimaryResourceId: primaryResourceId,
                                  composerHidden: true,
                                  frameBreakdown: {
                                      dimensions: normalizeFrameBreakdownDimensions(
                                          node.data.frameBreakdown?.dimensions
                                      ),
                                      sourceNodeId: source.nodeId,
                                      sourceTitle: source.title
                                  },
                                  updatedAt
                              }
                          }
                )
                let edges =
                    previousSourceNodeId && previousSourceNodeId !== source.nodeId
                        ? state.edges.filter(
                              (edge) =>
                                  !(
                                      edge.source === previousSourceNodeId &&
                                      edge.target === targetNodeId &&
                                      edge.data?.kind === 'reference'
                                  )
                          )
                        : state.edges
                if (
                    source.nodeId &&
                    !edges.some(
                        (edge) =>
                            edge.source === source.nodeId &&
                            edge.target === targetNodeId &&
                            edge.data?.kind === 'reference'
                    )
                ) {
                    edges = [...edges, createEdge(source.nodeId, targetNodeId, 'reference')]
                }
                const next = {nodes, edges, zones: state.zones, groups: state.groups}
                if (recordHistory) {
                    set({
                        ...withRecordedSnapshot(state, next),
                        selectedNodeIds: state.selectedNodeIds,
                        activeNodeId: state.activeNodeId
                    })
                } else {
                    set({...next, dirtyRevision: state.dirtyRevision + 1})
                }
                return true
            },

            setNodeLabels: (ids, color) => {
                const state = get()
                if (state.canvasMode !== 'free') return
                if (color !== undefined && !findLabel(color)) return
                const targets = new Set(ids)
                let changed = false
                const nodes = state.nodes.map((node) => {
                    if (
                        !targets.has(node.id) ||
                        node.data.flowBinding ||
                        node.data.labelColor === color ||
                        (color !== undefined && !nodeHasLabelContent(node.data))
                    )
                        return node
                    changed = true
                    return {...node, data: {...node.data, labelColor: color, updatedAt: new Date().toISOString()}}
                })
                if (changed)
                    set({
                        ...withRecordedSnapshot(state, {
                            nodes,
                            edges: state.edges,
                            groups: state.groups,
                            zones: state.zones
                        }),
                        selectedNodeIds: state.selectedNodeIds,
                        activeNodeId: state.activeNodeId
                    })
            },

            applyTemplate: (template, offset = {x: 0, y: 0}) => {
                const state = get()
                if (state.canvasMode === 'flow') return
                set(withRecordedSnapshot(state, applyTemplateToSnapshot(state, template, offset)))
            },

            undo: () => {
                set({emotionSession: null})
                const state = get()
                const previous = state.historyPast.at(-1)
                if (!previous) return
                const current = cleanSnapshot(state)
                const target =
                    state.canvasMode === 'flow'
                        ? mergeFlowBusinessForHistory(current, previous)
                        : structuredClone(previous)
                set({
                    ...target,
                    selectedNodeIds: [],
                    activeNodeId: null,
                    chatContextNodeIds: [],
                    historyPast: state.historyPast.slice(0, -1),
                    historyFuture: [current, ...state.historyFuture].slice(0, historyLimit(current)),
                    diagnostics: [],
                    selectedDiagnosticIds: [],
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            redo: () => {
                set({emotionSession: null})
                const state = get()
                const next = state.historyFuture[0]
                if (!next) return
                const current = cleanSnapshot(state)
                const target =
                    state.canvasMode === 'flow' ? mergeFlowBusinessForHistory(current, next) : structuredClone(next)
                set({
                    ...target,
                    selectedNodeIds: [],
                    activeNodeId: null,
                    chatContextNodeIds: [],
                    historyPast: appendHistory(state.historyPast, current, target),
                    historyFuture: state.historyFuture.slice(1),
                    diagnostics: [],
                    selectedDiagnosticIds: [],
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            setViewport: (viewport) =>
                set((state) => ({
                    viewport,
                    dirtyRevision: state.dirtyRevision + (state.readOnly ? 0 : 1)
                })),
            setNodeFilter: (nodeFilter) => set({nodeFilter}),
            beginReferencePick: (targetNodeId) =>
                set((state) => {
                    const target = state.nodes.find((node) => node.id === targetNodeId)
                    if (
                        !target ||
                        target.data.flowBinding ||
                        (target.data.kind !== 'image' &&
                            target.data.kind !== 'video' &&
                            target.data.kind !== 'frame_breakdown' &&
                            target.data.kind !== 'smart_edit')
                    )
                        return state
                    const previousNodeFilter = state.referencePicker?.previousNodeFilter ?? state.nodeFilter
                    return {
                        emotionSession: null,
                        referencePicker: {
                            targetNodeId,
                            targetKind: target.data.kind,
                            previousNodeFilter
                        },
                        nodeFilter: 'all',
                        nodes: state.nodes.map((node) => ({...node, selected: node.id === targetNodeId})),
                        selectedNodeIds: [targetNodeId],
                        activeNodeId: targetNodeId,
                        chatContextNodeIds: [targetNodeId]
                    }
                }),
            cancelReferencePick: () =>
                set((state) => {
                    const picker = state.referencePicker
                    if (!picker) return state
                    const targetExists = state.nodes.some((node) => node.id === picker.targetNodeId)
                    return {
                        referencePicker: null,
                        nodeFilter: picker.previousNodeFilter,
                        nodes: state.nodes.map((node) => ({
                            ...node,
                            selected: targetExists && node.id === picker.targetNodeId
                        })),
                        selectedNodeIds: targetExists ? [picker.targetNodeId] : [],
                        activeNodeId: targetExists ? picker.targetNodeId : null,
                        chatContextNodeIds: targetExists ? [picker.targetNodeId] : []
                    }
                }),
            completeReferencePick: (sourceNodeId) => {
                const state = get()
                const picker = state.referencePicker
                if (!picker) return false
                const target = state.nodes.find((node) => node.id === picker.targetNodeId)
                const source = state.nodes.find((node) => node.id === sourceNodeId)
                if (
                    !target ||
                    !source ||
                    referencePickDisabledReason(target, source) ||
                    connectedVideoDisabledReason(source, target, state)
                )
                    return false

                if (target.data.kind === 'frame_breakdown') {
                    const applied = get().setFrameBreakdownSource(target.id, {
                        nodeId: source.id,
                        title: source.data.title,
                        mediaUrl: source.data.mediaUrl || '',
                        resourceIds: source.data.canvasResourceIds,
                        primaryResourceId: source.data.canvasPrimaryResourceId
                    })
                    if (!applied) return false
                    set({
                        referencePicker: null,
                        nodeFilter: picker.previousNodeFilter,
                        nodes: get().nodes.map((node) => ({...node, selected: node.id === target.id})),
                        selectedNodeIds: [target.id],
                        activeNodeId: target.id,
                        chatContextNodeIds: [target.id]
                    })
                    return true
                }

                const ref = nodeToComposerRef(source)
                const attachmentRef = {...ref, channel: 'attachment' as const}
                const nodes = state.nodes.map((node) =>
                    node.id !== target.id
                        ? {...node, selected: false}
                        : {
                              ...node,
                              selected: true,
                              data: {
                                  ...node.data,
                                  composerRefs: upsertComposerRef(node.data.composerRefs, attachmentRef),
                                  generationOptions:
                                      node.data.kind === 'video'
                                          ? withVideoReference(node.data.generationOptions ?? {}, attachmentRef)
                                          : node.data.generationOptions,
                                  updatedAt: new Date().toISOString()
                              }
                          }
                )
                const canAddEdge = canConnectNodes(source.data.kind, target.data.kind)
                const duplicateEdge = state.edges.some((edge) => edge.source === source.id && edge.target === target.id)
                const edges =
                    canAddEdge && !duplicateEdge
                        ? [...state.edges, createEdge(source.id, target.id, 'reference')]
                        : state.edges
                set({
                    ...withRecordedSnapshot(state, {nodes, edges, zones: state.zones, groups: state.groups}),
                    referencePicker: null,
                    nodeFilter: picker.previousNodeFilter,
                    selectedNodeIds: [target.id],
                    activeNodeId: target.id,
                    chatContextNodeIds: [target.id]
                })
                return true
            },
            removeComposerReference: (targetNodeId, ref, draft) => {
                const state = get()
                if (state.readOnly) return false
                const target = state.nodes.find((node) => node.id === targetNodeId)
                if (!target) return false
                const refId = ref.id
                const actual = target.data.composerRefs?.find((item) => item.id === refId)

                if (state.canvasMode === 'free') {
                    const sourceId = composerRefNodeId(actual ?? ref)
                    const linked = sourceId
                        ? state.edges.filter((edge) => edge.source === sourceId && edge.target === targetNodeId)
                        : []
                    if (linked.some((edge) => edge.data?.flowManaged) || (!linked.length && !actual)) return false
                    const source = linked.length ? state.nodes.find((node) => node.id === sourceId) : undefined
                    const key = sourceKeyOfRef(actual ?? ref)
                    const data = source
                        ? clearConnectionReference(source, target, {includeMentions: true, draft})
                        : removeComposerRefs(
                              target.data,
                              (item) =>
                                  sourceKeyOfRef(item) === key ||
                                  Boolean(sourceId && composerRefNodeId(item) === sourceId),
                              draft
                          )
                    const removing = new Set(linked.map((edge) => edge.id))
                    const nodes = data
                        ? state.nodes.map((node) =>
                              node.id === targetNodeId
                                  ? {
                                        ...node,
                                        data
                                    }
                                  : node
                          )
                        : state.nodes
                    const edges = linked.length ? state.edges.filter((edge) => !removing.has(edge.id)) : state.edges
                    set({
                        ...withRecordedSnapshot(state, {nodes, edges, zones: state.zones, groups: state.groups}),
                        selectedNodeIds: state.selectedNodeIds,
                        activeNodeId: state.activeNodeId,
                        chatContextNodeIds: state.chatContextNodeIds,
                        emotionSession: state.emotionSession
                    })
                    return true
                }

                const removal = removeVideoReference(
                    target.data.composerRefs,
                    target.data.generationOptions ?? {},
                    refId
                )
                const removedRef = removal.previousRef
                if (!removedRef) return false

                const nodes = state.nodes.map((node) =>
                    node.id !== targetNodeId
                        ? node
                        : {
                              ...node,
                              data: {
                                  ...node.data,
                                  prompt: draft.prompt,
                                  composerRefs: removal.composerRefs,
                                  ...(target.data.kind === 'video'
                                      ? {generationOptions: removal.generationOptions}
                                      : {}),
                                  updatedAt: new Date().toISOString()
                              }
                          }
                )
                const keepsSourceDependency = removedRef.nodeId
                    ? removal.composerRefs.some((ref) => ref.nodeId === removedRef.nodeId)
                    : false
                const edges =
                    removedRef.nodeId && !keepsSourceDependency
                        ? state.edges.filter(
                              (edge) =>
                                  !(
                                      edge.source === removedRef.nodeId &&
                                      edge.target === targetNodeId &&
                                      edge.data?.kind === 'reference'
                                  )
                          )
                        : state.edges

                set({
                    ...withRecordedSnapshot(state, {nodes, edges, zones: state.zones, groups: state.groups}),
                    selectedNodeIds: state.selectedNodeIds,
                    activeNodeId: state.activeNodeId,
                    chatContextNodeIds: state.chatContextNodeIds
                })
                return true
            },
            setEdgeKind: (edgeKind) => set({edgeKind}),
            setCanvasTool: (canvasTool) => set({canvasTool}),
            setMiniMapOpen: (miniMapOpen) => set({miniMapOpen}),
            setHideEdges: (hideEdges) => set({hideEdges}),
            setGridSnapEnabled: (gridSnapEnabled) => set({gridSnapEnabled}),
            setReducedMotion: () => set({reducedMotion: false}),
            setLeftCollapsed: (leftCollapsed) => set({leftCollapsed}),
            setRightCollapsed: (rightCollapsed) => set({rightCollapsed}),
            openDirector: (directorOpenNodeId) => set({directorOpenNodeId, emotionSession: null}),
            closeDirector: () => set({directorOpenNodeId: null}),
            openEmotionSession: (nodeId) => {
                const state = get()
                const node = state.nodes.find((item) => item.id === nodeId)
                if (state.canvasMode !== 'free' || node?.data.kind !== 'image' || !node.data.mediaUrl) return
                if (state.emotionSession?.nodeId === nodeId) {
                    set({emotionSession: null})
                    return
                }
                state.cancelReferencePick()
                state.selectNodes([nodeId])
                set({
                    emotionSession: createEmotionSession(nodeId, node.data.mediaUrl),
                    referencePicker: null,
                    imageLightingNodeId: null,
                    imageMultiAngleNodeId: null,
                    imageEditSession: null,
                    videoEditSession: null,
                    videoClipSession: null,
                    touchEditSession: null,
                    layerSplitSession: null
                })
            },
            patchEmotionSession: (sessionId, patch) =>
                set((state) =>
                    state.emotionSession?.id === sessionId
                        ? {emotionSession: patchEmotionSession(state.emotionSession, patch)}
                        : state
                ),
            closeEmotionSession: (sessionId) =>
                set((state) => (!sessionId || state.emotionSession?.id === sessionId ? {emotionSession: null} : state)),
            openImageLighting: (imageLightingNodeId) =>
                set({
                    imageLightingNodeId,
                    emotionSession: null,
                    imageMultiAngleNodeId: null,
                    imageEditSession: null,
                    videoEditSession: null,
                    videoClipSession: null,
                    touchEditSession: null,
                    layerSplitSession: null
                }),
            closeImageLighting: () => set({imageLightingNodeId: null}),
            openImageMultiAngle: (imageMultiAngleNodeId) =>
                set({
                    imageMultiAngleNodeId,
                    imageLightingNodeId: null,
                    emotionSession: null,
                    imageEditSession: null,
                    videoEditSession: null,
                    videoClipSession: null,
                    touchEditSession: null,
                    layerSplitSession: null
                }),
            closeImageMultiAngle: () => set({imageMultiAngleNodeId: null}),
            openImageEditSession: (imageEditSession) =>
                set({
                    imageEditSession: {
                        ...imageEditSession,
                        sourceIdentity: editorSource(get().nodes.find((node) => node.id === imageEditSession.nodeId))
                    },
                    videoEditSession: null,
                    videoClipSession: null,
                    imageLightingNodeId: null,
                    emotionSession: null,
                    imageMultiAngleNodeId: null,
                    touchEditSession: null,
                    layerSplitSession: null
                }),
            patchImageEditSession: (patch) =>
                set((state) => {
                    if (!state.imageEditSession) return state
                    return {imageEditSession: {...state.imageEditSession, ...patch}}
                }),
            closeImageEditSession: (expected) =>
                set((state) =>
                    expected === undefined || state.imageEditSession === expected ? {imageEditSession: null} : state
                ),
            openVideoEditSession: ({nodeId, mode}) =>
                set({
                    videoEditSession: {
                        ...createVideoEditSession(nodeId, mode),
                        sourceIdentity: editorSource(get().nodes.find((node) => node.id === nodeId))
                    },
                    videoClipSession: null,
                    imageEditSession: null,
                    imageLightingNodeId: null,
                    emotionSession: null,
                    imageMultiAngleNodeId: null,
                    touchEditSession: null,
                    layerSplitSession: null
                }),
            patchVideoEditSession: (patch) =>
                set((state) => {
                    if (!state.videoEditSession) return state
                    return {videoEditSession: {...state.videoEditSession, ...patch}}
                }),
            closeVideoEditSession: (expected) =>
                set((state) =>
                    expected === undefined || state.videoEditSession === expected ? {videoEditSession: null} : state
                ),
            openVideoClipSession: (session) =>
                set({
                    videoClipSession: {
                        ...session,
                        sourceIdentity: editorSource(get().nodes.find((node) => node.id === session.nodeId))
                    },
                    imageEditSession: null,
                    videoEditSession: null,
                    imageLightingNodeId: null,
                    emotionSession: null,
                    imageMultiAngleNodeId: null,
                    touchEditSession: null,
                    layerSplitSession: null
                }),
            patchVideoClipSession: (patch) =>
                set((state) => {
                    if (!state.videoClipSession) return state
                    return {videoClipSession: {...state.videoClipSession, ...patch}}
                }),
            closeVideoClipSession: (expected) =>
                set((state) =>
                    expected === undefined || state.videoClipSession === expected ? {videoClipSession: null} : state
                ),
            openTouchEditSession: ({nodeId}) =>
                set({
                    touchEditSession: {
                        ...createEmptyTouchEditSession(nodeId),
                        sourceIdentity: editorSource(get().nodes.find((node) => node.id === nodeId))
                    },
                    imageEditSession: null,
                    videoEditSession: null,
                    videoClipSession: null,
                    imageLightingNodeId: null,
                    emotionSession: null,
                    imageMultiAngleNodeId: null,
                    layerSplitSession: null
                }),
            patchTouchEditSession: (patch) =>
                set((state) => {
                    if (!state.touchEditSession) return state
                    return {touchEditSession: {...state.touchEditSession, ...patch}}
                }),
            closeTouchEditSession: (expected) =>
                set((state) =>
                    expected === undefined || state.touchEditSession === expected ? {touchEditSession: null} : state
                ),
            openLayerSplitSession: ({nodeId}) =>
                set({
                    layerSplitSession: {
                        ...createEmptyLayerSplitSession(nodeId),
                        sourceIdentity: editorSource(get().nodes.find((node) => node.id === nodeId))
                    },
                    imageEditSession: null,
                    videoEditSession: null,
                    videoClipSession: null,
                    touchEditSession: null,
                    imageLightingNodeId: null,
                    emotionSession: null,
                    imageMultiAngleNodeId: null
                }),
            patchLayerSplitSession: (patch) =>
                set((state) => {
                    if (!state.layerSplitSession) return state
                    return {layerSplitSession: {...state.layerSplitSession, ...patch}}
                }),
            closeLayerSplitSession: (expected) =>
                set((state) =>
                    expected === undefined || state.layerSplitSession === expected ? {layerSplitSession: null} : state
                ),

            upsertTask: (task) => {
                set((state) => ({
                    tasks: [task, ...state.tasks.filter((item) => item.id !== task.id)].slice(0, 30)
                }))
            },

            patchTask: (id, patch) => {
                set((state) => ({
                    tasks: state.tasks.map((task) =>
                        task.id === id ? {...task, ...patch, updatedAt: new Date().toISOString()} : task
                    )
                }))
            },

            removeTask: (id) => set((state) => ({tasks: state.tasks.filter((task) => task.id !== id)})),

            addMessage: (message) => {
                const id = createId('message')
                set((state) => ({
                    messages: [...state.messages, {...message, id, createdAt: new Date().toISOString()}].slice(-80),
                    dirtyRevision: state.dirtyRevision + 1
                }))
                return id
            },

            updateMessage: (id, patch) => {
                set((state) => ({
                    messages: state.messages.map((item) => (item.id === id ? {...item, ...patch} : item)),
                    dirtyRevision: state.dirtyRevision + 1
                }))
            },

            clearMessages: () => set((state) => ({messages: [], dirtyRevision: state.dirtyRevision + 1})),
            setConversation: (conversation) =>
                set((state) => ({
                    conversation,
                    dirtyRevision: state.dirtyRevision + 1
                })),

            runDiagnostics: () => {
                const diagnostics = diagnoseGraph(get().nodes, get().edges)
                set({diagnostics, selectedDiagnosticIds: diagnostics.map((item) => item.id)})
                return diagnostics
            },

            setSelectedDiagnostics: (selectedDiagnosticIds) => set({selectedDiagnosticIds}),

            repairSelectedDiagnostics: () => {
                const state = get()
                if (!state.selectedDiagnosticIds.length) return
                const next = repairDiagnostics(state, state.diagnostics, state.selectedDiagnosticIds)
                set({
                    ...withRecordedSnapshot(state, next),
                    diagnostics: [],
                    selectedDiagnosticIds: []
                })
            },

            setDirectorScene: (scene) => {
                set((state) => ({
                    directorScenes: {...state.directorScenes, [scene.id]: scene},
                    dirtyRevision: state.dirtyRevision + 1
                }))
            },

            saveCurrentTemplate: (name) => {
                const state = get()
                const indexById = new Map(state.nodes.map((node, index) => [node.id, index]))
                const template: Template = {
                    id: createId('template'),
                    name: name.trim() || translateGlobal('components.supporting.stores.canvas.ui.4c37713b'),
                    description: translateGlobal('components.supporting.stores.canvas.ui.6334203d', {
                        p0: state.nodes.length ?? ''
                    }),
                    source: 'personal',
                    nodes: state.nodes.map((node) => ({
                        kind: node.data.kind,
                        title: node.data.title,
                        zoneId: node.data.zoneId ?? 'planning',
                        position: node.position,
                        mediaKind: node.data.mediaKind,
                        imagePurpose: node.data.imagePurpose
                    })),
                    edges: state.edges.flatMap((edge) => {
                        const sourceIndex = indexById.get(edge.source)
                        const targetIndex = indexById.get(edge.target)
                        if (sourceIndex == null || targetIndex == null) return []
                        return [{sourceIndex, targetIndex, kind: edge.data?.kind ?? 'flow'}]
                    })
                }
                set({
                    personalTemplates: [template, ...state.personalTemplates],
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            deletePersonalTemplate: (id) =>
                set((state) => ({
                    personalTemplates: state.personalTemplates.filter((item) => item.id !== id),
                    dirtyRevision: state.dirtyRevision + 1
                })),

            savePersonalSkill: (name, description) => {
                const state = get()
                const skill: Skill = {
                    id: createId('skill'),
                    name: name.trim() || translateGlobal('components.supporting.stores.canvas.ui.7e3339ff'),
                    description:
                        description.trim() || translateGlobal('components.supporting.stores.canvas.ui.0541e2d9'),
                    action: 'gen_unit_chain',
                    source: 'personal'
                }
                set({
                    personalSkills: [skill, ...state.personalSkills],
                    dirtyRevision: state.dirtyRevision + 1
                })
            },

            deletePersonalSkill: (id) =>
                set((state) => ({
                    personalSkills: state.personalSkills.filter((item) => item.id !== id),
                    dirtyRevision: state.dirtyRevision + 1
                })),

            addDirectorCapture: (sourceNodeId, mediaUrl, title) => {
                return get().addDirectorCaptures(sourceNodeId, [{mediaUrl, title}])[0] ?? ''
            },

            addDirectorCaptures: (sourceNodeId, items) => {
                const shots = items.filter((item) => item.mediaUrl).slice(0, DIRECTOR_BATCH_SHOT_LIMIT)
                if (!shots.length) return []
                const state = get()
                const source = state.nodes.find((node) => node.id === sourceNodeId)
                const origin = source ? {x: source.position.x + 330, y: source.position.y + 20} : {x: 1068, y: 160}
                const occupied = state.nodes.map((item) => toNodeRect(item))
                const created: CanvasNode[] = []
                const edges = [...state.edges]
                for (const [index, shot] of shots.entries()) {
                    const desired = {x: origin.x + index * 330, y: origin.y}
                    const draft = createNode('image', desired, {
                        title: shot.title?.trim() || translateGlobal('components.supporting.stores.canvas.ui.e941e405'),
                        status: 'success',
                        mediaKind: 'image',
                        imagePurpose: 'reference',
                        mediaUrl: shot.mediaUrl,
                        resultSummary: translateGlobal('components.supporting.stores.canvas.ui.97eff319'),
                        zoneId: 'scene-character'
                    })
                    const size = nodeDimensions(draft)
                    const node = {...draft, position: placeNodeWithoutOverlap(desired, size, occupied)}
                    occupied.push(toNodeRect(node))
                    created.push(node)
                    edges.push(createEdge(sourceNodeId, node.id, 'reference'))
                }
                set(
                    withRecordedSnapshot(state, {
                        nodes: [...state.nodes, ...created],
                        edges,
                        zones: state.zones,
                        groups: state.groups
                    })
                )
                const lastId = created.at(-1)?.id
                set({
                    selectedNodeIds: created.map((node) => node.id),
                    activeNodeId: lastId,
                    chatContextNodeIds: created.map((node) => node.id)
                })
                return created.map((node) => node.id)
            },

            addDirectorTimelineOutput: (sourceNodeId, summary) => {
                const state = get()
                const source = state.nodes.find((node) => node.id === sourceNodeId)
                const desired = source ? {x: source.position.x + 330, y: source.position.y + 220} : {x: 1068, y: 380}
                const draft = createNode('text', desired, {
                    title: translateGlobal('components.supporting.stores.canvas.ui.2f9f6908'),
                    status: 'success',
                    mediaKind: 'text',
                    prompt: summary,
                    resultSummary: summary,
                    zoneId: 'shot-production'
                })
                const size = nodeDimensions(draft)
                const occupied = state.nodes.map((item) => toNodeRect(item))
                const node = {...draft, position: placeNodeWithoutOverlap(desired, size, occupied)}
                const edge = createEdge(sourceNodeId, node.id, 'flow')
                set(
                    withRecordedSnapshot(state, {
                        nodes: [...state.nodes, node],
                        edges: [...state.edges, edge],
                        zones: state.zones,
                        groups: state.groups
                    })
                )
                set({selectedNodeIds: [node.id], activeNodeId: node.id, chatContextNodeIds: [node.id]})
                return node.id
            },

            addDirectorVideoOutput: (sourceNodeId, mediaUrl, resourceId) => {
                const state = get()
                const source = state.nodes.find((node) => node.id === sourceNodeId)
                const desired = source ? {x: source.position.x + 360, y: source.position.y + 220} : {x: 1068, y: 380}
                const draft = createNode('video', desired, {
                    title: translateGlobal('components.supporting.stores.canvas.ui.009e1d1e', {
                        p0:
                            (source?.data.title ||
                                translateGlobal('components.supporting.stores.canvas.ui.2c6bdb8a')) ??
                            ''
                    }),
                    status: 'success',
                    mediaKind: 'video',
                    operationOrigin: 'director_recording',
                    mediaUrl,
                    resultSummary: translateGlobal('components.supporting.stores.canvas.ui.c4e3877e'),
                    zoneId: 'shot-production',
                    ...(resourceId ? {canvasResourceIds: [resourceId], canvasPrimaryResourceId: resourceId} : {})
                })
                const node = {
                    ...draft,
                    position: placeNodeWithoutOverlap(
                        desired,
                        nodeDimensions(draft),
                        state.nodes.map((item) => toNodeRect(item))
                    )
                }
                set(
                    withRecordedSnapshot(state, {
                        nodes: [...state.nodes, node],
                        edges: [...state.edges, createEdge(sourceNodeId, node.id, 'reference')],
                        zones: state.zones,
                        groups: state.groups
                    })
                )
                set({selectedNodeIds: [node.id], activeNodeId: node.id, chatContextNodeIds: [node.id]})
                return node.id
            },

            markSaving: () => set({saveStatus: 'saving', saveError: ''}),
            markSaved: (savedAt, revision) =>
                set((state) => ({
                    saveStatus: 'saved',
                    savedAt,
                    saveError: '',
                    dirtyRevision: revision != null && state.dirtyRevision === revision ? 0 : state.dirtyRevision
                })),
            markSaveError: (saveError) => set({saveStatus: 'error', saveError})
        },
        get
    )
)

export function getWorkspaceData(): WorkspaceData {
    const state = useUiStore.getState()
    const snapshot = cleanSnapshot(state)
    return {
        version: 3,
        scopeKey: state.scopeKey,
        canvasMode: state.canvasMode,
        title: state.title,
        nodes: snapshot.nodes,
        edges: snapshot.edges,
        zones: snapshot.zones,
        groups: snapshot.groups,
        viewport: state.viewport,
        tasks: state.tasks,
        messages: state.messages,
        conversation: state.conversation,
        savedAssets: state.savedAssets,
        directorScenes: state.directorScenes,
        personalTemplates: state.personalTemplates,
        personalSkills: state.personalSkills,
        reducedMotion: false,
        savedAt: state.savedAt
    }
}

export function addUnitChain(title = translateGlobal('components.supporting.stores.canvas.ui.08baf2c3')): void {
    const store = useUiStore.getState()
    const template = STUDIO_TEMPLATES[0]
    const chainNodes = template.nodes.filter((node) => node.imagePurpose === 'storyboard' || node.kind === 'video')
    const unitTemplate: Template = {
        id: 'unit-chain-runtime',
        name: translateGlobal('components.supporting.stores.canvas.ui.c1021982'),
        description: '',
        nodes: chainNodes.map((node, index) => ({
            ...node,
            title:
                index === 0
                    ? title
                    : translateGlobal('components.supporting.stores.canvas.ui.a6c1e604', {p0: title ?? ''}),
            position: {x: node.position.x, y: node.position.y + store.nodes.length * 10}
        })),
        edges: [{sourceIndex: 0, targetIndex: 1, kind: 'sequence'}]
    }
    store.applyTemplate(unitTemplate)
}

export function createTask(title: string, options: Partial<Task> = {}): Task {
    const now = new Date().toISOString()
    return {
        id: options.id ?? createId('task'),
        title,
        nodeId: options.nodeId,
        targetNodeIds: options.targetNodeIds,
        runId: options.runId,
        stage: options.stage ?? translateGlobal('components.supporting.stores.canvas.ui.dba1223d'),
        progress: options.progress ?? 0,
        status: options.status ?? 'queued',
        errorMessage: options.errorMessage,
        remoteTaskId: options.remoteTaskId,
        remoteTaskType: options.remoteTaskType,
        resultKind: options.resultKind,
        inputSnapshotHash: options.inputSnapshotHash,
        inputNodeIds: options.inputNodeIds,
        autonomyMode: options.autonomyMode,
        completedNodeIds: options.completedNodeIds,
        createdAt: options.createdAt ?? now,
        updatedAt: now
    }
}

export function canGenerateNode(node: CanvasNode | undefined): boolean {
    return Boolean(node && STUDIO_NODE_META[node.data.kind].generatable)
}
