import type {DirectorObject, DirectorPropShape} from '@/types'
import {
    PREVIZ_BOX_SIZE,
    PREVIZ_CONE_HEIGHT,
    PREVIZ_HUMAN_HEIGHT_METERS,
    PREVIZ_SPHERE_RADIUS
} from '@/utils/previz/scene-units'

export const DIRECTOR_PROP_HEIGHT: Record<DirectorPropShape, number> = {
    box: PREVIZ_BOX_SIZE,
    sphere: PREVIZ_SPHERE_RADIUS * 2,
    cylinder: 1.2,
    cone: PREVIZ_CONE_HEIGHT,
    pyramid: 1.1,
    torus: 0.28,
    capsule: 1.59
}

export function directorActorHeight(object: Pick<DirectorObject, 'transform'>): number {
    return PREVIZ_HUMAN_HEIGHT_METERS * Math.max(0.01, Math.abs(object.transform.scale[1]))
}
