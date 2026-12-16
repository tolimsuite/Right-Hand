import {translate as translateGlobal} from '@/locales'

export type CameraMarkKind = 'motion' | 'technique' | 'shot_size' | 'camera_angle'

export interface CameraMark {
    id: string
    kind: CameraMarkKind
    optionKey: string
    label: string
    description?: string
}

export interface CameraMarkDraft {
    kind: CameraMarkKind
    optionKey: string
    label: string
    description?: string
}

const CAMERA_MARK_PATTERN =
    /^\{\{camera:([^|{}]+)\|(motion|technique|shot_size|camera_angle)\|([^|{}]*)\|([^|{}]*)(?:\|([^{}]*))?\}\}/

let cameraMarkSerial = 0

export function createCameraMarkId(): string {
    cameraMarkSerial += 1
    return `camera_${Date.now().toString(36)}_${cameraMarkSerial.toString(36)}`
}

export function cameraMarkToken(mark: CameraMark): string {
    const description = mark.description ? `|${encodeURIComponent(mark.description)}` : ''
    return `{{camera:${encodeURIComponent(mark.id)}|${mark.kind}|${encodeURIComponent(mark.optionKey)}|${encodeURIComponent(mark.label)}${description}}}`
}

export function readCameraMarkAt(
    prompt: string,
    index: number
): {mark: CameraMark; length: number} | {raw: string} | null {
    if (!prompt.startsWith('{{camera:', index)) return null
    const match = CAMERA_MARK_PATTERN.exec(prompt.slice(index))
    if (!match) return null
    try {
        const mark: CameraMark = {
            id: decodeURIComponent(match[1]),
            kind: match[2] as CameraMarkKind,
            optionKey: decodeURIComponent(match[3]),
            label: decodeURIComponent(match[4]),
            ...(match[5] ? {description: decodeURIComponent(match[5])} : {})
        }
        if (!mark.id || !mark.label) return {raw: match[0]}
        return {mark, length: match[0].length}
    } catch {
        return {raw: match[0]}
    }
}

export function listCameraMarks(prompt: string): CameraMark[] {
    const marks: CameraMark[] = []
    let index = 0
    while (index < prompt.length) {
        const token = readCameraMarkAt(prompt, index)
        if (token && 'mark' in token) {
            marks.push(token.mark)
            index += token.length
            continue
        }
        index += 1
    }
    return marks
}

export function promptForModel(prompt: string): string {
    let result = ''
    let index = 0
    while (index < prompt.length) {
        const token = readCameraMarkAt(prompt, index)
        if (token && 'mark' in token) {
            const description = token.mark.description?.trim()
            if (!description)
                throw new Error(translateGlobal('components.utils.studio.camera.mark.a48b3526', {p0: token.mark.label}))
            result += description
            index += token.length
            continue
        }
        if (token && 'raw' in token) {
            result += token.raw
            index += token.raw.length
            continue
        }
        result += prompt[index]
        index += 1
    }
    return result
}

export function cameraMarkParameters(prompt: string): {motion?: string; shootingTechnique?: string} {
    const marks = listCameraMarks(prompt)
    const separator = translateGlobal('components.shared.bac0ba03')
    const motion = marks
        .filter((mark) => mark.kind === 'motion')
        .map((mark) => mark.label)
        .join(separator)
    const shootingTechnique = marks
        .filter((mark) => mark.kind === 'technique')
        .map((mark) => mark.label)
        .join(separator)
    return {
        ...(motion ? {motion} : {}),
        ...(shootingTechnique ? {shootingTechnique} : {})
    }
}
