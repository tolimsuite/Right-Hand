import {PROMPT_TYPE} from '@/hooks/use-prompt-dictionary'
import {localeMessageValues} from '@/locales/locale-values'
import {promptPlaceholderTokenRegex} from './storyboard-prompt-protocol'
import {
    findParamGroup,
    findParamOptionByTag,
    PARAM_TYPE_ORDER,
    type PromptParamGroup,
    type PromptParamOption,
    type PromptParamRefValue,
    type PromptParamType,
    selectionToParamRef,
    stripAt
} from './storyboard-prompt-param-core'

export * from './storyboard-prompt-param-core'

const SECTION_KEYS = {
    compositionLong: 'components.supporting.utils.storyboard.prompt.sections.composition_long',
    compositionShort: 'components.supporting.utils.storyboard.prompt.sections.composition_short',
    shotSize: 'components.supporting.utils.storyboard.prompt.sections.shot_size',
    cameraAngleLong: 'components.supporting.utils.storyboard.prompt.sections.camera_angle_long',
    cameraAngleShort: 'components.supporting.utils.storyboard.prompt.sections.camera_angle_short',
    focalLengthLong: 'components.supporting.utils.storyboard.prompt.sections.focal_length_long',
    focalLengthShort: 'components.supporting.utils.storyboard.prompt.sections.focal_length_short',
    colorToneLong: 'components.supporting.utils.storyboard.prompt.sections.color_tone_long',
    colorToneShort: 'components.supporting.utils.storyboard.prompt.sections.color_tone_short',
    lighting: 'components.supporting.utils.storyboard.prompt.sections.lighting',
    exposureBlurLong: 'components.supporting.utils.storyboard.prompt.sections.exposure_blur_long',
    exposureBlurShort: 'components.supporting.utils.storyboard.prompt.sections.exposure_blur_short',
    imageDescription: 'components.supporting.utils.storyboard.prompt.sections.image_description',
    characterPerformance: 'components.supporting.utils.storyboard.prompt.sections.character_performance',
    visualStyle: 'components.supporting.utils.storyboard.prompt.sections.visual_style',
    cameraMovement: 'components.supporting.utils.storyboard.prompt.sections.camera_movement',
    specialShootingTechnique: 'components.supporting.utils.storyboard.prompt.sections.special_shooting_technique',
    shootingTechniqueShort: 'components.supporting.utils.storyboard.prompt.sections.shooting_technique_short'
} as const

function sectionLabels(...keys: string[]): string[] {
    return Array.from(new Set(keys.flatMap(localeMessageValues)))
}

type LabeledFieldDef = { paramType: PromptParamType; labels: string[] }

const IMAGE_LABELED_FIELD_DEFS: LabeledFieldDef[] = [
    {paramType: PROMPT_TYPE.composition, labels: sectionLabels(SECTION_KEYS.compositionLong, SECTION_KEYS.compositionShort)},
    {paramType: PROMPT_TYPE.shot_size, labels: sectionLabels(SECTION_KEYS.shotSize)},
    {paramType: PROMPT_TYPE.camera_angle, labels: sectionLabels(SECTION_KEYS.cameraAngleLong, SECTION_KEYS.cameraAngleShort)},
    {paramType: PROMPT_TYPE.focal_length, labels: sectionLabels(SECTION_KEYS.focalLengthLong, SECTION_KEYS.focalLengthShort)},
    {paramType: PROMPT_TYPE.color_tone, labels: sectionLabels(SECTION_KEYS.colorToneLong, SECTION_KEYS.colorToneShort)},
    {paramType: PROMPT_TYPE.lighting, labels: sectionLabels(SECTION_KEYS.lighting)},
    {paramType: PROMPT_TYPE.exposure_blur, labels: sectionLabels(SECTION_KEYS.exposureBlurLong, SECTION_KEYS.exposureBlurShort)}
]

const IMAGE_SECTION_STOP_LABELS = sectionLabels(
    SECTION_KEYS.imageDescription,
    SECTION_KEYS.characterPerformance,
    SECTION_KEYS.visualStyle,
    SECTION_KEYS.compositionLong,
    SECTION_KEYS.compositionShort,
    SECTION_KEYS.shotSize,
    SECTION_KEYS.cameraAngleLong,
    SECTION_KEYS.cameraAngleShort,
    SECTION_KEYS.focalLengthLong,
    SECTION_KEYS.focalLengthShort,
    SECTION_KEYS.colorToneLong,
    SECTION_KEYS.colorToneShort,
    SECTION_KEYS.lighting,
    SECTION_KEYS.exposureBlurLong,
    SECTION_KEYS.exposureBlurShort,
    SECTION_KEYS.cameraMovement,
    SECTION_KEYS.specialShootingTechnique,
    SECTION_KEYS.shootingTechniqueShort
)

const VIDEO_LABELED_FIELD_DEFS: LabeledFieldDef[] = [
    {paramType: PROMPT_TYPE.camera_movement, labels: sectionLabels(SECTION_KEYS.cameraMovement)},
    {paramType: PROMPT_TYPE.shooting_technique, labels: sectionLabels(SECTION_KEYS.specialShootingTechnique, SECTION_KEYS.shootingTechniqueShort)}
]

const VIDEO_SECTION_STOP_LABELS = sectionLabels(
    SECTION_KEYS.cameraMovement,
    SECTION_KEYS.imageDescription,
    SECTION_KEYS.characterPerformance,
    SECTION_KEYS.visualStyle,
    SECTION_KEYS.specialShootingTechnique,
    SECTION_KEYS.shootingTechniqueShort,
    SECTION_KEYS.compositionLong,
    SECTION_KEYS.compositionShort,
    SECTION_KEYS.shotSize,
    SECTION_KEYS.cameraAngleLong,
    SECTION_KEYS.cameraAngleShort,
    SECTION_KEYS.focalLengthLong,
    SECTION_KEYS.focalLengthShort,
    SECTION_KEYS.colorToneLong,
    SECTION_KEYS.colorToneShort,
    SECTION_KEYS.lighting,
    SECTION_KEYS.exposureBlurLong,
    SECTION_KEYS.exposureBlurShort
)

function isLabeledSectionHeader(plain: string, label: string, index: number): boolean {
    if (index < 0) return false
    const ch = plain[index + label.length]
    return ch === '：' || ch === ':'
}

function extractLabeledSectionBody(
    plain: string,
    fieldLabel: string,
    stopLabels: string[]
): { body: string; bodyStart: number; bodyEnd: number } | null {
    const idx = plain.indexOf(fieldLabel)
    if (idx < 0 || !isLabeledSectionHeader(plain, fieldLabel, idx)) return null

    let bodyStart = idx + fieldLabel.length
    if (plain[bodyStart] === '：' || plain[bodyStart] === ':') bodyStart += 1
    while (bodyStart < plain.length && /\s/.test(plain[bodyStart] ?? '')) bodyStart += 1

    let bodyEnd = plain.length
    for (const stop of stopLabels) {
        if (stop === fieldLabel) continue
        let from = bodyStart
        while (from < plain.length) {
            const stopIdx = plain.indexOf(stop, from)
            if (stopIdx < 0) break
            if (isLabeledSectionHeader(plain, stop, stopIdx)) {
                bodyEnd = Math.min(bodyEnd, stopIdx)
                break
            }
            from = stopIdx + stop.length
        }
    }

    const body = plain.slice(bodyStart, bodyEnd).trim()
    if (!body) return null
    return {body, bodyStart, bodyEnd}
}

function matchParamOptionInFragment(
    fragment: string,
    group: PromptParamGroup
): { option: PromptParamOption; matchedPhrase: string } | null {
    const text = String(fragment || '').trim()
    if (!text) return null

    const byTag = findParamOptionByTag([group], text)
    if (byTag) {
        return {option: byTag.option, matchedPhrase: stripAt(byTag.option.value)}
    }

    const candidates = group.options
        .filter((o) => o.key !== 'none')
        .map((o) => ({option: o, label: stripAt(o.value)}))
        .filter((c) => c.label)
        .sort((a, b) => b.label.length - a.label.length)

    for (const {option, label} of candidates) {
        if (text.includes(label)) return {option, matchedPhrase: label}
    }

    const firstClause = text.split(/[，,。；;\n]/)[0]?.trim() || ''
    if (!firstClause) return null

    for (const {option, label} of candidates) {
        if (label.includes(firstClause) || firstClause.includes(label)) {
            return {option, matchedPhrase: firstClause}
        }
        if (firstClause.length >= 2 && label.length >= 2 && label.slice(0, 2) === firstClause.slice(0, 2)) {
            return {option, matchedPhrase: firstClause}
        }
    }
    return null
}

export interface ParamRefTextRange {
    start: number
    end: number
    ref: PromptParamRefValue
}

function expandParamPhraseRangeInPlain(
    text: string,
    phraseStart: number,
    phraseEnd: number
): { start: number; end: number } {
    let start = phraseStart
    const end = phraseEnd
    while (start > 0) {
        const ch = text[start - 1]
        if (ch === '@' || /\s/.test(ch ?? '')) {
            start -= 1
            continue
        }
        break
    }
    return {start, end}
}

function collectLabeledParamRefRanges(
    plain: string,
    groups: PromptParamGroup[],
    fieldDefs: LabeledFieldDef[],
    stopLabels: string[]
): ParamRefTextRange[] {
    const text = String(plain || '')
    if (!text) return []

    const ranges: ParamRefTextRange[] = []
    const usedTypes = new Set<PromptParamType>()

    for (const field of fieldDefs) {
        if (usedTypes.has(field.paramType)) continue
        const group = findParamGroup(groups, field.paramType)
        if (!group) continue

        for (const label of field.labels) {
            const section = extractLabeledSectionBody(text, label, stopLabels)
            if (!section) continue

            const match = matchParamOptionInFragment(section.body, group)
            if (!match) continue

            const phraseStart = text.indexOf(match.matchedPhrase, section.bodyStart)
            if (phraseStart < 0 || phraseStart + match.matchedPhrase.length > section.bodyEnd) continue

            const ref = selectionToParamRef(field.paramType, match.option)
            if (!ref) continue

            const expanded = expandParamPhraseRangeInPlain(
                text,
                phraseStart,
                phraseStart + match.matchedPhrase.length
            )
            if (expanded.end > section.bodyEnd) continue

            ranges.push({
                start: expanded.start,
                end: expanded.end,
                ref
            })
            usedTypes.add(field.paramType)
            break
        }
    }

    return ranges.sort((a, b) => a.start - b.start)
}

function extractLabeledParamSelectionsFromPlain(
    plain: string,
    groups: PromptParamGroup[],
    fieldDefs: LabeledFieldDef[],
    stopLabels: string[]
): Partial<Record<PromptParamType, { key: string; value: string }>> {
    const result: Partial<Record<PromptParamType, { key: string; value: string }>> = {
        ...extractParamSelectionsFromPlain(plain, groups)
    }

    for (const field of fieldDefs) {
        if (result[field.paramType]) continue
        const group = findParamGroup(groups, field.paramType)
        if (!group) continue

        for (const label of field.labels) {
            const section = extractLabeledSectionBody(plain, label, stopLabels)
            if (!section) continue
            const match = matchParamOptionInFragment(section.body, group)
            if (match) {
                result[field.paramType] = {key: match.option.key, value: match.option.value}
                break
            }
        }
    }

    return result
}

function plainHasLabeledParamFields(
    plain: string,
    fieldDefs: LabeledFieldDef[],
    stopLabels: string[]
): boolean {
    const text = String(plain || '')
    return fieldDefs.some((field) =>
        field.labels.some((label) => extractLabeledSectionBody(text, label, stopLabels) != null)
    )
}

export function collectImageLabeledParamRefRanges(
    plain: string,
    groups: PromptParamGroup[]
): ParamRefTextRange[] {
    return collectLabeledParamRefRanges(plain, groups, IMAGE_LABELED_FIELD_DEFS, IMAGE_SECTION_STOP_LABELS)
}

export function collectVideoLabeledParamRefRanges(
    plain: string,
    groups: PromptParamGroup[]
): ParamRefTextRange[] {
    return collectLabeledParamRefRanges(plain, groups, VIDEO_LABELED_FIELD_DEFS, VIDEO_SECTION_STOP_LABELS)
}

export function extractImagePromptParamSelectionsFromPlain(
    plain: string,
    groups: PromptParamGroup[]
): Partial<Record<PromptParamType, { key: string; value: string }>> {
    return extractLabeledParamSelectionsFromPlain(
        plain,
        groups,
        IMAGE_LABELED_FIELD_DEFS,
        IMAGE_SECTION_STOP_LABELS
    )
}

export function extractVideoPromptParamSelectionsFromPlain(
    plain: string,
    groups: PromptParamGroup[]
): Partial<Record<PromptParamType, { key: string; value: string }>> {
    return extractLabeledParamSelectionsFromPlain(
        plain,
        groups,
        VIDEO_LABELED_FIELD_DEFS,
        VIDEO_SECTION_STOP_LABELS
    )
}

export function plainHasImageLabeledParamFields(plain: string): boolean {
    return plainHasLabeledParamFields(plain, IMAGE_LABELED_FIELD_DEFS, IMAGE_SECTION_STOP_LABELS)
}

export function plainHasVideoLabeledParamFields(plain: string): boolean {
    return plainHasLabeledParamFields(plain, VIDEO_LABELED_FIELD_DEFS, VIDEO_SECTION_STOP_LABELS)
}

export function extractParamSelectionsFromPlain(
    plain: string,
    groups: PromptParamGroup[]
): Partial<Record<PromptParamType, { key: string; value: string }>> {
    const result: Partial<Record<PromptParamType, { key: string; value: string }>> = {}
    if (!plain?.includes('@')) return result

    const stripped = plain.replace(promptPlaceholderTokenRegex('image'), ' ')
    const re = /@([^\s@]+)/g
    let m: RegExpExecArray | null
    while ((m = re.exec(stripped)) !== null) {
        const hit = findParamOptionByTag(groups, m[1])
        if (hit && !result[hit.group.paramType]) {
            result[hit.group.paramType] = {key: hit.option.key, value: hit.option.value}
        }
    }
    return result
}

export {PARAM_TYPE_ORDER}
