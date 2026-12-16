'use client'

import type {CanvasPublicationState} from '@/types/canvas-api'
import {canvasPublicationStateLabel} from '@/utils/canvas/canvas-publication-state'
import {PublicationSummary as ReviewSummary} from '@/components/share/publication/publication-status'

export {publicationTone, PublicationBadge} from '@/components/share/publication/publication-status'

export function PublicationSummary({state}: {state: CanvasPublicationState}) {
    return (
        <ReviewSummary
            state={{
                reviewStatus: state.reviewStatus,
                reviewReason: state.reviewReason ?? undefined,
                visibility: state.visibility,
                isPublic: state.isPublic
            }}
            label={canvasPublicationStateLabel(state)}
        />
    )
}
