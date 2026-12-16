import {Plane, Vector3} from 'three'
import type {DirectorCamera, DirectorPathDrawPlane, DirectorSceneData, DirectorTransformTuple} from '@/types'
import {translate as translateGlobal} from '@/locales'
import {applyDirectorTimelineAt} from './director-timeline'

const PATH_PLANE_LABEL_KEYS: Record<DirectorPathDrawPlane, string> = {
    xz: 'components.studio.director.director.path.drawing.c15f1e05',
    xy: 'components.studio.director.director.path.drawing.6880df89',
    yz: 'components.studio.director.director.path.drawing.cb08dcf6'
}

export const DIRECTOR_PATH_PLANES: Array<{value: DirectorPathDrawPlane; labelKey: string; label: string}> = (
    [
        {value: 'xz', labelKey: PATH_PLANE_LABEL_KEYS.xz},
        {value: 'xy', labelKey: PATH_PLANE_LABEL_KEYS.xy},
        {value: 'yz', labelKey: PATH_PLANE_LABEL_KEYS.yz}
    ] as Array<{value: DirectorPathDrawPlane; labelKey: string}>
).map((item) => ({
    ...item,
    get label() {
        return translateGlobal(item.labelKey)
    }
}))

export function normalizeDirectorPathPlane(value: unknown): DirectorPathDrawPlane {
    return value === 'xy' || value === 'yz' ? value : 'xz'
}

export function directorPathDrawingTarget(scene: DirectorSceneData, id: string | null, time: number) {
    const object = scene.objects.find((item) => item.id === id)
    const bookmark = scene.cameraBookmarks?.find((camera) => camera.id === id)
    if (!object && !bookmark && id !== 'main-camera') {
        throw new Error(translateGlobal('components.studio.director.director.path.drawing.3e7b5daa'))
    }
    if (object?.locked || bookmark?.locked || (id === 'main-camera' && scene.mainCameraLocked))
        throw new Error(translateGlobal('components.studio.director.director.path.drawing.87ba3ce8'))
    const evaluated = applyDirectorTimelineAt(scene, time)
    const camera =
        id === 'main-camera' ? evaluated.camera : evaluated.cameraBookmarks?.find((item) => item.id === id)?.camera
    const position = camera?.position ?? evaluated.objects.find((item) => item.id === id)!.transform.position
    return {position: [...position] as DirectorTransformTuple, camera, time}
}

export function directorPathDrawingPlane(plane: DirectorPathDrawPlane, origin: DirectorTransformTuple) {
    const normal = plane === 'xy' ? new Vector3(0, 0, 1) : plane === 'yz' ? new Vector3(1, 0, 0) : new Vector3(0, 1, 0)
    return new Plane().setFromNormalAndCoplanarPoint(normal, new Vector3(...origin))
}

export function directorPathDrawingView(plane: DirectorPathDrawPlane, origin: DirectorTransformTuple): DirectorCamera {
    const offset = plane === 'xy' ? [0, 0, 16] : plane === 'yz' ? [16, 0, 0] : [0, 20, 0.01]
    return {
        position: origin.map((value, i) => value + offset[i]) as DirectorTransformTuple,
        target: [...origin],
        fov: 48
    }
}
