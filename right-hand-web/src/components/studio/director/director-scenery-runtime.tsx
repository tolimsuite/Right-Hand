'use client'
import {useTranslation} from '@/locales'
import {type RefObject, useEffect, useState} from 'react'
import type {Group} from 'three'
import {App} from 'antd'
import type {DirectorSceneData} from '@/types'
import type {DirectorViewportHandle} from './director-viewport'
import {cloneDirectorScenery, findDirectorPart, loadDirectorPackage} from './director-scene-package-loader'
import {directorScenePackages} from '@/utils/studio/director-scene-packages'
import {disposeDirectorObjectTree} from './director-runtime-resources'

export function DirectorSceneryRuntime({
    viewport,
    scene,
    ready,
    selectedId,
    onError
}: {
    viewport: RefObject<DirectorViewportHandle | null>
    scene: DirectorSceneData
    ready: boolean
    selectedId: string | null
    onError?: (error: Error) => void
}) {
    useTranslation()
    return (
        <>
            {directorScenePackages(scene).map((pkg) => (
                <SceneryPackage
                    key={pkg.mediaId}
                    viewport={viewport}
                    scene={scene}
                    ready={ready}
                    selectedId={selectedId}
                    mediaId={pkg.mediaId}
                    url={pkg.url}
                    bundle={pkg.bundle}
                    onError={onError}
                />
            ))}
        </>
    )
}

function SceneryPackage({
    viewport,
    scene,
    ready,
    selectedId,
    mediaId,
    url,
    bundle,
    onError
}: {
    viewport: RefObject<DirectorViewportHandle | null>
    scene: DirectorSceneData
    ready: boolean
    selectedId: string | null
    mediaId: string
    url: string
    bundle?: import('@/types/canvas-api').CanvasModelBundle
    onError?: (error: Error) => void
}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const [loaded, setLoaded] = useState<{url: string; root: Group}>()
    useEffect(() => {
        if (!url || !ready) return
        let disposed = false
        let source: Group | undefined
        void loadDirectorPackage(url, bundle)
            .then((root) => {
                source = root
                if (disposed) disposeDirectorObjectTree(root)
                else setLoaded({url, root})
            })
            .catch((error) => {
                if (!disposed) {
                    message.error(
                        error instanceof Error
                            ? error.message
                            : translate('components.studio.director.director.scenery.runtime.a925ad00')
                    )
                    onError?.(
                        error instanceof Error
                            ? error
                            : new Error(translate('components.studio.director.director.scenery.runtime.a925ad00'))
                    )
                }
            })
        return () => {
            disposed = true
            if (source) disposeDirectorObjectTree(source)
        }
    }, [url, ready, bundle, onError, message])
    useEffect(() => {
        const runtime = viewport.current?.getRuntime()
        if (!runtime || !ready || !loaded || loaded.url !== url) return
        const groups: ReturnType<typeof cloneDirectorScenery>[] = []
        for (const object of scene.objects.filter(
            (o) => o.kind === 'scenery' && o.visible !== false && o.scenery?.scenePackageMediaId === mediaId
        )) {
            const part = findDirectorPart(loaded.root, object.scenery!.meshPath)
            if (!part) {
                onError?.(
                    new Error(
                        translate('components.studio.director.director.scenery.runtime.36dcb448', {
                            p0: object.scenery!.meshPath ?? ''
                        })
                    )
                )
                continue
            }
            const group = cloneDirectorScenery(part, object, scene.viewportPrefs?.shading === 'xray')
            group.userData.directorScenery = true
            groups.push(group)
            runtime.objectRoot.add(group)
            if (object.id === selectedId && !object.locked) runtime.transformControls.attach(group)
        }
        runtime.render()
        return () => {
            groups.forEach((g) => {
                if (runtime.transformControls.object === g) runtime.transformControls.detach()
                runtime.objectRoot.remove(g)
                disposeDirectorObjectTree(g)
            })
        }
    }, [viewport, loaded, url, mediaId, scene.objects, scene.viewportPrefs?.shading, ready, selectedId, onError])
    return null
}
