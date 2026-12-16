import {translate as translateGlobal} from '@/locales'
import type {AudioClientContract, AudioFileContract, AudioSchema} from '@/types/audio-model'
import {audioConstraints, audioGet, audioSchema} from '@/utils/audio-model-contract'

export interface StudioAudioUploadTarget {
    path: string
    label: string
    rule: AudioFileContract
}

const FILE_LABELS: Record<string, string> = {
    reference_id: 'components.utils.studio.audio.input.112e4190',
    melody_id: 'components.utils.studio.audio.input.12034147',
    instrumental_id: 'components.utils.studio.audio.input.1e5c0e48',
    upload_audio_id: 'components.utils.studio.audio.input.e795ab6f',
    audio_url: 'components.utils.studio.audio.input.af088f31',
    url: 'components.utils.studio.audio.input.9ef3c6cd',
    files: 'components.utils.studio.audio.input.2d29f91c',
    audio: 'components.utils.studio.audio.input.2d29f91c',
    image_url: 'components.utils.studio.audio.input.c3f52033',
    image: 'components.utils.studio.audio.input.c3f52033',
    image_id: 'components.utils.studio.audio.input.4d2b4893',
    video_url: 'components.utils.studio.audio.input.5315fbcf',
    video: 'components.utils.studio.audio.input.5315fbcf',
    video_id: 'components.utils.studio.audio.input.5315fbcf'
}

function schemaAt(contract: AudioClientContract, parts: string[]): AudioSchema {
    let schema = contract.schema
    for (const part of parts) {
        schema = audioSchema(schema, contract.schema)
        schema = /^\d+$/.test(part) ? (schema.items ?? {}) : (schema.properties?.[part] ?? {})
    }
    return audioSchema(schema, contract.schema)
}

export function studioAudioUploadTargets(
    contract: AudioClientContract,
    values: Record<string, unknown>
): StudioAudioUploadTarget[] {
    const result: StudioAudioUploadTarget[] = [],
        constraints = audioConstraints(contract, values)
    for (const [pattern, rule] of Object.entries(contract.files)) {
        if (contract.managedFields.some((field) => pattern === field || pattern.startsWith(`${field}.`))) continue
        const parts = pattern.split('.')
        const visit = (index: number, path: string[]) => {
            if (index >= parts.length) {
                const field = path.join('.')
                if (constraints.get(`options.${field}`)?.forbidden) return
                const name = path.filter((part) => !/^\d+$/.test(part)).at(-1) ?? field
                const position = path
                    .filter((part) => /^\d+$/.test(part))
                    .map((part) => Number(part) + 1)
                    .join(' · ')
                const labelKey = FILE_LABELS[name]
                const baseLabel = labelKey
                    ? translateGlobal(labelKey)
                    : (schemaAt(contract, path).title ??
                      translateGlobal('components.utils.studio.audio.input.af088f31'))
                result.push({path: field, rule, label: `${baseLabel}${position ? ` ${position}` : ''}`})
                return
            }
            if (parts[index] !== '*') {
                visit(index + 1, [...path, parts[index]])
                return
            }
            const current = audioGet(values, path.join('.')),
                count = Array.isArray(current) ? current.length : 0
            const max = Math.max(0, Math.min(100, schemaAt(contract, path).maxItems ?? rule.maxItems ?? 100))
            for (let item = 0; item < Math.min(count + 1, max); item++) visit(index + 1, [...path, String(item)])
        }
        visit(0, [])
    }
    return result
}

export function validateStudioAudioAttachment(file: File, rule: AudioFileContract) {
    const extension = file.name.split('.').at(-1)?.toLowerCase() ?? ''
    const formats = rule.formats?.map((format) => format.replace(/^\./, '').toLowerCase())
    if (rule.mediaType === 'AUDIO') {
        const audioFormats = formats ?? ['mp3', 'wav', 'm4a', 'aac', 'flac', 'ogg', 'opus', 'aiff', 'aif', 'wma']
        if (!audioFormats.includes(extension))
            throw new Error(
                translateGlobal('components.utils.studio.audio.input.07a3d5fd', {
                    p0: audioFormats.join(translateGlobal('components.shared.bac0ba03')) ?? ''
                })
            )
    } else if (formats?.length && !formats.includes(extension))
        throw new Error(
            translateGlobal('components.utils.studio.audio.input.09431f4a', {
                p0: formats.join(translateGlobal('components.shared.bac0ba03')) ?? ''
            })
        )
    if (rule.maxFileSizeMb != null && file.size > rule.maxFileSizeMb * 1024 * 1024)
        throw new Error(translateGlobal('components.utils.studio.audio.input.51627c3d', {p0: rule.maxFileSizeMb ?? ''}))
}
