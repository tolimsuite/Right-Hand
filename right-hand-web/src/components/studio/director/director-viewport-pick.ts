export const DIRECTOR_VIEWPORT_CLICK_PX = 5
export const DIRECTOR_VIEWPORT_DOUBLE_CLICK_MS = 350

export function isDirectorViewportClick(dx: number, dy: number, threshold = DIRECTOR_VIEWPORT_CLICK_PX): boolean {
    return (dx * dx + dy * dy) <= threshold * threshold
}

export type DirectorViewportPickAction =
    | { type: 'keep' }
    | { type: 'select'; id: string | null }

export function resolveDirectorViewportPick(helperHit: boolean, objectId: string | null): DirectorViewportPickAction {
    if (helperHit && !objectId) return {type: 'keep'}
    return {type: 'select', id: objectId}
}

export function shouldSuspendDirectorTransformForPointer(options: {
    pickedId: string | null
    selectedId: string | null
    dragging: boolean
}): boolean {
    if (options.dragging || !options.pickedId) return false
    return options.pickedId !== options.selectedId
}

export function shouldApplyDirectorStoredCameraPose(orbitEcho: boolean): boolean {
    return !orbitEcho
}

export function isDirectorViewportDoubleClick(
    previous: { id: string; at: number } | null,
    nextId: string,
    now: number,
    windowMs = DIRECTOR_VIEWPORT_DOUBLE_CLICK_MS
): boolean {
    return Boolean(previous && previous.id === nextId && now - previous.at <= windowMs)
}
