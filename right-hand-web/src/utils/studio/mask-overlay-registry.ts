import type {ImageMaskOverlayHandle} from '@/components/canvas/node/image/image-mask-overlay'

const handles = new Map<string, ImageMaskOverlayHandle>()
const listeners = new Set<() => void>()

function emit() {
    listeners.forEach((listener) => listener())
}

export function registerMaskOverlay(nodeId: string, handle: ImageMaskOverlayHandle | null) {
    if (handle) handles.set(nodeId, handle)
    else handles.delete(nodeId)
    emit()
}

export function notifyMaskOverlay() {
    emit()
}

export function getMaskOverlay(nodeId: string): ImageMaskOverlayHandle | null {
    return handles.get(nodeId) ?? null
}

export function subscribeMaskOverlay(listener: () => void): () => void {
    listeners.add(listener)
    return () => {
        listeners.delete(listener)
    }
}
