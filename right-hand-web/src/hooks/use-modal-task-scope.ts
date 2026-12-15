import {parseFormEditorScopeKey} from '@/utils/step3-form-editor-scope-key'

export function buildModalEditorScopeKey(
    editorScopeKey: string,
    sceneIndex: number
): string {
    const base = String(editorScopeKey || '').trim()
    if (!base) return ''
    const formTyped = parseFormEditorScopeKey(base)
    if (formTyped) {
        return `${formTyped.tab}-${formTyped.assetIndex}-${sceneIndex}`
    }
    if (/^\d+-\d+$/.test(base)) {
        const charIdx = base.split('-')[0]
        return `${charIdx}-${sceneIndex}`
    }
    const typedMatch = base.match(/^(scene|character|prop)-(\d+)$/i)
    if (typedMatch) {
        return `${typedMatch[1].toLowerCase()}-${sceneIndex}`
    }
    return `${base}#${sceneIndex}`
}

export function buildModalTaskOverlayKey(parts: {
    editorScopeKey: string
    sceneIdx: number
    entityId?: string | number | null
    itemIdx?: number | null
    taskKind?: string
}): string {
    const scope = buildModalEditorScopeKey(parts.editorScopeKey, parts.sceneIdx)
    const prefix = scope || 'modal'
    const entity =
        parts.entityId != null && String(parts.entityId).trim() !== ''
            ? String(parts.entityId)
            : ''
    const item =
        parts.itemIdx != null && Number(parts.itemIdx) >= 0 ? String(parts.itemIdx) : '-1'
    const kind = String(parts.taskKind || 'default').trim()
    return `${prefix}|ent-${entity}|${parts.sceneIdx}|${item}|${kind}`
}

export function matchesModalTaskOverlayKey(
    targetKey: string,
    parts: {
        editorScopeKey: string
        sceneIdx: number
        entityId?: string | number | null
        itemIdx?: number | null
        taskKind?: string
    }
): boolean {
    if (!targetKey) return false
    return targetKey === buildModalTaskOverlayKey(parts)
}

export function matchesAnyModalTaskOverlayKey(
    targetKey: string,
    parts: {
        editorScopeKey: string
        sceneIdx: number
        entityId?: string | number | null
        itemIdx?: number | null
        taskKinds: string[]
    }
): boolean {
    if (!targetKey) return false
    return parts.taskKinds.some((taskKind) =>
        matchesModalTaskOverlayKey(targetKey, {...parts, taskKind})
    )
}
