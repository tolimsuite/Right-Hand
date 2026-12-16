'use client'

import {useEffect, useState} from 'react'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {
    resolvePreferredModelCode as resolveStudioPreferredModelCode,
    shouldResolvePreferredModelFromProject as shouldResolveStudioPreferredModelFromProject
} from '@/utils/studio/composer-default-model'

export function useStudioPreferredModelCode(sceneCode?: string | null): string {
    const canvasMode = useStudioUiStore((state) => state.canvasMode)
    const projectId = useCreationStore((state) => state.currentProjectId)
    const episodeId = useCreationStore((state) => state.currentEpisodeId)
    const [preferredModelCode, setPreferredModelCode] = useState('')

    useEffect(() => {
        let active = true
        if (!shouldResolveStudioPreferredModelFromProject({canvasMode, projectId, sceneCode})) {
            setPreferredModelCode('')
            return () => {
                active = false
            }
        }
        void resolveStudioPreferredModelCode({
            projectId,
            episodeId,
            sceneCode
        })
            .then((next) => {
                if (active) setPreferredModelCode(next)
            })
            .catch(() => {
                if (active) setPreferredModelCode('')
            })
        return () => {
            active = false
        }
    }, [canvasMode, episodeId, projectId, sceneCode])

    return preferredModelCode
}
