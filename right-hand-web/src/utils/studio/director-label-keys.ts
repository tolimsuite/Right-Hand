import type {DirectorPropShape} from '@/types'
import {
    DIRECTOR_ACTOR_BODY_PRESET_IDS,
    DIRECTOR_CURRENT_VIEW_PRESET_ID,
    DIRECTOR_FRONT_PANORAMA_PRESET_ID
} from './director-compatibility'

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

export const DIRECTOR_CAMERA_PRESET_LABEL_KEYS: Record<string, string> = {
    [DIRECTOR_CURRENT_VIEW_PRESET_ID]: 'components.studio.director.director.sidebar.dcb5dd8b',
    正面中景: 'components.studio.director.director.label.keys.430f6dbc',
    正面特写: 'components.studio.director.director.label.keys.0e88cec9',
    [DIRECTOR_FRONT_PANORAMA_PRESET_ID]: 'components.studio.director.director.label.keys.0276ad4d',
    侧面跟拍: 'components.studio.director.director.label.keys.9819c4d2',
    侧面近景: 'components.studio.director.director.label.keys.5b359022',
    背面中景: 'components.studio.director.director.label.keys.c7e6b6d7',
    背面全景: 'components.studio.director.director.label.keys.57b147e8',
    '45° 斜拍': 'components.studio.director.director.label.keys.8f4a7e38',
    低角度仰拍: 'components.studio.director.director.label.keys.ab06b235',
    低角度广角: 'components.studio.director.director.label.keys.f291521a',
    过肩镜头: 'components.studio.director.director.label.keys.14b9b98f',
    主观镜头: 'components.studio.director.director.label.keys.456713ea',
    荷兰角: 'components.studio.director.director.label.keys.b5cd2e7a'
}

export const DIRECTOR_ACTOR_PRESET_TEMPLATES = [
    {preset: '标准男性', labelKey: 'components.studio.director.director.sidebar.0917b2d4'},
    {preset: '标准女性', labelKey: 'components.studio.director.director.sidebar.8c58187f'},
    {preset: '健硕', labelKey: 'components.studio.director.director.sidebar.78caa41b'},
    {preset: '纤细', labelKey: 'components.studio.director.director.sidebar.35f02e88'},
    {preset: '少年', labelKey: 'components.studio.director.director.sidebar.07958701'},
    {preset: '儿童', labelKey: 'components.studio.director.director.sidebar.d3f38ea8'},
    {preset: '宽厚', labelKey: 'components.studio.director.director.sidebar.54f0640a'},
    {preset: '二头身', labelKey: 'components.studio.director.director.sidebar.54ff2c2f'}
] as const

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
