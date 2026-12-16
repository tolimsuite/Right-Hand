import type {UserModelListItem} from '@/types/business-api'
import {translate as translateGlobal} from '@/locales'
import {
    buildAspectRatioSelectOptions,
    buildCountSelectOptions,
    buildDurationSelectOptions,
    buildQualitySelectOptions,
    buildVideoCountSelectOptions,
    buildVideoQualitySelectOptions,
    type ModelCapabilitySnapshot,
    parseModelCapability,
    type SelectOption
} from '@/utils/model-capability'

export const FREE_ASPECT_RATIO_VALUES = ['16:9', '9:16', '1:1', '4:3'] as const

export const ASPECT_RATIO_OPTIONS = [
    '1:1',
    '1:2',
    '2:1',
    '9:16',
    '16:9',
    '3:4',
    '4:3',
    '3:2',
    '2:3',
    '4:5',
    '5:4',
    '21:9',
    '9:21'
].map((value) => ({
    value,
    label: value
}))

export function aspectRatioOptions(mode: 'free' | 'flow') {
    return mode === 'flow' ? ASPECT_RATIO_OPTIONS : FREE_ASPECT_RATIO_VALUES.map((value) => ({value, label: value}))
}

export const VIDEO_DURATION_OPTIONS = [3, 5, 8].map((value) => ({
    value,
    get label() {
        return translateGlobal('components.utils.studio.generation-options.276bfdc0', {p0: value})
    }
}))

export const VOICE_OPTIONS = [
    {
        value: 'natural',
        get label() {
            return translateGlobal('components.utils.studio.generation-options.5939ab35')
        }
    },
    {
        value: 'cinematic',
        get label() {
            return translateGlobal('components.utils.studio.generation-options.cabd12cb')
        }
    },
    {
        value: 'light',
        get label() {
            return translateGlobal('components.utils.studio.generation-options.5dd996af')
        }
    }
]

const VIDEO_FALLBACK_SIZES = ['720p', '1080p'] as const

export function resolveParamsPanelOptions(
    mode: 'image' | 'video',
    model?: UserModelListItem | null,
    allowAutomaticDuration = false
): {
    snapshot: ModelCapabilitySnapshot
    ratioOptions: SelectOption<string>[]
    qualityOptions: SelectOption<string>[]
    countOptions: SelectOption<number>[]
    durationOptions: SelectOption<string>[]
    supportsDuration: boolean
} {
    const parsed = parseModelCapability(model, undefined, allowAutomaticDuration)
    const snapshot: ModelCapabilitySnapshot =
        mode === 'video' && !model
            ? {
                  ...parsed,
                  sizeOptions: [...VIDEO_FALLBACK_SIZES],
                  defaultSize: '1080p'
              }
            : parsed

    return {
        snapshot,
        ratioOptions: buildAspectRatioSelectOptions(snapshot),
        qualityOptions:
            mode === 'video' ? buildVideoQualitySelectOptions(snapshot) : buildQualitySelectOptions(snapshot),
        countOptions: mode === 'video' ? buildVideoCountSelectOptions(snapshot) : buildCountSelectOptions(snapshot),
        durationOptions: buildDurationSelectOptions(snapshot),
        supportsDuration: mode === 'video' && snapshot.supportsDuration && snapshot.durationOptions.length > 0
    }
}
