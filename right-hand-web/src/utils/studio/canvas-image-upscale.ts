import {translate as translateGlobal} from '@/locales'
import type {UserModelListItem} from '@/types/business-api'
import type {ImageHdScale} from '@/types'
import {findModelCapability, modelForCapability} from '@/utils/model-capability'
import {allowedParameterOptions, modelParameterConstraints} from '@/utils/model-parameter-constraints'
import {HD_SCALES} from './image-ai-tools'

const FACTOR_PATHS = ['options.parameters.upscale_factor', 'options.upscale_factor']

function upscaleContract(model: UserModelListItem) {
    const projected = modelForCapability(model, 'image_upscale')!
    const constraints = modelParameterConstraints(projected)
    const factorPath = FACTOR_PATHS.find((path) => constraints.has(path))
    return {projected, constraints, factorPath}
}

export function canvasImageUpscaleScales(model: UserModelListItem): ImageHdScale[] {
    const {constraints, factorPath} = upscaleContract(model)
    return allowedParameterOptions(HD_SCALES, factorPath ? constraints.get(factorPath) : undefined)
}

export function canvasImageUpscaleSettings(
    model: UserModelListItem,
    width: number,
    height: number,
    scale: ImageHdScale
) {
    if (!canvasImageUpscaleScales(model).includes(scale))
        throw new Error(translateGlobal('components.utils.studio.canvas.image.upscale.0d06b857'))
    const {projected, factorPath} = upscaleContract(model)
    const presentation = findModelCapability(model, 'image_upscale')?.presentation
    const supportsText = presentation?.supportsTextInput ?? projected.supportsTextInput
    const prompt =
        supportsText === false || projected.capability?.promptOptional === true
            ? ''
            : translateGlobal('components.utils.studio.canvas.image.upscale.2fddc58a', {p0: scale ?? ''})
    const parameters =
        factorPath === 'options.parameters.upscale_factor'
            ? {parameters: {upscale_factor: scale}}
            : factorPath
              ? {upscale_factor: scale}
              : undefined
    const hasSize = projected.parameterSchema?.some((parameter) => parameter.name === 'size')
    return {
        prompt,
        ...(!factorPath || hasSize ? {size: `${width * scale}x${height * scale}`} : {}),
        ...(parameters ? {parameters} : {})
    }
}
