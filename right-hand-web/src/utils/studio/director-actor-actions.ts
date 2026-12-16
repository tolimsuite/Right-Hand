import type {DirectorActorAction, DirectorActorActionClip, DirectorObject, DirectorSceneData} from '@/types'
import {translate as translateGlobal} from '@/locales'
import {buildDirectorPosePresets} from './director-pose-presets'
import {sampleDirectorImportedAction, validDirectorActionAsset} from './director-action-library'
import {createId} from './graph'

const actionRows: Array<[DirectorActorAction, string, string]> = [
    [
        'stand',
        'components.utils.studio.director-actor-actions.f185cdeb',
        'components.utils.studio.director-actor-actions.5f3ce050'
    ],
    [
        'walk',
        'components.utils.studio.director-actor-actions.8cbfa18c',
        'components.utils.studio.director-actor-actions.a9beb10c'
    ],
    [
        'run',
        'components.utils.studio.director-actor-actions.52c24a5f',
        'components.utils.studio.director-actor-actions.1c41ae8f'
    ],
    [
        'crouch',
        'components.utils.studio.director-actor-actions.76877f78',
        'components.utils.studio.director-actor-actions.fae1b295'
    ],
    [
        'crouch_cry',
        'components.utils.studio.director-actor-actions.47b553a4',
        'components.utils.studio.director-actor-actions.5f6b02d7'
    ],
    [
        'sit',
        'components.utils.studio.director-actor-actions.99851675',
        'components.utils.studio.director-actor-actions.a5f7149f'
    ],
    [
        'wave',
        'components.utils.studio.director-actor-actions.cf1c0534',
        'components.utils.studio.director-actor-actions.ad37ee93'
    ],
    [
        'nod',
        'components.utils.studio.director-actor-actions.d1738abc',
        'components.utils.studio.director-actor-actions.1a9cb391'
    ],
    [
        'shake_head',
        'components.utils.studio.director-actor-actions.097851d3',
        'components.utils.studio.director-actor-actions.c0d7fda2'
    ],
    [
        'look_around',
        'components.utils.studio.director-actor-actions.a0834c9b',
        'components.utils.studio.director-actor-actions.2d25fc39'
    ],
    [
        'talk',
        'components.utils.studio.director-actor-actions.40df117b',
        'components.utils.studio.director-actor-actions.7d7f7728'
    ],
    [
        'bow',
        'components.utils.studio.director-actor-actions.4831445e',
        'components.utils.studio.director-actor-actions.2857844e'
    ],
    [
        'think',
        'components.utils.studio.director-actor-actions.e4d85681',
        'components.utils.studio.director-actor-actions.6b376eaf'
    ],
    [
        'phone',
        'components.utils.studio.director-actor-actions.0a768a45',
        'components.utils.studio.director-actor-actions.b0a48d29'
    ],
    [
        'arms_crossed',
        'components.utils.studio.director-actor-actions.f3fc6500',
        'components.utils.studio.director-actor-actions.888a2d1d'
    ],
    [
        'hands_hips',
        'components.utils.studio.director-actor-actions.a776e46b',
        'components.utils.studio.director-actor-actions.884f3084'
    ],
    [
        'reach',
        'components.utils.studio.director-actor-actions.631e7a48',
        'components.utils.studio.director-actor-actions.33008be1'
    ],
    [
        'cheer',
        'components.utils.studio.director-actor-actions.e19948d9',
        'components.utils.studio.director-actor-actions.4240e61e'
    ],
    [
        'stretch',
        'components.utils.studio.director-actor-actions.3c9f8be1',
        'components.utils.studio.director-actor-actions.885071a0'
    ],
    [
        'kneel',
        'components.utils.studio.director-actor-actions.a8b73dc6',
        'components.utils.studio.director-actor-actions.3d8756b0'
    ],
    [
        'march',
        'components.utils.studio.director-actor-actions.8eb3d6c7',
        'components.utils.studio.director-actor-actions.1781b682'
    ],
    [
        'tiptoe',
        'components.utils.studio.director-actor-actions.4c530f7a',
        'components.utils.studio.director-actor-actions.4b6fc2f3'
    ],
    [
        'jump',
        'components.utils.studio.director-actor-actions.afe69f12',
        'components.utils.studio.director-actor-actions.375da2df'
    ],
    [
        'squat_repeat',
        'components.utils.studio.director-actor-actions.6847135f',
        'components.utils.studio.director-actor-actions.59cdee19'
    ],
    [
        'lunge',
        'components.utils.studio.director-actor-actions.b009c9e4',
        'components.utils.studio.director-actor-actions.c7330603'
    ],
    [
        'punch',
        'components.utils.studio.director-actor-actions.1c8113ad',
        'components.utils.studio.director-actor-actions.3b2b85d3'
    ],
    [
        'kick',
        'components.utils.studio.director-actor-actions.41713378',
        'components.utils.studio.director-actor-actions.36c6cf15'
    ],
    [
        'throw',
        'components.utils.studio.director-actor-actions.6327ae95',
        'components.utils.studio.director-actor-actions.e6c13cfb'
    ],
    [
        'push',
        'components.utils.studio.director-actor-actions.1945a835',
        'components.utils.studio.director-actor-actions.abfc0a19'
    ],
    [
        'pull',
        'components.utils.studio.director-actor-actions.56d904b7',
        'components.utils.studio.director-actor-actions.9941e160'
    ],
    [
        'dance',
        'components.utils.studio.director-actor-actions.428bfd47',
        'components.utils.studio.director-actor-actions.90497818'
    ],
    [
        'wave_both',
        'components.utils.studio.director-actor-actions.4bbde7c4',
        'components.utils.studio.director-actor-actions.8fb09ff5'
    ],
    [
        'pose',
        'components.utils.studio.director-actor-actions.41fe055a',
        'components.utils.studio.director-actor-actions.7edcb94a'
    ]
]

export const DIRECTOR_ACTOR_ACTIONS: Array<{
    key: DirectorActorAction
    labelKey: string
    descriptionKey: string
    label: string
    description: string
}> = actionRows.map(([key, labelKey, descriptionKey]) => ({
    key,
    labelKey,
    descriptionKey,
    get label() {
        return translateGlobal(labelKey)
    },
    get description() {
        return translateGlobal(descriptionKey)
    }
}))
const presets = buildDirectorPosePresets()
const actionNames = new Set([...DIRECTOR_ACTOR_ACTIONS.map((item) => item.key), 'imported'])
const finite = (value: unknown, min: number, max: number): value is number =>
    typeof value === 'number' && Number.isFinite(value) && value >= min && value <= max
const frame = (time: number) => Math.round(time * 30) / 30
const smooth = (t: number) => {
    const x = Math.max(0, Math.min(1, t))
    return x * x * (3 - 2 * x)
}
export const directorActionLabel = (action: DirectorActorAction) =>
    DIRECTOR_ACTOR_ACTIONS.find((item) => item.key === action)?.label ??
    (action === 'imported' ? translateGlobal('components.utils.studio.director-actor-actions.b4ffa165') : action)

function validClip(value: unknown): value is DirectorActorActionClip {
    if (!value || typeof value !== 'object' || Array.isArray(value)) return false
    const clip = value as DirectorActorActionClip
    return (
        typeof clip.id === 'string' &&
        Boolean(clip.id) &&
        clip.id.length < 256 &&
        typeof clip.actorId === 'string' &&
        Boolean(clip.actorId) &&
        clip.actorId.length < 256 &&
        actionNames.has(clip.action) &&
        finite(clip.start, 0, 86400) &&
        finite(clip.end, 0, 86400) &&
        clip.end - clip.start >= 1 / 30 - 1e-6 &&
        finite(clip.speed, 0.25, 3) &&
        finite(clip.intensity, 0, 1) &&
        finite(clip.blendIn, 0, Math.min(2, clip.end - clip.start) + 1e-6) &&
        (clip.action !== 'imported' || validDirectorActionAsset(clip.motion)) &&
        (clip.action !== 'pose' || (clip.pose != null && typeof clip.pose === 'object' && !Array.isArray(clip.pose))) &&
        (clip.pose === undefined ||
            (clip.pose != null &&
                typeof clip.pose === 'object' &&
                !Array.isArray(clip.pose) &&
                Object.entries(clip.pose).length <= 64 &&
                Object.entries(clip.pose).every(
                    ([joint, value]) =>
                        joint.length < 64 &&
                        finite(value, joint === 'rootHeight' ? -1.5 : -180, joint === 'rootHeight' ? 0.5 : 180)
                )))
    )
}

export function normalizeDirectorActionClips(value: unknown, duration: number): DirectorActorActionClip[] {
    if (!Array.isArray(value)) return []
    return value
        .filter(validClip)
        .filter((clip) => clip.start <= duration - 1 / 30 + 1e-6)
        .map((clip) => ({
            id: clip.id,
            actorId: clip.actorId,
            action: clip.action,
            start: clip.start,
            end: Math.min(duration, clip.end),
            speed: clip.speed,
            intensity: clip.intensity,
            blendIn: Math.min(clip.blendIn, duration - clip.start),
            ...(clip.pose ? {pose: {...clip.pose}} : {}),
            ...(clip.action === 'imported'
                ? {motion: clip.motion, assetId: clip.assetId, assetName: clip.assetName}
                : {})
        }))
        .sort((a, b) => a.actorId.localeCompare(b.actorId) || a.start - b.start || a.id.localeCompare(b.id))
}

export function validateDirectorActionClips(value: unknown, scene: DirectorSceneData): DirectorActorActionClip[] {
    if (!Array.isArray(value) || value.length > 2000 || !value.every(validClip))
        throw new Error(translateGlobal('components.utils.studio.director-actor-actions.e2a95652'))
    const actors = new Set(scene.objects.filter((object) => object.kind === 'actor').map((object) => object.id))
    const ids = new Set<string>()
    const ends = new Map<string, number>()
    const clips = normalizeDirectorActionClips(value, scene.timeline?.duration ?? 10)
    if (clips.length !== value.length)
        throw new Error(translateGlobal('components.utils.studio.director-actor-actions.fec6a223'))
    for (const clip of clips) {
        if (!actors.has(clip.actorId) || ids.has(clip.id))
            throw new Error(translateGlobal('components.utils.studio.director-actor-actions.61dd16f7'))
        if (clip.start < (ends.get(clip.actorId) ?? 0) - 1e-6)
            throw new Error(translateGlobal('components.utils.studio.director-actor-actions.82a57028'))
        const original = value.find((item) => item.id === clip.id)!
        if (original.end > (scene.timeline?.duration ?? 10) + 1e-6)
            throw new Error(translateGlobal('components.utils.studio.director-actor-actions.fec6a223'))
        ends.set(clip.actorId, clip.end)
        ids.add(clip.id)
    }
    return clips
}

export function sampleDirectorActorAction(clip: DirectorActorActionClip, time: number): Record<string, number> {
    const t = Math.max(0, Math.min(time, clip.end) - clip.start) * clip.speed
    const amount = clip.intensity
    if (clip.action === 'imported' && clip.motion) return sampleDirectorImportedAction(clip.motion, t, amount)
    if (clip.action === 'pose') return {...clip.pose}
    const cycle = t * Math.PI * 2 * 0.6
    const swing = Math.sin(cycle),
        pulse = (1 - Math.cos(cycle)) / 2
    if (clip.action === 'march' || clip.action === 'tiptoe') {
        const high = clip.action === 'march'
        return {
            leftHip: swing * (high ? 58 : 18) * amount,
            rightHip: -swing * (high ? 58 : 18) * amount,
            leftKnee: Math.max(0, swing) * (high ? 92 : 22) * amount,
            rightKnee: Math.max(0, -swing) * (high ? 92 : 22) * amount,
            leftShoulder: -swing * 32 * amount,
            rightShoulder: swing * 32 * amount,
            leftElbow: 40,
            rightElbow: 40,
            leftAnkle: high ? 0 : -26,
            rightAnkle: high ? 0 : -26,
            rootHeight: (high ? Math.abs(swing) * 0.025 : 0.05 + Math.abs(swing) * 0.02) * amount
        }
    }
    if (clip.action === 'jump') {
        const phase = t % 2,
            crouch = phase < 0.5 ? Math.sin((phase / 0.5) * Math.PI) : 0
        const flight = phase >= 0.5 && phase < 1.3 ? Math.sin(((phase - 0.5) / 0.8) * Math.PI) : 0
        const landing = phase >= 1.3 && phase < 1.7 ? Math.sin(((phase - 1.3) / 0.4) * Math.PI) : 0
        const bend = (crouch * 55 + landing * 38) * amount
        return {
            rootHeight: (flight * 0.38 - crouch * 0.2 - landing * 0.13) * amount,
            leftHip: bend,
            rightHip: bend,
            leftKnee: bend * 1.35,
            rightKnee: bend * 1.35,
            leftShoulder: (flight * 135 - crouch * 25) * amount,
            rightShoulder: (flight * 135 - crouch * 25) * amount,
            leftElbow: 15,
            rightElbow: 15,
            spine: -crouch * 12 * amount
        }
    }
    if (clip.action === 'squat_repeat')
        return {
            rootHeight: -0.55 * pulse * amount,
            spine: -15 * pulse * amount,
            leftHip: pulse * 95 * amount,
            rightHip: pulse * 95 * amount,
            leftKnee: pulse * 115 * amount,
            rightKnee: pulse * 115 * amount,
            leftAnkle: pulse * 22 * amount,
            rightAnkle: pulse * 22 * amount,
            leftShoulder: pulse * 55 * amount,
            rightShoulder: pulse * 55 * amount
        }
    if (clip.action === 'lunge')
        return {
            rootHeight: -0.28 * Math.abs(swing) * amount,
            leftHip: swing * 55 * amount,
            rightHip: -swing * 55 * amount,
            leftKnee: Math.abs(swing) * 75 * amount,
            rightKnee: Math.abs(swing) * 75 * amount,
            leftShoulder: -swing * 25 * amount,
            rightShoulder: swing * 25 * amount,
            spine: -Math.abs(swing) * 10 * amount
        }
    if (clip.action === 'punch') {
        const left = Math.max(0, swing) * amount,
            right = Math.max(0, -swing) * amount
        return {
            leftShoulder: 25 + 60 * left,
            rightShoulder: 25 + 60 * right,
            leftElbow: 90 - 80 * left,
            rightElbow: 90 - 80 * right,
            chest: swing * 12 * amount,
            leftKnee: 12,
            rightKnee: 12,
            leftFingers: 60,
            rightFingers: 60
        }
    }
    if (clip.action === 'kick')
        return {
            rightHip: pulse * 85 * amount,
            rightKnee: Math.max(0, swing) * 75 * amount,
            leftShoulder: pulse * 30 * amount,
            rightShoulder: -pulse * 25 * amount,
            spine: pulse * 8 * amount,
            leftKnee: 8
        }
    if (clip.action === 'throw')
        return {
            rightShoulder: (-45 + 145 * pulse) * amount,
            rightElbow: (85 - 72 * pulse) * amount,
            leftShoulder: pulse * 35 * amount,
            chest: swing * 16 * amount,
            spine: -pulse * 15 * amount,
            headX: pulse * 8 * amount
        }
    if (clip.action === 'push' || clip.action === 'pull') {
        const extension = clip.action === 'push' ? pulse : 1 - pulse
        return {
            leftShoulder: (35 + 45 * extension) * amount,
            rightShoulder: (35 + 45 * extension) * amount,
            leftElbow: (95 - 85 * extension) * amount,
            rightElbow: (95 - 85 * extension) * amount,
            spine: (clip.action === 'push' ? -12 : 10) * pulse * amount,
            leftKnee: 10 + pulse * 15,
            rightKnee: 10 + pulse * 15
        }
    }
    if (clip.action === 'dance')
        return {
            leftHip: swing * 22 * amount,
            rightHip: -swing * 22 * amount,
            leftKnee: 12 + Math.max(0, swing) * 28 * amount,
            rightKnee: 12 + Math.max(0, -swing) * 28 * amount,
            leftShoulder: (45 + swing * 40) * amount,
            rightShoulder: (45 - swing * 40) * amount,
            leftElbow: 65,
            rightElbow: 65,
            chest: swing * 15 * amount,
            rootHeight: -0.06 * pulse * amount
        }
    if (clip.action === 'wave_both')
        return {
            leftShoulder: 110 + swing * 15 * amount,
            rightShoulder: 110 - swing * 15 * amount,
            leftElbow: 65,
            rightElbow: 65,
            leftWrist: swing * 30 * amount,
            rightWrist: -swing * 30 * amount,
            chest: swing * 4 * amount
        }
    if (clip.action === 'walk' || clip.action === 'run') {
        const running = clip.action === 'run'
        const phase = t * Math.PI * 2 * (running ? 1.35 : 0.85)
        const swing = Math.sin(phase) * amount
        return {
            leftHip: swing * (running ? 42 : 25),
            rightHip: -swing * (running ? 42 : 25),
            leftKnee: 5 + Math.max(0, -swing) * (running ? 65 : 32),
            rightKnee: 5 + Math.max(0, swing) * (running ? 65 : 32),
            leftShoulder: -swing * (running ? 40 : 22),
            rightShoulder: swing * (running ? 40 : 22),
            leftElbow: running ? 65 : 18,
            rightElbow: running ? 65 : 18,
            spine: running ? -8 : -2,
            chest: Math.sin(phase) * 3 * amount,
            rootHeight: Math.abs(Math.sin(phase)) * (running ? 0.08 : 0.025) * amount
        }
    }
    if (clip.action === 'crouch' || clip.action === 'crouch_cry') {
        const sob = clip.action === 'crouch_cry' ? Math.sin(t * Math.PI * 2 * 0.8) * amount : 0
        return {
            ...presets.crouch,
            rootHeight: -0.68 + sob * 0.005,
            headX: 28 + sob * 3,
            chest: sob * 2,
            leftShoulder: 35 + sob * 3,
            rightShoulder: 35 - sob * 3,
            leftElbow: 120,
            rightElbow: 120,
            leftWrist: -18,
            rightWrist: -18
        }
    }
    if (clip.action === 'sit') return {...presets.sit}
    if (clip.action === 'wave') return {...presets.wave, rightWrist: Math.sin(t * Math.PI * 2 * 0.75) * 24 * amount}
    const slow = Math.sin(t * Math.PI * 2 * 0.35) * amount
    const gesture = (1 - Math.cos(t * Math.PI * 2 * 0.3)) * 0.5 * amount
    if (clip.action === 'nod') return {headX: gesture * 22}
    if (clip.action === 'shake_head') return {headY: slow * 24}
    if (clip.action === 'look_around') return {headY: Math.sin(t * Math.PI * 2 * 0.16) * 48 * amount, chest: slow * 4}
    if (clip.action === 'talk')
        return {
            headX: slow * 5,
            chest: slow * 3,
            rightShoulder: 22 + gesture * 22,
            rightElbow: 58 + slow * 15,
            leftShoulder: 12,
            leftElbow: 25
        }
    if (clip.action === 'bow')
        return {
            spine: -gesture * 40,
            leftHip: gesture * 30,
            rightHip: gesture * 30,
            headX: gesture * 16
        }
    if (clip.action === 'cheer' || clip.action === 'stretch')
        return {
            leftShoulder: 150 + slow * 8,
            rightShoulder: 150 - slow * 8,
            leftElbow: 15,
            rightElbow: 15,
            chest: slow * 3
        }
    const preset = (
        {
            think: 'think',
            phone: 'phone',
            arms_crossed: 'arms-crossed',
            hands_hips: 'hands-hips',
            reach: 'reach',
            kneel: 'kneel-both'
        } as Record<string, string>
    )[clip.action]
    if (preset) return {...presets[preset], ...(clip.action === 'kneel' ? {rootHeight: -0.78} : {}), chest: slow * 1.5}
    const breath = Math.sin(t * Math.PI * 2 * 0.3) * amount
    return {chest: breath * 2, leftShoulder: breath, rightShoulder: -breath, rootHeight: breath * 0.006}
}

function mixPose(from: Record<string, number>, to: Record<string, number>, weight: number): Record<string, number> {
    return Object.fromEntries(
        [...new Set([...Object.keys(from), ...Object.keys(to)])].map((joint) => [
            joint,
            (from[joint] ?? 0) * (1 - weight) + (to[joint] ?? 0) * weight
        ])
    )
}

export function evaluateDirectorActorActions(
    object: DirectorObject,
    clips: DirectorActorActionClip[],
    time: number,
    basePose: Record<string, number>,
    authoredPose?: Record<string, number> | null
): DirectorObject {
    if (object.kind !== 'actor') return object
    const actions = clips.filter((clip) => clip.actorId === object.id)
    const index = actions.findLastIndex((clip) => clip.start <= time)
    if (index < 0) return object
    const clip = actions[index]
    const previous = actions[index - 1]
    const before = previous ? sampleDirectorActorAction(previous, previous.end) : basePose
    const current = sampleDirectorActorAction(clip, time)
    const weight = clip.blendIn > 0 ? smooth((time - clip.start) / clip.blendIn) : 1
    return {...object, pose: {...mixPose(before, current, weight), ...authoredPose}}
}

function editableActor(scene: DirectorSceneData, actorId: string) {
    const actor = scene.objects.find((object) => object.id === actorId && object.kind === 'actor')
    if (!actor) throw new Error(translateGlobal('components.utils.studio.director-actor-actions.bd104869'))
    if (actor.locked) throw new Error(translateGlobal('components.utils.studio.director-actor-actions.47d89a89'))
    return actor
}

export function appendDirectorActorAction(
    scene: DirectorSceneData,
    actorId: string,
    action: DirectorActorAction,
    playhead: number,
    source?: DirectorActorActionClip
): {
    scene: DirectorSceneData
    clip: DirectorActorActionClip
} {
    const actor = editableActor(scene, actorId)
    const actions = scene.timeline?.actionClips ?? []
    const start = frame(
        Math.max(playhead, 0, ...actions.filter((clip) => clip.actorId === actorId).map((clip) => clip.end))
    )
    const end = frame(start + (source ? source.end - source.start : 3))
    const clip: DirectorActorActionClip = {
        id: createId('action'),
        actorId,
        action,
        start,
        end,
        speed: source?.speed ?? 1,
        intensity: source?.intensity ?? 1,
        blendIn: Math.min(source?.blendIn ?? 0.35, end - start),
        ...(action === 'imported'
            ? {
                  motion: source?.motion,
                  assetId: source?.assetId,
                  assetName: source?.assetName
              }
            : {}),
        ...(action === 'pose' ? {pose: {...(source?.pose ?? actor.pose)}} : {})
    }
    const timeline = {
        ...scene.timeline!,
        duration: Math.max(scene.timeline?.duration ?? 10, end),
        actionClips: [...actions, clip],
        laneIds: [...new Set([...(scene.timeline?.laneIds ?? []), `action:${actorId}`])]
    }
    const next = {...scene, timeline}
    timeline.actionClips = validateDirectorActionClips(timeline.actionClips, next)
    return {scene: next, clip}
}

export function updateDirectorActorAction(
    scene: DirectorSceneData,
    id: string,
    patch: Partial<Omit<DirectorActorActionClip, 'id' | 'actorId'>>
): DirectorSceneData {
    const current = scene.timeline?.actionClips?.find((clip) => clip.id === id)
    if (!current) throw new Error(translateGlobal('components.utils.studio.director-actor-actions.b0558aca'))
    editableActor(scene, current.actorId)
    const next = {...current, ...patch, id: current.id, actorId: current.actorId}
    next.start = frame(next.start)
    next.end = frame(next.end)
    next.blendIn = Math.min(next.blendIn, Math.max(0, next.end - next.start))
    if (next.action !== 'pose') delete next.pose
    if (next.action !== 'imported') {
        delete next.motion
        delete next.assetId
        delete next.assetName
    }
    if (!validClip(next)) throw new Error(translateGlobal('components.utils.studio.director-actor-actions.0930e217'))
    const updated = {
        ...scene,
        timeline: {
            ...scene.timeline!,
            duration: Math.max(scene.timeline!.duration, next.end),
            actionClips: scene.timeline!.actionClips!.map((clip) => (clip.id === id ? next : clip))
        }
    }
    updated.timeline.actionClips = validateDirectorActionClips(updated.timeline.actionClips, updated)
    return updated
}

export function removeDirectorActorAction(scene: DirectorSceneData, id: string): DirectorSceneData {
    const clip = scene.timeline?.actionClips?.find((item) => item.id === id)
    if (!clip) return scene
    editableActor(scene, clip.actorId)
    return {
        ...scene,
        timeline: {...scene.timeline!, actionClips: scene.timeline!.actionClips!.filter((item) => item.id !== id)}
    }
}
