import {translate as translateGlobal} from '@/locales'
import type {AssistantContextRef, AssistantSessionSnapshot} from '@/types/assistant-api'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import {getWorkspaceData, useUiStore} from '@/stores/canvas/ui'
import {serializeCanvasWorkspace, stableCanvasJson} from '@/utils/canvas/canvas-workspace-adapter'

export function canvasAssistantSelectionFingerprint(ids: string[]): string {
    const selected = new Set(ids)
    const objects = serializeCanvasWorkspace(getWorkspaceData()).filter(
        (item) => item.objectType === 'NODE' && selected.has(item.objectId)
    )
    return stableCanvasJson(objects.sort((a, b) => a.objectId.localeCompare(b.objectId)))
}

export function canvasAssistantReferenceContent(payload: Record<string, unknown>): Record<string, unknown> {
    const value = structuredClone(payload)
    delete value.position
    delete value.size
    const metadata = value.metadata as Record<string, unknown> | undefined
    if (!metadata || typeof metadata !== 'object' || Array.isArray(metadata)) return value
    delete metadata.hidden
    delete metadata.draggable
    const data = metadata.studioData as Record<string, unknown> | undefined
    if (data && typeof data === 'object' && !Array.isArray(data)) {
        for (const key of [
            'displayWidth',
            'displayHeight',
            'modelName',
            'canvasCurrentTaskId',
            'canvasCurrentResultId',
            'canvasLatestTaskStatus'
        ])
            delete data[key]
        if (value.nodeType === 'TEXT') delete data.model
        if (data.canvasTransient === false) delete data.canvasTransient
        if (Array.isArray(data.canvasResourceIds) && !data.canvasResourceIds.length) delete data.canvasResourceIds
        if (!Object.keys(data).length) delete metadata.studioData
    }
    if (!Object.keys(metadata).length) delete value.metadata
    return value
}

function referenceFingerprint(ids: string[]): string {
    const selected = new Set(ids)
    return stableCanvasJson(
        serializeCanvasWorkspace(getWorkspaceData())
            .filter((item) => item.objectType === 'NODE' && selected.has(item.objectId))
            .map((item) => ({...item, payload: canvasAssistantReferenceContent(item.payload)}))
            .sort((a, b) => a.objectId.localeCompare(b.objectId))
    )
}

export async function prepareCanvasAssistantContextRefresh(
    runtime: CanvasProjectWorkspaceRuntime,
    scopeKey: string
): Promise<void> {
    const workspaceId = runtime.project?.workspace.workspaceId
    if (!workspaceId || !runtime.canEdit || !runtime.canMutate || useUiStore.getState().scopeKey !== scopeKey)
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.93a63799'))
    await runtime.saveNow()
    if (
        useUiStore.getState().scopeKey !== scopeKey ||
        String(runtime.project?.workspace.workspaceId) !== String(workspaceId) ||
        useUiStore.getState().dirtyRevision > 0
    )
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.755ce4bf'))
}

export function captureCanvasAssistantContext(
    runtime: CanvasProjectWorkspaceRuntime,
    scopeKey: string,
    nodeIds: string[]
): AssistantContextRef[] {
    const workspaceId = runtime.project?.workspace.workspaceId
    const state = useUiStore.getState()
    if (!workspaceId || !runtime.canEdit || state.scopeKey !== scopeKey)
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.5d39389b'))
    if (state.dirtyRevision > 0)
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.6fcf90fa'))
    return [...new Set(nodeIds)].map((id): AssistantContextRef => {
        const node = state.nodes.find((item) => item.id === id),
            version = runtime.getNodeVersion(id)
        if (
            !node ||
            node.data.flowBinding ||
            node.data.canvasTransient ||
            runtime.isNodeBusy(id) ||
            !Number.isSafeInteger(version) ||
            !version ||
            version < 1
        )
            throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.c1316c78'))
        return {
            kind: 'FREE_CANVAS',
            workspaceId: String(workspaceId),
            objectId: id,
            objectVersion: version,
            label: String(node.data.title || node.data.label || id)
        }
    })
}

export async function resolveCanvasAssistantContext(
    runtime: CanvasProjectWorkspaceRuntime,
    scopeKey: string,
    nodeIds: string[],
    selectionPolicy: 'CURRENT' | 'FIXED' = 'CURRENT'
): Promise<AssistantContextRef[]> {
    const workspaceId = runtime.project?.workspace.workspaceId
    if (!workspaceId || !runtime.canEdit || !runtime.canMutate)
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.5d39389b'))
    const ids = [...new Set(nodeIds)]
    if (!ids.length) throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.a8b1b750'))
    const before = useUiStore.getState()
    if (before.scopeKey !== scopeKey)
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.2e2843f5'))
    for (const id of ids) {
        const node = before.nodes.find((item) => item.id === id)
        if (!node || node.data.flowBinding || node.data.canvasTransient || runtime.isNodeBusy(id))
            throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.62cc5b97'))
    }
    const fingerprint = referenceFingerprint(ids)
    await runtime.saveNow()
    const after = useUiStore.getState()
    if (
        after.scopeKey !== scopeKey ||
        (selectionPolicy === 'CURRENT' &&
            stableCanvasJson([...after.chatContextNodeIds].sort()) !== stableCanvasJson([...ids].sort()))
    )
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.6b070cbe'))
    if (fingerprint !== referenceFingerprint(ids))
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.5dc551c5'))
    return ids.map((id): AssistantContextRef => {
        const node = after.nodes.find((item) => item.id === id)
        const version = runtime.getNodeVersion(id)
        if (
            !node ||
            !version ||
            !Number.isSafeInteger(version) ||
            version < 1 ||
            node.data.canvasTransient ||
            runtime.isNodeBusy(id)
        )
            throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.964e928d'))
        return {
            kind: 'FREE_CANVAS',
            workspaceId: String(workspaceId),
            objectId: id,
            objectVersion: version,
            label: String(node.data.title || node.data.label || id)
        }
    })
}

export function locateCanvasAssistantTarget(
    runtime: CanvasProjectWorkspaceRuntime,
    scopeKey: string,
    ref: AssistantContextRef
): void {
    const state = useUiStore.getState()
    if (
        ref.kind !== 'FREE_CANVAS' ||
        ref.workspaceId !== String(runtime.project?.workspace.workspaceId) ||
        state.scopeKey !== scopeKey
    )
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.5bb1b2a6'))
    if (!state.nodes.some((node) => node.id === ref.objectId))
        throw new Error(translateGlobal('components.utils.studio.canvas.assistant.context.d27b79c6'))
    state.selectNodes([ref.objectId])
    window.requestAnimationFrame(() => {
        if (useUiStore.getState().scopeKey === scopeKey)
            window.dispatchEvent(new CustomEvent('canvas:focus-node', {detail: {nodeId: ref.objectId}}))
    })
}

export function canvasAssistantSnapshotSignature(
    snapshot: AssistantSessionSnapshot,
    workspaceId: string
): string | null {
    if (snapshot.workspaceId !== workspaceId) return null
    const terminal = new Set(['SUCCEEDED', 'COMPLETED', 'FAILED', 'CANCELLED', 'CANCELED'])
    const changes = [
        ...snapshot.artifacts.map((item) => 'artifact:' + item.artifactId + ':' + item.revision + ':' + item.status),
        ...snapshot.tasks
            .filter((item) => terminal.has(item.status))
            .map((item) => 'task:' + item.taskId + ':' + item.status),
        ...(snapshot.steps || [])
            .filter((item) => terminal.has(item.status))
            .map((item) => 'step:' + item.stepId + ':' + item.status)
    ]
    return changes.length ? snapshot.sessionId + ':' + changes.sort().join('|') : null
}
