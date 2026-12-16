import {translate as translateGlobal} from '@/locales'
import type {DirectorCamera, DirectorCapture, DirectorSceneData} from '@/types'
import {createId as studioId} from '@/utils/studio/graph'
import {DIRECTOR_LEGACY_SHOT_TITLE_SUFFIX_PATTERN} from '@/utils/studio/director-compatibility'
import {listDirectorAuthoredCameras} from './director-camera-state'

export const DIRECTOR_BATCH_SHOT_LIMIT = 12

export interface DirectorShotTarget {
    id: string
    name: string
    camera: DirectorCamera
}

export function listDirectorBatchShotTargets(scene: DirectorSceneData): DirectorShotTarget[] {
    return listDirectorAuthoredCameras(scene)
        .filter((camera) => camera.visible !== false)
        .map(({id, name, camera}) => ({id, name, camera: structuredClone(camera)}))
}

export function resolveDirectorBatchShotPlan(
    scene: DirectorSceneData,
    selectedIds?: string[] | null
): {targets: DirectorShotTarget[]; omitted: number} {
    const available = listDirectorBatchShotTargets(scene)
    const requested = (selectedIds ?? []).filter(Boolean)
    const matched = requested.length ? available.filter((item) => requested.includes(item.id)) : available
    const targets = matched.slice(0, DIRECTOR_BATCH_SHOT_LIMIT)
    return {targets, omitted: Math.max(0, matched.length - targets.length)}
}

export function resolveDirectorBatchShotTargets(
    scene: DirectorSceneData,
    selectedIds?: string[] | null
): DirectorShotTarget[] {
    return resolveDirectorBatchShotPlan(scene, selectedIds).targets
}

export function resolveDirectorShotCanvasTitle(captureName: string): string {
    return translateGlobal('components.studio.director.director.batch.shots.5c96a75d', {
        p0: captureName.replace(DIRECTOR_LEGACY_SHOT_TITLE_SUFFIX_PATTERN, '') ?? ''
    })
}

export function createDirectorShotCapture(
    target: DirectorShotTarget,
    mediaUrl: string,
    index: number
): DirectorCapture {
    return {
        id: studioId('capture'),
        name: translateGlobal('components.studio.director.director.batch.shots.43c9269b', {
            p0: target.name ?? '',
            p1: String(index).padStart(2, '0') ?? ''
        }),
        mediaUrl,
        camera: structuredClone(target.camera),
        createdAt: new Date().toISOString()
    }
}

export function appendDirectorShotCaptures(scene: DirectorSceneData, captures: DirectorCapture[]): DirectorSceneData {
    if (!captures.length) return scene
    const nextCaptures = [...(scene.captures ?? []), ...captures]
    const previewImageUrl = captures.at(-1)?.mediaUrl ?? scene.previewImageUrl
    return {
        ...scene,
        captures: nextCaptures,
        previewImageUrl,
        updatedAt: new Date().toISOString()
    }
}
