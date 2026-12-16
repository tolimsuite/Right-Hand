'use client'

import {useTranslation} from '@/locales'
import {digestSha256Hex} from '@/utils/sha256'
import {canvasResourceMatchesNodeMedia} from '@/utils/canvas/canvas-current-result-resource'
import {
    canvasDirectorSceneIds,
    clearCanvasDirectorCheckpoints,
    recoverCanvasDirectorScenes
} from '@/utils/canvas/canvas-director-scene-recovery'
import {prepareCanvasDirectorSceneWrite} from '@/utils/canvas/canvas-director-scene-save'
import {createCanvasResourceAccess} from '@/utils/canvas/canvas-publication-files'

import {
    canvasCollaborationState,
    canvasCollaborationTicket,
    canvasEntitlementEffective,
    canvasGenerateAudio,
    canvasGenerateHistory,
    canvasGenerateResultSelect,
    canvasGenerateTask,
    canvasGenerateVideo,
    canvasImageLayerMerge,
    canvasImageSplit,
    canvasMemberList,
    canvasProjectDetail,
    canvasQuoteVideoTool,
    canvasResourceRegister,
    canvasResourceTransfer,
    canvasResourceUpload,
    canvasTextImport,
    canvasTextResultAdopt,
    canvasWorkspaceActiveTasks,
    canvasWorkspaceCopy,
    canvasWorkspaceDraftDelete,
    canvasWorkspaceDraftList,
    canvasWorkspaceDraftSave,
    canvasWorkspaceMutate,
    canvasWorkspaceUndo,
    canvasWorkspaceViewLoad,
    canvasWorkspaceViewSave
} from '@/utils/business/canvas'
import {audioParameterErrors, audioParametersWithFiles, audioParametersWithPrompt} from '@/utils/audio-model-contract'

import {message as antdMessage} from 'antd'
import {useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {getWorkspaceData, useUiStore} from '@/stores/canvas/ui'
import {useUserStore} from '@/stores/canvas/user'
import type {
    CanvasCollaborationState,
    CanvasDraft,
    CanvasEntitlements,
    CanvasImageLayerMergeResult,
    CanvasImageSplitResult,
    CanvasMediaType,
    CanvasMutation,
    CanvasObjectRecord,
    CanvasProjectDetail,
    CanvasProjectRole,
    CanvasResource,
    CanvasSceneAdoption,
    CanvasSceneDocument,
    CanvasTaskHistory,
    CanvasTaskProjection,
    CanvasWorkspaceLoad,
    CanvasWorkspaceView
} from '@/types/canvas-api'
import type {ComposerRef, LayerSeparationState} from '@/types'
import type {UserModelListItem} from '@/types/business-api'
import {userGenerationImage, userGenerationVideo} from '@/utils/business/generation'
import {userTaskCancel} from '@/utils/business/task'
import {startCanvasTextGenerationStream} from '@/utils/canvas/canvas-text-generation-stream'
import {canvasOperationId} from '@/utils/canvas/canvas-id'
import {canvasRuntimeInvoke} from '@/utils/business/canvas-runtime'
import type {CanvasRuntimeInvokeRequest, CanvasRuntimeRun} from '@/types/canvas-runtime-api'
import type {
    UserGenerationKind,
    UserGenerationTask,
    UserImageGenerationRequest,
    UserTextGenerationRequest,
    UserVideoGenerationRequest
} from '@/types/generation-api'
import {
    applyCanvasDeferredNodePositions,
    type CanvasDeferredNodePosition,
    type CanvasSerializedObject,
    hydrateCanvasWorkspace,
    mergeCanvasTaskProjections,
    preserveCanvasDeferredNodePositions,
    preserveCanvasTaskOwnedObjects,
    preserveCanvasTransientNodes,
    serializeCanvasPersonalView,
    serializeCanvasWorkspace,
    stableCanvasJson,
    updateCanvasDeferredNodePositions
} from '@/utils/canvas/canvas-workspace-adapter'
import {changedCanvasObjects, planCanvasMutationBatches} from '@/utils/canvas/canvas-workspace-mutations'
import {
    canvasAttachmentUploadDisabledReason,
    canvasProjectCanEdit,
    canvasProjectCanMutate
} from '@/utils/canvas/canvas-project-permission'
import {createCanvasUploadRegistry} from '@/utils/canvas/canvas-upload-registry'
import {canvasRetryLedger} from '@/utils/canvas/canvas-retry-ledger'
import {
    type CanvasPersonalView,
    canvasPersonalViewCoordinates,
    CanvasPersonalViewSaveConflictError,
    saveCanvasPersonalView
} from '@/utils/canvas/canvas-personal-view-save'
import {createCanvasSnapshotScheduler} from '@/utils/canvas/canvas-snapshot-scheduler'
import {createCanvasSessionGate} from '@/utils/canvas/canvas-session-gate'
import {
    canvasTaskAwaitingVerification,
    canvasTaskProgress,
    canvasTaskState,
    canvasVideoFinishEta,
    isCanvasTaskTerminal
} from '@/utils/canvas/canvas-task-state'
import {
    generationCompleteNotice,
    isNotifiableGenerationSuccess,
    notifyGenerationComplete,
    requestDesktopNotificationPermission
} from '@/utils/studio/desktop-notification'
import {updateCanvasNodeRuntime} from '@/utils/canvas/canvas-node-runtime'
import {createCanvasWorkspaceSaveQueue} from '@/utils/canvas/canvas-workspace-save-queue'
import {createCanvasGenerationTaskTracker} from '@/utils/canvas/canvas-generation-task-tracker'
import {parseCanvasApiJson} from '@/utils/canvas/parse-canvas-api-json'
import {canvasCollaborationNeedsState} from '@/utils/canvas/canvas-collaboration-reconciliation'
import {loadCanvasWorkspaceSnapshot} from '@/utils/canvas/canvas-workspace-snapshot-loader'
import {
    canvasTerminalPreview,
    isCurrentCanvasTaskResult,
    needsCanvasTerminalResult
} from '@/utils/canvas/canvas-terminal-result'
import {
    canvasAgentCollaborationResumeDelay,
    canvasCollaborationReconnectDelay,
    canvasCollaborationShouldAutoReconnect,
    canvasCollaborationWebsocketUrl
} from '@/utils/canvas/canvas-collaboration-socket'
import {apiErrorMessage} from '@/utils/api-error'
import {canvasUserModelList, canvasUserModelListByFuncCodes} from '@/utils/business/model'
import {
    canvasGenerationCapability,
    canvasOrdinaryVideoModels,
    canvasVideoCapabilityLabel,
    resolveCanvasVideoCapability
} from '@/utils/studio/canvas-generation-models'
import {canvasVideoLinkedRefs, canvasVideoNodeLinks} from '@/utils/studio/canvas-video-linked-nodes'
import {isCanvasGenerationResponseUnknown} from '@/utils/studio/canvas-generation-submit-error'
import {buildCanvasGenerationQuote} from '@/utils/studio/canvas-generation-quote'
import {canvasQuoteConnected, canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {handleSseErrorRecharge} from '@/utils/api'
import {
    assertCanvasReferenceTransport,
    buildCanvasGenerationReferences,
    buildCanvasGenerationRequest,
    buildCanvasTextNodeReferences,
    type CanvasGenerationMediaType,
    type CanvasGenerationReferenceCandidate,
    canvasGenerationReferenceRole,
    canvasGenerationTaskMessage,
    prepareCanvasVideoGenerationReferences,
    validateCanvasGenerationReferenceLimits
} from '@/utils/studio/canvas-generation'
import {createOperationInputHash, isOperationInputCurrent, isOperationRunCurrent} from '@/utils/studio/operation-run'
import {loadCanvasImage} from '@/utils/studio/canvas-image-load'
import {type CanvasNodeEditLease, createCanvasEditLeaseManager} from '@/utils/canvas/canvas-edit-lease-manager'
import {shouldLockSmartEdit} from '@/utils/studio/smart-edit-lock'
import {modelForCapability, modelSupportsCapability} from '@/utils/model-capability'
import {canvasImageUpscaleSettings} from '@/utils/studio/canvas-image-upscale'

type Baseline = Map<string, CanvasSerializedObject & {version: number}>
export type CanvasCollaborationConnectionStatus = 'idle' | 'connecting' | 'connected' | 'reconnecting' | 'paused'

export interface CanvasImageEditInput {
    sourceNodeId: string
    sourceResourceId?: string
    modelCode: string
    funcCode:
        | 'canvas.image.redraw'
        | 'canvas.image.erase'
        | 'canvas.image.expand'
        | 'canvas.image.relight'
        | 'canvas.image.layer_split'
        | 'canvas.image.touch_edit'
        | 'canvas.image.emotion'
        | 'canvas.image.portrait_texture'
        | 'canvas.image.multi_view'
        | 'canvas.image.style_apply'
    capabilityCode: 'image_edit' | 'image_inpainting' | 'image_outpainting' | 'image_layer_decomposition'
    imageEdit: Omit<NonNullable<UserImageGenerationRequest['imageEdit']>, 'sourceResourceId'>
    expectedImageCount?: number
    size?: string
    parameters?: Record<string, unknown>
}

export interface CanvasVideoToolInput {
    sourceNodeId: string
    sourceExpectedVersion?: number
    sourceResourceId?: string
    modelCode: string
    funcCode: string
    capabilityCode: string
    operation: string
    requestPrompt?: string
    parameters?: Record<string, unknown>
    durationSeconds?: number
    aspectRatio?: string
    referenceImageResourceIds?: string[]
}

type CanvasSnapshotRequest = {
    detail: CanvasProjectDetail
    allowHydrate: boolean
    allowDuringLocalGeneration: boolean
}

export type CanvasNodeGenerationResult =
    | {status: 'completed'}
    | {status: 'accepted'; reason?: string; recoveryError?: unknown}
    | {status: 'blocked'; reason: string}

type CanvasNodeGenerationOptions = {
    sessionId?: string
    imageUpscale?: {
        sourceNodeId: string
        modelCode: string
        sourceWidth: number
        sourceHeight: number
        scale: 2 | 4 | 6
    }
    imageEdit?: CanvasImageEditInput
    videoTool?: CanvasVideoToolInput
}

export interface CanvasProjectWorkspaceRuntime {
    getNodeVersion: (nodeId: string) => number | null
    refreshWorkspace: () => Promise<void>
    acquireNodeEditLease: (nodeId: string) => Promise<CanvasNodeEditLease | null>
    acquireNodeMutationLease: (nodeId: string) => Promise<{
        editSessionId: string
        objectVersion: number
        lease: CanvasNodeEditLease
    }>
    nodeEditLockOwner: (nodeId: string) => string | null
    project: CanvasProjectDetail | null
    role: CanvasProjectRole | null
    canEdit: boolean
    canMutate: boolean
    attachmentUploadDisabledReason: string
    connected: boolean
    collaborationStatus: CanvasCollaborationConnectionStatus
    collaborationError: string | null
    collaboration: CanvasCollaborationState | null
    collaborationRecoverable: boolean
    retryCollaboration: () => void
    retainCanvasCollaboration: () => () => void
    entitlements: CanvasEntitlements | null
    undoAvailable: boolean
    isNodeBusy: (nodeId: string) => boolean
    reserveGenerationNode: (nodeId: string) => void
    releaseGenerationNode: (nodeId: string) => void
    canUseFeature: (code: string) => boolean
    saveNow: (adoption?: CanvasSceneAdoption) => Promise<void>
    deleteNodes: (nodeIds: string[]) => Promise<void>
    refreshCollaboration: () => Promise<void>
    refreshProject: () => Promise<CanvasProjectDetail | null>
    copyNodes: (nodeIds: string[]) => Promise<void>
    undoLast: () => Promise<void>
    loadDrafts: () => Promise<CanvasDraft[]>
    saveNodeDraft: (nodeId: string, existingDraftVersion: number) => Promise<CanvasDraft>
    deleteNodeDraft: (nodeId: string, draftVersion: number) => Promise<void>
    applyNodeDraft: (draft: CanvasDraft, acceptStale?: boolean) => void
    nodeResources: (nodeId: string) => CanvasResource[]
    resourceById: (resourceId: string) => CanvasResource | undefined
    prepareGenerationQuote: (
        kind: UserGenerationKind,
        node: Parameters<typeof buildCanvasGenerationQuote>[0]['node'],
        model: UserModelListItem,
        prompt: string,
        sessionId?: string | null
    ) => ReturnType<typeof buildCanvasGenerationQuote>
    resolveResourceReference: (ref: ComposerRef, options?: {isCurrent?: () => boolean}) => Promise<CanvasResource>
    prepareLayerSplitSource: (nodeId: string) => Promise<{resourceId: string; expectedVersion: number}>
    transferResource: (resourceId: string, assetName: string) => Promise<void>
    generateNode: (
        kind: UserGenerationKind,
        nodeId: string,
        prompt: string,
        options?: CanvasNodeGenerationOptions
    ) => Promise<boolean>
    generateNodeResult: (
        kind: UserGenerationKind,
        nodeId: string,
        prompt: string,
        options?: CanvasNodeGenerationOptions
    ) => Promise<CanvasNodeGenerationResult>
    loadNodeHistory: (nodeId: string, pageNum?: number) => Promise<CanvasTaskHistory>
    selectNodeResult: (nodeId: string, resultId: string) => Promise<void>
    applyNodeTextResult: (
        nodeId: string,
        taskId: string,
        inputObjectVersion: number,
        textContent: string
    ) => Promise<void>
    uploadResource: (file: File, mediaType: CanvasMediaType) => Promise<CanvasResource>
    splitImage: (
        sourceNodeId: string,
        rows: number,
        columns: number,
        selectedCells?: Array<{
            row: number
            col: number
        }>
    ) => Promise<CanvasImageSplitResult>
    splitImageRegion: (
        sourceNodeId: string,
        region: {
            x: number
            y: number
            width: number
            height: number
        }
    ) => Promise<CanvasImageSplitResult>
    mergeImageLayers: (sourceNodeId: string) => Promise<CanvasImageLayerMergeResult>
    importNodeText: (nodeId: string, file: File) => Promise<void>
    invokeMember: (
        nodeId: string,
        request: Omit<CanvasRuntimeInvokeRequest, 'clientRequestId' | 'projectId' | 'workspaceId' | 'canvasNode'>
    ) => Promise<CanvasRuntimeRun>
    observeRun: (runId: string, nodeId: string, onHint: () => void) => () => void
    adoptRun: (nodeId: string, runId: string, mode: 'REPLACE' | 'APPEND' | 'CREATE_NODE') => Promise<void>
}

function serverBaseline(
    objects: CanvasObjectRecord[] = [],
    projection?: Pick<CanvasWorkspaceLoad, 'resources' | 'currentResults'> | null
): Baseline {
    const result: Baseline = new Map()
    const normalized = new Map(
        serializeCanvasWorkspace(
            hydrateCanvasWorkspace({
                scopeKey: 'canvas:baseline',
                projectName: '',
                objects,
                resources: projection?.resources,
                currentResults: projection?.currentResults
            })
        ).map((item) => [item.objectId, item.payload])
    )
    for (const object of objects) {
        if (object.deleted || !object.content) continue
        result.set(String(object.objectId), {
            objectId: String(object.objectId),
            objectType: object.objectType,
            payload: normalized.get(String(object.objectId)) || object.content,
            version: Number(object.objectVersion) || 0
        })
    }
    return result
}

function sameAdoptionScene(local: CanvasSceneDocument, saved: CanvasSceneDocument, sceneId: string) {
    const comparable = (document: CanvasSceneDocument) => ({
        ...document,
        scenes: document.scenes.map((scene) => {
            if (scene.id !== sceneId) return scene
            const {updatedAt: _updatedAt, modeling, ...director} = scene
            const model = modeling as {versions?: Record<string, unknown>[]} | undefined
            return {
                ...director,
                modeling: model && {
                    ...model,
                    versions: model.versions?.map((version) => {
                        const {id: _id, createdAt: _createdAt, ...content} = version
                        return content
                    })
                }
            }
        })
    })
    return stableCanvasJson(comparable(local)) === stableCanvasJson(comparable(saved))
}

export function useCanvasProjectWorkspace(
    scopeKey: string,
    projectId: string | null,
    enabled: boolean
): CanvasProjectWorkspaceRuntime {
    const translate = useTranslation()
    const beginLoad = useUiStore((state) => state.beginLoad)
    const hydrate = useUiStore((state) => state.hydrate)
    const setLoadError = useUiStore((state) => state.setLoadError)
    const markSaving = useUiStore((state) => state.markSaving)
    const markSaved = useUiStore((state) => state.markSaved)
    const markSaveError = useUiStore((state) => state.markSaveError)
    const dirtyRevision = useUiStore((state) => state.dirtyRevision)
    const [project, setProject] = useState<CanvasProjectDetail | null>(null)
    const [connected, setConnected] = useState(false)
    const [collaborationStatus, setCollaborationStatus] = useState<CanvasCollaborationConnectionStatus>('idle')
    const [collaborationError, setCollaborationError] = useState<string | null>(null)
    const [collaborationRecoverable, setCollaborationRecoverable] = useState(true)
    const [agentNeedsCollaboration, setAgentNeedsCollaboration] = useState(false)
    const agentCollaborationDemandRef = useRef(0)
    const agentResumeAttemptRef = useRef(0)
    const [collaboration, setCollaboration] = useState<CanvasCollaborationState | null>(null)
    const [entitlements, setEntitlements] = useState<CanvasEntitlements | null>(null)
    const entitlementsRef = useRef<CanvasEntitlements | null>(null)
    const [undoAvailable, setUndoAvailable] = useState(false)
    const [unboundTaskCount, setUnboundTaskCount] = useState(0)
    const projectRef = useRef<CanvasProjectDetail | null>(null)
    const baselineRef = useRef<Baseline>(new Map())
    const snapshotRef = useRef<CanvasWorkspaceLoad | null>(null)
    const workspaceIdRef = useRef('')
    const sessionIdRef = useRef('')
    const editLeasesRef = useRef(createCanvasEditLeaseManager())
    const ownUserIdRef = useRef<string | null>(null)
    const sessionGateRef = useRef(createCanvasSessionGate())
    const requestConnectionRef = useRef<() => void>(() => undefined)
    const collaborationPageIdRef = useRef('')
    const viewVersionRef = useRef(0)
    const savedPersonalViewRef = useRef<CanvasPersonalView | null>(null)
    const personalViewLoadedRef = useRef(false)
    const eventSeqRef = useRef(0)
    const websocketRef = useRef<WebSocket | null>(null)
    const heartbeatRef = useRef<number | null>(null)
    const reconnectRef = useRef<number | null>(null)
    const stoppedRef = useRef(true)
    const saveQueueRef = useRef(createCanvasWorkspaceSaveQueue())
    const resourceAccessRef = useRef(createCanvasResourceAccess())
    const ownOperationIdsRef = useRef(new Set<string>())
    const pendingSceneAdoptionRef = useRef<{scope: string; adoption: CanvasSceneAdoption} | null>(null)
    const resourceMediaTypeRef = useRef(new Map<string, CanvasMediaType>())
    const resourcesRef = useRef(new Map<string, CanvasResource>())
    const referenceRegistrationsRef = useRef(new Map<string, Promise<CanvasResource>>())
    const uploadRegistryRef = useRef(createCanvasUploadRegistry<CanvasResource>())
    const textImportFlightsRef = useRef(new Map<string, Promise<void>>())
    const undoStackRef = useRef<Array<{operationId: string; objectIds: string[]}>>([])
    const saveRequestKeysRef = useRef(new Map<string, string>())
    const copyRequestKeysRef = useRef(new Map<string, string>())
    const undoRequestKeysRef = useRef(new Map<string, string>())
    const structuralPromiseRef = useRef<Promise<void> | null>(null)
    const structuralUndoBaselineRef = useRef<string | undefined>(undefined)
    const pendingUndoRef = useRef<Promise<void> | null>(null)
    const transferRequestKeysRef = useRef(new Map<string, string>())
    const transferPromisesRef = useRef(new Map<string, Promise<void>>())
    const pendingAuthoritativeReloadRef = useRef(false)
    const generationPromisesRef = useRef(new Map<string, Promise<CanvasNodeGenerationResult>>())
    const [generationBusyRevision, setGenerationBusyRevision] = useState(0)
    const imageSplitPromisesRef = useRef(new Map<string, Promise<CanvasImageSplitResult>>())
    const imageLayerMergePromisesRef = useRef(new Map<string, Promise<CanvasImageLayerMergeResult>>())
    const reservedGenerationNodeIdsRef = useRef(new Map<string, 'preparing' | 'saved'>())
    const pendingTerminalResultsRef = useRef(new Map<string, {nodeId: string; inputVersion: number}>())
    const stalledTerminalTaskIdsRef = useRef(new Set<string>())
    const stoppedTaskQueriesRef = useRef(new Map<string, string>())
    const unreconciledTerminalTaskIdsRef = useRef(new Set<string>())
    const resultSelectionPromisesRef = useRef(new Map<string, Promise<void>>())
    const activeTaskNodeIdsRef = useRef(new Set<string>())
    const deletingNodeIdsRef = useRef(new Set<string>())
    const deferredTaskNodePositionsRef = useRef(new Map<string, CanvasDeferredNodePosition>())
    const taskTrackerRef = useRef<ReturnType<typeof createCanvasGenerationTaskTracker> | null>(null)
    const textStreamsRef = useRef(new Set<ReturnType<typeof startCanvasTextGenerationStream>>())
    const terminalSnapshotRef = useRef<{promise: Promise<void>; timer: number; resolve: () => void} | null>(null)
    const collaborationSchedulerRef = useRef<ReturnType<typeof createCanvasSnapshotScheduler<void>> | null>(null)
    const snapshotSchedulerRef = useRef<{
        loader: (workspaceId: string, request: CanvasSnapshotRequest) => Promise<void>
        scheduler: ReturnType<typeof createCanvasSnapshotScheduler<CanvasSnapshotRequest>>
    } | null>(null)

    const taskOwnedNodeIds = useCallback(() => {
        const deleting = deletingNodeIdsRef.current
        return new Set(
            [
                ...[...reservedGenerationNodeIdsRef.current].flatMap(([nodeId, phase]) =>
                    phase === 'saved' ? [nodeId] : []
                ),
                ...activeTaskNodeIdsRef.current,
                ...[...pendingTerminalResultsRef.current.values()].map((pending) => pending.nodeId)
            ].filter((nodeId) => !deleting.has(nodeId))
        )
    }, [])

    const releaseDeferredNodePosition = useCallback(
        (nodeId: string) => {
            if (!deferredTaskNodePositionsRef.current.delete(nodeId)) return
            useUiStore.setState((state) =>
                state.scopeKey === scopeKey ? {dirtyRevision: state.dirtyRevision + 1} : state
            )
        },
        [scopeKey]
    )

    useEffect(
        () =>
            useUiStore.subscribe((state, previous) => {
                if (!enabled || state.scopeKey !== scopeKey || state.nodes === previous.nodes) return
                const tracked = taskOwnedNodeIds()
                if (!tracked.size) return
                deferredTaskNodePositionsRef.current = updateCanvasDeferredNodePositions(
                    serializeCanvasWorkspace(getWorkspaceData()),
                    baselineRef.current,
                    tracked,
                    deferredTaskNodePositionsRef.current
                )
            }),
        [enabled, scopeKey, taskOwnedNodeIds]
    )

    const canUseFeature = useCallback((code: string) => {
        const entitlement = entitlementsRef.current?.items?.find((item) => item.entitlementCode === code)
        return entitlement?.enabled !== false
    }, [])

    const isNodeBusy = useCallback(
        (nodeId: string) =>
            reservedGenerationNodeIdsRef.current.has(nodeId) ||
            activeTaskNodeIdsRef.current.has(nodeId) ||
            generationPromisesRef.current.has(nodeId) ||
            [...pendingTerminalResultsRef.current.values()].some((pending) => pending.nodeId === nodeId),
        [generationBusyRevision]
    )

    const reserveGenerationNode = useCallback(
        (nodeId: string) => {
            const state = useUiStore.getState()
            if (state.scopeKey !== scopeKey || !state.nodes.some((node) => node.id === nodeId)) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.2d5804dd'))
            }
            if (!reservedGenerationNodeIdsRef.current.has(nodeId))
                reservedGenerationNodeIdsRef.current.set(nodeId, 'preparing')
            updateCanvasNodeRuntime(scopeKey, nodeId, {status: 'queued', errorMessage: undefined})
        },
        [scopeKey, translate]
    )

    const releaseGenerationNode = useCallback((nodeId: string) => {
        if (
            generationPromisesRef.current.has(nodeId) ||
            activeTaskNodeIdsRef.current.has(nodeId) ||
            [...pendingTerminalResultsRef.current.values()].some((pending) => pending.nodeId === nodeId)
        )
            return
        if (reservedGenerationNodeIdsRef.current.delete(nodeId) && !stoppedRef.current) {
            setGenerationBusyRevision((revision) => revision + 1)
        }
    }, [])

    const loadCollaborationState = useCallback(async (workspaceId: string) => {
        try {
            const state = await canvasCollaborationState(workspaceId)
            if (workspaceIdRef.current === workspaceId && !stoppedRef.current) {
                const ownSession = state.sessions.find((item) => String(item.sessionId || '') === sessionIdRef.current)
                if (ownSession?.userId != null) ownUserIdRef.current = String(ownSession.userId)
                setCollaboration(state)
            }
        } catch {}
    }, [])

    const refreshCollaboration = useCallback(
        (invalidateInFlight = false) => {
            const workspaceId = workspaceIdRef.current
            if (!workspaceId) return Promise.resolve()
            collaborationSchedulerRef.current ||= createCanvasSnapshotScheduler(loadCollaborationState)
            return collaborationSchedulerRef.current.request(workspaceId, undefined, invalidateInFlight)
        },
        [loadCollaborationState]
    )

    const waitForSession = useCallback(() => sessionGateRef.current.wait(() => requestConnectionRef.current()), [])
    const retryCollaboration = useCallback(() => requestConnectionRef.current(), [])
    const retainCanvasCollaboration = useCallback(() => {
        agentCollaborationDemandRef.current += 1
        setAgentNeedsCollaboration(true)
        return () => {
            agentCollaborationDemandRef.current = Math.max(0, agentCollaborationDemandRef.current - 1)
            if (agentCollaborationDemandRef.current === 0) setAgentNeedsCollaboration(false)
        }
    }, [])
    useEffect(() => {
        if (!agentNeedsCollaboration || !collaborationRecoverable) {
            agentResumeAttemptRef.current = 0
            return
        }
        if (collaborationStatus === 'connected') {
            agentResumeAttemptRef.current = 0
            return
        }
        if (collaborationStatus !== 'paused') return
        const attempt = agentResumeAttemptRef.current
        const timer = window.setTimeout(() => {
            agentResumeAttemptRef.current = attempt + 1
            retryCollaboration()
        }, canvasAgentCollaborationResumeDelay(attempt))
        return () => window.clearTimeout(timer)
    }, [agentNeedsCollaboration, collaborationRecoverable, collaborationStatus, retryCollaboration])
    const acquireNodeEditLease = useCallback(
        async (nodeId: string) => {
            const detail = projectRef.current
            const workspaceId = workspaceIdRef.current
            if (!detail || !workspaceId || detail.roleCode === 'VIEWER')
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.66017b87'))
            const members = await canvasMemberList(detail.projectId)
            if (workspaceIdRef.current !== workspaceId || stoppedRef.current)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.922b1598'))
            if (
                !shouldLockSmartEdit({
                    hasCanvasRuntime: true,
                    isTeamProject: members.items.length > 1 || detail.roleCode !== 'OWNER'
                })
            )
                return null
            const sessionId = await waitForSession()
            if (workspaceIdRef.current !== workspaceId || stoppedRef.current)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.922b1598'))
            return editLeasesRef.current.acquire(workspaceId, sessionId, [nodeId])
        },
        [waitForSession, translate]
    )
    const nodeEditLockOwner = useCallback(
        (nodeId: string) => {
            const lock = collaboration?.locks.find(
                (item) => String(item.objectId) === nodeId && item.sessionId !== sessionIdRef.current
            )
            return lock
                ? lock.nickName || translate('components.supporting.hooks.studio.use.canvas.project.workspace.5822448b')
                : null
        },
        [collaboration, translate]
    )

    const refreshProject = useCallback(async () => {
        if (!projectId) return null
        try {
            const detail = await canvasProjectDetail(projectId)
            projectRef.current = detail
            setProject(detail)
            return detail
        } catch {
            return null
        }
    }, [projectId])

    const loadAuthoritativeSnapshot = useCallback(
        async (requestedWorkspaceId: string, request: CanvasSnapshotRequest) => {
            const resourceAccess = resourceAccessRef.current
            const snapshotIdentity = canvasQuoteIdentity()
            if (String(request.detail.workspace.workspaceId) !== requestedWorkspaceId) return
            const {detail, allowHydrate, allowDuringLocalGeneration} = request
            const workspaceId = String(detail.workspace.workspaceId)
            const activeTasks = await canvasWorkspaceActiveTasks(workspaceId)
            if (stoppedRef.current || projectRef.current?.projectId !== detail.projectId) return
            activeTaskNodeIdsRef.current = new Set(
                activeTasks.items.filter((item) => item.objectId != null).map((item) => String(item.objectId))
            )
            setUnboundTaskCount(
                activeTasks.items.filter((item) => item.sourceType !== 'RUNTIME_RUN' && !item.taskId).length
            )
            const personalView: Promise<CanvasWorkspaceView> = personalViewLoadedRef.current
                ? Promise.resolve({viewVersion: viewVersionRef.current, view: savedPersonalViewRef.current})
                : canvasWorkspaceViewLoad(workspaceId)
            const [workspace, view] = await Promise.all([
                loadCanvasWorkspaceSnapshot(String(detail.projectId), workspaceId, snapshotRef.current),
                personalView
            ])
            if (
                stoppedRef.current ||
                projectRef.current?.projectId !== detail.projectId ||
                resourceAccessRef.current !== resourceAccess
            )
                return
            workspace.resources = await resourceAccess.prepare(workspace.resources, workspace.sceneDocument)
            if (
                stoppedRef.current ||
                projectRef.current?.projectId !== detail.projectId ||
                resourceAccessRef.current !== resourceAccess
            )
                return
            viewVersionRef.current = Number(view?.viewVersion) || 0
            savedPersonalViewRef.current = canvasPersonalViewCoordinates(view?.view || null)
            personalViewLoadedRef.current = true
            const tasks = mergeCanvasTaskProjections(workspace.tasks, activeTasks.items)
            const activeTaskIdentities = new Set(
                activeTasks.items.flatMap((task) =>
                    task.taskId != null
                        ? [String(task.taskId)]
                        : task.operationId
                          ? [`operation:${String(task.operationId)}`]
                          : []
                )
            )
            const localState = useUiStore.getState()
            if (
                allowHydrate &&
                localState.scopeKey === scopeKey &&
                localState.hydrated &&
                localState.dirtyRevision > 0
            ) {
                pendingAuthoritativeReloadRef.current = true
                if (allowDuringLocalGeneration && pendingTerminalResultsRef.current.size) {
                    const objects = new Map(
                        (workspace.objects ?? []).map((object) => [String(object.objectId), object])
                    )
                    const selections = new Map(
                        (workspace.currentResults ?? []).map((result) => [String(result.objectId), result])
                    )
                    const resources = new Map(
                        workspace.resources.map((resource) => [String(resource.resourceId), resource])
                    )
                    const localNodes = new Map(localState.nodes.map((node) => [node.id, node]))
                    for (const [taskId, pending] of pendingTerminalResultsRef.current) {
                        const object = objects.get(pending.nodeId)
                        const node = localNodes.get(pending.nodeId)
                        if (!object || object.deleted || !node) continue
                        const preview = canvasTerminalPreview(
                            node.data,
                            selections.get(node.id),
                            resources,
                            taskId,
                            pending.inputVersion,
                            Number(object.objectVersion),
                            baselineRef.current.get(node.id)?.version
                        )
                        if (!preview) continue
                        const {result} = preview
                        if (result.resource && result.resourceId) {
                            resourcesRef.current.set(result.resourceId, result.resource)
                            resourceMediaTypeRef.current.set(result.resourceId, result.resource.mediaType)
                        }
                        updateCanvasNodeRuntime(scopeKey, node.id, preview.patch)
                        pendingTerminalResultsRef.current.delete(taskId)
                        reservedGenerationNodeIdsRef.current.delete(node.id)
                    }
                }
                return
            }
            if (allowHydrate && !allowDuringLocalGeneration && reservedGenerationNodeIdsRef.current.size > 0) {
                pendingAuthoritativeReloadRef.current = true
                return
            }
            const objects = workspace.objects || []
            let waitingForTerminalResults = false
            for (const [taskId, pending] of pendingTerminalResultsRef.current) {
                const object = objects.find((item) => String(item.objectId) === pending.nodeId && !item.deleted)
                const selected = workspace.currentResults?.find((item) => String(item.objectId) === pending.nodeId)
                if (
                    object &&
                    Number(object.objectVersion) === pending.inputVersion &&
                    !isCurrentCanvasTaskResult(selected, taskId, pending.inputVersion)
                ) {
                    waitingForTerminalResults = true
                    continue
                }
                pendingTerminalResultsRef.current.delete(taskId)
                reservedGenerationNodeIdsRef.current.delete(pending.nodeId)
            }
            const sameScope = localState.scopeKey === scopeKey
            const hydratedWorkspace = allowHydrate
                ? preserveCanvasTransientNodes(
                      hydrateCanvasWorkspace({
                          scopeKey,
                          projectName: detail.projectName,
                          objects,
                          tasks,
                          runtimeTaskIds: new Set([
                              ...activeTaskIdentities,
                              ...pendingTerminalResultsRef.current.keys()
                          ]),
                          pendingResultTaskIds: new Set(pendingTerminalResultsRef.current.keys()),
                          reservedNodeIds: new Set(reservedGenerationNodeIdsRef.current.keys()),
                          resources: workspace.resources,
                          currentResults: workspace.currentResults,
                          sceneDocument: workspace.sceneDocument,
                          view
                      }),
                      sameScope ? localState : {scopeKey: '', nodes: [], edges: []}
                  )
                : undefined
            let recoveredScenes = false
            if (hydratedWorkspace && canvasProjectCanEdit(detail.roleCode)) {
                const ids = canvasDirectorSceneIds(hydratedWorkspace.nodes)
                if ([...ids].some((id) => !Object.hasOwn(hydratedWorkspace.directorScenes, id))) {
                    const actorId = useUserStore.getState().user?.id ?? ownUserIdRef.current
                    const recovered = await recoverCanvasDirectorScenes(
                        ids,
                        hydratedWorkspace.directorScenes,
                        sameScope ? localState.directorScenes : {},
                        actorId != null ? 'user:' + actorId : undefined,
                        scopeKey
                    )
                    if (
                        stoppedRef.current ||
                        projectRef.current?.projectId !== detail.projectId ||
                        resourceAccessRef.current !== resourceAccess ||
                        canvasQuoteIdentity() !== snapshotIdentity
                    )
                        return
                    const latest = useUiStore.getState()
                    if (latest.scopeKey !== scopeKey) return
                    if (
                        (latest.hydrated && latest.dirtyRevision > 0) ||
                        (!allowDuringLocalGeneration && reservedGenerationNodeIdsRef.current.size > 0)
                    ) {
                        pendingAuthoritativeReloadRef.current = true
                        return
                    }
                    recoveredScenes = Object.keys(recovered).length > 0
                    Object.assign(hydratedWorkspace.directorScenes, recovered)
                }
            }
            snapshotRef.current = workspace
            baselineRef.current = serverBaseline(objects, workspace)
            resourceMediaTypeRef.current = new Map(
                workspace.resources.map((item) => [String(item.resourceId), item.mediaType])
            )
            resourcesRef.current = new Map(workspace.resources.map((item) => [String(item.resourceId), item]))
            workspaceIdRef.current = String(detail.workspace.workspaceId)
            eventSeqRef.current = Number(workspace.workspace.eventSeq) || 0
            if (hydratedWorkspace) {
                pendingAuthoritativeReloadRef.current = waitingForTerminalResults
                const existingNodeIds = new Set(hydratedWorkspace.nodes.map((node) => node.id))
                if (sameScope) {
                    for (const [id, scene] of Object.entries(hydratedWorkspace.directorScenes)) {
                        const modeling = localState.directorScenes[id]?.modeling
                        if (!scene.modeling && modeling && workspace.sceneDocument?.schemaVersion !== 2) {
                            hydratedWorkspace.directorScenes[id] = {...scene, modeling}
                        }
                    }
                }
                for (const nodeId of deferredTaskNodePositionsRef.current.keys()) {
                    if (!existingNodeIds.has(nodeId)) deferredTaskNodePositionsRef.current.delete(nodeId)
                }
                hydrate(applyCanvasDeferredNodePositions(hydratedWorkspace, deferredTaskNodePositionsRef.current), {
                    reconcileInteraction: true,
                    readOnly: !canvasProjectCanEdit(detail.roleCode)
                })
                if (recoveredScenes)
                    useUiStore.setState((state) =>
                        state.scopeKey === scopeKey ? {dirtyRevision: state.dirtyRevision + 1} : state
                    )
            }
            for (const task of tasks) {
                if (task.sourceType === 'RUNTIME_RUN') continue
                if (!task.taskId || !task.objectId) continue
                const taskId = String(task.taskId)
                const nodeId = String(task.objectId)
                const object = objects.find((item) => String(item.objectId) === nodeId && !item.deleted)
                const current = workspace.currentResults?.find((item) => String(item.objectId) === nodeId)
                const taskIsActive =
                    activeTaskIdentities.has(taskId) ||
                    (task.operationId != null && activeTaskIdentities.has(`operation:${String(task.operationId)}`))
                const taskIsPendingResult = pendingTerminalResultsRef.current.has(taskId)
                const awaitingResult =
                    object &&
                    (taskIsPendingResult || stalledTerminalTaskIdsRef.current.has(taskId)) &&
                    needsCanvasTerminalResult(task, current, Number(object.objectVersion))
                if (isCanvasTaskTerminal(task.status)) stoppedTaskQueriesRef.current.delete(taskId)
                if (!awaitingResult) stalledTerminalTaskIdsRef.current.delete(taskId)
                const stoppedMessage = stoppedTaskQueriesRef.current.get(taskId)
                if (stoppedMessage) {
                    updateCanvasNodeRuntime(scopeKey, nodeId, {status: 'failed', errorMessage: stoppedMessage})
                } else if (awaitingResult && stalledTerminalTaskIdsRef.current.has(taskId)) {
                    updateCanvasNodeRuntime(scopeKey, nodeId, {
                        status: 'failed',
                        errorMessage: translate(
                            'components.supporting.hooks.studio.use.canvas.project.workspace.c9a6647e'
                        )
                    })
                } else if ((taskIsActive && !isCanvasTaskTerminal(task.status)) || taskIsPendingResult) {
                    void taskTrackerRef.current?.follow(taskId, nodeId, task)
                }
            }
        },
        [hydrate, scopeKey, translate]
    )

    const applyAuthoritativeSnapshot = useCallback(
        (
            detail: CanvasProjectDetail,
            allowHydrate: boolean,
            allowDuringLocalGeneration = false,
            invalidateInFlight = true
        ) => {
            if (snapshotSchedulerRef.current?.loader !== loadAuthoritativeSnapshot) {
                snapshotSchedulerRef.current = {
                    loader: loadAuthoritativeSnapshot,
                    scheduler: createCanvasSnapshotScheduler(loadAuthoritativeSnapshot)
                }
            }
            return snapshotSchedulerRef.current.scheduler.request(
                String(detail.workspace.workspaceId),
                {detail, allowHydrate, allowDuringLocalGeneration},
                invalidateInFlight
            )
        },
        [loadAuthoritativeSnapshot]
    )

    const reconcileTerminalTasks = useCallback((): Promise<void> => {
        const current = terminalSnapshotRef.current
        if (current) return current.promise
        let resolve!: () => void
        let reject!: (error: unknown) => void
        const promise = new Promise<void>((yes, no) => {
            resolve = yes
            reject = no
        })
        const timer = window.setTimeout(() => {
            terminalSnapshotRef.current = null
            const detail = projectRef.current
            if (!detail || stoppedRef.current) {
                resolve()
                return
            }
            void applyAuthoritativeSnapshot(detail, true, true, true).then(resolve, reject)
        }, 200)
        terminalSnapshotRef.current = {promise, timer, resolve}
        return promise
    }, [applyAuthoritativeSnapshot])

    useEffect(() => {
        if (!enabled) return
        const streams = textStreamsRef.current
        const tracker = createCanvasGenerationTaskTracker({
            workspaceId: () => workspaceIdRef.current,
            inputVersion: (nodeId) => baselineRef.current.get(nodeId)?.version,
            query: (workspaceId, taskId) => canvasGenerateTask(workspaceId, taskId),
            queryActive: canvasWorkspaceActiveTasks,
            onUpdate: (taskId, nodeId, task) => {
                const state = canvasTaskState(task)
                useUiStore.getState().patchTask(taskId, {
                    status: state.status,
                    stage: state.stage,
                    progress: canvasTaskProgress(task) ?? 0,
                    canvasProgress: canvasTaskProgress(task),
                    canvasVideoFinishEta: canvasVideoFinishEta(task),
                    canvasAwaitingVerification: canvasTaskAwaitingVerification(task),
                    errorMessage: state.status === 'failed' ? canvasGenerationTaskMessage(task) : undefined
                })
                if (!isCanvasTaskTerminal(task.status)) {
                    activeTaskNodeIdsRef.current.add(nodeId)
                    updateCanvasNodeRuntime(scopeKey, nodeId, {status: state.nodeStatus, errorMessage: undefined})
                }
            },
            onTerminal: async (taskId, nodeId, task) => {
                if (task.status.toUpperCase() !== 'SUCCEEDED') {
                    await reconcileTerminalTasks().catch(() => {
                        pendingAuthoritativeReloadRef.current = true
                    })
                    activeTaskNodeIdsRef.current.delete(nodeId)
                    releaseDeferredNodePosition(nodeId)
                    return
                }
                if (
                    ['IMAGE', 'VIDEO', 'AUDIO'].includes(String(task.mediaType).toUpperCase()) &&
                    !(
                        String(task.mediaType).toUpperCase() === 'AUDIO' &&
                        task.textContent &&
                        !task.ossUrl &&
                        !task.originUrl
                    )
                ) {
                    const inputVersion = task.inputObjectVersion ?? baselineRef.current.get(nodeId)?.version
                    if (inputVersion != null && !pendingTerminalResultsRef.current.has(taskId)) {
                        pendingTerminalResultsRef.current.set(taskId, {nodeId, inputVersion})
                    }
                }
                await reconcileTerminalTasks()
                if (pendingTerminalResultsRef.current.has(taskId)) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.57694794')
                    )
                }
                activeTaskNodeIdsRef.current.delete(nodeId)
                releaseDeferredNodePosition(nodeId)
            },
            onTerminalStalled: (taskId, nodeId, task) => {
                stalledTerminalTaskIdsRef.current.add(taskId)
                pendingTerminalResultsRef.current.delete(taskId)
                reservedGenerationNodeIdsRef.current.delete(nodeId)
                activeTaskNodeIdsRef.current.delete(nodeId)
                releaseDeferredNodePosition(nodeId)
                if (generationPromisesRef.current.has(nodeId)) unreconciledTerminalTaskIdsRef.current.add(taskId)
                const message = translate('components.supporting.hooks.studio.use.canvas.project.workspace.c49791a3')
                updateCanvasNodeRuntime(scopeKey, nodeId, {
                    status: 'failed',
                    errorMessage: message,
                    canvasLatestTaskStatus: String(task.status).toUpperCase()
                })
                antdMessage.error(message)
                useUiStore.getState().patchTask(taskId, {
                    status:
                        isCanvasTaskTerminal(task.status) && task.status.toUpperCase() === 'SUCCEEDED'
                            ? 'succeeded'
                            : 'failed',
                    stage: translate('components.supporting.hooks.studio.use.canvas.project.workspace.8d7dd818'),
                    errorMessage: message
                })
            },
            onUnavailable: (taskId) => {
                useUiStore.getState().patchTask(taskId, {
                    status: 'waiting',
                    stage: translate('components.supporting.hooks.studio.use.canvas.project.workspace.a6c25b73')
                })
            },
            onQueryStopped: (taskId, nodeId, error) => {
                const message = translate('components.supporting.hooks.studio.use.canvas.project.workspace.d904388a', {
                    p0: apiErrorMessage(error) ?? ''
                })
                stoppedTaskQueriesRef.current.set(taskId, message)
                updateCanvasNodeRuntime(scopeKey, nodeId, {status: 'failed', errorMessage: message})
                antdMessage.error(message)
                useUiStore.getState().patchTask(taskId, {
                    status: 'waiting',
                    stage: translate('components.supporting.hooks.studio.use.canvas.project.workspace.13ecb186'),
                    errorMessage: message
                })
            }
        })
        taskTrackerRef.current = tracker
        return () => {
            for (const stream of streams) stream.close()
            streams.clear()
            tracker.dispose()
            if (taskTrackerRef.current === tracker) taskTrackerRef.current = null
            const pending = terminalSnapshotRef.current
            if (pending) {
                window.clearTimeout(pending.timer)
                pending.resolve()
            }
            terminalSnapshotRef.current = null
        }
    }, [enabled, reconcileTerminalTasks, releaseDeferredNodePosition, scopeKey])

    useEffect(() => {
        if (!enabled || unboundTaskCount < 1) return
        let cancelled = false
        let timer: number | null = null
        const poll = async () => {
            const detail = projectRef.current
            if (!detail || cancelled || stoppedRef.current) return
            try {
                const active = await canvasWorkspaceActiveTasks(String(detail.workspace.workspaceId))
                if (cancelled || stoppedRef.current) return
                activeTaskNodeIdsRef.current = new Set(
                    active.items.filter((item) => item.objectId != null).map((item) => String(item.objectId))
                )
                const unbound = active.items.filter((item) => item.sourceType !== 'RUNTIME_RUN' && !item.taskId).length
                setUnboundTaskCount(unbound)
                for (const task of active.items) {
                    if (task.sourceType !== 'RUNTIME_RUN' && task.taskId && task.objectId) {
                        void taskTrackerRef.current?.follow(String(task.taskId), String(task.objectId), task)
                    }
                }
                if (unbound === 0) {
                    await applyAuthoritativeSnapshot(detail, true, false, false)
                }
            } catch {}
            if (!cancelled && !stoppedRef.current) {
                timer = window.setTimeout(() => void poll(), 8000)
            }
        }
        timer = window.setTimeout(() => void poll(), 8000)
        return () => {
            cancelled = true
            if (timer != null) window.clearTimeout(timer)
        }
    }, [unboundTaskCount, applyAuthoritativeSnapshot, enabled])

    useEffect(() => {
        if (!enabled || !projectId) return
        let cancelled = false
        sessionGateRef.current.fail(
            new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.922b1598'))
        )
        sessionGateRef.current = createCanvasSessionGate()
        ownUserIdRef.current =
            useUserStore.getState().user?.id == null ? null : String(useUserStore.getState().user?.id)
        stoppedRef.current = false
        resourceAccessRef.current.dispose()
        const resourceAccess = createCanvasResourceAccess()
        resourceAccessRef.current = resourceAccess
        setCollaborationRecoverable(true)
        pendingAuthoritativeReloadRef.current = false
        snapshotRef.current = null
        projectRef.current = null
        workspaceIdRef.current = ''
        personalViewLoadedRef.current = false
        viewVersionRef.current = 0
        savedPersonalViewRef.current = null
        setUnboundTaskCount(0)
        beginLoad(scopeKey)
        setProject(null)
        setConnected(false)
        setCollaborationStatus('idle')
        setCollaborationError(null)
        setCollaboration(null)
        setEntitlements(null)
        entitlementsRef.current = null
        activeTaskNodeIdsRef.current.clear()
        deletingNodeIdsRef.current.clear()
        reservedGenerationNodeIdsRef.current.clear()
        deferredTaskNodePositionsRef.current.clear()
        pendingTerminalResultsRef.current.clear()
        stalledTerminalTaskIdsRef.current.clear()
        stoppedTaskQueriesRef.current.clear()
        unreconciledTerminalTaskIdsRef.current.clear()
        undoStackRef.current = []
        saveRequestKeysRef.current.clear()
        copyRequestKeysRef.current.clear()
        undoRequestKeysRef.current.clear()
        setUndoAvailable(false)
        let reconnectAttempt = 0
        let connecting = false
        let hadConnected = false
        let deferredForEnvironment = false
        let automaticReconnectBlocked = false
        let collaborationDenied = false
        let lastHeartbeatAck = 0
        let heartbeatNonce = 0
        let acknowledgedHeartbeatNonce = 0

        if (!collaborationPageIdRef.current) {
            collaborationPageIdRef.current =
                `canvas_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 10)}`.slice(0, 64)
        }

        const environmentReady = () => !document.hidden && navigator.onLine !== false
        const pauseConnection = (reason: string) => {
            setConnected(false)
            setCollaborationStatus('paused')
            setCollaborationError(reason)
        }

        const scheduleReconnect = () => {
            if (cancelled || stoppedRef.current || automaticReconnectBlocked) return
            if (!environmentReady()) {
                deferredForEnvironment = true
                pauseConnection(
                    navigator.onLine === false
                        ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.a5039d6a')
                        : translate('components.supporting.hooks.studio.use.canvas.project.workspace.654d97aa')
                )
                return
            }
            if (!canvasCollaborationShouldAutoReconnect(hadConnected, reconnectAttempt)) {
                automaticReconnectBlocked = true
                pauseConnection(
                    hadConnected
                        ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.a64c1aef')
                        : translate('components.supporting.hooks.studio.use.canvas.project.workspace.44e77052')
                )
                return
            }
            if (reconnectRef.current != null) window.clearTimeout(reconnectRef.current)
            const delay = canvasCollaborationReconnectDelay(reconnectAttempt)
            reconnectAttempt += 1
            setCollaborationStatus('reconnecting')
            reconnectRef.current = window.setTimeout(() => void connect('reconnect'), delay)
        }

        const stopSocket = () => {
            if (heartbeatRef.current != null) window.clearInterval(heartbeatRef.current)
            if (reconnectRef.current != null) window.clearTimeout(reconnectRef.current)
            heartbeatRef.current = null
            reconnectRef.current = null
            const socket = websocketRef.current
            websocketRef.current = null
            if (socket && socket.readyState < WebSocket.CLOSING) socket.close(1000, 'page closed')
            sessionIdRef.current = ''
            sessionGateRef.current.disconnect()
            taskTrackerRef.current?.setRealtimeConnected(false)
            setConnected(false)
        }

        const connect = async (intent: 'initial' | 'reconnect' | 'manual' = 'initial') => {
            if (cancelled || stoppedRef.current || collaborationDenied || !workspaceIdRef.current) return
            if (!canUseFeature('canvas.collaborate')) return
            if (connecting || (websocketRef.current && websocketRef.current.readyState < WebSocket.CLOSING)) return
            if (!environmentReady()) {
                deferredForEnvironment = true
                pauseConnection(
                    navigator.onLine === false
                        ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.99647569')
                        : translate('components.supporting.hooks.studio.use.canvas.project.workspace.c1d0fe00')
                )
                return
            }
            deferredForEnvironment = false
            connecting = true
            setConnected(false)
            setCollaborationStatus(intent === 'reconnect' ? 'reconnecting' : 'connecting')
            setCollaborationError(null)
            if (reconnectRef.current != null) window.clearTimeout(reconnectRef.current)
            reconnectRef.current = null
            try {
                const ticket = await canvasCollaborationTicket(workspaceIdRef.current, collaborationPageIdRef.current)
                if (cancelled || stoppedRef.current) return
                const socket = new WebSocket(canvasCollaborationWebsocketUrl(ticket.websocketPath))
                websocketRef.current = socket
                socket.onmessage = (event) => {
                    if (websocketRef.current !== socket || cancelled || stoppedRef.current) return
                    let payload: Record<string, unknown>
                    try {
                        payload = parseCanvasApiJson<Record<string, unknown>>(String(event.data))
                    } catch {
                        return
                    }
                    const type = String(payload.type || '')
                    if (type === 'CONNECTED') {
                        if (String(payload.workspaceId || '') !== workspaceIdRef.current) {
                            socket.close(4001, 'workspace mismatch')
                            return
                        }
                        const recovering = reconnectAttempt > 0
                        hadConnected = true
                        reconnectAttempt = 0
                        automaticReconnectBlocked = false
                        sessionIdRef.current = String(payload.sessionId || ticket.sessionId)
                        sessionGateRef.current.ready(sessionIdRef.current)
                        setConnected(true)
                        setCollaborationStatus('connected')
                        setCollaborationError(null)
                        taskTrackerRef.current?.setRealtimeConnected(Number(payload.taskEventsVersion) >= 1)
                        void refreshCollaboration(true)
                        if (recovering && projectRef.current) {
                            if (useUiStore.getState().dirtyRevision === 0) {
                                void applyAuthoritativeSnapshot(projectRef.current, true).catch(() => undefined)
                            } else pendingAuthoritativeReloadRef.current = true
                        }
                        if (heartbeatRef.current != null) window.clearInterval(heartbeatRef.current)
                        lastHeartbeatAck = Date.now()
                        acknowledgedHeartbeatNonce = heartbeatNonce
                        const heartbeatMs = Math.max(5, Number(ticket.heartbeatSeconds) || 15) * 1000
                        heartbeatRef.current = window.setInterval(() => {
                            if (socket.readyState === WebSocket.OPEN) {
                                if (Date.now() - lastHeartbeatAck > heartbeatMs * 3) {
                                    socket.close(4002, 'heartbeat timeout')
                                    return
                                }
                                socket.send(
                                    JSON.stringify({
                                        type: 'HEARTBEAT',
                                        acknowledgedSeq: eventSeqRef.current,
                                        nonce: String(++heartbeatNonce)
                                    })
                                )
                            }
                        }, heartbeatMs)
                        return
                    }
                    if (type === 'HEARTBEAT_ACK') {
                        const nonce = Number(payload.nonce)
                        if (
                            Number.isSafeInteger(nonce) &&
                            nonce > acknowledgedHeartbeatNonce &&
                            nonce <= heartbeatNonce
                        ) {
                            acknowledgedHeartbeatNonce = nonce
                            lastHeartbeatAck = Date.now()
                        }
                        return
                    }
                    if (!sessionIdRef.current) return
                    if (type === 'RUNTIME_RUN_STATE') {
                        taskTrackerRef.current?.acceptRunEvent(payload)
                        return
                    }
                    if (canvasCollaborationNeedsState(payload, sessionIdRef.current, ownUserIdRef.current)) {
                        void refreshCollaboration(true)
                        return
                    }
                    if (type === 'SESSION_CLOSED') {
                        automaticReconnectBlocked = true
                        stopSocket()
                        pauseConnection(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.f02b1b75')
                        )
                        void refreshProject()
                        return
                    }
                    if (
                        type === 'WORKSPACE_COMMITTED' ||
                        type === 'WORKSPACE_IMPORTED' ||
                        type === 'TASK_ACCEPTED' ||
                        type === 'TASK_TERMINAL' ||
                        type === 'TEXT_AUTO_APPLIED' ||
                        type === 'RESULT_SELECTED' ||
                        type === 'RESULT_AUTO_SELECTED'
                    ) {
                        const operationId = String(payload.operationId || '')
                        const terminalProjection =
                            type === 'TASK_TERMINAL' || type === 'TEXT_AUTO_APPLIED' || type === 'RESULT_AUTO_SELECTED'
                        if (type === 'TASK_TERMINAL') {
                            const taskId = String(payload.taskId || '')
                            if (taskId && taskTrackerRef.current?.acceptEvent(payload)) {
                                return
                            }
                        } else if (type === 'TASK_ACCEPTED') {
                            taskTrackerRef.current?.acceptEvent(payload)
                        }
                        if (operationId && ownOperationIdsRef.current.delete(operationId)) return
                        if (useUiStore.getState().dirtyRevision === 0 && projectRef.current) {
                            if (terminalProjection) void reconcileTerminalTasks().catch(() => undefined)
                            else void applyAuthoritativeSnapshot(projectRef.current, true).catch(() => undefined)
                        } else {
                            pendingAuthoritativeReloadRef.current = true
                        }
                    }
                }
                socket.onclose = () => {
                    if (websocketRef.current !== socket) return
                    websocketRef.current = null
                    sessionIdRef.current = ''
                    sessionGateRef.current.disconnect()
                    taskTrackerRef.current?.setRealtimeConnected(false)
                    setConnected(false)
                    if (heartbeatRef.current != null) window.clearInterval(heartbeatRef.current)
                    heartbeatRef.current = null
                    if (cancelled || stoppedRef.current || automaticReconnectBlocked) return
                    if (!hadConnected) {
                        automaticReconnectBlocked = true
                        pauseConnection(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.44e77052')
                        )
                        return
                    }
                    scheduleReconnect()
                }
            } catch (error: unknown) {
                if (cancelled || stoppedRef.current) return
                const role = projectRef.current?.roleCode
                if (role === 'OWNER' || role === 'EDITOR') {
                    markSaveError(
                        apiErrorMessage(
                            error,
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.bdc9e748')
                        )
                    )
                }
                const status =
                    (
                        error as {
                            response?: {status?: number}
                            status?: number
                            code?: number
                        }
                    )?.response?.status ??
                    (error as {status?: number; code?: number})?.status ??
                    (error as {code?: number})?.code
                if (Number(status) === 401 || Number(status) === 403) {
                    collaborationDenied = true
                    automaticReconnectBlocked = true
                    setCollaborationRecoverable(false)
                    const text = apiErrorMessage(
                        error,
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.6ddb2920')
                    )
                    setCollaborationStatus('paused')
                    setCollaborationError(text)
                    sessionGateRef.current.fail(new Error(text))
                    return
                }
                scheduleReconnect()
            } finally {
                connecting = false
            }
        }

        const requestConnection = () => {
            if (cancelled || stoppedRef.current || collaborationDenied || connecting) return
            automaticReconnectBlocked = false
            reconnectAttempt = 0
            if (reconnectRef.current != null) window.clearTimeout(reconnectRef.current)
            reconnectRef.current = null
            void connect('manual')
        }
        requestConnectionRef.current = requestConnection

        const resumeDeferredConnection = () => {
            if (!deferredForEnvironment || !environmentReady()) return
            deferredForEnvironment = false
            automaticReconnectBlocked = false
            void connect(hadConnected ? 'reconnect' : 'initial')
        }
        window.addEventListener('online', resumeDeferredConnection)
        document.addEventListener('visibilitychange', resumeDeferredConnection)

        void (async () => {
            try {
                const detail = await canvasProjectDetail(projectId)
                if (cancelled) return
                projectRef.current = detail
                if (!ownUserIdRef.current && detail.roleCode === 'OWNER')
                    ownUserIdRef.current = String(detail.ownerUserId)
                setProject(detail)
                const entitlementLoad = canvasEntitlementEffective(String(detail.projectId))
                    .then((value) => {
                        if (cancelled) return
                        entitlementsRef.current = value
                        setEntitlements(value)
                    })
                    .catch(() => {
                        if (!cancelled) setEntitlements(null)
                    })
                await applyAuthoritativeSnapshot(detail, true)
                if (cancelled) return
                await entitlementLoad
                void connect()
            } catch (error: unknown) {
                if (!cancelled)
                    setLoadError(
                        apiErrorMessage(
                            error,
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.11f11591')
                        )
                    )
            }
        })()

        return () => {
            cancelled = true
            stoppedRef.current = true
            resourceAccess.dispose()
            window.removeEventListener('online', resumeDeferredConnection)
            document.removeEventListener('visibilitychange', resumeDeferredConnection)
            sessionGateRef.current.fail(
                new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.a50b7c07'))
            )
            requestConnectionRef.current = () => undefined
            stopSocket()
        }
    }, [
        applyAuthoritativeSnapshot,
        beginLoad,
        canUseFeature,
        enabled,
        markSaveError,
        projectId,
        reconcileTerminalTasks,
        refreshCollaboration,
        refreshProject,
        scopeKey,
        setLoadError
    ])

    const performSave = useCallback(
        async function performSave(): Promise<void> {
            const pending = pendingSceneAdoptionRef.current
            const requestedAdoption = pending?.scope === scopeKey ? pending.adoption : undefined
            const saveIdentity = canvasQuoteIdentity()
            const detail = projectRef.current
            const workspaceId = workspaceIdRef.current
            if (!enabled || !detail || !workspaceId) return
            const localRevision = useUiStore.getState().dirtyRevision
            const workspace = getWorkspaceData()
            const baseSnapshot = snapshotRef.current
            const baseObjects = baselineRef.current
            const currentSceneScope = () =>
                !stoppedRef.current &&
                workspaceIdRef.current === workspaceId &&
                canvasQuoteIdentity() === saveIdentity &&
                useUiStore.getState().scopeKey === scopeKey
            if (!currentSceneScope() || workspace.scopeKey !== scopeKey) return
            const ownedNodeIds = taskOwnedNodeIds()
            const current = serializeCanvasWorkspace(workspace)
            const currentObjectIds = new Set(current.map((item) => item.objectId))
            const bypassedTaskDeletion = [...ownedNodeIds].find(
                (nodeId) => baselineRef.current.get(nodeId)?.objectType === 'NODE' && !currentObjectIds.has(nodeId)
            )
            if (bypassedTaskDeletion) {
                const text = translate('components.supporting.hooks.studio.use.canvas.project.workspace.105ff728')
                markSaveError(text)
                throw new Error(text)
            }
            deferredTaskNodePositionsRef.current = updateCanvasDeferredNodePositions(
                current,
                baselineRef.current,
                ownedNodeIds,
                deferredTaskNodePositionsRef.current
            )
            const serialized = preserveCanvasTaskOwnedObjects(
                preserveCanvasDeferredNodePositions(current, baselineRef.current, deferredTaskNodePositionsRef.current),
                baselineRef.current,
                ownedNodeIds
            )
            const ordered = changedCanvasObjects(serialized, baseObjects)
            const flushCanvasBeforeAdoption = Boolean(requestedAdoption && ordered.length)
            const adoption = flushCanvasBeforeAdoption ? undefined : requestedAdoption
            const settleAdoption = () => {
                if (adoption && pendingSceneAdoptionRef.current === pending) pendingSceneAdoptionRef.current = null
            }
            if (detail.roleCode === 'VIEWER' && ordered.length > 0) {
                const text = translate('components.supporting.hooks.studio.use.canvas.project.workspace.16467198')
                markSaveError(text)
                throw new Error(text)
            }
            markSaving()
            try {
                if (!currentSceneScope())
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.7e53fe71')
                    )
                const batches = planCanvasMutationBatches(ordered, baseObjects)

                const actorId = useUserStore.getState().user?.id ?? ownUserIdRef.current
                const scenePlan =
                    !flushCanvasBeforeAdoption && canvasProjectCanEdit(detail.roleCode)
                        ? await prepareCanvasDirectorSceneWrite({
                              workspaceId,
                              workspace,
                              objects: serialized,
                              baseline: baseObjects.values(),
                              snapshot: baseSnapshot,
                              owner: actorId != null ? 'user:' + actorId : undefined,
                              resources: Array.from(resourcesRef.current.values()),
                              current: currentSceneScope
                          })
                        : undefined
                const recovered = scenePlan?.recovered
                if (!currentSceneScope())
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.7e53fe71')
                    )
                if (recovered && Object.keys(recovered).length)
                    useUiStore.setState((state) => ({
                        directorScenes: {...recovered, ...state.directorScenes}
                    }))
                const write = scenePlan?.write
                const sceneWrite = write
                    ? {
                          expectedVersion: write.expectedVersion,
                          document: write.document,
                          adoption
                      }
                    : undefined
                if (adoption && !write)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.d9070288')
                    )
                if (sceneWrite && baseSnapshot?.atomicSceneCommit !== true) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.52c51a9d')
                    )
                }
                const sessionId = ordered.length > 0 || sceneWrite ? await waitForSession() : sessionIdRef.current
                for (const batch of sceneWrite ? [ordered] : batches) {
                    if (baselineRef.current !== baseObjects)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.ccbe9114')
                        )
                    const objectIds = batch.map(({object}) => object.objectId)
                    const saveLease = batch.length
                        ? await editLeasesRef.current.acquire(workspaceId, sessionId, objectIds)
                        : undefined
                    const locks = saveLease?.locks ?? []
                    const tokenById = new Map(locks.map((lock) => [lock.objectId, lock.lockToken]))
                    const mutations: CanvasMutation[] = batch.map(({object: item, deleting}) => {
                        const before = baselineRef.current.get(item.objectId)
                        return {
                            objectId: item.objectId,
                            objectType: item.objectType,
                            action: deleting ? 'DELETE' : 'UPSERT',
                            expectedVersion: before?.version || 0,
                            lockToken: tokenById.get(item.objectId) || '',
                            ...(deleting ? {} : {payload: item.payload})
                        }
                    })
                    const fingerprint = stableCanvasJson({
                        mutations: mutations.map(({objectId, objectType, action, expectedVersion, payload}) => ({
                            objectId,
                            objectType,
                            action,
                            expectedVersion,
                            payload
                        })),
                        sceneWrite
                    })
                    const operationId = adoption
                        ? 'adopt_' +
                          (
                              await digestSha256Hex(
                                  new TextEncoder().encode(
                                      JSON.stringify([adoption.sceneId, adoption.projectId, adoption.stepId])
                                  )
                              )
                          ).slice(0, 58)
                        : saveRequestKeysRef.current.get(fingerprint) || canvasOperationId('mutate')
                    saveRequestKeysRef.current.set(fingerprint, operationId)
                    ownOperationIdsRef.current.add(operationId)
                    try {
                        if (!currentSceneScope())
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.7e53fe71')
                            )
                        if (baselineRef.current !== baseObjects)
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.ccbe9114')
                            )
                        const result = await canvasWorkspaceMutate({
                            workspaceId,
                            operationId,
                            sessionId,
                            mutations,
                            sceneWrite
                        })
                        if (adoption && result.adoptionReplay === true) {
                            const current = result.adoptionDocument as CanvasSceneDocument | undefined
                            if (
                                !write ||
                                !current ||
                                !sameAdoptionScene(write.document, current, adoption.sceneId) ||
                                !currentSceneScope() ||
                                useUiStore.getState().dirtyRevision !== localRevision
                            ) {
                                throw new Error(
                                    translate(
                                        'components.supporting.hooks.studio.use.canvas.project.workspace.c68ba2c1'
                                    )
                                )
                            }
                            saveRequestKeysRef.current.delete(fingerprint)
                            await clearCanvasDirectorCheckpoints(write.checkpoints)
                            if (!currentSceneScope() || useUiStore.getState().dirtyRevision !== localRevision) {
                                throw new Error(
                                    translate(
                                        'components.supporting.hooks.studio.use.canvas.project.workspace.b76e8769'
                                    )
                                )
                            }
                            markSaved(new Date().toISOString(), localRevision)
                            await applyAuthoritativeSnapshot(detail, true)
                            settleAdoption()
                            return
                        }
                        if (!currentSceneScope() || baselineRef.current !== baseObjects)
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.ea46e3d7')
                            )
                        if (sceneWrite && result.sceneVersion == null)
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.04e7b80d')
                            )
                        saveRequestKeysRef.current.delete(fingerprint)
                        eventSeqRef.current = Math.max(eventSeqRef.current, Number(result.eventSeq) || 0)
                        for (const object of result.objects || []) {
                            const id = String(object.objectId)
                            if (object.deleted || !object.content) baselineRef.current.delete(id)
                            else
                                baselineRef.current.set(id, {
                                    objectId: id,
                                    objectType: object.objectType,
                                    payload: serverBaseline([object], snapshotRef.current).get(id)!.payload,
                                    version: Number(object.objectVersion) || 1
                                })
                        }
                        if (write && baseSnapshot && result.sceneVersion != null) {
                            baseSnapshot.sceneDocument = write.document
                            baseSnapshot.sceneVersion = result.sceneVersion
                            await clearCanvasDirectorCheckpoints(write.checkpoints)
                        }
                        if (batch.length || sceneWrite) {
                            undoStackRef.current.push({
                                operationId: String(result.adoptionOperationId ?? operationId),
                                objectIds
                            })
                            setUndoAvailable(true)
                        }
                        settleAdoption()
                    } finally {
                        await saveLease?.release().catch(() => undefined)
                    }
                }
                if (flushCanvasBeforeAdoption) {
                    await performSave()
                    return
                }
                try {
                    if (!currentSceneScope())
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.b138b66f')
                        )
                    const viewResult = await saveCanvasPersonalView({
                        view: serializeCanvasPersonalView(workspace.viewport),
                        version: viewVersionRef.current,
                        savedView: savedPersonalViewRef.current,
                        save: (expectedVersion, view) => canvasWorkspaceViewSave({workspaceId, expectedVersion, view}),
                        load: () => canvasWorkspaceViewLoad(workspaceId)
                    })
                    viewVersionRef.current = viewResult.viewVersion
                    savedPersonalViewRef.current = viewResult.view
                } catch (error) {
                    if (error instanceof CanvasPersonalViewSaveConflictError) {
                        viewVersionRef.current = error.currentVersion
                        savedPersonalViewRef.current = error.currentView
                    }
                    throw error
                }
                if (!currentSceneScope())
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.069d7740')
                    )
                markSaved(new Date().toISOString(), localRevision)
                if (pendingAuthoritativeReloadRef.current && projectRef.current) {
                    pendingAuthoritativeReloadRef.current = false
                    try {
                        await applyAuthoritativeSnapshot(projectRef.current, true)
                    } catch {
                        pendingAuthoritativeReloadRef.current = true
                    }
                }
            } catch (error: unknown) {
                const text = apiErrorMessage(
                    error,
                    translate('components.supporting.hooks.studio.use.canvas.project.workspace.8323ae8a')
                )
                if (currentSceneScope()) markSaveError(text)
                throw error
            }
        },
        [
            applyAuthoritativeSnapshot,
            enabled,
            markSaveError,
            markSaved,
            markSaving,
            scopeKey,
            taskOwnedNodeIds,
            waitForSession,
            translate
        ]
    )

    const saveNow = useCallback(
        (adoption?: CanvasSceneAdoption) => {
            const pending = pendingSceneAdoptionRef.current
            if (
                adoption &&
                pending?.scope === scopeKey &&
                stableCanvasJson(adoption) !== stableCanvasJson(pending.adoption)
            ) {
                return Promise.reject(
                    new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.6f526ef0'))
                )
            }
            if (adoption && pending?.scope !== scopeKey) pendingSceneAdoptionRef.current = {scope: scopeKey, adoption}
            return saveQueueRef.current.run(performSave)
        },
        [performSave, scopeKey, translate]
    )

    const deleteNodes = useCallback(
        (nodeIds: string[]): Promise<void> => {
            if (structuralPromiseRef.current) {
                return Promise.reject(
                    new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.300f3794'))
                )
            }
            structuralUndoBaselineRef.current = undoStackRef.current.at(-1)?.operationId
            const promise = (async () => {
                const detail = projectRef.current
                const workspaceId = workspaceIdRef.current
                if (!detail || !workspaceId || detail.roleCode === 'VIEWER') {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.d46f9afe')
                    )
                }
                const state = useUiStore.getState()
                if (state.scopeKey !== scopeKey)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.c43819c3')
                    )
                const existingIds = new Set(state.nodes.map((node) => node.id))
                const targets = [...new Set(nodeIds)].filter((nodeId) => existingIds.has(nodeId))
                if (!targets.length) return
                const targetIds = new Set(targets)

                const active = await canvasWorkspaceActiveTasks(workspaceId)
                if (workspaceIdRef.current !== workspaceId || stoppedRef.current)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.c43819c3')
                    )
                activeTaskNodeIdsRef.current = new Set(
                    active.items.filter((item) => item.objectId != null).map((item) => String(item.objectId))
                )
                const targetTasks = active.items.filter(
                    (task) => task.objectId != null && targetIds.has(String(task.objectId))
                )
                const blocked = targetTasks.find(
                    (task) =>
                        task.sourceType === 'RUNTIME_RUN' ||
                        String(task.status || '').toUpperCase() !== 'QUEUED' ||
                        task.taskId == null ||
                        task.canCancel !== true
                )
                if (blocked) {
                    const node = state.nodes.find((item) => item.id === String(blocked.objectId))
                    const title = node?.data.title
                        ? `“${node.data.title}”`
                        : translate('components.supporting.hooks.studio.use.canvas.project.workspace.993575a5')
                    if (blocked.sourceType === 'RUNTIME_RUN') {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.6e35cc4d', {
                                p0: title ?? ''
                            })
                        )
                    }
                    if (String(blocked.status || '').toUpperCase() !== 'QUEUED') {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.0c079a50', {
                                p0: title ?? ''
                            })
                        )
                    }
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.716f00e9', {
                            p0: title ?? ''
                        })
                    )
                }

                for (const task of targetTasks) {
                    await userTaskCancel({taskId: String(task.taskId), taskSource: 'MEDIA'})
                }
                if (targetTasks.length > 0) {
                    const refreshed = await canvasWorkspaceActiveTasks(workspaceId)
                    if (workspaceIdRef.current !== workspaceId || stoppedRef.current)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.c43819c3')
                        )
                    activeTaskNodeIdsRef.current = new Set(
                        refreshed.items.filter((item) => item.objectId != null).map((item) => String(item.objectId))
                    )
                    if (refreshed.items.some((task) => task.objectId != null && targetIds.has(String(task.objectId)))) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.b4eeb9a2')
                        )
                    }
                }

                const serverActiveIds = new Set(targetTasks.map((task) => String(task.objectId)))
                const localBusy = targets.some(
                    (nodeId) =>
                        !serverActiveIds.has(nodeId) &&
                        (reservedGenerationNodeIdsRef.current.has(nodeId) ||
                            generationPromisesRef.current.has(nodeId) ||
                            [...pendingTerminalResultsRef.current.values()].some(
                                (pending) => pending.nodeId === nodeId
                            ))
                )
                if (localBusy)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.3eefc483')
                    )

                targets.forEach((nodeId) => deletingNodeIdsRef.current.add(nodeId))
                try {
                    const current = useUiStore.getState()
                    if (current.scopeKey !== scopeKey)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.c43819c3')
                        )
                    current.deleteNodes(targets, (next) => {
                        const desired = serializeCanvasWorkspace({...getWorkspaceData(), ...next})
                        const baseline = baselineRef.current
                        planCanvasMutationBatches(changedCanvasObjects(desired, baseline), baseline)
                    })
                    await saveNow()
                } finally {
                    targets.forEach((nodeId) => deletingNodeIdsRef.current.delete(nodeId))
                }
            })()
            structuralPromiseRef.current = promise
            void promise
                .finally(() => {
                    if (structuralPromiseRef.current === promise) structuralPromiseRef.current = null
                })
                .catch(() => undefined)
            return promise
        },
        [saveNow, scopeKey, translate]
    )

    const copyNodes = useCallback(
        (nodeIds: string[]): Promise<void> => {
            if (structuralPromiseRef.current) return structuralPromiseRef.current
            structuralUndoBaselineRef.current = undoStackRef.current.at(-1)?.operationId
            const promise = (async () => {
                const detail = projectRef.current
                const workspaceId = workspaceIdRef.current
                if (!detail || !workspaceId || detail.roleCode === 'VIEWER' || !sessionIdRef.current) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.44db054e')
                    )
                }
                await saveNow()
                const selected = new Set(nodeIds.filter((id) => baselineRef.current.get(id)?.objectType === 'NODE'))
                const {nodes, directorScenes} = useUiStore.getState()
                if (
                    nodes.some(
                        ({id, data}) =>
                            selected.has(id) &&
                            data.kind === 'director' &&
                            (!data.directorSceneId || !Object.hasOwn(directorScenes, data.directorSceneId))
                    )
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.c2c09da7')
                    )
                }
                const relatedEdges = Array.from(baselineRef.current.values())
                    .filter(
                        (item) =>
                            item.objectType === 'EDGE' &&
                            selected.has(String(item.payload.sourceObjectId || '')) &&
                            selected.has(String(item.payload.targetObjectId || ''))
                    )
                    .map((item) => item.objectId)
                const sourceIds = [...selected, ...relatedEdges]
                if (!sourceIds.length)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.f4a217f1')
                    )
                if (sourceIds.length > 100)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.471d09ca')
                    )
                const sources = sourceIds.map((id) => ({
                    sourceObjectId: id,
                    expectedVersion: baselineRef.current.get(id)!.version
                }))
                const fingerprint = stableCanvasJson(sources)
                const operationId = copyRequestKeysRef.current.get(fingerprint) || canvasOperationId('copy')
                copyRequestKeysRef.current.set(fingerprint, operationId)
                const result = await canvasWorkspaceCopy({
                    workspaceId,
                    operationId,
                    sources
                })
                copyRequestKeysRef.current.delete(fingerprint)
                ownOperationIdsRef.current.add(operationId)
                const copiedIds = Object.values(result.idMap || {}).map(String)
                if (copiedIds.length) {
                    undoStackRef.current.push({operationId, objectIds: copiedIds})
                    setUndoAvailable(true)
                }
                try {
                    await applyAuthoritativeSnapshot(detail, true)
                    const copiedNodeIds = nodeIds
                        .map((id) => result.idMap?.[id])
                        .filter((id): id is string => Boolean(id))
                    if (copiedNodeIds.length) useUiStore.getState().selectNodes(copiedNodeIds)
                } catch {
                    pendingAuthoritativeReloadRef.current = true
                    antdMessage.warning(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.89f7921a')
                    )
                }
            })()
            structuralPromiseRef.current = promise
            void promise
                .finally(() => {
                    if (structuralPromiseRef.current === promise) structuralPromiseRef.current = null
                })
                .catch(() => undefined)
            return promise
        },
        [applyAuthoritativeSnapshot, saveNow, translate]
    )

    const undoLast = useCallback(
        (id?: string): Promise<void> => {
            if (pendingUndoRef.current) return pendingUndoRef.current
            const preceding = structuralPromiseRef.current
            const previousTop = structuralUndoBaselineRef.current
            const requestedWorkspace = workspaceIdRef.current
            const promise = Promise.resolve(preceding).then(async () => {
                if (
                    stoppedRef.current ||
                    workspaceIdRef.current !== requestedWorkspace ||
                    useUiStore.getState().scopeKey !== scopeKey
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.1dd85c81')
                    )
                }
                const detail = projectRef.current
                const workspaceId = workspaceIdRef.current
                const sessionId = sessionIdRef.current
                const target = undoStackRef.current.at(-1)
                if (!detail || !workspaceId || !sessionId || detail.roleCode === 'VIEWER')
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.b659417b')
                    )
                if (!target || (id && target.operationId !== id) || (preceding && target.operationId === previousTop)) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.42ea8bfd')
                    )
                }
                if (useUiStore.getState().dirtyRevision > 0)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.d56861d2')
                    )
                const lease = target.objectIds.length
                    ? await editLeasesRef.current.acquire(workspaceId, sessionId, target.objectIds)
                    : undefined
                const locks = lease?.locks ?? []
                const operationId = undoRequestKeysRef.current.get(target.operationId) || canvasOperationId('undo')
                undoRequestKeysRef.current.set(target.operationId, operationId)
                try {
                    await canvasWorkspaceUndo({
                        workspaceId,
                        operationId,
                        targetOperationId: target.operationId,
                        sessionId,
                        locks
                    })
                    undoRequestKeysRef.current.delete(target.operationId)
                    undoStackRef.current.pop()
                    setUndoAvailable(undoStackRef.current.length > 0)
                    try {
                        await applyAuthoritativeSnapshot(detail, true)
                    } catch {
                        pendingAuthoritativeReloadRef.current = true
                        antdMessage.warning(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.65b96edf')
                        )
                    }
                } finally {
                    await lease?.release().catch(() => undefined)
                }
            })
            pendingUndoRef.current = promise
            structuralPromiseRef.current = promise
            void promise
                .finally(() => {
                    if (pendingUndoRef.current === promise) pendingUndoRef.current = null
                    if (structuralPromiseRef.current === promise) structuralPromiseRef.current = null
                })
                .catch(() => undefined)
            return promise
        },
        [applyAuthoritativeSnapshot, scopeKey, translate]
    )

    const loadDrafts = useCallback(async (): Promise<CanvasDraft[]> => {
        if (!workspaceIdRef.current) return []
        return (await canvasWorkspaceDraftList(workspaceIdRef.current)).items || []
    }, [])

    const saveNodeDraft = useCallback(
        async (nodeId: string, existingDraftVersion: number): Promise<CanvasDraft> => {
            const object = baselineRef.current.get(nodeId)
            const node = useUiStore.getState().nodes.find((item) => item.id === nodeId)
            if (!workspaceIdRef.current || projectRef.current?.roleCode === 'VIEWER' || !object || !node) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.be6b0d9a'))
            }
            return canvasWorkspaceDraftSave({
                workspaceId: workspaceIdRef.current,
                objectId: nodeId,
                expectedDraftVersion: existingDraftVersion,
                baseObjectVersion: object.version,
                payload: {prompt: node.data.prompt || '', documentContent: node.data.documentContent || ''}
            })
        },
        [translate]
    )

    const deleteNodeDraft = useCallback(
        async (nodeId: string, draftVersion: number): Promise<void> => {
            if (!workspaceIdRef.current)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.7c566974'))
            await canvasWorkspaceDraftDelete({
                workspaceId: workspaceIdRef.current,
                objectId: nodeId,
                expectedDraftVersion: draftVersion
            })
        },
        [translate]
    )

    const applyNodeDraft = useCallback(
        (draft: CanvasDraft, acceptStale = false) => {
            const nodeId = String(draft.objectId)
            const object = baselineRef.current.get(nodeId)
            const payload =
                draft.payload && typeof draft.payload === 'object' && !Array.isArray(draft.payload)
                    ? (draft.payload as Record<string, unknown>)
                    : null
            if (!object || !payload || ((draft.stale || object.version !== draft.baseObjectVersion) && !acceptStale)) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.16c6d904'))
            }
            useUiStore.getState().updateNodeData(nodeId, {
                prompt: typeof payload.prompt === 'string' ? payload.prompt : '',
                documentContent: typeof payload.documentContent === 'string' ? payload.documentContent : ''
            })
            useUiStore.getState().selectNodes([nodeId])
        },
        [translate]
    )

    const nodeResources = useCallback((nodeId: string): CanvasResource[] => {
        const node = useUiStore.getState().nodes.find((item) => item.id === nodeId)
        return [
            ...new Set(
                [
                    ...(node?.data.canvasPrimaryResourceId ? [node.data.canvasPrimaryResourceId] : []),
                    ...(node?.data.canvasResourceIds || [])
                ].map(String)
            )
        ]
            .map((id) => resourcesRef.current.get(String(id)))
            .filter((resource): resource is CanvasResource => Boolean(resource))
    }, [])
    const resourceById = useCallback(
        (resourceId: string): CanvasResource | undefined => resourcesRef.current.get(String(resourceId)),
        []
    )

    const prepareGenerationQuote = useCallback<CanvasProjectWorkspaceRuntime['prepareGenerationQuote']>(
        (kind, node, model, prompt, sessionId) => {
            const detail = projectRef.current
            const workspaceId = workspaceIdRef.current
            if (!detail || !workspaceId || stoppedRef.current)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.ab8621c4'))
            const workspace = useUiStore.getState()
            return buildCanvasGenerationQuote({
                kind,
                node,
                model,
                prompt,
                sessionId,
                snapshot: {
                    projectId: String(detail.projectId),
                    workspaceId,
                    nodes: workspace.nodes,
                    edges: workspace.edges,
                    resource: (id) => resourcesRef.current.get(id),
                    version: (id) => baselineRef.current.get(id)?.version
                }
            })
        },
        [translate]
    )

    const transferResource = useCallback(
        (resourceId: string, assetName: string): Promise<void> => {
            const inFlight = transferPromisesRef.current.get(resourceId)
            if (inFlight) return inFlight
            const workspaceId = workspaceIdRef.current
            const resource = resourcesRef.current.get(resourceId)
            if (!workspaceId || !resource || projectRef.current?.roleCode === 'VIEWER') {
                return Promise.reject(
                    new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.f778b992'))
                )
            }
            if (resource.mediaType !== 'IMAGE' && resource.mediaType !== 'VIDEO') {
                return Promise.reject(
                    new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.26a97731'))
                )
            }
            const name = assetName.slice(0, 100)
            const fingerprint = stableCanvasJson({
                resourceId,
                assetName: name,
                targetCategory: resource.mediaType === 'IMAGE' ? 'file' : null
            })
            const operationId = transferRequestKeysRef.current.get(fingerprint) || canvasOperationId('transfer')
            transferRequestKeysRef.current.set(fingerprint, operationId)
            const promise = canvasResourceTransfer({
                workspaceId,
                resourceId,
                operationId,
                assetName: name,
                ...(resource.mediaType === 'IMAGE' ? {targetCategory: 'file'} : {})
            }).then(() => undefined)
            transferPromisesRef.current.set(resourceId, promise)
            void promise.finally(() => transferPromisesRef.current.delete(resourceId)).catch(() => undefined)
            return promise
        },
        [translate]
    )

    const generateNodeResult = useCallback(
        (
            kind: UserGenerationKind,
            nodeId: string,
            prompt: string,
            generationOptions?: CanvasNodeGenerationOptions
        ): Promise<CanvasNodeGenerationResult> => {
            void requestDesktopNotificationPermission()
            const running = generationPromisesRef.current.get(nodeId)
            if (running) return running

            const holder: {promise?: Promise<CanvasNodeGenerationResult>} = {}
            const scopeKey = useUiStore.getState().scopeKey
            let generationLease: CanvasNodeEditLease | null = null
            let leaseHandedOff = false
            let accepted = false
            const promise = (async (): Promise<CanvasNodeGenerationResult> => {
                const detail = projectRef.current
                const workspaceId = workspaceIdRef.current
                if (!detail || !workspaceId || detail.roleCode === 'VIEWER') {
                    return {
                        status: 'blocked',
                        reason: translate('components.supporting.hooks.studio.use.canvas.project.workspace.57cae87a')
                    }
                }
                if (!canUseFeature('canvas.generate')) {
                    return {
                        status: 'blocked',
                        reason: translate('components.supporting.hooks.studio.use.canvas.project.workspace.ee5e93f1')
                    }
                }
                if (!canUseFeature('canvas.collaborate')) {
                    return {
                        status: 'blocked',
                        reason: translate('components.supporting.hooks.studio.use.canvas.project.workspace.95050c6a')
                    }
                }
                if (activeTaskNodeIdsRef.current.has(nodeId)) {
                    return {
                        status: 'blocked',
                        reason: translate('components.supporting.hooks.studio.use.canvas.project.workspace.f6bab239')
                    }
                }
                const initialNode = useUiStore.getState().nodes.find((item) => item.id === nodeId)
                if (!initialNode)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.edaf086d')
                    )
                const videoTool = generationOptions?.videoTool
                const legacyPortrait =
                    videoTool?.operation === 'PORTRAIT_FOREGROUND' && videoTool.requestPrompt === undefined
                const nodePrompt = legacyPortrait ? initialNode.data.prompt : prompt
                const subjectEdit = videoTool ? stableCanvasJson(initialNode.data.videoSubjectEdit) : undefined
                useUiStore.getState().updateNodeData(nodeId, {
                    canvasGenerationRetry: {
                        kind,
                        prompt: nodePrompt,
                        ...(initialNode.data.model ? {model: initialNode.data.model} : {}),
                        ...(initialNode.data.negativePrompt ? {negativePrompt: initialNode.data.negativePrompt} : {}),
                        ...(generationOptions ? {generationOptions: structuredClone(generationOptions)} : {})
                    }
                })
                if (initialNode.data.prompt !== nodePrompt) {
                    useUiStore.getState().updateNodeData(nodeId, {prompt: nodePrompt})
                }
                updateCanvasNodeRuntime(scopeKey, nodeId, {status: 'queued', errorMessage: undefined})
                const sessionId = await waitForSession()
                if (workspaceIdRef.current !== workspaceId || stoppedRef.current)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.4e6e9bd0')
                    )
                generationLease = await editLeasesRef.current.acquire(workspaceId, sessionId, [nodeId])
                await saveQueueRef.current.run(performSave, () =>
                    reservedGenerationNodeIdsRef.current.set(nodeId, 'saved')
                )

                const node = useUiStore.getState().nodes.find((item) => item.id === nodeId)
                const object = baselineRef.current.get(nodeId)
                if (!node || !object)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.b4d9c5d2')
                    )
                if (
                    node.data.prompt !== nodePrompt ||
                    (videoTool && stableCanvasJson(node.data.videoSubjectEdit) !== subjectEdit)
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.78c3c725')
                    )
                }
                const upscale = generationOptions?.imageUpscale
                const imageEdit = generationOptions?.imageEdit
                const imageDescribe = kind === 'text' ? node.data.imageDescribe : undefined
                if (imageDescribe && generationOptions?.sessionId)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.147a45d0')
                    )
                const taskTitle =
                    videoTool && node.data.kind === 'voice'
                        ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.bcd2a502')
                        : kind === 'audio'
                          ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.dc5a75bc')
                          : kind === 'text'
                            ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.988a3632')
                            : kind === 'image'
                              ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.6e18e986')
                              : translate('components.supporting.hooks.studio.use.canvas.project.workspace.e8651a35')
                if (
                    videoTool &&
                    (kind !== 'video' ||
                        upscale ||
                        imageEdit ||
                        node.data.model !== videoTool.modelCode ||
                        node.data.videoToolOptions?.sourceNodeId !== videoTool.sourceNodeId)
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.58a8e75a')
                    )
                }
                if (imageEdit && (kind !== 'image' || upscale || node.data.model !== imageEdit.modelCode)) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.29c47c3f')
                    )
                }
                if (
                    upscale &&
                    (kind !== 'image' ||
                        node.data.imagePurpose !== 'hd' ||
                        node.data.imageToolOptions?.sourceNodeId !== upscale.sourceNodeId)
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.abf3f71f')
                    )
                }
                const noticeTask = {
                    kind,
                    nodeId,
                    nodeTitle: node.data.title,
                    prompt,
                    projectName: detail.projectName,
                    operation: upscale ? ('upscale' as const) : ('generate' as const)
                }
                const workspaceGraph = useUiStore.getState()
                const videoGenerationRefs =
                    kind === 'video' || kind === 'image'
                        ? canvasVideoLinkedRefs({node, nodes: workspaceGraph.nodes, edges: workspaceGraph.edges})
                        : undefined
                const referenceNodeIds = videoGenerationRefs
                    ? videoGenerationRefs.flatMap((item) => (item.nodeId ? [item.nodeId] : []))
                    : (node.data.composerRefs || []).flatMap((item) => (item.nodeId ? [item.nodeId] : []))
                const inputNodeIds = [
                    nodeId,
                    ...(videoTool
                        ? [videoTool.sourceNodeId]
                        : imageDescribe
                          ? [imageDescribe.sourceNodeId]
                          : imageEdit
                            ? [imageEdit.sourceNodeId]
                            : upscale
                              ? [upscale.sourceNodeId]
                              : referenceNodeIds)
                ]
                const runId = canvasOperationId('node_run')
                updateCanvasNodeRuntime(scopeKey, nodeId, {operationRunId: runId})
                const clearRun = () => {
                    if (isOperationRunCurrent(scopeKey, runId, [nodeId])) {
                        updateCanvasNodeRuntime(scopeKey, nodeId, {operationRunId: undefined})
                    }
                }
                const inputSnapshotHash = createOperationInputHash(scopeKey, inputNodeIds)
                const live = () =>
                    workspaceIdRef.current === workspaceId &&
                    isOperationRunCurrent(scopeKey, runId, [nodeId]) &&
                    isOperationInputCurrent(scopeKey, inputSnapshotHash, inputNodeIds)

                const mediaTypeForKind = (value: unknown): CanvasGenerationMediaType | undefined => {
                    const normalized = String(value || '').toUpperCase()
                    return ['IMAGE', 'VIDEO', 'AUDIO', 'DOCUMENT'].includes(normalized)
                        ? (normalized as CanvasGenerationMediaType)
                        : undefined
                }
                const expectedMediaType = (value: unknown): CanvasGenerationMediaType | undefined => {
                    if (value === 'image') return 'IMAGE'
                    if (value === 'video') return 'VIDEO'
                    if (value === 'audio') return 'AUDIO'
                    if (value === 'text') return 'DOCUMENT'
                    return undefined
                }
                const resourceFromNode = (source: typeof node, wanted?: CanvasGenerationMediaType) => {
                    const ids = [
                        String(source.data.canvasPrimaryResourceId || ''),
                        ...(Array.isArray(source.data.canvasResourceIds)
                            ? source.data.canvasResourceIds.map(String)
                            : [])
                    ]
                    return [...new Set(ids)].find(
                        (id) =>
                            /^\d+$/.test(id) &&
                            id !== '0' &&
                            (!wanted || resourceMediaTypeRef.current.get(id) === wanted) &&
                            (!source.data.mediaUrl ||
                                canvasResourceMatchesNodeMedia(resourcesRef.current.get(id), source.data))
                    )
                }
                const registerTaskResult = async (source: typeof node, wanted?: CanvasGenerationMediaType) => {
                    const selectedResultId = String(source.data.canvasCurrentResultId || '')
                    if (/^\d+$/.test(selectedResultId) && selectedResultId !== '0') {
                        const selected = await canvasResourceRegister({
                            workspaceId,
                            sourceType: 'MEDIA_RESULT',
                            sourceId: selectedResultId
                        })
                        if (
                            (!wanted || selected.mediaType === wanted) &&
                            canvasResourceMatchesNodeMedia(selected, source.data)
                        ) {
                            resourcesRef.current.set(String(selected.resourceId), selected)
                            resourceMediaTypeRef.current.set(String(selected.resourceId), selected.mediaType)
                            return String(selected.resourceId)
                        }
                    }
                    const sourceTaskId = String(source.data.canvasCurrentTaskId || '')
                    if (!/^\d+$/.test(sourceTaskId) || sourceTaskId === '0') return undefined
                    const resource = await canvasResourceRegister({
                        workspaceId,
                        sourceType: 'MEDIA_TASK',
                        sourceId: sourceTaskId
                    })
                    resourcesRef.current.set(String(resource.resourceId), resource)
                    const resourceId = String(resource.resourceId)
                    resourceMediaTypeRef.current.set(resourceId, resource.mediaType)
                    if (
                        (!wanted || resource.mediaType === wanted) &&
                        canvasResourceMatchesNodeMedia(resource, source.data)
                    ) {
                        return resourceId
                    }
                    return undefined
                }

                const candidates: CanvasGenerationReferenceCandidate[] = []
                if (kind === 'image' && node.data.mediaUrl && !upscale) {
                    const currentResourceId =
                        resourceFromNode(node, 'IMAGE') ??
                        (await registerTaskResult(node, 'IMAGE').catch(() => undefined))
                    if (currentResourceId)
                        candidates.push({
                            resourceId: currentResourceId,
                            title: translate(
                                'components.supporting.hooks.studio.use.canvas.project.workspace.41fe4f75'
                            ),
                            mediaType: 'IMAGE',
                            role: 'REFERENCE'
                        })
                }

                const allNodes = useUiStore.getState().nodes
                if (imageDescribe) {
                    const source = allNodes.find((item) => item.id === imageDescribe.sourceNodeId)
                    if (source?.data.kind !== 'image' || !source.data.mediaUrl)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.a73bb1aa')
                        )
                    const resourceId = resourceFromNode(source, 'IMAGE') ?? (await registerTaskResult(source, 'IMAGE'))
                    if (!resourceId)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.44c1e955')
                        )
                    candidates.push({
                        resourceId,
                        title: translate('components.supporting.hooks.studio.use.canvas.project.workspace.728e2833'),
                        mediaType: 'IMAGE',
                        role: 'REFERENCE'
                    })
                }
                if (upscale) {
                    const source = allNodes.find((item) => item.id === upscale.sourceNodeId)
                    if (!source?.data.mediaUrl || source.data.kind !== 'image')
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.370f69ed')
                        )
                    const resourceId = resourceFromNode(source, 'IMAGE') ?? (await registerTaskResult(source, 'IMAGE'))
                    if (!resourceId)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.cfd6a693')
                        )
                    candidates.push({
                        resourceId,
                        title: translate('components.supporting.hooks.studio.use.canvas.project.workspace.728e2833'),
                        mediaType: 'IMAGE',
                        role: 'REFERENCE'
                    })
                }
                const textNodeCandidates: Array<{objectId: string; expectedVersion: number; title: string}> = []
                let imageEditSourceResourceId: string | undefined
                let videoToolSourceResourceId: string | undefined
                let videoToolSourceVersion: number | undefined
                let refreshVideoToolQuote = false
                if (imageEdit) {
                    const source = allNodes.find((item) => item.id === imageEdit.sourceNodeId)
                    if (source?.data.kind !== 'image' || !source.data.mediaUrl)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.91894daa')
                        )
                    imageEditSourceResourceId =
                        resourceFromNode(source, 'IMAGE') ?? (await registerTaskResult(source, 'IMAGE'))
                    if (!imageEditSourceResourceId)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.891cd922')
                        )
                    if (imageEdit.funcCode === 'canvas.image.layer_split') {
                        const sourceObject = baselineRef.current.get(source.id)
                        if (
                            imageEdit.imageEdit.sourceObjectId !== source.id ||
                            imageEdit.imageEdit.sourceExpectedVersion !== sourceObject?.version ||
                            imageEdit.sourceResourceId !== imageEditSourceResourceId
                        ) {
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.8229ef64')
                            )
                        }
                    }
                }
                if (videoTool) {
                    const source = allNodes.find((item) => item.id === videoTool.sourceNodeId)
                    if (source?.data.kind !== 'video' || !source.data.mediaUrl)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.699b2f7e')
                        )
                    videoToolSourceVersion = baselineRef.current.get(source.id)?.version
                    if (!videoToolSourceVersion)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.dd3baffb')
                        )
                    const quotedSource =
                        videoTool.sourceResourceId == null
                            ? undefined
                            : resourcesRef.current.get(videoTool.sourceResourceId)
                    videoToolSourceResourceId =
                        quotedSource?.mediaType === 'VIDEO' && canvasResourceMatchesNodeMedia(quotedSource, source.data)
                            ? String(quotedSource.resourceId)
                            : (resourceFromNode(source, 'VIDEO') ?? (await registerTaskResult(source, 'VIDEO')))
                    if (!videoToolSourceResourceId)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.6651a070')
                        )
                    refreshVideoToolQuote =
                        videoTool.sourceExpectedVersion != null &&
                        videoTool.sourceExpectedVersion !== videoToolSourceVersion
                    if (
                        (videoTool.sourceResourceId != null || refreshVideoToolQuote) &&
                        videoTool.sourceResourceId !== videoToolSourceResourceId
                    ) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.17a62aab')
                        )
                    }
                    candidates.push({
                        resourceId: videoToolSourceResourceId,
                        title: translate('components.supporting.hooks.studio.use.canvas.project.workspace.68068102'),
                        mediaType: 'VIDEO',
                        role: 'REFERENCE'
                    })
                    for (const imageId of videoTool.referenceImageResourceIds ?? []) {
                        if (resourceMediaTypeRef.current.get(imageId) !== 'IMAGE' || !resourcesRef.current.has(imageId))
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.1fb10d1f')
                            )
                        candidates.push({
                            resourceId: imageId,
                            title: translate(
                                'components.supporting.hooks.studio.use.canvas.project.workspace.5d02428b'
                            ),
                            mediaType: 'IMAGE',
                            role: 'REFERENCE'
                        })
                    }
                }
                const generationRefs =
                    videoTool || imageDescribe ? [] : (videoGenerationRefs ?? node.data.composerRefs ?? [])
                for (const ref of upscale || imageEdit ? [] : generationRefs) {
                    if (ref.kind === 'library' && ref.mediaKind === 'text') continue
                    if (ref.inputError) throw new Error(ref.inputError)
                    if (!(ref.mediaKind === 'text' && ref.nodeId))
                        assertCanvasReferenceTransport(kind, ref.mediaKind.toUpperCase(), ref.title)
                    if (ref.nodeId && ref.mediaKind === 'text') {
                        const source = allNodes.find((item) => item.id === ref.nodeId)
                        const sourceObject = baselineRef.current.get(ref.nodeId)
                        if (!source || source.data.kind !== 'text' || !sourceObject) {
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.ef5c852c', {
                                    p0: ref.title ?? ''
                                })
                            )
                        }
                        textNodeCandidates.push({
                            objectId: ref.nodeId,
                            expectedVersion: sourceObject.version,
                            title: ref.title
                        })
                        continue
                    }
                    const wanted = expectedMediaType(ref.mediaKind)
                    const directId = ref.kind === 'asset' || ref.kind === 'library' ? '' : String(ref.assetId || '')
                    let resourceId =
                        /^\d+$/.test(directId) && directId !== '0' && resourceMediaTypeRef.current.has(directId)
                            ? directId
                            : undefined
                    const source = ref.nodeId ? allNodes.find((item) => item.id === ref.nodeId) : undefined
                    if (!resourceId && source) {
                        resourceId =
                            resourceFromNode(source, wanted) ??
                            (await registerTaskResult(source, wanted).catch(() => undefined))
                    }
                    const mediaType = resourceId
                        ? mediaTypeForKind(resourceMediaTypeRef.current.get(resourceId))
                        : undefined
                    if (!resourceId || !mediaType || (wanted && mediaType !== wanted)) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.b021b299', {
                                p0: ref.title ?? ''
                            })
                        )
                    }
                    const role = canvasGenerationReferenceRole(kind, node, ref, mediaType)
                    candidates.push({resourceId, title: ref.title, mediaType, role})
                }

                const prepared = buildCanvasGenerationReferences({
                    kind,
                    prompt: videoTool?.requestPrompt ?? (legacyPortrait ? '' : prompt),
                    candidates
                })
                if (new Set(textNodeCandidates.map((item) => item.objectId)).size > 20)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.19212483')
                    )
                const textNodes = textNodeCandidates.length
                    ? buildCanvasTextNodeReferences({
                          prompt: prepared.prompt,
                          candidates: textNodeCandidates,
                          usedMentions: prepared.references.map((reference) => reference.mention)
                      })
                    : undefined
                const resolvedPrompt = textNodes?.prompt ?? prepared.prompt
                let capabilityCode: string | undefined
                let generationModel: UserModelListItem | undefined
                if (kind === 'image' || kind === 'video') {
                    const submittedResourceIds = new Set(prepared.references.map((reference) => reference.resourceId))
                    const hasImageReference = candidates.some(
                        (candidate) => candidate.mediaType === 'IMAGE' && submittedResourceIds.has(candidate.resourceId)
                    )
                    const ordinaryVideo = kind === 'video' && !videoTool && !upscale && !imageEdit
                    const businessFuncCode = ordinaryVideo
                        ? 'canvas.video.generate'
                        : (imageEdit?.funcCode ?? videoTool?.funcCode)
                    const listed = businessFuncCode
                        ? ((
                              await canvasUserModelListByFuncCodes(
                                  [businessFuncCode],
                                  ordinaryVideo ? undefined : String(detail.projectId)
                              )
                          ).find((group) => group.funcCode === businessFuncCode)?.models ?? [])
                        : await canvasUserModelList({
                              modelType: kind,
                              generateMode: upscale
                                  ? 'image_upscale'
                                  : canvasGenerationCapability(kind, hasImageReference)
                          })
                    const models = ordinaryVideo ? canvasOrdinaryVideoModels(listed) : listed
                    const selected = models.find((model) => model.modelCode === node.data.model)
                    const requiredCapability =
                        imageEdit?.capabilityCode ??
                        videoTool?.capabilityCode ??
                        (upscale
                            ? 'image_upscale'
                            : kind === 'video'
                              ? resolveCanvasVideoCapability({
                                    node,
                                    model: selected,
                                    links: canvasVideoNodeLinks(videoGenerationRefs ?? node.data.composerRefs ?? [])
                                })
                              : canvasGenerationCapability(kind, hasImageReference))
                    if (ordinaryVideo)
                        prepareCanvasVideoGenerationReferences(
                            requiredCapability,
                            selected,
                            prepared.references,
                            candidates
                        )
                    if (kind === 'image' && !imageEdit && !upscale) {
                        validateCanvasGenerationReferenceLimits(
                            selected,
                            requiredCapability,
                            prepared.references,
                            candidates
                        )
                    }
                    generationModel =
                        selected && ordinaryVideo
                            ? (modelForCapability(selected, requiredCapability) ?? selected)
                            : selected
                    if (imageEdit && !modelSupportsCapability(selected, requiredCapability)) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.dafe4490')
                        )
                    }
                    if (videoTool && !modelSupportsCapability(selected, requiredCapability)) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.257d5c09')
                        )
                    }
                    if (
                        upscale &&
                        (upscale.modelCode !== node.data.model || prepared.references.length !== 1 || !selected)
                    ) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.e3f127b9')
                        )
                    }
                    if (!modelSupportsCapability(selected, requiredCapability)) {
                        const modeName =
                            kind === 'image'
                                ? requiredCapability === 'text_to_image'
                                    ? translate(
                                          'components.supporting.hooks.studio.use.canvas.project.workspace.e80f297e'
                                      )
                                    : translate(
                                          'components.supporting.hooks.studio.use.canvas.project.workspace.3c60eb03'
                                      )
                                : canvasVideoCapabilityLabel(requiredCapability)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.f25b3f86', {
                                p0:
                                    (kind === 'image'
                                        ? translate(
                                              'components.supporting.hooks.studio.use.canvas.project.workspace.1f7ddfb7'
                                          )
                                        : translate(
                                              'components.supporting.hooks.studio.use.canvas.project.workspace.f0387568'
                                          )) ?? '',
                                p1: modeName ?? ''
                            })
                        )
                    }
                    capabilityCode = requiredCapability
                    if (upscale) {
                        if (capabilityCode !== 'image_upscale')
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.540f7eaa')
                            )
                        const width = upscale.sourceWidth * upscale.scale
                        const height = upscale.sourceHeight * upscale.scale
                        const maxPixels = selected.capability?.maxOutputPixels
                        if (
                            !Number.isInteger(width) ||
                            !Number.isInteger(height) ||
                            width < 1 ||
                            height < 1 ||
                            width > 32000 ||
                            height > 32000 ||
                            (typeof maxPixels === 'number' && maxPixels > 0 && width * height > maxPixels)
                        ) {
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.dcdeca4f')
                            )
                        }
                    }
                } else {
                    const models = imageDescribe
                        ? ((
                              await canvasUserModelListByFuncCodes(
                                  ['canvas.text.image_describe'],
                                  String(detail.projectId)
                              )
                          ).find((group) => group.funcCode === 'canvas.text.image_describe')?.models ?? [])
                        : kind === 'audio'
                          ? ((
                                await canvasUserModelListByFuncCodes(
                                    [node.data.generationOptions?.audioFunction ?? 'canvas.audio.generate'],
                                    String(detail.projectId)
                                )
                            ).find(
                                (group) =>
                                    group.funcCode ===
                                    (node.data.generationOptions?.audioFunction ?? 'canvas.audio.generate')
                            )?.models ?? [])
                          : await canvasUserModelList({modelType: 'text'})
                    const selected = models.find((model) => model.modelCode === node.data.model)
                    generationModel = selected
                    if (!selected)
                        throw new Error(
                            kind === 'audio'
                                ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.6b70c146')
                                : translate('components.supporting.hooks.studio.use.canvas.project.workspace.a3fd00ba')
                        )
                    if (kind === 'audio') {
                        const code = node.data.generationOptions?.audioCapability || selected.capabilityCode
                        const cap = selected.availableCapabilities?.find((item) => item.code === code)
                        if (!cap?.audio)
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.27dc8475')
                            )
                        generationModel = {
                            ...selected,
                            capabilityCode: cap.code,
                            audio: cap.audio,
                            billing: cap.billing
                        }
                        const values = audioParametersWithPrompt(
                            cap.audio,
                            audioParametersWithFiles(
                                node.data.generationOptions?.audioParameters ?? {},
                                node.data.generationOptions?.audioFiles,
                                (id) => resourcesRef.current.get(id)?.resourceUrl
                            ),
                            prompt
                        )
                        if (Object.keys(audioParameterErrors(cap.audio, values)).length)
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.e295456f')
                            )
                        capabilityCode = cap.code
                    } else {
                        capabilityCode = selected.capabilityCode || undefined
                        validateCanvasGenerationReferenceLimits(
                            selected,
                            capabilityCode ?? '',
                            prepared.references,
                            candidates
                        )
                    }
                }
                if (kind === 'audio') {
                    for (const id of node.data.generationOptions?.audioResourceIds ?? []) {
                        if (!prepared.references.some((item) => item.resourceId === id))
                            prepared.references.push({
                                resourceId: id,
                                mention: `audio_${prepared.references.length + 1}`,
                                role: 'REFERENCE'
                            })
                    }
                }
                const fingerprint = stableCanvasJson({
                    kind,
                    projectId: detail.projectId,
                    workspaceId,
                    expectedVersion: object.version,
                    prompt: resolvedPrompt,
                    model: node.data.model,
                    capabilityCode,
                    imageDescribe,
                    negativePrompt: node.data.negativePrompt,
                    generationOptions: node.data.generationOptions,
                    imageUpscale: upscale,
                    imageEdit: imageEdit ? {...imageEdit, sourceResourceId: imageEditSourceResourceId} : undefined,
                    videoTool: videoTool
                        ? {
                              ...videoTool,
                              sourceResourceId: videoToolSourceResourceId,
                              sourceVersion: videoToolSourceVersion
                          }
                        : undefined,
                    references: prepared.references,
                    nodeReferences: textNodes?.nodeReferences,
                    sessionId: kind === 'text' ? generationOptions?.sessionId : undefined
                })
                const generationScope = `generate:${workspaceId}:${nodeId}`
                const ledgerRequestId = canvasRetryLedger.getOrCreate(generationScope, fingerprint, () =>
                    canvasOperationId(`generate_${kind}`)
                )
                const clientRequestId =
                    imageEdit || upscale || videoTool ? ledgerRequestId.replaceAll('_', '-') : ledgerRequestId
                let taskId = ''
                let terminalSucceeded = false
                let terminalFailed = false
                let lockToken = ''
                const handoffGenerationLease = async () => {
                    await generationLease?.handoff()
                    leaseHandedOff = true
                }
                try {
                    const lock = generationLease?.locks[0]
                    if (!lock?.lockToken)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.7665dfd5')
                        )
                    lockToken = lock.lockToken
                    ownOperationIdsRef.current.add(clientRequestId)
                    const ordinaryRequest = buildCanvasGenerationRequest({
                        kind,
                        projectId: String(detail.projectId),
                        workspaceId,
                        clientRequestId,
                        canvasNode: {
                            objectId: nodeId,
                            expectedVersion: object.version,
                            editSessionId: sessionId,
                            lockToken
                        },
                        prompt: resolvedPrompt,
                        node,
                        model: generationModel,
                        references: prepared.references,
                        nodeReferences: textNodes?.nodeReferences,
                        session:
                            kind === 'text'
                                ? generationOptions?.sessionId
                                    ? {sessionId: generationOptions.sessionId}
                                    : {
                                          title:
                                              node.data.title ||
                                              translate(
                                                  'components.supporting.hooks.studio.use.canvas.project.workspace.94d33676'
                                              )
                                      }
                                : undefined,
                        capabilityCode
                    })
                    const requestBody =
                        kind === 'audio'
                            ? {
                                  workspaceId,
                                  objectId: nodeId,
                                  expectedVersion: object.version,
                                  sessionId,
                                  lockToken,
                                  operationId: clientRequestId,
                                  funcCode: node.data.generationOptions?.audioFunction,
                                  resourceIds: prepared.references.map((reference) => reference.resourceId),
                                  request: {
                                      modelCode: node.data.model!,
                                      capabilityCode: capabilityCode!,
                                      parameters: audioParametersWithPrompt(
                                          generationModel!.audio!,
                                          audioParametersWithFiles(
                                              node.data.generationOptions?.audioParameters ?? {},
                                              node.data.generationOptions?.audioFiles,
                                              (id) => resourcesRef.current.get(id)?.resourceUrl
                                          ),
                                          prompt
                                      )
                                  }
                              }
                            : videoTool
                              ? {
                                    workspaceId,
                                    objectId: nodeId,
                                    expectedVersion: object.version,
                                    sessionId,
                                    lockToken,
                                    operationId: clientRequestId,
                                    resourceIds: prepared.references.map((reference) => reference.resourceId),
                                    videoTool: {
                                        operation: videoTool.operation,
                                        sourceObjectId: videoTool.sourceNodeId,
                                        sourceExpectedVersion: videoToolSourceVersion!,
                                        sourceResourceId: videoToolSourceResourceId!
                                    },
                                    request: {
                                        modelName: videoTool.modelCode,
                                        capabilityCode: videoTool.capabilityCode,
                                        prompt: resolvedPrompt,
                                        ...(videoTool.durationSeconds != null
                                            ? {durationSeconds: videoTool.durationSeconds}
                                            : {}),
                                        ...(videoTool.aspectRatio ? {aspectRatio: videoTool.aspectRatio} : {}),
                                        options: videoTool.parameters ?? {}
                                    }
                                }
                              : imageEdit
                                ? ({
                                      modelName: imageEdit.modelCode,
                                      funcCode: imageEdit.funcCode,
                                      capabilityCode: imageEdit.capabilityCode,
                                      projectId: String(detail.projectId),
                                      workspaceId,
                                      clientRequestId,
                                      canvasNode: {
                                          objectId: nodeId,
                                          expectedVersion: object.version,
                                          editSessionId: sessionId,
                                          lockToken
                                      },
                                      prompt,
                                      ...(imageEdit.size ? {size: imageEdit.size} : {}),
                                      expectedImageCount: imageEdit.expectedImageCount ?? 1,
                                      ...(imageEdit.parameters ? {parameters: imageEdit.parameters} : {}),
                                      imageEdit: {...imageEdit.imageEdit, sourceResourceId: imageEditSourceResourceId!}
                                  } satisfies UserImageGenerationRequest)
                                : upscale
                                  ? ({
                                        modelName: upscale.modelCode,
                                        capabilityCode: 'image_upscale',
                                        projectId: String(detail.projectId),
                                        workspaceId,
                                        clientRequestId,
                                        canvasNode: {
                                            objectId: nodeId,
                                            expectedVersion: object.version,
                                            editSessionId: sessionId,
                                            lockToken
                                        },
                                        ...canvasImageUpscaleSettings(
                                            generationModel!,
                                            upscale.sourceWidth,
                                            upscale.sourceHeight,
                                            upscale.scale
                                        ),
                                        expectedImageCount: 1,
                                        references: prepared.references
                                    } satisfies UserImageGenerationRequest)
                                  : ordinaryRequest
                    let textStream: ReturnType<typeof startCanvasTextGenerationStream> | null = null
                    let streamFinished = false
                    const submitGeneration = (): Promise<{
                        task: UserGenerationTask | CanvasTaskProjection
                    }> =>
                        kind === 'text'
                            ? (() => {
                                  let sawDelta = false
                                  textStream = startCanvasTextGenerationStream(
                                      requestBody as UserTextGenerationRequest,
                                      () => {
                                          if (sawDelta) return
                                          sawDelta = true
                                          if (taskId)
                                              useUiStore.getState().patchTask(taskId, {
                                                  stage: translate(
                                                      'components.supporting.hooks.studio.use.canvas.project.workspace.00012a6b'
                                                  )
                                              })
                                      }
                                  )
                                  textStreamsRef.current.add(textStream)
                                  void textStream.finished.then(() => {
                                      streamFinished = true
                                      textStreamsRef.current.delete(textStream!)
                                      if (taskId) taskTrackerRef.current?.wake(taskId)
                                  })
                                  return textStream.accepted
                              })()
                            : kind === 'audio'
                              ? canvasGenerateAudio(requestBody as Parameters<typeof canvasGenerateAudio>[0]).then(
                                    (task) => ({task})
                                )
                              : videoTool
                                ? canvasGenerateVideo(
                                      requestBody as Extract<
                                          typeof requestBody,
                                          {
                                              videoTool: object
                                          }
                                      >
                                  ).then((task) => ({task}))
                                : kind === 'image'
                                  ? userGenerationImage(requestBody as UserImageGenerationRequest)
                                  : userGenerationVideo(requestBody as UserVideoGenerationRequest)
                    let response: {task: UserGenerationTask | CanvasTaskProjection} | null = null
                    try {
                        if (videoTool && refreshVideoToolQuote) {
                            const body = requestBody as Extract<typeof requestBody, {videoTool: object}>
                            await canvasQuoteVideoTool({
                                workspaceId,
                                resourceIds: body.resourceIds,
                                videoTool: body.videoTool,
                                request: body.request
                            })
                        }
                        if (
                            videoTool &&
                            (!live() ||
                                baselineRef.current.get(videoTool.sourceNodeId)?.version !== videoToolSourceVersion)
                        ) {
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.2f627511')
                            )
                        }
                        response = await submitGeneration()
                    } catch (submitError: unknown) {
                        if (!isCanvasGenerationResponseUnknown(submitError)) throw submitError
                        const [activeResult, historyResult] = await Promise.allSettled([
                            canvasWorkspaceActiveTasks(workspaceId),
                            canvasGenerateHistory({workspaceId, objectId: nodeId, pageNum: 1, pageSize: 20})
                        ])
                        const active =
                            activeResult.status === 'fulfilled'
                                ? activeResult.value.items.find((item) => item.operationId === clientRequestId)
                                : undefined
                        const historical =
                            historyResult.status === 'fulfilled'
                                ? historyResult.value.items.find((item) => item.operationId === clientRequestId)
                                : undefined
                        const recoveredTaskId = active?.taskId || historical?.taskId
                        if (recoveredTaskId) {
                            accepted = true
                            activeTaskNodeIdsRef.current.add(nodeId)
                            await handoffGenerationLease()
                            response = {task: await canvasGenerateTask(workspaceId, String(recoveredTaskId))}
                        } else if (active) {
                            accepted = true
                            activeTaskNodeIdsRef.current.add(nodeId)
                            await handoffGenerationLease()
                            updateCanvasNodeRuntime(scopeKey, nodeId, {
                                status: 'generating',
                                errorMessage: undefined
                            })
                            useUiStore.getState().upsertTask({
                                id: `canvas-pending:${clientRequestId}`,
                                nodeId,
                                targetNodeIds: [nodeId],
                                canvasOperationId: clientRequestId,
                                canCancel: false,
                                title: taskTitle,
                                stage: translate(
                                    'components.supporting.hooks.studio.use.canvas.project.workspace.ebafe118'
                                ),
                                progress: 0,
                                status: 'waiting',
                                createdAt: active.createTime || new Date().toISOString(),
                                updatedAt: active.updateTime || new Date().toISOString()
                            })
                            clearRun()
                            await applyAuthoritativeSnapshot(detail, true).catch(() => undefined)
                            antdMessage.info(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.41b6df73')
                            )
                            return {status: 'accepted'}
                        } else {
                            throw submitError
                        }
                    }
                    if (!response?.task?.taskId)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.8b9e47b0')
                        )
                    accepted = true
                    await handoffGenerationLease()
                    taskId = String(response.task.taskId)
                    activeTaskNodeIdsRef.current.add(nodeId)
                    const now = new Date().toISOString()
                    updateCanvasNodeRuntime(scopeKey, nodeId, {
                        status: 'generating',
                        canvasCurrentTaskId: taskId,
                        errorMessage: undefined
                    })
                    useUiStore.getState().upsertTask({
                        id: taskId,
                        nodeId,
                        targetNodeIds: [nodeId],
                        runId,
                        inputSnapshotHash,
                        inputNodeIds,
                        canvasTaskId: taskId,
                        canvasOperationId: clientRequestId,
                        canCancel: kind !== 'text' && String(response.task.status || '').toUpperCase() === 'QUEUED',
                        resultKind: kind === 'text' ? undefined : kind,
                        title: taskTitle,
                        stage:
                            String(response.task.status || '').toUpperCase() === 'QUEUED'
                                ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.0eddabe7')
                                : translate('components.supporting.hooks.studio.use.canvas.project.workspace.11f883ff'),
                        progress: 0,
                        status: String(response.task.status || '').toUpperCase() === 'QUEUED' ? 'queued' : 'running',
                        createdAt: now,
                        updatedAt: now
                    })

                    const tracker = taskTrackerRef.current
                    if (!tracker) return {status: 'accepted'}
                    const latest = await tracker.follow(
                        taskId,
                        nodeId,
                        response.task,
                        Boolean(textStream && !streamFinished)
                    )
                    if (!latest) return {status: 'accepted'}

                    if (unreconciledTerminalTaskIdsRef.current.delete(taskId)) {
                        return {
                            status: 'accepted',
                            reason: translate(
                                'components.supporting.hooks.studio.use.canvas.project.workspace.321ddb46'
                            )
                        }
                    }

                    const finalStatus = String(latest.status || '').toUpperCase()
                    const canNotify = finalStatus === 'SUCCEEDED' && isNotifiableGenerationSuccess(kind, latest)
                    if (stoppedRef.current || workspaceIdRef.current !== workspaceId) {
                        if (canNotify) notifyGenerationComplete(noticeTask)
                        return {status: 'accepted'}
                    }

                    if (finalStatus !== 'SUCCEEDED') {
                        canvasRetryLedger.clear(generationScope, fingerprint)
                        terminalFailed = true
                        const failure = canvasGenerationTaskMessage(
                            latest,
                            finalStatus.startsWith('CANCEL')
                                ? translate('components.supporting.hooks.studio.use.canvas.project.workspace.a0168bb4')
                                : translate('components.supporting.hooks.studio.use.canvas.project.workspace.f133f05a')
                        )
                        handleSseErrorRecharge(
                            {
                                needRecharge: latest.needRecharge,
                                rechargeOwner: latest.rechargeOwner || undefined,
                                userMessage: latest.userMessage || undefined,
                                errorMessage: latest.errorMessage || undefined
                            },
                            failure
                        )
                        if (live()) {
                            updateCanvasNodeRuntime(scopeKey, nodeId, {status: 'failed', errorMessage: failure})
                        }
                        throw new Error(failure)
                    }
                    if (!live()) {
                        terminalSucceeded = true
                        canvasRetryLedger.clear(generationScope, fingerprint)
                        if (canNotify) notifyGenerationComplete(noticeTask)
                        useUiStore.getState().patchTask(taskId, {
                            status: 'succeeded',
                            stage: translate(
                                'components.supporting.hooks.studio.use.canvas.project.workspace.6b1e86b8'
                            ),
                            progress: 100,
                            updatedAt: new Date().toISOString()
                        })
                        clearRun()
                        return {status: 'completed'}
                    }

                    if (kind === 'text' && !String(latest.textContent ?? '').trim()) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.162517b2')
                        )
                    }
                    terminalSucceeded = true
                    canvasRetryLedger.clear(generationScope, fingerprint)
                    clearRun()
                    antdMessage.success(generationCompleteNotice(noticeTask).toastTitle)
                    notifyGenerationComplete(noticeTask)
                    return {status: 'completed'}
                } catch (error: unknown) {
                    if (!terminalSucceeded && live()) {
                        const failure = apiErrorMessage(
                            error,
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.f133f05a')
                        )
                        updateCanvasNodeRuntime(
                            scopeKey,
                            nodeId,
                            accepted && !terminalFailed
                                ? {
                                      status: 'generating',
                                      errorMessage: translate(
                                          'components.supporting.hooks.studio.use.canvas.project.workspace.28178d49'
                                      )
                                  }
                                : {status: 'failed', errorMessage: failure}
                        )
                        if (taskId) {
                            useUiStore.getState().patchTask(taskId, {
                                status: accepted && !terminalFailed ? 'waiting' : 'failed',
                                stage:
                                    accepted && !terminalFailed
                                        ? translate(
                                              'components.supporting.hooks.studio.use.canvas.project.workspace.6079fe00'
                                          )
                                        : translate(
                                              'components.supporting.hooks.studio.use.canvas.project.workspace.f133f05a'
                                          ),
                                errorMessage: failure,
                                updatedAt: new Date().toISOString()
                            })
                        }
                    }
                    if (!accepted && !isCanvasGenerationResponseUnknown(error))
                        canvasRetryLedger.clear(generationScope, fingerprint)
                    clearRun()
                    if (accepted && !terminalFailed && !terminalSucceeded) {
                        return {
                            status: 'accepted',
                            reason: translate(
                                'components.supporting.hooks.studio.use.canvas.project.workspace.28178d49'
                            ),
                            recoveryError: error
                        }
                    }
                    throw error
                } finally {
                    if (!accepted) ownOperationIdsRef.current.delete(clientRequestId)
                }
            })()
                .catch((error: unknown) => {
                    const state = useUiStore.getState()
                    const current = state.nodes.find((item) => item.id === nodeId)
                    if (state.scopeKey === scopeKey && current?.data.status === 'queued') {
                        updateCanvasNodeRuntime(scopeKey, nodeId, {
                            status: 'failed',
                            errorMessage: apiErrorMessage(
                                error,
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.f133f05a')
                            )
                        })
                    }
                    throw error
                })
                .finally(async () => {
                    if (!leaseHandedOff) await generationLease?.release().catch(() => undefined)
                    if (![...pendingTerminalResultsRef.current.values()].some((pending) => pending.nodeId === nodeId)) {
                        reservedGenerationNodeIdsRef.current.delete(nodeId)
                    }
                    if (generationPromisesRef.current.get(nodeId) === holder.promise) {
                        generationPromisesRef.current.delete(nodeId)
                        if (!stoppedRef.current) setGenerationBusyRevision((revision) => revision + 1)
                    }
                    if (!accepted) releaseDeferredNodePosition(nodeId)
                    if (
                        reservedGenerationNodeIdsRef.current.size === 0 &&
                        pendingAuthoritativeReloadRef.current &&
                        useUiStore.getState().dirtyRevision === 0 &&
                        projectRef.current
                    ) {
                        pendingAuthoritativeReloadRef.current = false
                        void applyAuthoritativeSnapshot(projectRef.current, true).catch(() => {
                            pendingAuthoritativeReloadRef.current = true
                        })
                    }
                })
            holder.promise = promise
            generationPromisesRef.current.set(nodeId, promise)
            return promise
        },
        [applyAuthoritativeSnapshot, canUseFeature, performSave, releaseDeferredNodePosition, waitForSession, translate]
    )

    const generateNode = useCallback<CanvasProjectWorkspaceRuntime['generateNode']>(
        async (...args) => {
            const result = await generateNodeResult(...args)
            if (result.status === 'blocked') {
                antdMessage.warning(result.reason)
                return false
            }
            if (result.status === 'accepted' && 'recoveryError' in result) throw result.recoveryError
            return true
        },
        [generateNodeResult]
    )

    const loadNodeHistory = useCallback(
        async (nodeId: string, pageNum = 1) => {
            if (!workspaceIdRef.current)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.7c566974'))
            return canvasGenerateHistory({workspaceId: workspaceIdRef.current, objectId: nodeId, pageNum, pageSize: 20})
        },
        [translate]
    )

    const selectNodeResult = useCallback(
        (nodeId: string, resultId: string): Promise<void> => {
            const inFlight = resultSelectionPromisesRef.current.get(nodeId)
            if (inFlight) return inFlight
            const promise = (async () => {
                const workspaceId = workspaceIdRef.current
                const sessionId = sessionIdRef.current
                const detail = projectRef.current
                const object = baselineRef.current.get(nodeId)
                if (!workspaceId || !sessionId || !detail || !object || detail.roleCode === 'VIEWER')
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.bb3d4c95')
                    )
                const lease = await editLeasesRef.current.acquire(workspaceId, sessionId, [nodeId])
                const lock = lease.locks[0]
                if (!lock?.lockToken)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.7665dfd5')
                    )
                const fingerprint = stableCanvasJson({nodeId, resultId, expectedVersion: object.version})
                const selectionScope = `select:${workspaceId}:${nodeId}`
                const operationId = canvasRetryLedger.getOrCreate(selectionScope, fingerprint, () =>
                    canvasOperationId('select_result')
                )
                try {
                    await canvasGenerateResultSelect({
                        workspaceId,
                        objectId: nodeId,
                        expectedVersion: object.version,
                        resultId,
                        sessionId,
                        lockToken: lock.lockToken,
                        operationId
                    })
                    canvasRetryLedger.clear(selectionScope, fingerprint)
                    await applyAuthoritativeSnapshot(detail, true)
                } finally {
                    await lease.release().catch(() => undefined)
                }
            })()
            resultSelectionPromisesRef.current.set(nodeId, promise)
            void promise
                .finally(() => {
                    if (resultSelectionPromisesRef.current.get(nodeId) === promise)
                        resultSelectionPromisesRef.current.delete(nodeId)
                })
                .catch(() => undefined)
            return promise
        },
        [applyAuthoritativeSnapshot, translate]
    )

    const applyNodeTextResult = useCallback(
        async (nodeId: string, taskId: string, inputObjectVersion: number, textContent: string) => {
            const detail = projectRef.current
            const object = baselineRef.current.get(nodeId)
            const node = useUiStore.getState().nodes.find((item) => item.id === nodeId)
            if (!detail || detail.roleCode === 'VIEWER' || !sessionIdRef.current || !object || !node) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.a4f3fb90'))
            }
            if (object.version !== inputObjectVersion) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.13c892ab'))
            }
            if (!textContent.trim())
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.a1d148a5'))
            useUiStore.getState().updateNodeData(nodeId, {
                documentContent: textContent,
                ...(node.data.kind === 'voice'
                    ? {
                          audioTextTaskId: taskId,
                          audioTextSelectionVersion: node.data.canvasAudioSelectionVersion ?? 0,
                          mediaUrl: undefined
                      }
                    : {}),
                resultSummary: textContent.slice(0, 180),
                mediaKind: node.data.kind === 'voice' ? 'audio' : 'text',
                status: 'success',
                canvasCurrentTaskId: taskId,
                errorMessage: undefined
            })
            await saveNow()
        },
        [saveNow, translate]
    )

    const uploadResource = useCallback(
        async (file: File, mediaType: CanvasMediaType) => {
            const workspaceId = workspaceIdRef.current
            const detail = projectRef.current
            if (!workspaceId || !detail || stoppedRef.current)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.f36d3d73'))
            const disabledReason = canvasAttachmentUploadDisabledReason(detail.roleCode)
            if (disabledReason) throw new Error(disabledReason)
            const resource = await uploadRegistryRef.current.run(workspaceId, mediaType, file, async () => {
                const resources = await canvasResourceUpload(workspaceId, [{file, mediaType}])
                const uploaded = resources[0]
                if (!uploaded)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.9dd6bbdc')
                    )
                return uploaded
            })
            if (
                stoppedRef.current ||
                workspaceIdRef.current !== workspaceId ||
                projectRef.current?.projectId !== detail.projectId
            ) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.8392e3fc'))
            }
            resourceMediaTypeRef.current.set(String(resource.resourceId), resource.mediaType)
            resourcesRef.current.set(String(resource.resourceId), resource)
            return resource
        },
        [translate]
    )

    const resolveResourceReference = useCallback(
        async (
            ref: ComposerRef,
            options?: {
                isCurrent?: () => boolean
            }
        ): Promise<CanvasResource> => {
            const expectedIdentity = canvasQuoteIdentity()
            const current = () =>
                canvasQuoteConnected() && canvasQuoteIdentity() === expectedIdentity && options?.isCurrent?.() !== false
            if (!current())
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.6d9df9a0'))
            const workspaceId = workspaceIdRef.current
            if (!workspaceId)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.7f59ae3c'))
            const expectedProjectId = projectRef.current?.projectId
            const expectedScope = useUiStore.getState().scopeKey
            const assertCurrent = () => {
                if (
                    !current() ||
                    stoppedRef.current ||
                    workspaceIdRef.current !== workspaceId ||
                    projectRef.current?.projectId !== expectedProjectId ||
                    useUiStore.getState().scopeKey !== expectedScope
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.6d9df9a0')
                    )
                }
            }
            const register = (request: Parameters<typeof canvasResourceRegister>[0]) => {
                assertCurrent()
                const key = JSON.stringify([
                    expectedIdentity,
                    workspaceId,
                    request.sourceType,
                    request.sourceId,
                    request.sourceCategoryCode
                ])
                const existing = referenceRegistrationsRef.current.get(key)
                if (existing) return existing
                const promise = canvasResourceRegister(request)
                referenceRegistrationsRef.current.set(key, promise)
                void promise
                    .finally(() => {
                        if (referenceRegistrationsRef.current.get(key) === promise)
                            referenceRegistrationsRef.current.delete(key)
                    })
                    .catch(() => undefined)
                return promise
            }
            const expected = ref.mediaKind === 'text' ? 'DOCUMENT' : ref.mediaKind.toUpperCase()
            const knownId = String(ref.assetId || '')
            const external = ref.kind === 'asset' || ref.kind === 'library'
            let resource = external ? undefined : resourcesRef.current.get(knownId)
            const source = ref.nodeId ? useUiStore.getState().nodes.find((item) => item.id === ref.nodeId) : undefined
            const sourceUrl = source?.data.mediaUrl
            const sourceVersion = source ? baselineRef.current.get(source.id)?.version : undefined
            if (!resource && source) {
                const ids = [
                    String(source.data.canvasPrimaryResourceId || ''),
                    ...(source.data.canvasResourceIds || []).map(String)
                ]
                resource = ids
                    .map((id) => resourcesRef.current.get(id))
                    .find((item) => item?.mediaType === expected && canvasResourceMatchesNodeMedia(item, source.data))
                if (!resource) {
                    const resultId = String(source.data.canvasCurrentResultId || '')
                    if (/^\d+$/.test(resultId) && resultId !== '0') {
                        resource = await register({workspaceId, sourceType: 'MEDIA_RESULT', sourceId: resultId})
                    }
                }
                if (!resource) {
                    const taskId = String(source.data.canvasCurrentTaskId || '')
                    if (/^\d+$/.test(taskId) && taskId !== '0') {
                        resource = await register({workspaceId, sourceType: 'MEDIA_TASK', sourceId: taskId})
                    }
                }
            }
            if (!resource && ref.kind === 'asset' && ref.personalAudioAssetId) {
                resource = await register({workspaceId, sourceType: 'AUDIO_ASSET', sourceId: ref.personalAudioAssetId})
            }
            if (
                !resource &&
                /^\d+$/.test(knownId) &&
                knownId !== '0' &&
                (ref.kind === 'asset' || ref.kind === 'library')
            ) {
                resource = await register({
                    workspaceId,
                    sourceType:
                        ref.kind === 'library'
                            ? 'OFFICIAL_ASSET'
                            : ref.sourceCategoryCode
                              ? 'ASSET_CENTER'
                              : 'USER_ASSET',
                    sourceId: knownId,
                    ...(ref.kind === 'asset' && ref.sourceCategoryCode
                        ? {sourceCategoryCode: ref.sourceCategoryCode}
                        : {})
                })
            }
            assertCurrent()
            const currentSource = source ? useUiStore.getState().nodes.find((node) => node.id === source.id) : undefined
            if (
                source &&
                (!currentSource ||
                    currentSource.data.mediaUrl !== sourceUrl ||
                    baselineRef.current.get(source.id)?.version !== sourceVersion)
            )
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.ed0ffa60'))
            if (
                !resource ||
                resource.mediaType !== expected ||
                (source?.data.mediaUrl && !canvasResourceMatchesNodeMedia(resource, source.data))
            ) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.64862f69'))
            }
            const id = String(resource.resourceId)
            resourcesRef.current.set(id, resource)
            resourceMediaTypeRef.current.set(id, resource.mediaType)
            if (source && canvasResourceMatchesNodeMedia(resource, source.data)) {
                const resourceIds = [...new Set([...(source.data.canvasResourceIds || []).map(String), id])]
                if (
                    !(source.data.canvasResourceIds || []).map(String).includes(id) ||
                    source.data.canvasPrimaryResourceId !== id
                ) {
                    useUiStore.getState().updateNodeData(source.id, {
                        canvasResourceIds: resourceIds,
                        canvasPrimaryResourceId: id
                    })
                    await saveNow()
                }
            }
            assertCurrent()
            return resource
        },
        [saveNow, translate]
    )

    const prepareLayerSplitSource = useCallback(
        async (nodeId: string) => {
            await saveNow()
            const node = useUiStore.getState().nodes.find((item) => item.id === nodeId)
            const object = baselineRef.current.get(nodeId)
            if (!node || node.data.kind !== 'image' || !node.data.mediaUrl || !object) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.927f9078'))
            }
            const resource = await resolveResourceReference(nodeToComposerRef(node))
            const resourceId = String(resource.resourceId)
            const latestNode = useUiStore.getState().nodes.find((item) => item.id === nodeId)
            if (!(latestNode?.data.canvasResourceIds || []).map(String).includes(resourceId)) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.9b4db020'))
            }
            return {resourceId, expectedVersion: baselineRef.current.get(nodeId)?.version ?? object.version}
        },
        [resolveResourceReference, saveNow, translate]
    )

    const splitImageInternal = useCallback(
        (
            sourceNodeId: string,
            rows: number,
            columns: number,
            selectedCells?: Array<{
                row: number
                col: number
            }>,
            region?: {x: number; y: number; width: number; height: number}
        ) => {
            const requestKey = `${sourceNodeId}:${region ? `region:${stableCanvasJson(region)}` : `${rows}x${columns}:${JSON.stringify(selectedCells || [])}`}`
            const running = imageSplitPromisesRef.current.get(requestKey)
            if (running) return running
            const promise = (async (): Promise<CanvasImageSplitResult> => {
                const detail = projectRef.current
                const workspaceId = workspaceIdRef.current
                if (!workspaceId || !detail || detail.roleCode === 'VIEWER')
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.023f9184')
                    )
                if (
                    !region &&
                    (!Number.isInteger(rows) ||
                        !Number.isInteger(columns) ||
                        rows < 1 ||
                        columns < 1 ||
                        rows > 5 ||
                        columns > 5 ||
                        rows * columns < 2)
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.d07bbedf')
                    )
                }
                if (
                    region &&
                    (!Number.isInteger(region.x) ||
                        !Number.isInteger(region.y) ||
                        !Number.isInteger(region.width) ||
                        !Number.isInteger(region.height) ||
                        region.x < 0 ||
                        region.y < 0 ||
                        region.width < 1 ||
                        region.height < 1)
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.2ef69b5c')
                    )
                }
                const initial = useUiStore.getState().nodes.find((item) => item.id === sourceNodeId)
                if (initial?.data.kind !== 'image' || !initial.data.mediaUrl)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.9657b90a')
                    )
                const sourceUrl = initial.data.mediaUrl
                await saveNow()
                await waitForSession()
                if (workspaceIdRef.current !== workspaceId || stoppedRef.current)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.9101ae4e')
                    )
                let source = useUiStore.getState().nodes.find((item) => item.id === sourceNodeId)
                if (!source || source.data.mediaUrl !== sourceUrl)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.661f6d4c')
                    )
                let resourceId = [
                    String(source.data.canvasPrimaryResourceId || ''),
                    ...(source.data.canvasResourceIds || []).map(String)
                ].find(
                    (id) =>
                        /^\d+$/.test(id) &&
                        id !== '0' &&
                        resourceMediaTypeRef.current.get(id) === 'IMAGE' &&
                        resourcesRef.current.get(id)?.resourceUrl === sourceUrl
                )
                if (resourceId && String(source.data.canvasPrimaryResourceId || '') !== resourceId) {
                    useUiStore.getState().updateNodeData(sourceNodeId, {canvasPrimaryResourceId: resourceId})
                    await saveNow()
                    source = useUiStore.getState().nodes.find((item) => item.id === sourceNodeId)
                }
                if (!source || source.data.mediaUrl !== sourceUrl)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.661f6d4c')
                    )
                if (!resourceId) {
                    const selectedResultId = String(source.data.canvasCurrentResultId || '')
                    if (/^\d+$/.test(selectedResultId) && selectedResultId !== '0') {
                        const registered = await canvasResourceRegister({
                            workspaceId,
                            sourceType: 'MEDIA_RESULT',
                            sourceId: selectedResultId
                        })
                        if (registered.mediaType === 'IMAGE' && registered.resourceUrl === sourceUrl) {
                            resourceId = String(registered.resourceId)
                            resourcesRef.current.set(resourceId, registered)
                            resourceMediaTypeRef.current.set(resourceId, registered.mediaType)
                        }
                    }
                }
                if (!resourceId) {
                    const taskId = String(source.data.canvasCurrentTaskId || '')
                    if (!/^\d+$/.test(taskId) || taskId === '0')
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.6c921644')
                        )
                    const registered = await canvasResourceRegister({
                        workspaceId,
                        sourceType: 'MEDIA_TASK',
                        sourceId: taskId
                    })
                    if (registered.mediaType !== 'IMAGE' || registered.resourceUrl !== sourceUrl) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.2e209dec')
                        )
                    }
                    resourceId = String(registered.resourceId)
                    resourcesRef.current.set(resourceId, registered)
                    resourceMediaTypeRef.current.set(resourceId, registered.mediaType)
                }
                if (
                    resourceId &&
                    (source.data.canvasPrimaryResourceId !== resourceId ||
                        !(source.data.canvasResourceIds || []).includes(resourceId))
                ) {
                    useUiStore.getState().updateNodeData(sourceNodeId, {
                        canvasResourceIds: [
                            ...new Set([...(source.data.canvasResourceIds || []).map(String), resourceId])
                        ],
                        canvasPrimaryResourceId: resourceId
                    })
                    await saveNow()
                    source = useUiStore.getState().nodes.find((item) => item.id === sourceNodeId)
                }
                const expectedVersion = baselineRef.current.get(sourceNodeId)?.version
                if (!source || source.data.mediaUrl !== sourceUrl || !resourceId || !expectedVersion) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.89fa7811')
                    )
                }
                const result = await canvasImageSplit({
                    workspaceId,
                    sourceObjectId: sourceNodeId,
                    sourceResourceId: resourceId,
                    expectedVersion,
                    clientRequestId: canvasOperationId('image_split'),
                    mode: region ? 'REGIONS' : 'GRID',
                    ...(region
                        ? {regions: [region]}
                        : {rows, columns, ...(selectedCells?.length ? {selectedCells} : {})})
                })
                if (workspaceIdRef.current !== workspaceId || stoppedRef.current)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.a5cb298a')
                    )
                const current = useUiStore.getState().nodes.find((item) => item.id === sourceNodeId)
                if (!current || current.data.mediaUrl !== sourceUrl)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.25719cde')
                    )
                for (const output of result.outputs) {
                    const id = String(output.resourceId)
                    const registered: CanvasResource = {
                        resourceId: id,
                        workspaceId,
                        mediaType: 'IMAGE',
                        resourceUrl: output.resourceUrl
                    }
                    resourcesRef.current.set(id, registered)
                    resourceMediaTypeRef.current.set(id, 'IMAGE')
                }
                return result
            })()
            imageSplitPromisesRef.current.set(requestKey, promise)
            void promise
                .finally(() => {
                    if (imageSplitPromisesRef.current.get(requestKey) === promise)
                        imageSplitPromisesRef.current.delete(requestKey)
                })
                .catch(() => undefined)
            return promise
        },
        [saveNow, waitForSession, translate]
    )

    const splitImage = useCallback(
        (
            sourceNodeId: string,
            rows: number,
            columns: number,
            selectedCells?: Array<{
                row: number
                col: number
            }>
        ) => splitImageInternal(sourceNodeId, rows, columns, selectedCells),
        [splitImageInternal]
    )
    const splitImageRegion = useCallback(
        (
            sourceNodeId: string,
            region: {
                x: number
                y: number
                width: number
                height: number
            }
        ) => splitImageInternal(sourceNodeId, 0, 0, undefined, region),
        [splitImageInternal]
    )

    const mergeImageLayers = useCallback(
        (sourceNodeId: string): Promise<CanvasImageLayerMergeResult> => {
            const initialState = useUiStore.getState().nodes.find((item) => item.id === sourceNodeId)
                ?.data.layerSeparation
            const requestKey = `${sourceNodeId}:${stableCanvasJson(initialState || null)}`
            const running = imageLayerMergePromisesRef.current.get(requestKey)
            if (running) return running
            const promise = (async (): Promise<CanvasImageLayerMergeResult> => {
                const detail = projectRef.current
                const workspaceId = workspaceIdRef.current
                if (!workspaceId || !detail || detail.roleCode === 'VIEWER') {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.7067d304')
                    )
                }
                if (!initialState?.layers.length)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.c8c8989d')
                    )
                const validateState = (state: LayerSeparationState) => {
                    const ids = [state.backgroundResourceId, ...state.layers.map((layer) => layer.resourceId)].filter(
                        (id): id is string => Boolean(id)
                    )
                    if (
                        ids.length !== state.layers.length + (state.backgroundResourceId ? 1 : 0) ||
                        ids.some((id) => !/^\d+$/.test(id) || id === '0')
                    ) {
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.481ef175')
                        )
                    }
                    for (const id of ids) {
                        if (resourcesRef.current.get(id)?.mediaType !== 'IMAGE') {
                            throw new Error(
                                translate('components.supporting.hooks.studio.use.canvas.project.workspace.4e2e25ab')
                            )
                        }
                    }
                }
                validateState(initialState)
                const inputFingerprint = stableCanvasJson(initialState)
                await saveNow()
                await waitForSession()
                if (workspaceIdRef.current !== workspaceId || stoppedRef.current) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.1fd54d11')
                    )
                }
                const currentNode = useUiStore.getState().nodes.find((item) => item.id === sourceNodeId)
                const state = currentNode?.data.layerSeparation
                if (!state || stableCanvasJson(state) !== inputFingerprint) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.a750f18b')
                    )
                }
                validateState(state)
                let width = Number(state.canvasWidth) || 0
                let height = Number(state.canvasHeight) || 0
                if (width < 1 || height < 1) {
                    const sourceUrl = state.backgroundUrl || state.layers.find((layer) => layer.mediaUrl)?.mediaUrl
                    if (!sourceUrl)
                        throw new Error(
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.422f3333')
                        )
                    const image = await loadCanvasImage(sourceUrl)
                    try {
                        width = image.width
                        height = image.height
                    } finally {
                        image.dispose()
                    }
                }
                const expectedVersion = baselineRef.current.get(sourceNodeId)?.version
                if (!expectedVersion)
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.117c0ae0')
                    )
                const fingerprint = stableCanvasJson({sourceNodeId, expectedVersion, width, height, state})
                const scope = `image-layer-merge:${workspaceId}:${sourceNodeId}`
                const clientRequestId = canvasRetryLedger.getOrCreate(scope, fingerprint, () =>
                    canvasOperationId('layer_merge')
                )
                const result = await canvasImageLayerMerge({
                    workspaceId,
                    sourceObjectId: sourceNodeId,
                    expectedVersion,
                    clientRequestId,
                    canvas: {width, height},
                    ...(state.backgroundResourceId ? {backgroundResourceId: state.backgroundResourceId} : {}),
                    layers: state.layers.map((layer) => ({
                        layerId: layer.id,
                        resourceId: String(layer.resourceId),
                        rect: {
                            x: layer.transform.rect.x,
                            y: layer.transform.rect.y,
                            width: layer.transform.rect.w,
                            height: layer.transform.rect.h
                        },
                        rotationDeg: layer.transform.rotationDeg,
                        flipX: layer.transform.flipX,
                        flipY: layer.transform.flipY,
                        opacity: layer.transform.opacity ?? 1,
                        visible: layer.transform.visible !== false
                    }))
                })
                canvasRetryLedger.clear(scope, fingerprint)
                const latestState = useUiStore.getState().nodes.find((item) => item.id === sourceNodeId)
                    ?.data.layerSeparation
                if (!latestState || stableCanvasJson(latestState) !== inputFingerprint) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.e2143eb8')
                    )
                }
                const id = String(result.resourceId)
                const resource: CanvasResource = {
                    resourceId: id,
                    workspaceId,
                    mediaType: 'IMAGE',
                    resourceUrl: result.resourceUrl,
                    sourceType: 'LAYER_MERGE'
                }
                resourcesRef.current.set(id, resource)
                resourceMediaTypeRef.current.set(id, 'IMAGE')
                return result
            })()
            imageLayerMergePromisesRef.current.set(requestKey, promise)
            void promise
                .finally(() => {
                    if (imageLayerMergePromisesRef.current.get(requestKey) === promise)
                        imageLayerMergePromisesRef.current.delete(requestKey)
                })
                .catch(() => undefined)
            return promise
        },
        [saveNow, waitForSession, translate]
    )

    const importNodeText = useCallback(
        (nodeId: string, file: File): Promise<void> => {
            const workspaceId = workspaceIdRef.current
            const detail = projectRef.current
            const initial = useUiStore.getState()
            const node = initial.nodes.find((item) => item.id === nodeId)
            if (
                !workspaceId ||
                stoppedRef.current ||
                !detail ||
                canvasAttachmentUploadDisabledReason(detail.roleCode) ||
                node?.data.kind !== 'text'
            ) {
                return Promise.reject(
                    new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.6fdd4d08'))
                )
            }
            const key = `${workspaceId}:${nodeId}`
            if (textImportFlightsRef.current.has(key))
                return Promise.reject(
                    new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.d15f8c10'))
                )
            const promise = (async () => {
                const result = await canvasTextImport(workspaceId, file)
                const store = useUiStore.getState()
                if (
                    workspaceIdRef.current !== workspaceId ||
                    store.scopeKey !== initial.scopeKey ||
                    projectRef.current?.projectId !== detail.projectId
                )
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.cb0daf55')
                    )
                const target = store.nodes.find((item) => item.id === nodeId)
                if (!target || target.data.kind !== 'text')
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.6d5008c9')
                    )
                if (
                    target.data.documentContent !== node.data.documentContent ||
                    target.data.resultSummary !== node.data.resultSummary ||
                    (node.data.documentContent === undefined && target.data.prompt !== node.data.prompt)
                ) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.bee6ff6b')
                    )
                }
                store.updateNodeData(nodeId, {
                    documentContent: result.textContent,
                    mediaKind: 'text',
                    status: 'success'
                })
                try {
                    await saveNow()
                } catch (error) {
                    throw new Error(
                        translate('components.supporting.hooks.studio.use.canvas.project.workspace.7c97077f', {
                            p0:
                                apiErrorMessage(
                                    error,
                                    translate(
                                        'components.supporting.hooks.studio.use.canvas.project.workspace.d92b4e90'
                                    )
                                ) ?? ''
                        })
                    )
                }
            })()
            textImportFlightsRef.current.set(key, promise)
            void promise
                .finally(() => {
                    if (textImportFlightsRef.current.get(key) === promise) textImportFlightsRef.current.delete(key)
                })
                .catch(() => undefined)
            return promise
        },
        [saveNow, translate]
    )

    const invokeMember = useCallback(
        async (
            nodeId: string,
            request: Omit<CanvasRuntimeInvokeRequest, 'clientRequestId' | 'projectId' | 'workspaceId' | 'canvasNode'>
        ) => {
            const detail = projectRef.current
            const workspaceId = workspaceIdRef.current
            if (!detail || !workspaceId || detail.roleCode === 'VIEWER')
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.1452ef3a'))
            if (!canUseFeature('canvas.generate'))
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.ee5e93f1'))
            await saveNow()
            const sessionId = await waitForSession()
            const object = baselineRef.current.get(nodeId)
            if (!object || workspaceIdRef.current !== workspaceId)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.a8a2e325'))
            const fingerprint = stableCanvasJson({nodeId, version: object.version, request})
            const scope = `runtime:${workspaceId}:${nodeId}`
            const clientRequestId = canvasRetryLedger.getOrCreate(scope, fingerprint, () =>
                canvasOperationId('runtime')
            )
            const lease = await editLeasesRef.current.acquire(workspaceId, sessionId, [nodeId])
            const lock = lease.locks[0]
            if (!lock?.lockToken)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.7665dfd5'))
            let accepted = false
            try {
                const run = await canvasRuntimeInvoke({
                    ...request,
                    clientRequestId,
                    projectId: detail.projectId,
                    workspaceId,
                    canvasNode: {
                        objectId: nodeId,
                        expectedVersion: object.version,
                        editSessionId: sessionId,
                        lockToken: lock.lockToken
                    }
                })
                accepted = run.status !== 'FAILED' && run.status !== 'CANCELED'
                if (accepted) await lease.handoff()
                canvasRetryLedger.clear(scope, fingerprint)
                await applyAuthoritativeSnapshot(detail, true, true).catch(() => undefined)
                return run
            } finally {
                if (!accepted) {
                    await lease.release().catch(() => undefined)
                }
            }
        },
        [applyAuthoritativeSnapshot, canUseFeature, saveNow, waitForSession, translate]
    )

    const adoptRun = useCallback(
        async (nodeId: string, runId: string, mode: 'REPLACE' | 'APPEND' | 'CREATE_NODE') => {
            const detail = projectRef.current
            const workspaceId = workspaceIdRef.current
            if (!detail || !workspaceId || detail.roleCode === 'VIEWER')
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.5f7e445b'))
            await saveNow()
            const sessionId = await waitForSession()
            const object = baselineRef.current.get(nodeId)
            if (!object)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.77a43620'))
            const expectedVersion = mode === 'CREATE_NODE' ? 0 : object.version
            const fingerprint = stableCanvasJson({nodeId, runId, mode, expectedVersion})
            const scope = `adopt:${workspaceId}:${nodeId}`
            const operationId = canvasRetryLedger.getOrCreate(scope, fingerprint, () => canvasOperationId('adopt'))
            const targetId = mode === 'CREATE_NODE' ? `text_${operationId}`.slice(0, 64) : nodeId
            const lease = await editLeasesRef.current.acquire(workspaceId, sessionId, [targetId])
            const lock = lease.locks[0]
            if (!lock?.lockToken)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.7665dfd5'))
            try {
                await canvasTextResultAdopt({
                    workspaceId,
                    runId,
                    mode,
                    objectId: targetId,
                    expectedVersion,
                    sessionId,
                    lockToken: lock.lockToken,
                    operationId,
                    ...(mode === 'CREATE_NODE'
                        ? {title: translate('components.supporting.hooks.studio.use.canvas.project.workspace.9dade8a8')}
                        : {})
                })
                canvasRetryLedger.clear(scope, fingerprint)
                await applyAuthoritativeSnapshot(detail, true)
            } finally {
                await lease.release().catch(() => undefined)
            }
        },
        [applyAuthoritativeSnapshot, saveNow, waitForSession, translate]
    )

    useEffect(() => {
        if (!enabled || !projectId || dirtyRevision === 0) return
        if (project?.roleCode !== 'VIEWER' && !connected) return
        const identity = canvasQuoteIdentity()
        const timer = window.setTimeout(() => {
            void saveNow().catch((error: unknown) => {
                if (useUiStore.getState().scopeKey === scopeKey && canvasQuoteIdentity() === identity) {
                    antdMessage.error(
                        apiErrorMessage(
                            error,
                            translate('components.supporting.hooks.studio.use.canvas.project.workspace.12e1de23')
                        )
                    )
                }
            })
        }, 650)
        return () => window.clearTimeout(timer)
    }, [connected, dirtyRevision, enabled, project?.roleCode, projectId, saveNow, scopeKey])

    useEffect(() => {
        if (!enabled) return
        const beforeUnload = (event: BeforeUnloadEvent) => {
            if (useUiStore.getState().dirtyRevision === 0) return
            event.preventDefault()
            event.returnValue = ''
        }
        window.addEventListener('beforeunload', beforeUnload)
        return () => window.removeEventListener('beforeunload', beforeUnload)
    }, [enabled])

    const acquireNodeMutationLease = useCallback(
        async (nodeId: string) => {
            const detail = projectRef.current
            const workspaceId = workspaceIdRef.current
            if (!detail || !workspaceId || detail.roleCode === 'VIEWER')
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.66017b87'))
            await saveNow()
            const editSessionId = await waitForSession()
            if (workspaceIdRef.current !== workspaceId || stoppedRef.current)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.922b1598'))
            const objectVersion = baselineRef.current.get(nodeId)?.version
            if (!objectVersion || !Number.isSafeInteger(objectVersion))
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.19e979ff'))
            const lease = await editLeasesRef.current.acquire(workspaceId, editSessionId, [nodeId])
            if (workspaceIdRef.current !== workspaceId || stoppedRef.current) {
                await lease.release()
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.project.workspace.922b1598'))
            }
            return {editSessionId, objectVersion, lease}
        },
        [saveNow, waitForSession, translate]
    )
    const getNodeVersion = useCallback((nodeId: string) => baselineRef.current.get(nodeId)?.version ?? null, [])
    const observeRun = useCallback(
        (runId: string, nodeId: string, onHint: () => void) =>
            taskTrackerRef.current?.observeRun(runId, nodeId, onHint) ?? (() => undefined),
        []
    )
    const refreshWorkspace = useCallback(async () => {
        if (projectRef.current) await applyAuthoritativeSnapshot(projectRef.current, true)
    }, [applyAuthoritativeSnapshot])

    return useMemo(
        () => ({
            getNodeVersion,
            refreshWorkspace,
            acquireNodeEditLease,
            acquireNodeMutationLease,
            nodeEditLockOwner,
            project,
            role: project?.roleCode || null,
            canEdit: canvasProjectCanEdit(project?.roleCode),
            canMutate: canvasProjectCanMutate(project?.roleCode, connected),
            attachmentUploadDisabledReason: canvasAttachmentUploadDisabledReason(
                enabled && String(project?.projectId) === projectId ? project?.roleCode : null
            ),
            connected,
            collaborationStatus,
            collaborationError,
            collaboration,
            collaborationRecoverable,
            retryCollaboration,
            retainCanvasCollaboration,
            entitlements,
            undoAvailable,
            isNodeBusy,
            reserveGenerationNode,
            releaseGenerationNode,
            canUseFeature,
            saveNow,
            deleteNodes,
            refreshCollaboration,
            refreshProject,
            copyNodes,
            undoLast,
            loadDrafts,
            saveNodeDraft,
            deleteNodeDraft,
            applyNodeDraft,
            nodeResources,
            resourceById,
            resolveResourceReference,
            prepareGenerationQuote,
            prepareLayerSplitSource,
            transferResource,
            generateNode,
            generateNodeResult,
            loadNodeHistory,
            selectNodeResult,
            applyNodeTextResult,
            uploadResource,
            splitImage,
            splitImageRegion,
            mergeImageLayers,
            importNodeText,
            invokeMember,
            observeRun,
            adoptRun
        }),
        [
            nodeEditLockOwner,
            acquireNodeEditLease,
            acquireNodeMutationLease,
            adoptRun,
            applyNodeDraft,
            applyNodeTextResult,
            canUseFeature,
            collaboration,
            collaborationError,
            collaborationRecoverable,
            collaborationStatus,
            connected,
            copyNodes,
            deleteNodeDraft,
            deleteNodes,
            enabled,
            entitlements,
            generateNode,
            generateNodeResult,
            getNodeVersion,
            importNodeText,
            invokeMember,
            isNodeBusy,
            loadDrafts,
            loadNodeHistory,
            mergeImageLayers,
            nodeResources,
            observeRun,
            resourceById,
            prepareGenerationQuote,
            prepareLayerSplitSource,
            project,
            projectId,
            refreshCollaboration,
            refreshProject,
            refreshWorkspace,
            releaseGenerationNode,
            reserveGenerationNode,
            resolveResourceReference,
            retainCanvasCollaboration,
            retryCollaboration,
            saveNodeDraft,
            saveNow,
            selectNodeResult,
            splitImage,
            splitImageRegion,
            transferResource,
            undoAvailable,
            undoLast,
            uploadResource
        ]
    )
}
