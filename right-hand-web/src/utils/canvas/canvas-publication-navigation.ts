import type {CanvasPublicationCard} from '@/types/canvas-api'

export function canvasPublicationHref(publicationId: string, options: { process?: boolean; history?: boolean } = {}) {
    const query = new URLSearchParams({publicationId})
    if (options.history) query.set('mode', 'history')
    if (options.process) {
        query.set('studioMode', 'free')
        return `/create/studio?${query}`
    }
    if (options.history) query.set('view', 'media')
    return `/canvas/work?${query}`
}

export function canViewCanvasPublicationProcess(detail: Pick<CanvasPublicationCard, 'isPublic' | 'visibility'> | null) {
    return detail?.isPublic === true && detail.visibility === 'PUBLIC'
}
