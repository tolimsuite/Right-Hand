import {translate as translateGlobal} from '@/locales'
import type {EmotionFace} from '@/types'

export const EMOTION_LABEL_KEYS = [
    [
        'components.utils.studio.emotion-grid.9cad61bc',
        'components.utils.studio.emotion-grid.74240d71',
        'components.utils.studio.emotion-grid.0f46ecd2',
        'components.utils.studio.emotion-grid.b6ca1c08',
        'components.utils.studio.emotion-grid.41b27e20'
    ],
    [
        'components.utils.studio.emotion-grid.e4191e94',
        'components.utils.studio.emotion-grid.445acecf',
        'components.utils.studio.emotion-grid.3b92d43a',
        'components.utils.studio.emotion-grid.cc0e3323',
        'components.utils.studio.emotion-grid.8e678a21'
    ],
    [
        'components.utils.studio.emotion-grid.9448dfca',
        'components.utils.studio.emotion-grid.877da207',
        'components.utils.studio.emotion-grid.0d526f57',
        'components.utils.studio.emotion-grid.b365fade',
        'components.utils.studio.emotion-grid.7da9928d'
    ],
    [
        'components.utils.studio.emotion-grid.f715b3aa',
        'components.utils.studio.emotion-grid.5ef9cc89',
        'components.utils.studio.emotion-grid.89e59c05',
        'components.utils.studio.emotion-grid.7ad58aa0',
        'components.utils.studio.emotion-grid.efb2ce6b'
    ],
    [
        'components.utils.studio.emotion-grid.d987a486',
        'components.utils.studio.emotion-grid.a2d9b33a',
        'components.utils.studio.emotion-grid.ac75c71f',
        'components.utils.studio.emotion-grid.4153000c',
        'components.utils.studio.emotion-grid.7f372374'
    ]
] as const

export function emotionGridLabels(): string[][] {
    return EMOTION_LABEL_KEYS.map((row) => row.map((key) => translateGlobal(key)))
}

const clamp = (v: number) => Math.max(-1, Math.min(1, Number.isFinite(v) ? v : 0))

export function emotionGridPoint(affinity: number, arousal: number) {
    const column = Math.round((clamp(affinity) + 1) * 2)
    const row = Math.round((1 - clamp(arousal)) * 2)
    return {
        column,
        row,
        affinity: column / 2 - 1,
        arousal: 1 - row / 2,
        get label() {
            return translateGlobal(EMOTION_LABEL_KEYS[row][column])
        }
    }
}

export function buildEmotionPrompt(face: EmotionFace): string {
    const point = emotionGridPoint(face.affinity, face.arousal)
    const {x, y, w, h} = face.rect
    const percent = (v: number) => `${(v * 100).toFixed(1)}%`
    return translateGlobal('components.utils.studio.emotion-grid.b1285757', {
        p0: point.label,
        p1: percent(x),
        p2: percent(y),
        p3: percent(w),
        p4: percent(h),
        p5: point.affinity,
        p6: point.arousal
    })
}
