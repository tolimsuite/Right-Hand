import {translate as translateGlobal} from '@/locales'
import {localeMessageValues} from '@/locales/locale-values'
import type {UserModelListItem} from '@/types/business-api'
import type {UserGenerationReference} from '@/types/generation-api'
import {resolveCapabilityRecord} from '@/utils/model-capability'
import {canvasVideoCapabilityLabel} from './canvas-generation-models'
import type {CanvasGenerationReferenceCandidate} from './canvas-generation'

export class CanvasGenerationInputError extends Error {}

type Capability = Record<string, unknown>

interface ReferenceContext {
    mode: string
    sources: Capability[]
    inputs: {media: string; role: UserGenerationReference['role']}[]
}

type ReferenceRule = (context: ReferenceContext) => string | undefined

const MODE_LABEL_KEYS: Record<string, string> = {
    image_to_video: 'components.utils.studio.canvas.model.input.validation.b562915a',
    last_frame_to_video: 'components.utils.studio.canvas.model.input.validation.f38a87a5',
    image_to_image: 'components.utils.studio.canvas.model.input.validation.e58cf130',
    text_to_image: 'components.utils.studio.canvas.model.input.validation.e2925727'
}

function modeLabel(code: string): string | undefined {
    const key = MODE_LABEL_KEYS[code]
    return key ? translateGlobal(key) : undefined
}

function limits(sources: Capability[], field: string): number[] {
    return sources
        .map((source) => source[field])
        .filter((n): n is number => typeof n === 'number' && Number.isInteger(n) && n >= 0)
}

const referenceCounts: ReferenceRule = ({inputs, sources, mode}) => {
    const counts = {IMAGE: 0, VIDEO: 0, AUDIO: 0}
    for (const {media} of inputs) {
        if (media === 'IMAGE' || media === 'VIDEO' || media === 'AUDIO') counts[media]++
    }
    const maximums = [
        [
            'maxReferenceImages',
            counts.IMAGE,
            translateGlobal('components.utils.studio.canvas.model.input.validation.044b17cd'),
            translateGlobal('components.utils.studio.canvas.model.input.validation.78a9c81d')
        ],
        [
            'maxReferenceVideos',
            counts.VIDEO,
            translateGlobal('components.utils.studio.canvas.model.input.validation.5035bce6'),
            translateGlobal('components.utils.studio.canvas.model.input.validation.8b0cb652')
        ],
        [
            'maxReferenceAudios',
            counts.AUDIO,
            translateGlobal('components.utils.studio.canvas.model.input.validation.af088f31'),
            translateGlobal('components.utils.studio.canvas.model.input.validation.8b0cb652')
        ],
        [
            'maxReferenceMaterials',
            counts.IMAGE + counts.VIDEO + counts.AUDIO,
            translateGlobal('components.utils.studio.canvas.model.input.validation.b7a3ff19'),
            translateGlobal('components.utils.studio.canvas.model.input.validation.8b0cb652')
        ]
    ] as const
    for (const [field, count, label, unit] of maximums) {
        const max = Math.min(...limits(sources, field))
        if (count > max)
            return max === 0
                ? translateGlobal('components.utils.studio.canvas.model.input.validation.70690170', {
                      p0: mode ?? '',
                      p1: label ?? ''
                  })
                : translateGlobal('components.utils.studio.canvas.model.input.validation.3b528ec4', {
                      p0: mode ?? '',
                      p1: max ?? '',
                      p2: unit ?? '',
                      p3: label ?? '',
                      p4: count ?? '',
                      p5: unit ?? ''
                  })
    }
    const minimum = Math.max(...limits(sources, 'minReferenceImages'))
    if (counts.IMAGE < minimum)
        return translateGlobal('components.utils.studio.canvas.model.input.validation.c17ff995', {
            p0: mode ?? '',
            p1: minimum ?? '',
            p2: counts.IMAGE ?? ''
        })
}

const MEDIA_LABEL_KEYS: Record<string, string> = {
    image: 'components.utils.studio.canvas.model.input.validation.044b17cd',
    video: 'components.utils.studio.canvas.model.input.validation.5035bce6',
    audio: 'components.utils.studio.canvas.model.input.validation.af088f31',
    firstframe: 'components.utils.studio.canvas.model.input.validation.d4fc35fa',
    lastframe: 'components.utils.studio.canvas.model.input.validation.2416d173'
}

function inputName(input: string) {
    const name = input.trim().toLowerCase().replace(/[_-]/g, '')
    if (/^start(frame|image)$/.test(name)) return 'firstframe'
    if (/^end(frame|image)$/.test(name)) return 'lastframe'
    return name.replace(/^(?:reference)?(image|video|audio)s?$/, '$1')
}

const referenceTypes: ReferenceRule = ({inputs, sources, mode}) => {
    for (const {media, role} of inputs) {
        const frame = role === 'FIRST_FRAME' || role === 'LAST_FRAME'
        const name = inputName(frame ? role : media)
        const mediaLabelKey = MEDIA_LABEL_KEYS[name]
        if (!mediaLabelKey) continue
        const mediaLabel = translateGlobal(mediaLabelKey)
        for (const source of sources) {
            const allowed = Array.isArray(source.allowedInputs)
                ? source.allowedInputs.filter((v): v is string => typeof v === 'string').map(inputName)
                : []
            if (
                (name === 'video' && source.supportsVideoInput === false) ||
                (name === 'audio' && source.supportsReferenceAudio === false) ||
                (allowed.length > 0 && !allowed.includes(name) && !(frame && allowed.includes('image')))
            ) {
                return translateGlobal('components.utils.studio.canvas.model.input.validation.6f3cd16b', {
                    p0: mode ?? '',
                    p1: mediaLabel ?? ''
                })
            }
        }
    }
}

const referenceRules: ReferenceRule[] = [referenceCounts, referenceTypes]

export function validateCanvasGenerationReferenceLimits(
    model: UserModelListItem | undefined,
    code: string,
    references: UserGenerationReference[],
    candidates: CanvasGenerationReferenceCandidate[]
) {
    if (!model) return
    const capability = resolveCapabilityRecord(model)
    const option = model.availableCapabilities?.find((item) => item.code === code)
    const modeCode = option?.generateMode || code
    const scene = modeCode.replace(/_([a-z])/g, (_, letter: string) => letter.toUpperCase())
    const sceneRule = (capability.sceneRules as Record<string, Capability> | undefined)?.[scene]
    const defaultCode = model.capabilityCode || model.generateMode
    const sources = [
        !defaultCode || defaultCode === code ? capability : undefined,
        sceneRule,
        option?.presentation
    ].filter((source): source is Capability => source != null)
    const label = modeLabel(modeCode) ?? canvasVideoCapabilityLabel(modeCode, option?.label)
    const modeSuffixes = localeMessageValues('components.utils.studio.canvas.model.input.validation.mode_suffix')
    const hasModeSuffix = modeSuffixes.some((suffix) => label.toLowerCase().endsWith(suffix.toLowerCase()))
    const mode =
        !label || label === modeCode
            ? translateGlobal('components.utils.studio.canvas.model.input.validation.ca225a43')
            : hasModeSuffix
              ? label
              : translateGlobal('components.utils.studio.canvas.model.input.validation.b1832c7c', {p0: label})
    const media = new Map(candidates.map((item) => [item.resourceId, item.mediaType]))
    const inputs = references.map((ref) => ({media: media.get(ref.resourceId) ?? '', role: ref.role}))
    for (const rule of referenceRules) {
        const message = rule({mode, sources, inputs})
        if (message) throw new CanvasGenerationInputError(message)
    }
}

export function canvasModelPromptPolicy(model: UserModelListItem | null | undefined, code?: string | null) {
    const presentation = model?.availableCapabilities?.find((option) => option.code === code)?.presentation
    const acceptsText = (presentation?.supportsTextInput ?? model?.supportsTextInput) !== false
    const optional =
        !acceptsText || (presentation?.promptOptional ?? resolveCapabilityRecord(model).promptOptional) === true
    return {acceptsText, optional}
}
