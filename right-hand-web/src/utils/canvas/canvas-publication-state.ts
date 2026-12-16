import {translate as translateGlobal} from '@/locales'
import type {CanvasPublicationState} from '@/types/canvas-api'

export function canvasPublicationStateLabel(state?: CanvasPublicationState): string {
    if (!state) return translateGlobal('components.supporting.utils.canvas.canvas.publication.state.6977d924')
    if (state.visibility === 'ADMIN_OFFLINE')
        return translateGlobal('components.supporting.utils.canvas.canvas.publication.state.e34f7ff5')
    if (state.pendingId)
        return state.isPublic
            ? translateGlobal('components.supporting.utils.canvas.canvas.publication.state.a19abbbf')
            : translateGlobal('components.supporting.utils.canvas.canvas.publication.state.c782b45c')
    if (state.reviewStatus === 'REJECTED')
        return state.isPublic
            ? translateGlobal('components.supporting.utils.canvas.canvas.publication.state.b4781767')
            : translateGlobal('components.supporting.utils.canvas.canvas.publication.state.58cffa0f')
    if (state.isPublic)
        return state.hasUnpublishedChanges
            ? translateGlobal('components.supporting.utils.canvas.canvas.publication.state.8beff296')
            : translateGlobal('components.supporting.utils.canvas.canvas.publication.state.9a08cde7')
    return state.hasApprovedVersion
        ? translateGlobal('components.supporting.utils.canvas.canvas.publication.state.db235b71')
        : translateGlobal('components.supporting.utils.canvas.canvas.publication.state.6977d924')
}
