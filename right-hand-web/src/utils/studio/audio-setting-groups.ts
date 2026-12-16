import {translate as translateGlobal} from '@/locales'
import type {AudioClientContract, AudioSchema} from '@/types/audio-model'
import {
    audioFieldContract,
    audioGet,
    audioSchema,
    audioSchemaType,
    isImplicitAudioField
} from '@/utils/audio-model-contract'
import type {ParameterConstraint} from '@/utils/model-parameter-constraints'

const LABELS: Record<string, string> = {
    prompt: 'components.utils.studio.audio.setting.groups.06760676',
    text_prompt: 'components.utils.studio.audio.setting.groups.67e5aa61',
    description: 'components.utils.studio.audio.setting.groups.c7033d16',
    lyrics: 'components.utils.studio.audio.setting.groups.fa6eb3a9',
    language_code: 'components.utils.studio.audio.setting.groups.faa95eb2',
    audio_config: 'components.utils.studio.audio.setting.groups.b495057d',
    audio_setting: 'components.utils.studio.audio.setting.groups.b495057d',
    sample_rate: 'components.utils.studio.audio.setting.groups.f8b7e1f1',
    audio_sample_rate: 'components.utils.studio.audio.setting.groups.f8b7e1f1',
    format: 'components.utils.studio.audio.setting.groups.6ee80748',
    output_format: 'components.utils.studio.audio.setting.groups.6ee80748',
    bitrate: 'components.utils.studio.audio.setting.groups.17d8634a',
    music_length_ms: 'components.utils.studio.audio.setting.groups.60601f50',
    duration: 'components.utils.studio.audio.setting.groups.89508d9b',
    n: 'components.utils.studio.audio.setting.groups.d8099328',
    variants_num: 'components.utils.studio.audio.setting.groups.1739dc19',
    gender: 'components.utils.studio.audio.setting.groups.b36f4553',
    vocal_gender: 'components.utils.studio.audio.setting.groups.b36f4553',
    voice_id: 'components.utils.studio.audio.setting.groups.5d1e31e7',
    vocal_id: 'components.utils.studio.audio.setting.groups.09560866',
    references: 'components.utils.studio.audio.setting.groups.b7a3ff19',
    audio_url: 'components.utils.studio.audio.setting.groups.af088f31',
    image_url: 'components.utils.studio.audio.setting.groups.c3f52033',
    videos: 'components.utils.studio.audio.setting.groups.5315fbcf',
    video: 'components.utils.studio.audio.setting.groups.5315fbcf',
    video_url: 'components.utils.studio.audio.setting.groups.5315fbcf',
    reference_id: 'components.utils.studio.audio.setting.groups.112e4190',
    melody_id: 'components.utils.studio.audio.setting.groups.12034147',
    instrumental_id: 'components.utils.studio.audio.setting.groups.1e5c0e48',
    upload_audio_id: 'components.utils.studio.audio.setting.groups.e795ab6f',
    image_id: 'components.utils.studio.audio.setting.groups.4d2b4893',
    video_id: 'components.utils.studio.audio.setting.groups.5315fbcf',
    song_id: 'components.utils.studio.audio.setting.groups.33c88ccf',
    url: 'components.utils.studio.audio.setting.groups.96e725d1',
    text: 'components.utils.studio.audio.setting.groups.f6d12f8b',
    inputs: 'components.utils.studio.audio.setting.groups.44f90d4f',
    messages: 'components.utils.studio.audio.setting.groups.b8099653',
    queryParameters: 'components.utils.studio.audio.setting.groups.80d1444e',
    stream: 'components.utils.studio.audio.setting.groups.876b14a7',
    mode: 'components.utils.studio.audio.setting.groups.6c7cfd77',
    styles: 'components.utils.studio.audio.setting.groups.82807c5c',
    force_instrumental: 'components.utils.studio.audio.setting.groups.1fc10f17',
    is_instrumental: 'components.utils.studio.audio.setting.groups.1fc10f17',
    lyrics_optimizer: 'components.utils.studio.audio.setting.groups.4c6dbbc9',
    stems: 'components.utils.studio.audio.setting.groups.76683830',
    ducking: 'components.utils.studio.audio.setting.groups.db5c18ab',
    preserve_speech: 'components.utils.studio.audio.setting.groups.83a3d0b1',
    add_sfx: 'components.utils.studio.audio.setting.groups.cc1a4e89',
    separate_tracks: 'components.utils.studio.audio.setting.groups.089f03e3',
    use_audio_as_reference: 'components.utils.studio.audio.setting.groups.2678c0d8',
    composition_plan: 'components.utils.studio.audio.setting.groups.df0c13f0',
    chunks: 'components.utils.studio.audio.setting.groups.f80ff17b',
    generate_type: 'components.utils.studio.audio.setting.groups.23198d79',
    extend_at: 'components.utils.studio.audio.setting.groups.8451134d',
    extend_type: 'components.utils.studio.audio.setting.groups.c9ac8ce9',
    edit_start: 'components.utils.studio.audio.setting.groups.16581c34',
    edit_end: 'components.utils.studio.audio.setting.groups.2f55fb2f',
    generate_start: 'components.utils.studio.audio.setting.groups.ca389f3a',
    generate_end: 'components.utils.studio.audio.setting.groups.ded73848',
    watermark: 'components.utils.studio.audio.setting.groups.39aaafc1',
    aigc_watermark: 'components.utils.studio.audio.setting.groups.0671e099',
    close_socket: 'components.utils.studio.audio.setting.groups.2c212e14',
    close_context: 'components.utils.studio.audio.setting.groups.88a8e4f2',
    voices: 'components.utils.studio.audio.setting.groups.2864a16b',
    settings: 'components.utils.studio.audio.setting.groups.ab47f7a8',
    segments: 'components.utils.studio.audio.setting.groups.fc262d96',
    start: 'components.utils.studio.audio.setting.groups.a40b83e6',
    label: 'components.utils.studio.audio.setting.groups.aead4a72',
    enable_subtitle: 'components.utils.studio.audio.setting.groups.c75d1872',
    enable: 'components.utils.studio.audio.setting.groups.45bb0e88',
    speech_rate: 'components.utils.studio.audio.setting.groups.6ab7aea2',
    loudness_rate: 'components.utils.studio.audio.setting.groups.8d3ff9f9',
    pitch: 'components.utils.studio.audio.setting.groups.1d34b3b7',
    pitch_rate: 'components.utils.studio.audio.setting.groups.1d34b3b7',
    emotion: 'components.utils.studio.audio.setting.groups.f45bf0b3',
    speed: 'components.utils.studio.audio.setting.groups.6ab7aea2',
    vol: 'components.utils.studio.audio.setting.groups.0318c7ef',
    channel: 'components.utils.studio.audio.setting.groups.08ee926b',
    speaker: 'components.utils.studio.audio.setting.groups.cd7735fc'
}

const SUMMARY = [
    'language_code',
    'audio_sample_rate',
    'sample_rate',
    'format',
    'output_format',
    'duration',
    'music_length_ms'
]
const RANK: Record<string, number> = {
    language_code: 0,
    voice_id: 1,
    vocal_id: 1,
    audio_sample_rate: 2,
    sample_rate: 2,
    format: 3,
    output_format: 3,
    bitrate: 4,
    duration: 5,
    music_length_ms: 5,
    lyrics: 6
}

export interface AudioSettingOption {
    value: unknown
    label: string
}

export interface AudioSettingGroup {
    path: string
    title: string
    required: boolean
    kind: 'segments' | 'switch' | 'number' | 'text' | 'menu' | 'slider' | 'list' | 'field'
    value: unknown
    schema: AudioSchema
    options?: AudioSettingOption[]
    minimum?: number
    maximum?: number
}

const SLIDER_FIELDS = new Set(['speech_rate', 'loudness_rate', 'speed', 'vol', 'pitch', 'pitch_rate'])
const SLIDER_FALLBACK: Record<string, {min: number; max: number}> = {
    speech_rate: {min: -50, max: 100},
    loudness_rate: {min: -50, max: 100},
    speed: {min: -50, max: 100},
    vol: {min: -50, max: 100},
    pitch: {min: -12, max: 12},
    pitch_rate: {min: -12, max: 12}
}

function sliderBounds(name: string, schema: AudioSchema) {
    if (!SLIDER_FIELDS.has(name)) return null
    const fallback = SLIDER_FALLBACK[name]
    const min = schema.minimum ?? fallback?.min
    const max = schema.maximum ?? fallback?.max
    if (min == null || max == null || min >= max) return null
    return {min, max}
}

function hasVisibleControl(
    contract: AudioClientContract,
    schema: AudioSchema,
    path: string,
    required: boolean,
    depth: number
): boolean {
    if (depth > 12 || path === contract.promptPath || contract.managedFields.includes(path)) return false
    const resolved = audioSchema(schema, contract.schema)
    const name =
        path
            .split('.')
            .filter((part) => !/^\d+$/.test(part))
            .at(-1) ?? ''
    if (name && (isImplicitAudioField(name, required) || name.endsWith('_data') || name.endsWith('_base64')))
        return false
    if (audioFieldContract(contract, path)) return false
    if (audioSchemaType(resolved) === 'object' && resolved.properties) {
        return Object.entries(resolved.properties).some(([key, child]) =>
            hasVisibleControl(contract, child, `${path}.${key}`, resolved.required?.includes(key) ?? false, depth + 1)
        )
    }
    if (audioSchemaType(resolved) === 'array')
        return hasVisibleControl(contract, resolved.items ?? {}, `${path}.0`, true, depth + 1)
    return true
}

const machineName = (value: string) => /^[A-Za-z0-9_.]+$/.test(value)

export function audioSettingLabel(name: string, schema?: AudioSchema) {
    const title = schema?.title?.trim()
    if (title && !machineName(title)) return title
    const key = LABELS[name]
    return key ? translateGlobal(key) : (title ?? name)
}

function choiceLabel(contract: AudioClientContract, name: string, item: unknown) {
    const custom = contract.choiceLabels?.[name]?.[String(item)]
    if (custom) return custom
    if (
        (name === 'sample_rate' || name === 'audio_sample_rate') &&
        typeof item === 'number' &&
        item >= 1000 &&
        item % 100 === 0
    ) {
        const khz = item / 1000
        return `${Number.isInteger(khz) ? khz : Math.round(khz * 10) / 10}k`
    }
    return String(item)
}

function pushGroup(
    groups: AudioSettingGroup[],
    contract: AudioClientContract,
    schema: AudioSchema,
    path: string,
    required: boolean,
    current: unknown
) {
    const name = path.split('.').at(-1) ?? path
    const label = audioSettingLabel(name, schema)
    const isSampleRate = name === 'sample_rate' || name === 'audio_sample_rate'
    const title =
        isSampleRate && !schema.enum?.length && !contract.sharedChoices[name]?.length
            ? translateGlobal('components.utils.studio.audio.setting.groups.14af7987')
            : label
    const file = audioFieldContract(contract, path)
    if (file || isImplicitAudioField(name, required)) return
    if (schema.oneOf?.length || schema.anyOf?.length || (name === 'segments' && audioSchemaType(schema) === 'string')) {
        groups.push({path, title, required, kind: 'field', value: current, schema})
        return
    }
    const type = audioSchemaType(schema)
    if (type === 'array') {
        if (!hasVisibleControl(contract, schema.items ?? {}, `${path}.0`, true, 0)) return
        groups.push({path, title, required, kind: 'list', value: current, schema})
        return
    }
    const bounds = type === 'number' || type === 'integer' ? sliderBounds(name, schema) : null
    if (bounds) {
        groups.push({
            path,
            title,
            required,
            kind: 'slider',
            value: current,
            schema,
            minimum: bounds.min,
            maximum: bounds.max
        })
        return
    }
    const choices = schema.enum ?? contract.sharedChoices[name]
    if (choices?.length && choices.length <= 8) {
        groups.push({
            path,
            title,
            required,
            kind: 'segments',
            value: current,
            schema,
            options: choices.map((item) => ({value: item, label: choiceLabel(contract, name, item)}))
        })
        return
    }
    if (choices?.length) {
        groups.push({
            path,
            title,
            required,
            kind: 'menu',
            value: current,
            schema,
            options: choices.map((item) => ({value: item, label: choiceLabel(contract, name, item)}))
        })
        return
    }
    groups.push({
        path,
        title,
        required,
        kind: type === 'boolean' ? 'switch' : type === 'number' || type === 'integer' ? 'number' : 'text',
        value: current,
        schema
    })
}

function visit(
    groups: AudioSettingGroup[],
    contract: AudioClientContract,
    value: Record<string, unknown>,
    constraints: Map<string, ParameterConstraint>,
    raw: AudioSchema,
    path: string,
    required: boolean,
    depth: number
) {
    if (depth > 12 || !path || path === contract.promptPath || contract.managedFields.includes(path)) return
    const name = path.split('.').at(-1) ?? path
    if (name.endsWith('_data') || name.endsWith('_base64') || audioFieldContract(contract, path)) return
    const current = audioGet(value, path)
    const constraint = constraints.get(`options.${path}`)
    if (constraint?.forbidden && current == null) return
    required ||= constraint?.required === true
    if (isImplicitAudioField(name, required)) return
    const base = audioSchema(raw, contract.schema)
    const schema = constraint?.choices
        ? {...base, enum: constraint.choices.filter((option) => !base.enum || base.enum.includes(option))}
        : base
    if (
        audioSchemaType(schema) === 'object' &&
        schema.properties &&
        !schema.oneOf?.length &&
        !schema.anyOf?.length &&
        !audioFieldContract(contract, path)
    ) {
        for (const [key, child] of Object.entries(schema.properties)) {
            visit(
                groups,
                contract,
                value,
                constraints,
                child,
                `${path}.${key}`,
                schema.required?.includes(key) ?? false,
                depth + 1
            )
        }
        return
    }
    pushGroup(groups, contract, schema, path, required, current)
}

function sortGroups(groups: AudioSettingGroup[]) {
    return groups
        .map((group, index) => ({group, index}))
        .sort((left, right) => {
            const rank = (group: AudioSettingGroup) =>
                RANK[group.path.split('.').at(-1) ?? ''] ??
                (group.kind === 'segments' || group.kind === 'switch' ? 20 : 40)
            return rank(left.group) - rank(right.group) || left.index - right.index
        })
        .map((item) => item.group)
}

export function projectAudioSettingGroups(
    contract: AudioClientContract,
    value: Record<string, unknown>,
    constraints: Map<string, ParameterConstraint>
) {
    const groups: AudioSettingGroup[] = []
    const root = audioSchema(contract.schema, contract.schema)
    for (const [key, child] of Object.entries(root.properties ?? {})) {
        visit(groups, contract, value, constraints, child, key, root.required?.includes(key) ?? false, 0)
    }
    return sortGroups(groups)
}

export function projectAudioSettingSlice(
    contract: AudioClientContract,
    value: Record<string, unknown>,
    schema: AudioSchema,
    path: string,
    constraints: Map<string, ParameterConstraint>
) {
    const groups: AudioSettingGroup[] = []
    visit(groups, contract, value, constraints, schema, path, true, 0)
    return sortGroups(groups)
}

export function studioAudioSettingChipLabel(contract: AudioClientContract, groups: AudioSettingGroup[]) {
    const parts: string[] = []
    for (const name of SUMMARY) {
        const group = groups.find(
            (item) => item.path.split('.').at(-1) === name && item.value != null && item.value !== ''
        )
        if (!group) continue
        const matched = group.options?.find((option) => option.value === group.value)?.label
        parts.push(
            matched ??
                (name === 'duration' && typeof group.value === 'number'
                    ? translateGlobal('components.utils.studio.audio.setting.groups.931659a2', {p0: group.value ?? ''})
                    : name === 'music_length_ms' && typeof group.value === 'number' && group.value % 1000 === 0
                      ? translateGlobal('components.utils.studio.audio.setting.groups.931659a2', {
                            p0: group.value / 1000
                        })
                      : choiceLabel(contract, name, group.value))
        )
        if (parts.length === 4) break
    }
    return parts.length ? parts.join(' · ') : translateGlobal('components.utils.studio.audio.setting.groups.eba27e2e')
}
