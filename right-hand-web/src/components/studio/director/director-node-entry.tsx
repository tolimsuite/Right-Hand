'use client'

import {useTranslation} from '@/locales'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {isDirectorDefaultNodeTitle} from '@/utils/studio/director-compatibility'

export function DirectorNodeEntry({nodeId, title}: {nodeId: string; title: string}) {
    const translate = useTranslation()
    const openDirector = useStudioUiStore((state) => state.openDirector)
    const runtime = useCanvasProjectRuntime()
    const hasScene = useStudioUiStore((state) => {
        const sceneId = state.nodes.find((node) => node.id === nodeId)?.data.directorSceneId
        return Boolean(sceneId && Object.hasOwn(state.directorScenes, sceneId))
    })
    const missing = Boolean(runtime?.project) && !hasScene
    const hasCustomTitle = Boolean(title) && !isDirectorDefaultNodeTitle(title)
    return (
        <button
            type="button"
            className="studio-node-card__director-open nodrag"
            data-scene-missing={missing || undefined}
            aria-label={
                missing
                    ? translate('components.studio.director.director.node.entry.65d88154')
                    : hasCustomTitle
                      ? translate('components.studio.director.director.node.entry.8f7160ca', {p0: title ?? ''})
                      : translate('components.studio.director.director.node.entry.5aa685c4')
            }
            onClick={(event) => {
                event.stopPropagation()
                openDirector(nodeId)
            }}
        >
            {missing
                ? translate('components.studio.director.director.node.entry.5aab4754')
                : translate('components.studio.director.director.node.entry.5aa685c4')}
        </button>
    )
}
