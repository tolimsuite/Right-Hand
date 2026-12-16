import {translate as translateGlobal} from '@/locales'
import type {PrevizScene} from '@/types/previz'
import {nativeCameraId, nativeCameraOwner, nativeCamerasFromDocument} from './native-cameras'

type GlbDocument = Parameters<typeof nativeCamerasFromDocument>[0] & {
    nodes?: {extras?: {hf_id?: unknown}}[]
    animations?: {name?: string}[]
}

export function findRunSceneReplacement(
    scene: PrevizScene,
    incoming: {
        projectId: string
        runtimeRunId?: string
        sceneId: string
        engine: string
        editorVersion?: string
        entry?: string
    }
) {
    if (!incoming.runtimeRunId) return undefined
    const candidates = scene.nodes.filter((node) => {
        if (node.kind !== 'GLB') return false
        const origin = scene.assets.find((asset) => asset.id === node.assetId)?.buildOrigin
        return (
            origin?.projectId === incoming.projectId &&
            origin.runtimeRunId === incoming.runtimeRunId &&
            (origin.sceneId === incoming.sceneId || (origin.entry !== undefined && origin.entry === incoming.entry)) &&
            origin.engine === incoming.engine &&
            origin.editorVersion === incoming.editorVersion
        )
    })
    if (candidates.length > 1)
        throw new Error(translateGlobal('components.supporting.utils.previz.adoption.safety.2d70f9e3'))
    return candidates[0]?.id
}

export function assessGlbReplacement(scene: PrevizScene, targetId: string, document: GlbDocument) {
    const target = scene.nodes.find((node) => node.id === targetId),
        ids = new Map<string, number>()
    for (const node of document.nodes || [])
        if (typeof node.extras?.hf_id === 'string') ids.set(node.extras.hf_id, (ids.get(node.extras.hf_id) || 0) + 1)
    const missingEdits = [
        ...(target?.assetObjectIds || []),
        ...Object.keys(target?.assetOverrides || {}),
        ...scene.timeline.tracks.filter((t) => t.nodeId === targetId && t.objectId).map((t) => t.objectId!)
    ].some((id) => ids.get(id) !== 1)
    const playback = target?.assetPlayback,
        clip = playback && document.animations?.[playback.clipIndex]
    const changedAnimation = Boolean(
        playback && (!clip || (playback.clipName !== undefined && clip.name !== playback.clipName))
    )
    const cameras = new Set(nativeCamerasFromDocument(document).map((camera) => nativeCameraId(targetId, camera.hfId)))
    const missingCamera = scene.shots.some(
        (shot) => nativeCameraOwner(shot.cameraId) === targetId && !cameras.has(shot.cameraId)
    )
    const canReplace = Boolean(target && target.kind === 'GLB' && !target.locked && !missingCamera)
    return {
        canReplace,
        canRetain: canReplace && !missingEdits && !changedAnimation,
        missingEdits,
        changedAnimation,
        missingCamera,
        reason:
            !target || target.locked
                ? translateGlobal('components.supporting.utils.previz.adoption.safety.3de1c835')
                : missingCamera
                  ? translateGlobal('components.supporting.utils.previz.adoption.safety.dc628ccd')
                  : missingEdits || changedAnimation
                    ? translateGlobal('components.supporting.utils.previz.adoption.safety.7156d7a5')
                    : translateGlobal('components.supporting.utils.previz.adoption.safety.463e8ada')
    }
}
