'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef} from 'react'
import {useCreationStore} from '@/stores/canvas/creation'
import {userEpisodeDetail} from '@/utils/business-api'
import {applyEpisodeRowToCreationStore} from '@/utils/hydrate-creation-store-from-project-detail'
import {isProjectPublished} from '@/utils/project-audit'

type PreviewPublicationStateOptions = {
    pageReady: boolean
    isPreviewStep: boolean
}

export function usePreviewPublicationState(options: PreviewPublicationStateOptions) {
    const translate = useTranslation()
    const currentProjectIsPublic = useCreationStore((s) => s.currentProjectIsPublic)
    const currentProjectType = useCreationStore((s) => s.currentProjectType)
    const currentProjectId = useCreationStore((s) => s.currentProjectId)
    const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
    const currentEpisodeStatus = useCreationStore((s) => s.currentEpisodeStatus)
    const currentProjectStatus = useCreationStore((s) => s.currentProjectStatus)
    const currentEpisodeStatusReason = useCreationStore((s) => s.currentEpisodeStatusReason)
    const currentProjectStatusReason = useCreationStore((s) => s.currentProjectStatusReason)

    const episodeLoadGenerationRef = useRef(0)
    const loadedEpisodeKeyRef = useRef('')

    const isPublished = isProjectPublished(currentProjectIsPublic)

    const auditFailureReason = (() => {
        if (!options.isPreviewStep) return ''
        const isSeries = currentProjectType === 'series'
        const status = isSeries ? currentEpisodeStatus : currentProjectStatus
        if (status !== 5) return ''
        const reason = isSeries ? currentEpisodeStatusReason : currentProjectStatusReason
        return String(reason || '').trim() || translate('components.supporting.hooks.use.preview.publication.state.cefa8b1b')
    })()

    const {pageReady, isPreviewStep} = options
    useEffect(() => {
        const generation = ++episodeLoadGenerationRef.current
        if (!pageReady || !isPreviewStep || currentProjectType !== 'series') return
        const pid = Number(currentProjectId)
        const eid = Number(currentEpisodeId)
        if (!Number.isFinite(pid) || pid <= 0 || !Number.isFinite(eid) || eid <= 0) return

        const episodeKey = `${pid}:${eid}`
        if (loadedEpisodeKeyRef.current === episodeKey) return
        loadedEpisodeKeyRef.current = episodeKey

        void userEpisodeDetail({id: eid})
            .then((episode) => {
                if (generation !== episodeLoadGenerationRef.current) return
                const store = useCreationStore.getState()
                if (
                    store.currentProjectId !== pid ||
                    store.currentEpisodeId !== eid ||
                    store.currentProjectType !== 'series'
                ) {
                    return
                }
                applyEpisodeRowToCreationStore(store, episode)
            })
            .catch(() => {
                if (
                    generation === episodeLoadGenerationRef.current &&
                    loadedEpisodeKeyRef.current === episodeKey
                ) {
                    loadedEpisodeKeyRef.current = ''
                }
            })
    }, [pageReady, isPreviewStep, currentProjectType, currentProjectId, currentEpisodeId])

    return {
        isPublished,
        auditFailureReason
    }
}
