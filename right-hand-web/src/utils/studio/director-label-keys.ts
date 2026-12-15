import type {DirectorPropShape} from '@/types'
import {localeMessage} from '@/locales/locale-values'
import {DIRECTOR_ACTOR_BODY_PRESET_IDS} from './director-compatibility'

function zhText(key: string): string {
    return localeMessage('zh-CN', key)
}

export const DIRECTOR_PROP_SHAPE_LABEL_KEYS: Record<DirectorPropShape, string> = {
    box: 'components.studio.director.director.label.keys.d9bf71d0',
    sphere: 'components.studio.director.director.label.keys.64218ac9',
    cylinder: 'components.studio.director.director.label.keys.9c352395',
    torus: 'components.studio.director.director.label.keys.08d66a44',
    cone: 'components.studio.director.director.label.keys.2cc5c214',
    pyramid: 'components.studio.director.director.label.keys.5dd3651c',
    capsule: 'components.studio.director.director.label.keys.c20bbe6a'
}

export const DIRECTOR_JOINT_GROUP_LABEL_KEYS: Record<string, string> = {
    neck: 'components.studio.director.director.label.keys.1eab1331',
    leftShoulder: 'components.studio.director.director.label.keys.9468ea0c',
    rightShoulder: 'components.studio.director.director.label.keys.7e93b159',
    leftHip: 'components.studio.director.director.label.keys.ca18a517'
}

export const DIRECTOR_JOINT_LABEL_KEYS: Record<string, string> = {
    neck: 'components.studio.director.director.label.keys.d3296da6',
    headX: 'components.studio.director.director.label.keys.4ee1445c',
    headY: 'components.studio.director.director.label.keys.60ca6551',
    spine: 'components.studio.director.director.label.keys.28576b3b',
    chest: 'components.studio.director.director.label.keys.9ffafb29',
    leftShoulder: 'components.studio.director.director.label.keys.00fb7955',
    leftElbow: 'components.studio.director.director.label.keys.970e2ed7',
    leftWrist: 'components.studio.director.director.label.keys.14bec1ee',
    leftThumb: 'components.studio.director.director.label.keys.10c25608',
    leftFingers: 'components.studio.director.director.label.keys.e7e1a6d9',
    rightShoulder: 'components.studio.director.director.label.keys.8253375d',
    rightElbow: 'components.studio.director.director.label.keys.3cf8cda1',
    rightWrist: 'components.studio.director.director.label.keys.93a03a7d',
    rightThumb: 'components.studio.director.director.label.keys.b92b5aff',
    rightFingers: 'components.studio.director.director.label.keys.6fd7b4df',
    leftHip: 'components.studio.director.director.label.keys.9c459c36',
    leftKnee: 'components.studio.director.director.label.keys.d5b141a3',
    leftAnkle: 'components.studio.director.director.label.keys.1b39151a',
    rightHip: 'components.studio.director.director.label.keys.486ae802',
    rightKnee: 'components.studio.director.director.label.keys.ddf69de7',
    rightAnkle: 'components.studio.director.director.label.keys.be5fb9ef'
}

export const DIRECTOR_ASPECT_RATIO_LABEL_KEYS: Record<string, string> = {
    adaptive: 'components.studio.director.director.label.keys.468a17c0'
}

const DIRECTOR_CAMERA_PRESET_LABEL_KEYS_INTERNAL = [
    'components.studio.director.director.sidebar.dcb5dd8b',
    'components.studio.director.director.label.keys.430f6dbc',
    'components.studio.director.director.label.keys.0e88cec9',
    'components.studio.director.director.label.keys.0276ad4d',
    'components.studio.director.director.label.keys.9819c4d2',
    'components.studio.director.director.label.keys.5b359022',
    'components.studio.director.director.label.keys.c7e6b6d7',
    'components.studio.director.director.label.keys.57b147e8',
    'components.studio.director.director.label.keys.8f4a7e38',
    'components.studio.director.director.label.keys.ab06b235',
    'components.studio.director.director.label.keys.f291521a',
    'components.studio.director.director.label.keys.14b9b98f',
    'components.studio.director.director.label.keys.456713ea',
    'components.studio.director.director.label.keys.b5cd2e7a',
] as const

export const DIRECTOR_CAMERA_PRESET_LABEL_KEYS: Record<string, string> = Object.fromEntries(
    DIRECTOR_CAMERA_PRESET_LABEL_KEYS_INTERNAL.map((key) => [zhText(key), key])
)

const DIRECTOR_ACTOR_PRESET_LABEL_KEYS = [
    'components.studio.director.director.sidebar.0917b2d4',
    'components.studio.director.director.sidebar.8c58187f',
    'components.studio.director.director.sidebar.78caa41b',
    'components.studio.director.director.sidebar.35f02e88',
    'components.studio.director.director.sidebar.07958701',
    'components.studio.director.director.sidebar.d3f38ea8',
    'components.studio.director.director.sidebar.54f0640a',
    'components.studio.director.director.sidebar.54ff2c2f',
] as const

export const DIRECTOR_ACTOR_PRESET_TEMPLATES = DIRECTOR_ACTOR_PRESET_LABEL_KEYS.map((labelKey) => ({
    preset: zhText(labelKey),
    labelKey
}))

export const DIRECTOR_ACTOR_BODY_PRESET_OPTIONS = [
    {
        value: DIRECTOR_ACTOR_BODY_PRESET_IDS.standard,
        labelKey: 'components.studio.director.director.previz.inspector.0927fbe4'
    },
    {
        value: DIRECTOR_ACTOR_BODY_PRESET_IDS.stout,
        labelKey: 'components.studio.director.director.previz.inspector.54f0640a'
    },
    {
        value: DIRECTOR_ACTOR_BODY_PRESET_IDS.slim,
        labelKey: 'components.studio.director.director.previz.inspector.35f02e88'
    }
] as const

export const DIRECTOR_CROWD_LABEL_KEY = 'components.studio.director.director.label.keys.33b29751'