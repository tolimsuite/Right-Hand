import {translate as translateGlobal} from '@/locales'
import type {UserModelListItem} from '@/types/business-api'
import type {CanvasNode} from '@/types'
import type {ModelParameter} from '@/types/model-parameters'
import {parseModelCapability, resolveCapabilityRecord, resolveFixedImageSizeSelection} from '@/utils/model-capability'
import {cameraMarkParameters, promptForModel} from './camera-mark'

function optionalText(value: string | undefined): string | undefined {
    return value?.trim() || undefined
}

export function imageOutputOptions(model?: UserModelListItem | null): ModelParameter[] {
    return (model?.parameterSchema?.find((parameter) => parameter.name === 'options')?.properties ?? []).filter(
        (parameter) => ['background', 'output_format', 'watermark'].includes(parameter.name)
    )
}

export function canvasImageParameters(node: CanvasNode, model?: UserModelListItem | null) {
    const options = node.data.generationOptions ?? {}
    const supportsSizePreset = model?.supportsSizePreset ?? resolveCapabilityRecord(model).supportsSizePreset
    const selectedQuality = optionalText(options.quality)
    const fixed =
        model &&
        supportsSizePreset !== false &&
        (!selectedQuality || /^(?:auto|\d+[kp]|\d+\s*[x×*]\s*\d+)$/i.test(selectedQuality))
            ? resolveFixedImageSizeSelection(parseModelCapability(model), options)
            : undefined
    const quality = fixed?.quality ?? selectedQuality
    const outputOptions = imageOutputOptions(model)
    const customSize =
        outputOptions.length && resolveCapabilityRecord(model).allowCustomWH
            ? optionalText(options.imageCustomSize)
            : undefined
    const size =
        customSize ??
        (supportsSizePreset === false
            ? undefined
            : quality && /^\d+(?:\.\d+)?k$/i.test(quality)
              ? quality.toUpperCase()
              : quality)
    return {
        size,
        expectedImageCount: options.count ?? 1,
        aspectRatio: customSize ? undefined : (fixed?.aspectRatio ?? optionalText(options.aspectRatio)),
        styleId: optionalText(options.styleId),
        outputParameters: outputOptions.map(({name}): [string, string | boolean | undefined] => [
            name,
            options.imageParameters?.[name]
        ])
    }
}

export function canvasImagePrompt(node: CanvasNode, prompt: string): string {
    const options = node.data.generationOptions
    const style = optionalText(options?.stylePrompt)
    if ((options?.styleId || options?.styleName) && !style) {
        throw new Error(translateGlobal('components.utils.studio.canvas.generation.parameters.adbd6b07'))
    }
    const text = promptForModel(prompt)
    return style
        ? [text, translateGlobal('components.utils.studio.canvas.generation.parameters.84fdeee1', {p0: style ?? ''})]
              .filter(Boolean)
              .join('\n')
        : text
}

function declaresVideoOption(parameters: ModelParameter[] | null | undefined, name: string): boolean {
    return Boolean(
        parameters?.some(
            (parameter) =>
                parameter.name === name ||
                ((parameter.name === 'options' || parameter.name === 'parameters') &&
                    parameter.properties?.some((option) => option.name === name))
        )
    )
}

export function canvasVideoParameters(node: CanvasNode, prompt: string, model?: UserModelListItem | null) {
    const options = node.data.generationOptions ?? {}
    const camera = cameraMarkParameters(prompt)
    const parameters = Object.fromEntries(
        Object.entries({
            resolution: optionalText(options.quality),
            motion:
                !model || declaresVideoOption(model.parameterSchema, 'motion')
                    ? camera.motion || optionalText(options.motion)
                    : undefined,
            shootingTechnique:
                !model || declaresVideoOption(model.parameterSchema, 'shootingTechnique')
                    ? camera.shootingTechnique || optionalText(options.shootingTechnique)
                    : undefined
        }).filter(([, value]) => value !== undefined)
    )
    return {
        prompt: canvasImagePrompt(node, prompt),
        durationSeconds: model?.supportsDuration === false ? undefined : options.duration,
        aspectRatio: optionalText(options.aspectRatio),
        ...(typeof options.audioEnabled === 'boolean' ? {audio: options.audioEnabled} : {}),
        parameters: Object.keys(parameters).length ? parameters : undefined
    }
}
