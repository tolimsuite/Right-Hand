import enUS from '@/locales/en-US/en-US'
import zhCN from '@/locales/zh-CN/zh-CN'

export interface SettingSelectOption {
    key: string
    value: string
    label?: string
    image?: string
    description?: string
}

export const PROMPT_LABEL_KEYS = {
    none: 'components.supporting.prompt_labels.none',
    itemFallback: 'components.supporting.prompt_labels.item_fallback'
} as const

export const NONE: SettingSelectOption = {
    key: 'none',
    value: (zhCN as Record<string, string>)[PROMPT_LABEL_KEYS.none],
    image: ''
}

export const PROMPT_TYPE = {
    style: 'style',
    composition: 'composition',
    shot_size: 'shot_size',
    camera_angle: 'camera_angle',
    focal_length: 'focal_length',
    color_tone: 'color_tone',
    lighting: 'lighting',
    exposure_blur: 'exposure_blur',
    camera_movement: 'camera_movement',
    shooting_technique: 'shooting_technique'
} as const

const PROMPT_LABEL_OPTION_KEYS: Record<string, readonly string[]> = {
    [PROMPT_TYPE.composition]: [
        'none',
        'rule_of_thirds',
        'centered',
        'diagonal',
        'framing',
        'leading_lines',
        'symmetrical',
        'golden_ratio',
        'triangular'
    ],
    [PROMPT_TYPE.shot_size]: [
        'none',
        'extreme_close_up',
        'close_up',
        'medium_close_up',
        'medium_shot',
        'medium_full',
        'full_shot',
        'long_shot',
        'extreme_long_shot'
    ],
    [PROMPT_TYPE.camera_angle]: [
        'none',
        'eye_level',
        'high_angle',
        'low_angle',
        'bird_eye',
        'worm_eye',
        'over_shoulder',
        'side_shot',
        'dutch_angle',
        'third_person'
    ],
    [PROMPT_TYPE.focal_length]: [
        'none',
        'fish_eye',
        'wide',
        'standard',
        'portrait',
        'telephoto',
        'super_telephoto',
        'macro',
        'zoom'
    ],
    [PROMPT_TYPE.color_tone]: [
        'none',
        'warm',
        'cool',
        'neutral',
        'high_saturation',
        'low_saturation',
        'monochrome',
        'complementary',
        'analogous'
    ],
    [PROMPT_TYPE.lighting]: [
        'none',
        'natural',
        'soft',
        'hard',
        'backlight',
        'side_light',
        'rim_light',
        'dramatic',
        'golden_hour'
    ],
    [PROMPT_TYPE.exposure_blur]: [
        'none',
        'long_exposure',
        'multiple_exposure',
        'macro',
        'tilt_shift',
        'high_speed',
        'shallow_dof',
        'reflection',
        'silhouette'
    ],
    [PROMPT_TYPE.camera_movement]: [
        'none',
        'fixed',
        'follow',
        'orbit',
        'zoom_in',
        'zoom_out',
        'pan_left',
        'pan_right',
        'tilt_up',
        'tilt_down',
        'dolly_in',
        'dolly_out'
    ],
    [PROMPT_TYPE.shooting_technique]: [
        'none',
        'hitchcock_zoom',
        'time_lapse',
        'quick_push',
        'quick_pull',
        'whip_pan',
        'bullet_time',
        'fpv',
        'macro',
        'first_person',
        'slow_motion',
        'probe',
        'dutch_roll'
    ]
}

function promptLabelKey(promptType: string, key: string): string | undefined {
    if (!PROMPT_LABEL_OPTION_KEYS[promptType]?.includes(key)) return undefined
    return key === 'none' ? PROMPT_LABEL_KEYS.none : `components.supporting.prompt_labels.${promptType}.${key}`
}

export function legacyLabelForKey(promptType: string, key: string): string | undefined {
    const translationKey = promptLabelKey(promptType, key)
    return translationKey ? (zhCN as Record<string, string>)[translationKey] : undefined
}

export function legacyLabelTranslationKey(promptType: string, key: string): string | undefined {
    return promptLabelKey(promptType, key)
}

const PROMPT_LABEL_KEY_BY_TEXT = new Map<string, string>()
for (const [promptType, keys] of Object.entries(PROMPT_LABEL_OPTION_KEYS)) {
    for (const key of keys) {
        const translationKey = promptLabelKey(promptType, key)
        if (!translationKey) continue
        for (const dictionary of [zhCN, enUS] as Record<string, string>[]) {
            const label = dictionary[translationKey]
            if (label && !PROMPT_LABEL_KEY_BY_TEXT.has(label)) {
                PROMPT_LABEL_KEY_BY_TEXT.set(label, translationKey)
            }
        }
    }
}

export function localizePromptLabel(value: string, translate: (key: string) => string): string {
    const key = PROMPT_LABEL_KEY_BY_TEXT.get(value)
    return key ? translate(key) : value
}

export function promptOptionLabel(option: SettingSelectOption, translate: (key: string) => string): string {
    const localized = localizePromptLabel(option.value, translate)
    return localized !== option.value ? localized : option.label || option.value
}
