import {translate as translateGlobal} from '@/locales'
import type {UserModelListItem} from '@/types/business-api'
import {coerceVideoGenerationSettings, parseModelCapability} from '@/utils/model-capability'

export interface VideoGenerationRequestSettings {
    durationSeconds?: number
    aspectRatio?: string
    options: {resolution?: string}
}

export function resolveVideoGenerationRequestSettings(
    value: {quality?: string; duration?: number; aspectRatio?: string},
    model: UserModelListItem
): VideoGenerationRequestSettings {
    const snapshot = parseModelCapability(
        model,
        {
            durationSeconds: value.duration,
            aspectRatio: value.aspectRatio,
            options: {resolution: value.quality}
        },
        true
    )
    const settings = coerceVideoGenerationSettings(
        {
            quality: value.quality ?? '',
            duration: String(value.duration ?? snapshot.defaultDurationSeconds),
            aspectRatio: value.aspectRatio ?? '',
            count: 1,
            audio: 'silent'
        },
        snapshot
    )
    if (!snapshot.sizeOptions.length)
        throw new Error(translateGlobal('components.supporting.utils.video.generation.request.5bb50cb4'))
    if (model.supportsDuration !== false && !snapshot.durationOptions.length)
        throw new Error(translateGlobal('components.supporting.utils.video.generation.request.fe8eb393'))
    return {
        ...(snapshot.supportsDuration ? {durationSeconds: Number(settings.duration)} : {}),
        ...(snapshot.aspectRatioOptions.length ? {aspectRatio: settings.aspectRatio} : {}),
        options: {resolution: settings.quality}
    }
}
