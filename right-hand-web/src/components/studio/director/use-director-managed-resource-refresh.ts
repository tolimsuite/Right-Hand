'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from 'react'
import type {DirectorSceneData} from '@/types'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {
    type CanvasRegisteredModelResource,
    canvasRegisteredModelResourcesRead
} from '@/utils/canvas/canvas-registered-model-resources'
import {directorManagedResourceIds, refreshDirectorManagedResourceLinks} from './director-managed-resource-refresh'

type RefreshState = {key: string; status: 'loading' | 'ready' | 'error'; error: string}

export function useDirectorManagedResourceRefresh(input: {
    scene: DirectorSceneData
    nodeId: string
    scopeKey: string
    workspaceId?: string
    getScene: () => DirectorSceneData
    applyScene: (scene: DirectorSceneData) => void
}) {
    const translate = useTranslation()
    const {scene, nodeId, scopeKey, workspaceId} = input
    const key = JSON.stringify([scopeKey, nodeId, scene.id, workspaceId])
    const current = useRef(input)
    useEffect(() => {
        current.current = input
    }, [input])
    const running = useRef<Promise<void> | null>(null)
    const generation = useRef(0)
    const [state, setState] = useState<RefreshState>(() => ({key, status: 'loading', error: ''}))
    const refresh = useCallback((): Promise<void> => {
        if (running.current) return running.current
        const epoch = ++generation.current
        const snapshot = current.current
        const sceneId = snapshot.getScene().id
        const isCurrent = () => {
            const editor = useStudioUiStore.getState()
            return (
                generation.current === epoch &&
                editor.scopeKey === scopeKey &&
                editor.directorOpenNodeId === nodeId &&
                current.current.scopeKey === scopeKey &&
                current.current.nodeId === nodeId &&
                current.current.workspaceId === workspaceId &&
                editor.nodes.some((node) => node.id === nodeId) &&
                current.current.getScene().id === sceneId
            )
        }
        const promise = (async () => {
            try {
                if (!isCurrent()) return
                const ids = directorManagedResourceIds(snapshot.getScene())
                if (!ids.length) {
                    if (isCurrent()) setState({key, status: 'ready', error: ''})
                    return
                }
                setState({key, status: 'loading', error: ''})
                if (!workspaceId)
                    throw new Error(
                        translate('components.studio.director.use.director.managed.resource.refresh.64c2c717')
                    )
                const rows: CanvasRegisteredModelResource[] = []
                for (let offset = 0; offset < ids.length; offset += 100) {
                    rows.push(
                        ...(await canvasRegisteredModelResourcesRead(workspaceId, ids.slice(offset, offset + 100)))
                    )
                    if (!isCurrent()) return
                }
                if (!isCurrent()) return
                snapshot.applyScene(refreshDirectorManagedResourceLinks(current.current.getScene(), rows, ids))
                setState({key, status: 'ready', error: ''})
            } catch (error) {
                if (isCurrent())
                    setState({
                        key,
                        status: 'error',
                        error:
                            error instanceof Error
                                ? error.message
                                : translate('components.studio.director.use.director.managed.resource.refresh.5a50b192')
                    })
            }
        })()
        running.current = promise
        void promise.finally(() => {
            if (running.current === promise) running.current = null
        })
        return promise
    }, [key, nodeId, scopeKey, workspaceId, translate])
    const invalidate = useCallback(() => {
        generation.current++
        running.current = null
    }, [])
    useEffect(() => {
        void refresh()
        return invalidate
    }, [refresh, invalidate])
    return {...(state.key === key ? state : {key, status: 'loading' as const, error: ''}), refresh}
}
