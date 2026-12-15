'use client'

import {useCallback, useRef} from 'react'
import {useRouter} from 'next/navigation'
import {useCreateFlowPublishExport} from '@/components/create/create-flow-shell/use-create-flow-publish-export'
import {runFlowSubmit} from '@/hooks/create-flow-route-steps/step-submit'
import {usePreviewPublicationState} from '@/hooks/use-preview-publication-state'
import {useCreationStore} from '@/stores/canvas/creation'

function hasExportedVideoInStore(): boolean {
    const store = useCreationStore.getState()
    return (
        store.currentExportStatus === 2 ||
        Boolean(String(store.currentFinalVideoUrl || '').trim()) ||
        Boolean(String(store.currentPendingVideoUrl || '').trim())
    )
}

export function useStudioFlowPublishExport(pageReady: boolean) {
    const router = useRouter()
    const projectIdRef = useRef<number | null>(null)
    const currentProjectId = useCreationStore((state) => state.currentProjectId)
    projectIdRef.current = currentProjectId && currentProjectId > 0 ? currentProjectId : null

    const {isPublished: previewIsPublished} = usePreviewPublicationState({
        pageReady,
        isPreviewStep: true
    })

    const handleSubmit = useCallback(
        async (opts?: {
            alsoPublish?: boolean
            coverUrl?: string
            projectDesc?: string
        }) => runFlowSubmit(
            {
                getCanSubmit: () => hasExportedVideoInStore(),
                navigateToWorks: () => router.push('/works')
            },
            opts
        ),
        [router]
    )

    return useCreateFlowPublishExport({
        previewIsPublished,
        getActiveProjectId: () => projectIdRef.current,
        handleSubmit
    })
}
