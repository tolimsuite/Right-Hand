'use client'

import type {canvasPublicationVersions} from '@/utils/canvas/canvas-publication-api'
import {withAppBasePath} from '@/utils/app-base-path'
import {PublicationHistory} from '@/components/share/publication/publication-history'

type Version = Awaited<ReturnType<typeof canvasPublicationVersions>>[number]

export function StudioPublicationHistory(props: {
    versions: Version[] | null
    loading: boolean
    error: string
    onRetry: () => void
}) {
    return (
        <PublicationHistory
            {...props}
            versionHref={(id) => withAppBasePath(`/canvas/work?publicationId=${encodeURIComponent(id)}&mode=history`)}
        />
    )
}
