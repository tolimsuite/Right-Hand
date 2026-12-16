import {translate as translateGlobal} from '@/locales'
import type {DirectorPathClip, DirectorSceneData, DirectorViewportPrefs} from '@/types'
import {insertDirectorCameraClip} from '@/utils/studio/director-path-clip-ops'
import {createDirectorPresetClip, type DirectorCameraMovePreset} from '@/utils/studio/director-path-presets'
import {normalizeDirectorTimeline} from '@/utils/studio/director-timeline'
import {isDirectorCameraLocked, resolveDirectorCamera} from './director-camera-state'

export type DirectorPathDrawMode = Exclude<NonNullable<DirectorViewportPrefs['pathDrawMode']>, false | 'point'>

export function addDirectorPresetToScene(
    scene: DirectorSceneData,
    cameraId: string,
    preset: DirectorCameraMovePreset,
    mode: 'replace' | 'append',
    duration: number,
    start: number
): DirectorSceneData {
    if (isDirectorCameraLocked(scene, cameraId))
        throw new Error(translateGlobal('components.studio.director.director.motion.panel.state.338cbf00'))
    const camera = resolveDirectorCamera(scene, cameraId)
    if (!camera) throw new Error(translateGlobal('components.studio.director.director.motion.panel.state.59a52c06'))
    const timeline = normalizeDirectorTimeline(scene.timeline)
    const clip = createDirectorPresetClip({cameraId, camera, preset, duration, start})
    const pathClips = insertDirectorCameraClip(timeline.pathClips ?? [], clip, mode)
    return {
        ...scene,
        updatedAt: new Date().toISOString(),
        timeline: {
            ...timeline,
            duration: Math.max(timeline.duration, ...pathClips.map((item) => item.end)),
            pathClips
        }
    }
}

export function startDirectorCameraPathDrawing(
    scene: DirectorSceneData,
    cameraId: string,
    mode: DirectorPathDrawMode
): DirectorSceneData {
    if (!resolveDirectorCamera(scene, cameraId))
        throw new Error(translateGlobal('components.studio.director.director.motion.panel.state.59a52c06'))
    if (isDirectorCameraLocked(scene, cameraId))
        throw new Error(translateGlobal('components.studio.director.director.motion.panel.state.87ba3ce8'))
    return {
        ...scene,
        viewMode: 'director',
        viewportPrefs: {...scene.viewportPrefs!, pathDrawMode: mode}
    }
}

export function updateDirectorCameraClip(scene: DirectorSceneData, clip: DirectorPathClip): DirectorSceneData {
    const timeline = normalizeDirectorTimeline(scene.timeline)
    if (isDirectorCameraLocked(scene, clip.targetId))
        throw new Error(translateGlobal('components.studio.director.director.motion.panel.state.9eeb258a'))
    return {
        ...scene,
        updatedAt: new Date().toISOString(),
        timeline: {
            ...timeline,
            duration: Math.max(timeline.duration, clip.end),
            pathClips: (timeline.pathClips ?? []).map((item) => (item.id === clip.id ? clip : item))
        }
    }
}
