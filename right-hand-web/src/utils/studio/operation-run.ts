import {translate as translateGlobal} from '@/locales'
import {useUiStore} from '@/stores/canvas/ui'
import {createId} from './graph'

const VOLATILE_NODE_DATA_KEYS = new Set([
    'status',
    'errorMessage',
    'resultSummary',
    'updatedAt',
    'operationRunId',
    'audioRunId',
    'canvasCurrentTaskId',
    'highlightRefNodeId'
])

function stableValue(value: unknown): unknown {
    if (Array.isArray(value)) return value.map(stableValue)
    if (!value || typeof value !== 'object') return value
    return Object.fromEntries(
        Object.entries(value as Record<string, unknown>)
            .filter(([key]) => !VOLATILE_NODE_DATA_KEYS.has(key))
            .sort(([a], [b]) => a.localeCompare(b))
            .map(([key, item]) => [key, stableValue(item)])
    )
}

function fnv1a(value: string): string {
    let hash = 0x811c9dc5
    for (let index = 0; index < value.length; index += 1) {
        hash ^= value.charCodeAt(index)
        hash = Math.imul(hash, 0x01000193)
    }
    return `v1-${(hash >>> 0).toString(36)}`
}

export function createOperationInputHash(scopeKey: string, nodeIds: string[]): string {
    const store = useUiStore.getState()
    const nodes = [...new Set(nodeIds)].map((id) => {
        const node = store.nodes.find((item) => item.id === id)
        return node ? {id: node.id, data: stableValue(node.data)} : {id, missing: true}
    })
    return fnv1a(JSON.stringify({scopeKey, nodes}))
}

export function beginOperationRun(scopeKey: string, nodeIds: string[]): string | null {
    const store = useUiStore.getState()
    const uniqueIds = [...new Set(nodeIds)]
    if (store.scopeKey !== scopeKey || uniqueIds.some((id) => !store.nodes.some((node) => node.id === id))) {
        return null
    }
    const runId = createId('operation-run')
    for (const nodeId of uniqueIds) store.updateNodeData(nodeId, {operationRunId: runId}, false)
    return runId
}

export function isOperationRunCurrent(scopeKey: string, runId: string, nodeIds: string[]): boolean {
    const store = useUiStore.getState()
    return (
        store.scopeKey === scopeKey &&
        [...new Set(nodeIds)].every((id) =>
            store.nodes.some((node) => node.id === id && node.data.operationRunId === runId)
        )
    )
}

export function clearOperationRun(scopeKey: string, runId: string, nodeIds: string[]): void {
    const store = useUiStore.getState()
    if (store.scopeKey !== scopeKey) return
    for (const nodeId of [...new Set(nodeIds)]) {
        const node = store.nodes.find((item) => item.id === nodeId)
        if (node?.data.operationRunId === runId) store.updateNodeData(nodeId, {operationRunId: undefined}, false)
    }
}

export function settleOperationRun(scopeKey: string, runId: string, nodeIds: string[]): void {
    const store = useUiStore.getState()
    if (store.scopeKey !== scopeKey) return
    for (const nodeId of [...new Set(nodeIds)]) {
        const node = store.nodes.find((item) => item.id === nodeId)
        if (node?.data.operationRunId !== runId && node?.data.audioRunId !== runId) continue
        const pending = node.data.status === 'generating' || node.data.status === 'queued'
        store.updateNodeData(
            nodeId,
            {
                operationRunId: undefined,
                audioRunId: node.data.audioRunId === runId ? undefined : node.data.audioRunId,
                ...(pending
                    ? {
                          status: node.data.mediaUrl ? 'success' : 'empty',
                          resultSummary: translateGlobal('components.utils.studio.operation-run.ab65c2ab')
                      }
                    : {})
            },
            false
        )
    }
}

export function isOperationInputCurrent(scopeKey: string, inputSnapshotHash: string, nodeIds: string[]): boolean {
    return createOperationInputHash(scopeKey, nodeIds) === inputSnapshotHash
}
