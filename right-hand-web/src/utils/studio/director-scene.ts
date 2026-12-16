import {PREVIZ_HUMAN_HEIGHT_METERS} from '@/utils/previz/scene-units'
import {DIRECTOR_PROP_HEIGHT, directorActorHeight} from './director-scene-units'
import {pruneDirectorPaths} from './director-path-clips'
import {normalizeDirectorPathPlane} from './director-path-drawing'
import {DEFAULT_DIRECTOR_SCENE} from './catalog'
import {
    createDirectorEnvironmentLights,
    DIRECTOR_ENVIRONMENT_COLORS,
    type DirectorEnvironment,
    type DirectorWeather
} from './director-environment'
import {
    DIRECTOR_VIEWPORT_GEOMETRY_COLOR,
    DIRECTOR_VIEWPORT_GROUND_OPACITY,
    resolveDirectorCharacterColor
} from '@/components/studio/director/director-viewport-theme'
import {DIRECTOR_PANORAMA_DEFAULT_RADIUS} from '@/components/studio/director/director-panorama'
import type {
    DirectorAspectRatio,
    DirectorCamera,
    DirectorCameraBookmark,
    DirectorLight,
    DirectorObject,
    DirectorPropShape,
    DirectorSceneData,
    DirectorTransform,
    NodeData
} from '@/types'
import {createId} from './graph'
import {resolveDirectorActiveCameraId} from '@/components/studio/director/director-camera-state'
import {restoreDirectorModelAsset} from './director-model-catalog'
import {normalizeDirectorLensSpec} from './director-camera-catalog'
import {
    DEFAULT_DIRECTOR_OBSERVER_CAMERA,
    normalizeDirectorCamera,
    resolveDirectorObserverCamera
} from './director-camera-pose'
import {buildDirectorPosePresets} from './director-pose-presets'
import {translate as translateGlobal} from '@/locales'
import {DIRECTOR_LEGACY_OBLIQUE_PRESET_ID, directorActorPresetScale} from './director-compatibility'
import {DIRECTOR_CAMERA_PRESET_LABEL_KEYS} from './director-label-keys'
import {
    createDefaultDirectorTimeline,
    normalizeDirectorTimeline,
    removeDirectorTimelineTracksForObjects
} from './director-timeline'

export {
    applyDirectorTimelineAt,
    sampleDirectorTransform,
    normalizeDirectorTimeline,
    createDefaultDirectorTimeline,
    countDirectorTimelineKeyframes
} from './director-timeline'

export const DIRECTOR_JOINT_GROUPS = [
    {
        get label() {
            return translateGlobal('components.utils.studio.director-scene.1eab1331')
        },
        joints: ['neck', 'headX', 'headY', 'spine', 'chest']
    },
    {
        get label() {
            return translateGlobal('components.utils.studio.director-scene.9468ea0c')
        },
        joints: ['leftShoulder', 'leftElbow', 'leftWrist', 'leftThumb', 'leftFingers']
    },
    {
        get label() {
            return translateGlobal('components.utils.studio.director-scene.7e93b159')
        },
        joints: ['rightShoulder', 'rightElbow', 'rightWrist', 'rightThumb', 'rightFingers']
    },
    {
        get label() {
            return translateGlobal('components.utils.studio.director-scene.ca18a517')
        },
        joints: ['leftHip', 'leftKnee', 'leftAnkle', 'rightHip', 'rightKnee', 'rightAnkle']
    }
] as const

export const DIRECTOR_JOINT_LABELS: Record<string, string> = {
    get neck() {
        return translateGlobal('components.utils.studio.director-scene.d3296da6')
    },
    get headX() {
        return translateGlobal('components.utils.studio.director-scene.4ee1445c')
    },
    get headY() {
        return translateGlobal('components.utils.studio.director-scene.60ca6551')
    },
    get spine() {
        return translateGlobal('components.utils.studio.director-scene.28576b3b')
    },
    get chest() {
        return translateGlobal('components.utils.studio.director-scene.9ffafb29')
    },
    get leftShoulder() {
        return translateGlobal('components.utils.studio.director-scene.00fb7955')
    },
    get leftElbow() {
        return translateGlobal('components.utils.studio.director-scene.970e2ed7')
    },
    get leftWrist() {
        return translateGlobal('components.utils.studio.director-scene.14bec1ee')
    },
    get leftThumb() {
        return translateGlobal('components.utils.studio.director-scene.10c25608')
    },
    get leftFingers() {
        return translateGlobal('components.utils.studio.director-scene.e7e1a6d9')
    },
    get rightShoulder() {
        return translateGlobal('components.utils.studio.director-scene.8253375d')
    },
    get rightElbow() {
        return translateGlobal('components.utils.studio.director-scene.3cf8cda1')
    },
    get rightWrist() {
        return translateGlobal('components.utils.studio.director-scene.93a03a7d')
    },
    get rightThumb() {
        return translateGlobal('components.utils.studio.director-scene.b92b5aff')
    },
    get rightFingers() {
        return translateGlobal('components.utils.studio.director-scene.6fd7b4df')
    },
    get leftHip() {
        return translateGlobal('components.utils.studio.director-scene.9c459c36')
    },
    get leftKnee() {
        return translateGlobal('components.utils.studio.director-scene.d5b141a3')
    },
    get leftAnkle() {
        return translateGlobal('components.utils.studio.director-scene.1b39151a')
    },
    get rightHip() {
        return translateGlobal('components.utils.studio.director-scene.486ae802')
    },
    get rightKnee() {
        return translateGlobal('components.utils.studio.director-scene.ddf69de7')
    },
    get rightAnkle() {
        return translateGlobal('components.utils.studio.director-scene.be5fb9ef')
    }
}

export const DIRECTOR_POSE_PRESETS: Record<string, Record<string, number>> = buildDirectorPosePresets()

function directorCameraPresetId(labelKey: string): string {
    return Object.entries(DIRECTOR_CAMERA_PRESET_LABEL_KEYS).find(([, value]) => value === labelKey)?.[0] ?? labelKey
}

export const DIRECTOR_CAMERA_PRESETS: Record<string, DirectorCamera> = {
    [directorCameraPresetId('components.studio.director.director.sidebar.dcb5dd8b')]: {
        position: [0, 1.55, 5.4],
        target: [0, 1.05, 0],
        fov: 50
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.430f6dbc')]: {
        position: [0, 2.5, 7.2],
        target: [0, 1.35, 0],
        fov: 42
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.0e88cec9')]: {
        position: [0, 2.15, 3.5],
        target: [0, 1.65, 0],
        fov: 36
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.0276ad4d')]: {
        position: [0, 3.3, 11.5],
        target: [0, 1.25, 0],
        fov: 46
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.9819c4d2')]: {
        position: [8.5, 2.7, 0],
        target: [0, 1.35, 0],
        fov: 42
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.5b359022')]: {
        position: [4.2, 2.2, 0],
        target: [0, 1.55, 0],
        fov: 36
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.c7e6b6d7')]: {
        position: [0, 2.6, -7.2],
        target: [0, 1.35, 0],
        fov: 42
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.57b147e8')]: {
        position: [0, 3.4, -11.5],
        target: [0, 1.25, 0],
        fov: 46
    },
    [DIRECTOR_LEGACY_OBLIQUE_PRESET_ID]: {position: [6.2, 3.1, 6.2], target: [0, 1.45, 0], fov: 40},
    [directorCameraPresetId('components.studio.director.director.label.keys.ab06b235')]: {
        position: [4.8, 0.7, 5.5],
        target: [0, 1.85, 0],
        fov: 48
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.f291521a')]: {
        position: [5.5, 0.55, 6.8],
        target: [0, 1.65, 0],
        fov: 64
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.14b9b98f')]: {
        position: [2.2, 2.0, 3.2],
        target: [-0.5, 1.55, -0.6],
        fov: 38
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.456713ea')]: {
        position: [0, 1.72, 1.4],
        target: [0, 1.62, -3],
        fov: 52
    },
    [directorCameraPresetId('components.studio.director.director.label.keys.b5cd2e7a')]: {
        position: [5.8, 3.2, 6.5],
        target: [0, 1.4, 0],
        fov: 44
    }
}

export const DIRECTOR_ASPECT_RATIOS: Array<{value: DirectorAspectRatio; label: string; ratio: number | null}> = [
    {
        value: 'adaptive',
        get label() {
            return translateGlobal('components.utils.studio.director-scene.468a17c0')
        },
        ratio: null
    },
    {value: '21:9', label: '21:9', ratio: 21 / 9},
    {value: '16:9', label: '16:9', ratio: 16 / 9},
    {value: '4:3', label: '4:3', ratio: 4 / 3},
    {value: '1:1', label: '1:1', ratio: 1},
    {value: '3:4', label: '3:4', ratio: 3 / 4},
    {value: '9:16', label: '9:16', ratio: 9 / 16}
]

export const DIRECTOR_PROP_SHAPES: Array<{value: DirectorPropShape; label: string}> = [
    {
        value: 'box',
        get label() {
            return translateGlobal('components.utils.studio.director-scene.d9bf71d0')
        }
    },
    {
        value: 'sphere',
        get label() {
            return translateGlobal('components.utils.studio.director-scene.64218ac9')
        }
    },
    {
        value: 'cylinder',
        get label() {
            return translateGlobal('components.utils.studio.director-scene.9c352395')
        }
    },
    {
        value: 'torus',
        get label() {
            return translateGlobal('components.utils.studio.director-scene.08d66a44')
        }
    },
    {
        value: 'cone',
        get label() {
            return translateGlobal('components.utils.studio.director-scene.2cc5c214')
        }
    },
    {
        value: 'pyramid',
        get label() {
            return translateGlobal('components.utils.studio.director-scene.5dd3651c')
        }
    },
    {
        value: 'capsule',
        get label() {
            return translateGlobal('components.utils.studio.director-scene.c20bbe6a')
        }
    }
]

export function cloneDirectorScene(scene: DirectorSceneData): DirectorSceneData {
    return structuredClone(scene)
}

export function createDefaultDirectorScene(sceneId = createId('director-scene')): DirectorSceneData {
    const scene = cloneDirectorScene(DEFAULT_DIRECTOR_SCENE)
    scene.id = sceneId
    scene.environmentPreset ??= 'studio'
    scene.gridVisible ??= true
    scene.gridSnap ??= false
    scene.groundVisible ??= true
    scene.groundOpacity ??= DIRECTOR_VIEWPORT_GROUND_OPACITY
    scene.aspectRatio ??= '16:9'
    scene.viewMode ??= 'director'
    scene.directorCamera ??= structuredClone(DEFAULT_DIRECTOR_OBSERVER_CAMERA)
    scene.cameraBookmarks ??= []
    scene.camera = normalizeDirectorCamera(scene.camera)
    scene.modelAssets ??= []
    scene.panoramaHistory ??= []
    scene.panoramaYaw ??= 0
    scene.panoramaRadius ??= DIRECTOR_PANORAMA_DEFAULT_RADIUS
    scene.captures ??= []
    scene.timeline ??= createDefaultDirectorTimeline()
    scene.timeline = normalizeDirectorTimeline(scene.timeline)
    scene.viewportPrefs ??= {
        shading: 'solid',
        cameraPreset: 'persp',
        showNameplates: false,
        timelineOpen: false,
        showMonitorPip: true
    }
    scene.prompt ??= ''
    scene.sourceNodeIds ??= []
    scene.updatedAt = new Date().toISOString()
    return scene
}

export function normalizeDirectorScene(input: DirectorSceneData): DirectorSceneData {
    const defaults = createDefaultDirectorScene(input.id)
    const mainCamera = normalizeDirectorCamera(input.camera ?? defaults.camera)
    const cameraBookmarks = (input.cameraBookmarks ?? []).map((bookmark) => ({
        ...bookmark,
        camera: normalizeDirectorCamera(bookmark.camera),
        lens: bookmark.lens ? normalizeDirectorLensSpec(bookmark.lens) : undefined,
        visible: bookmark.visible ?? true,
        locked: bookmark.locked ?? false
    }))
    const directorCamera = resolveDirectorObserverCamera(input.directorCamera ?? defaults.directorCamera, [
        ...(input.mainCameraPresent === false ? [] : [mainCamera]),
        ...cameraBookmarks.map((bookmark) => bookmark.camera)
    ])
    const scene: DirectorSceneData = {
        ...defaults,
        ...cloneDirectorScene(input),
        weather: input.environmentPreset === 'studio' ? undefined : input.weather,
        viewportPrefs: {
            ...defaults.viewportPrefs!,
            ...input.viewportPrefs,
            pathDrawMode: false,
            pathDrawPlane: normalizeDirectorPathPlane(input.viewportPrefs?.pathDrawPlane)
        },
        objects: (input.objects ?? defaults.objects)
            .filter((o) => o.kind !== 'scenery' || o.scenery)
            .map((object) => ({
                ...object,
                kind: ['actor', 'prop', 'scenery'].includes(object.kind) ? object.kind : ('prop' as const),
                ...(object.kind === 'actor'
                    ? {
                          actorMeta: {
                              heightMeters: Math.min(2.2, Math.max(0.8, directorActorHeight(object))),
                              locomotion: 'idle' as const,
                              identifyColor: object.color,
                              ...object.actorMeta
                          }
                      }
                    : {}),
                visible: object.visible ?? true,
                locked: object.locked ?? false
            })),
        lights: input.lights ?? defaults.lights,
        camera: mainCamera,
        directorCamera,
        mainCameraPresent: input.mainCameraPresent,
        mainCameraLens: input.mainCameraLens ? normalizeDirectorLensSpec(input.mainCameraLens) : undefined,
        mainCameraAimObjectId: input.mainCameraAimObjectId,
        cameraBookmarks,
        modelAssets: (input.modelAssets ?? []).map(restoreDirectorModelAsset),
        actionLibrary: input.actionLibrary ?? [],
        panoramaHistory: input.panoramaHistory ?? [],
        panoramaYaw: input.panoramaYaw ?? defaults.panoramaYaw,
        panoramaRadius: input.panoramaRadius ?? defaults.panoramaRadius,
        captures: input.captures ?? [],
        timeline: normalizeDirectorTimeline(input.timeline ?? defaults.timeline),
        sourceNodeIds: input.sourceNodeIds ?? []
    }
    scene.activeCameraId = resolveDirectorActiveCameraId(scene) || undefined
    if (!scene.activeCameraId) scene.viewMode = 'director'
    return pruneDirectorPaths(scene)
}

export function resolveDirectorObjectSpawnPosition(
    index: number,
    kind: 'actor' | 'prop',
    shape: DirectorPropShape = 'box'
): [number, number, number] {
    const y = kind === 'prop' ? DIRECTOR_PROP_HEIGHT[shape] / 2 : 0
    if (index <= 1) return [0, y, 0]
    const slot = index - 1
    const column = slot % 3
    const row = Math.floor(slot / 3)
    const x = (column - 1) * 1.15
    const z = row * 1.15
    return [x, y, z]
}

export function createDirectorActor(
    index: number,
    preset = translateGlobal('components.utils.studio.director-scene.0927fbe4')
): DirectorObject {
    const scale = directorActorPresetScale(preset)
    return {
        id: createId('actor'),
        kind: 'actor',
        actorMeta: {heightMeters: PREVIZ_HUMAN_HEIGHT_METERS * scale, bodyPreset: preset, locomotion: 'idle'},
        name: `${preset} ${index}`,
        color: resolveDirectorCharacterColor(index),
        visible: true,
        locked: false,
        transform: {
            position: resolveDirectorObjectSpawnPosition(index, 'actor'),
            rotation: [0, 0, 0],
            scale: [scale, scale, scale]
        },
        pose: {}
    }
}

export function createDirectorProp(
    index: number,
    shape: DirectorPropShape = index % 3 === 0 ? 'sphere' : index % 2 === 0 ? 'cylinder' : 'box'
): DirectorObject {
    return {
        id: createId('prop'),
        kind: 'prop',
        name: `${DIRECTOR_PROP_SHAPES.find((item) => item.value === shape)?.label ?? translateGlobal('components.utils.studio.director-scene.fc405cb4')} ${index}`,
        color: DIRECTOR_VIEWPORT_GEOMETRY_COLOR,
        visible: true,
        locked: false,
        shape,
        transform: {
            position: resolveDirectorObjectSpawnPosition(index, 'prop', shape),
            rotation: [0, 0, 0],
            scale: [1, 1, 1]
        },
        pose: {}
    }
}

export function createDirectorActorGroup(
    startIndex: number,
    rows: number,
    columns: number,
    spacing: number
): DirectorObject[] {
    const safeRows = Math.min(8, Math.max(1, Math.round(rows)))
    const safeColumns = Math.min(8, Math.max(1, Math.round(columns)))
    const safeSpacing = Math.min(4, Math.max(0.6, spacing))
    const crowdGroupId = createId('crowd')
    return Array.from({length: safeRows * safeColumns}, (_, offset) => {
        const row = Math.floor(offset / safeColumns)
        const column = offset % safeColumns
        const actor = createDirectorActor(startIndex + offset)
        actor.name = translateGlobal('components.utils.studio.director-scene.dfd7c2b0', {p0: startIndex + offset})
        actor.crowdGroupId = crowdGroupId
        actor.color = ['#37c874', '#ffcc4a', '#ff6d6d', '#4f8cff', '#ab5be8'][offset % 5]
        actor.transform.position = [
            (column - (safeColumns - 1) / 2) * safeSpacing,
            0,
            (row - (safeRows - 1) / 2) * safeSpacing
        ]
        return actor
    })
}

export function createDirectorCameraBookmark(
    index: number,
    name: string,
    camera: DirectorCamera,
    preset?: string,
    lens?: DirectorCameraBookmark['lens']
): DirectorCameraBookmark {
    return {
        id: createId('camera'),
        name: name || translateGlobal('components.utils.studio.director-scene.e7847987', {p0: index}),
        camera: normalizeDirectorCamera(structuredClone(camera)),
        lens: normalizeDirectorLensSpec(lens),
        preset,
        visible: true,
        locked: false,
        createdAt: new Date().toISOString()
    }
}

export function resolveDirectorAspectRatio(value: DirectorAspectRatio | undefined): number | null {
    const option = DIRECTOR_ASPECT_RATIOS.find((item) => item.value === (value ?? '16:9'))
    return option ? option.ratio : 16 / 9
}

export function removeDirectorObjects(scene: DirectorSceneData, objectIds: string[]): DirectorSceneData {
    const idSet = new Set(objectIds)
    return {
        ...scene,
        objects: scene.objects.filter((item) => !idSet.has(item.id)),
        mainCameraAimObjectId: idSet.has(scene.mainCameraAimObjectId ?? '') ? undefined : scene.mainCameraAimObjectId,
        cameraBookmarks: scene.cameraBookmarks?.map((camera) =>
            idSet.has(camera.aimObjectId ?? '') ? {...camera, aimObjectId: undefined} : camera
        ),
        timeline: scene.timeline
            ? removeDirectorTimelineTracksForObjects(normalizeDirectorTimeline(scene.timeline), objectIds)
            : undefined,
        updatedAt: new Date().toISOString()
    }
}

export function removeDirectorObject(scene: DirectorSceneData, objectId: string): DirectorSceneData {
    return removeDirectorObjects(scene, [objectId])
}

export function createDirectorLight(index: number, kind: 'point' | 'spot'): DirectorLight {
    return {
        id: createId('light'),
        kind,
        name: `${kind === 'point' ? translateGlobal('components.utils.studio.director-scene.0516ef64') : translateGlobal('components.utils.studio.director-scene.5e52c938')} ${index}`,
        color: '#fff0d0',
        intensity: 1.5,
        position: [2 + index * 0.4, 4, 2],
        enabled: true
    }
}

export function patchTransformAxis(
    transform: DirectorTransform,
    field: keyof DirectorTransform,
    axis: number,
    value: number
): DirectorTransform {
    const tuple = [...transform[field]] as [number, number, number]
    tuple[axis] = value
    return {...transform, [field]: tuple}
}

export function applyDirectorLightPreset(
    scene: DirectorSceneData,
    preset: 'cinematic' | 'soft' | 'night'
): DirectorSceneData {
    const colors =
        preset === 'night'
            ? ['#6f8dff', '#5377ff', '#85b6ff', '#ed55c7']
            : preset === 'soft'
              ? ['#d6e8ff', '#fff1dd', '#cce4ff', '#ffd4df']
              : ['#9cc8ff', '#fff1d4', '#8bcaff', '#ff7ea8']
    const intensities =
        preset === 'night' ? [0.28, 1.4, 0.45, 2.8] : preset === 'soft' ? [0.85, 1.2, 0.95, 0.8] : [0.65, 2.2, 0.8, 2.4]
    const ids = ['ambient', 'key', 'fill', 'rim']
    return {
        ...scene,
        lights: scene.lights.map((light) => {
            const index = ids.indexOf(light.id)
            return index === -1 ? light : {...light, color: colors[index], intensity: intensities[index], enabled: true}
        }),
        updatedAt: new Date().toISOString()
    }
}

export function applyDirectorEnvironment(scene: DirectorSceneData, preset: DirectorEnvironment): DirectorSceneData {
    const defaults = createDirectorEnvironmentLights(preset)
    const builtinIds = new Set(defaults.map((light) => light.id))
    return {
        ...scene,
        environmentPreset: preset,
        environmentColor: DIRECTOR_ENVIRONMENT_COLORS[preset],
        weather: preset === 'studio' ? undefined : scene.weather,
        lights: [...defaults, ...scene.lights.filter((light) => !builtinIds.has(light.id))],
        updatedAt: new Date().toISOString()
    }
}

export function applyDirectorWeather(scene: DirectorSceneData, weather: DirectorWeather): DirectorSceneData {
    const outdoor = (scene.environmentPreset ?? 'studio') === 'studio' ? applyDirectorEnvironment(scene, 'day') : scene
    return {...outdoor, weather: weather === 'clear' ? undefined : weather, updatedAt: new Date().toISOString()}
}

export function resolveDirectorNodePreviewUrl(
    data: Pick<NodeData, 'kind' | 'mediaUrl' | 'directorSceneId'>,
    scenes: Record<string, DirectorSceneData>
): string | undefined {
    if (data.kind !== 'director') return undefined
    const fromNode = String(data.mediaUrl || '').trim()
    if (fromNode) return fromNode
    const sceneId = data.directorSceneId
    if (!sceneId) return undefined
    const fromScene = String(scenes[sceneId]?.previewImageUrl || '').trim()
    return fromScene || undefined
}
