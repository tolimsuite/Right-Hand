import {translate as translateGlobal} from '@/locales'
import {type CanvasSerializedObject, stableCanvasJson} from './canvas-workspace-adapter'

type WorkspaceChange = {object: CanvasSerializedObject; deleting: boolean}

function nodeReferences({objectType, payload}: CanvasSerializedObject): string[] {
    if (objectType === 'EDGE') return [String(payload.sourceObjectId), String(payload.targetObjectId)]
    return objectType === 'GROUP' && Array.isArray(payload.childObjectIds) ? payload.childObjectIds.map(String) : []
}

export function changedCanvasObjects(
    current: CanvasSerializedObject[],
    baseline: ReadonlyMap<string, CanvasSerializedObject>
) {
    const currentIds = new Set(current.map((item) => item.objectId))
    const upserts = current.filter((item) => {
        const before = baseline.get(item.objectId)
        return (
            !before ||
            before.objectType !== item.objectType ||
            stableCanvasJson(before.payload) !== stableCanvasJson(item.payload)
        )
    })
    const deletes = Array.from(baseline.values()).filter((item) => !currentIds.has(item.objectId))
    const weight = (item: CanvasSerializedObject) =>
        item.objectType === 'NODE' ? 0 : item.objectType === 'EDGE' ? 1 : 2
    return [
        ...deletes.sort((a, b) => weight(b) - weight(a)).map((object) => ({object, deleting: true})),
        ...upserts.sort((a, b) => weight(a) - weight(b)).map((object) => ({object, deleting: false}))
    ]
}

export function planCanvasMutationBatches(
    changes: WorkspaceChange[],
    baseline: ReadonlyMap<string, CanvasSerializedObject>
) {
    const batchLimit = 50
    const byId = new Map(changes.map((change) => [change.object.objectId, change]))
    const deletedNodes = changes.filter((change) => change.deleting && change.object.objectType === 'NODE')
    const deletedIds = new Set(deletedNodes.map((change) => change.object.objectId))
    const dependencies = new Map<string, WorkspaceChange[]>()

    for (const before of deletedNodes.length ? baseline.values() : []) {
        const refs = new Set(nodeReferences(before).filter((id) => deletedIds.has(id)))
        if (!refs.size) continue
        const change = byId.get(before.objectId)
        if (!change || (!change.deleting && nodeReferences(change.object).some((id) => deletedIds.has(id)))) {
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.workspace.mutations.8f51cb7b'))
        }
        for (const id of refs) {
            const list = dependencies.get(id) ?? []
            list.push(change)
            dependencies.set(id, list)
        }
    }

    const batches: WorkspaceChange[][] = []
    const planned = new Set<WorkspaceChange>()
    let batch: WorkspaceChange[] = []
    const append = (unit: WorkspaceChange[]) => {
        if (unit.length > batchLimit)
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.workspace.mutations.337488fb'))
        if (batch.length + unit.length > batchLimit) {
            batches.push(batch)
            batch = []
        }
        batch.push(...unit)
        unit.forEach((change) => planned.add(change))
    }

    for (const related of dependencies.values()) {
        for (const change of related) {
            if (change.deleting || planned.has(change)) continue
            for (const id of nodeReferences(change.object)) {
                const create = byId.get(id)
                if (!baseline.has(id) && create && !planned.has(create)) append([create])
            }
        }
    }
    const dependencyChanges = new Set(Array.from(dependencies.values()).flat())
    for (const change of changes) {
        if (planned.has(change) || dependencyChanges.has(change)) continue
        const related = dependencies.get(change.object.objectId) ?? []
        append([...related.filter((item) => !planned.has(item)), change])
    }
    if (batch.length) batches.push(batch)
    return batches
}
