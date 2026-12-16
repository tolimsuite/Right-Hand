import {translate as translateGlobal} from '@/locales'
import type {
    CanvasNode as StudioCanvasNode,
    StoryboardAssetKind as StudioStoryboardAssetKind,
    StoryboardAssetRef as StudioStoryboardAssetRef,
    StoryboardDialogueItem as StudioStoryboardDialogueItem,
    StoryboardTableRow as StudioStoryboardTableRow
} from '@/types'

export const STUDIO_STORYBOARD_ROW_COLORS = ['', '#10251f', '#252014', '#132432', '#231b2d', '#25272b'] as const

let fallbackId = 0

function localId(prefix: string): string {
    const randomId = globalThis.crypto?.randomUUID?.()
    if (randomId) return `${prefix}-${randomId}`
    fallbackId += 1
    return `${prefix}-${Date.now()}-${fallbackId}`
}

function text(value: unknown): string {
    return typeof value === 'string' ? value.trim() : ''
}

function duration(value: unknown): number {
    const next = Number(value)
    if (!Number.isFinite(next)) return 5
    return Math.min(10, Math.max(3, Math.round(next)))
}

export function createStudioStoryboardRow(index: number): StudioStoryboardTableRow {
    return {
        id: localId('shot'),
        shot: translateGlobal('components.utils.studio.storyboard.script.71f26509', {p0: index ?? ''}),
        duration: 5,
        description: '',
        shotSize: '',
        lighting: '',
        dialogue: [],
        soundEffect: '',
        cameraMovement: '',
        finalPrompt: '',
        motionPrompt: ''
    }
}

function normalizeDialogue(value: unknown): StudioStoryboardDialogueItem[] {
    if (!Array.isArray(value)) return []
    return value.flatMap((item, index) => {
        if (!item || typeof item !== 'object') return []
        const source = item as Partial<StudioStoryboardDialogueItem>
        const kind = source.kind === 'narration' ? 'narration' : 'dialogue'
        return [
            {
                id: text(source.id) || `line-${index + 1}`,
                kind,
                speaker: kind === 'dialogue' ? text(source.speaker) : undefined,
                content: text(source.content)
            }
        ]
    })
}

export function normalizeStudioStoryboardRows(value: unknown): StudioStoryboardTableRow[] {
    if (!Array.isArray(value)) return []
    return value.flatMap((item, index) => {
        if (!item || typeof item !== 'object') return []
        const source = item as Partial<StudioStoryboardTableRow> & {title?: unknown}
        return [
            {
                id: text(source.id) || `shot-${index + 1}`,
                shot:
                    text(source.shot) ||
                    translateGlobal('components.utils.studio.storyboard.script.71f26509', {p0: index + 1}),
                duration: duration(source.duration),
                description: text(source.description) || text(source.title),
                shotSize: text(source.shotSize),
                lighting: text(source.lighting),
                dialogue: normalizeDialogue(source.dialogue),
                soundEffect: text(source.soundEffect),
                cameraMovement: text(source.cameraMovement),
                finalPrompt: text(source.finalPrompt),
                motionPrompt: text(source.motionPrompt),
                rowColor: STUDIO_STORYBOARD_ROW_COLORS.includes(
                    source.rowColor as (typeof STUDIO_STORYBOARD_ROW_COLORS)[number]
                )
                    ? source.rowColor
                    : undefined
            }
        ]
    })
}

export function studioStoryboardRowsFromNode(node: StudioCanvasNode): StudioStoryboardTableRow[] {
    const stored = normalizeStudioStoryboardRows(node.data.storyboardRows)
    if (stored.length) return stored
    const localText = node.data.resultSummary || (node.data.status === 'success' ? node.data.prompt : '')
    const paragraphs = String(localText || '')
        .split(/\r?\n+/)
        .map((line) => line.trim())
        .filter(Boolean)
    if (paragraphs.length) {
        return paragraphs.map((description, index) => ({
            ...createStudioStoryboardRow(index + 1),
            description
        }))
    }
    return [createStudioStoryboardRow(1)]
}

export function normalizeStudioStoryboardAssets(
    value: unknown,
    availableNodeIds?: ReadonlySet<string>
): StudioStoryboardAssetRef[] {
    if (!Array.isArray(value)) return []
    const seen = new Set<string>()
    const order: Record<StudioStoryboardAssetKind, number> = {scene: 0, character: 1, prop: 2}
    return value
        .flatMap((item) => {
            if (!item || typeof item !== 'object') return []
            const source = item as Partial<StudioStoryboardAssetRef>
            if (source.kind !== 'scene' && source.kind !== 'character' && source.kind !== 'prop') return []
            const nodeId = text(source.nodeId)
            const imageUrl = text(source.imageUrl)
            if (!nodeId || !imageUrl || seen.has(source.kind)) return []
            if (availableNodeIds && !availableNodeIds.has(nodeId)) return []
            seen.add(source.kind)
            return [
                {
                    kind: source.kind,
                    nodeId,
                    title: text(source.title) || translateGlobal('components.utils.studio.storyboard.script.8312a236'),
                    imageUrl
                }
            ]
        })
        .sort((left, right) => order[left.kind] - order[right.kind])
}

function dialogueText(items: StudioStoryboardDialogueItem[]): string {
    return items
        .filter((item) => item.content.trim())
        .map((item) =>
            item.kind === 'narration'
                ? translateGlobal('components.utils.studio.storyboard.script.12099480', {p0: item.content.trim() ?? ''})
                : translateGlobal('components.utils.studio.storyboard.script.376c2438', {
                      p0: item.speaker?.trim() || translateGlobal('components.utils.studio.storyboard.script.58242635'),
                      p1: item.content.trim()
                  })
        )
        .join(translateGlobal('components.shared.9b091a81'))
}

export function composeBalancedStoryboardPrompt(
    row: StudioStoryboardTableRow
): Pick<StudioStoryboardTableRow, 'finalPrompt' | 'motionPrompt'> {
    const dialogue = dialogueText(row.dialogue)
    const visual = [
        translateGlobal('components.utils.studio.storyboard.script.5aca66fa', {
            p0: row.shot ?? '',
            p1: row.duration ?? ''
        }),
        row.shotSize && translateGlobal('components.utils.studio.storyboard.script.8b22d452', {p0: row.shotSize ?? ''}),
        row.description &&
            translateGlobal('components.utils.studio.storyboard.script.25651a59', {p0: row.description ?? ''}),
        row.lighting && translateGlobal('components.utils.studio.storyboard.script.188175f4', {p0: row.lighting ?? ''}),
        dialogue && translateGlobal('components.utils.studio.storyboard.script.d730458e', {p0: dialogue ?? ''}),
        row.soundEffect &&
            translateGlobal('components.utils.studio.storyboard.script.f8db34fd', {p0: row.soundEffect ?? ''})
    ]
        .filter(Boolean)
        .join(translateGlobal('components.utils.studio.storyboard.script.a3bded96'))
    const motion = [
        translateGlobal('components.utils.studio.storyboard.script.98b5ab8b', {p0: row.duration ?? ''}),
        row.cameraMovement &&
            translateGlobal('components.utils.studio.storyboard.script.2af40560', {p0: row.cameraMovement ?? ''}),
        row.description &&
            translateGlobal('components.utils.studio.storyboard.script.8cc0ce7a', {p0: row.description ?? ''}),
        dialogue && translateGlobal('components.utils.studio.storyboard.script.c5b88d7a', {p0: dialogue ?? ''}),
        row.soundEffect &&
            translateGlobal('components.utils.studio.storyboard.script.6f071b3d', {p0: row.soundEffect ?? ''})
    ]
        .filter(Boolean)
        .join(translateGlobal('components.utils.studio.storyboard.script.a3bded96'))
    return {finalPrompt: visual, motionPrompt: motion}
}

const PROMPT_SOURCE_FIELDS: ReadonlySet<keyof StudioStoryboardTableRow> = new Set([
    'duration',
    'description',
    'shotSize',
    'lighting',
    'dialogue',
    'soundEffect',
    'cameraMovement'
])

export function patchStudioStoryboardRow(
    row: StudioStoryboardTableRow,
    patch: Partial<StudioStoryboardTableRow>
): StudioStoryboardTableRow {
    const sourceChanged = Object.keys(patch).some((key) =>
        PROMPT_SOURCE_FIELDS.has(key as keyof StudioStoryboardTableRow)
    )
    return sourceChanged ? {...row, ...patch, finalPrompt: '', motionPrompt: ''} : {...row, ...patch}
}

export function storyboardRowsToPrompt(rows: StudioStoryboardTableRow[]): string {
    return rows
        .map((row, index) => {
            const dialogue = dialogueText(row.dialogue)
            const details = [
                translateGlobal('components.utils.studio.storyboard.script.10aa7bd8', {
                    p0: index + 1,
                    p1: row.shot ?? '',
                    p2: row.duration ?? ''
                }),
                row.description &&
                    translateGlobal('components.utils.studio.storyboard.script.25651a59', {p0: row.description ?? ''}),
                row.shotSize &&
                    translateGlobal('components.utils.studio.storyboard.script.8b22d452', {p0: row.shotSize ?? ''}),
                row.lighting &&
                    translateGlobal('components.utils.studio.storyboard.script.4d8fe137', {p0: row.lighting ?? ''}),
                dialogue && translateGlobal('components.utils.studio.storyboard.script.fdb85293', {p0: dialogue ?? ''}),
                row.soundEffect &&
                    translateGlobal('components.utils.studio.storyboard.script.f8db34fd', {p0: row.soundEffect ?? ''}),
                row.cameraMovement &&
                    translateGlobal('components.utils.studio.storyboard.script.2af40560', {
                        p0: row.cameraMovement ?? ''
                    }),
                row.finalPrompt &&
                    translateGlobal('components.utils.studio.storyboard.script.7b7eb2f7', {p0: row.finalPrompt ?? ''}),
                row.motionPrompt &&
                    translateGlobal('components.utils.studio.storyboard.script.bc44315f', {p0: row.motionPrompt ?? ''})
            ].filter(Boolean)
            return details.join('\n')
        })
        .join('\n\n')
}

export interface StudioStoryboardProgress {
    confirmedShots: number
    assetCount: number
    promptCount: number
    totalShots: number
    complete: boolean
}

export function studioStoryboardProgress(
    rows: StudioStoryboardTableRow[],
    assets: StudioStoryboardAssetRef[]
): StudioStoryboardProgress {
    const totalShots = rows.length
    const confirmedShots = rows.filter((row) => row.description.trim()).length
    const promptCount = rows.filter((row) => row.finalPrompt.trim() && row.motionPrompt.trim()).length
    return {
        confirmedShots,
        assetCount: new Set(assets.map((asset) => asset.kind)).size,
        promptCount,
        totalShots,
        complete: totalShots > 0 && promptCount === totalShots
    }
}

export function buildStoryboardSynthesisInstruction(
    rows: StudioStoryboardTableRow[],
    assets: StudioStoryboardAssetRef[]
): string {
    const input = rows.map((row) => ({
        id: row.id,
        shot: row.shot,
        duration: row.duration,
        description: row.description,
        shotSize: row.shotSize,
        lighting: row.lighting,
        dialogue: row.dialogue,
        soundEffect: row.soundEffect,
        cameraMovement: row.cameraMovement
    }))
    const shotFormat = JSON.stringify({
        id: translateGlobal('components.utils.studio.storyboard.script.206a8a85'),
        finalPrompt: translateGlobal('components.utils.studio.storyboard.script.6b105a5d'),
        motionPrompt: translateGlobal('components.utils.studio.storyboard.script.dc405eaa')
    })
    return [
        translateGlobal('components.utils.studio.storyboard.script.fd3c344c'),
        translateGlobal('components.utils.studio.storyboard.script.747f93e7', {p0: '{"shots":[...]}'}),
        translateGlobal('components.utils.studio.storyboard.script.111296bb', {p0: shotFormat}),
        translateGlobal('components.utils.studio.storyboard.script.c0b0f071', {
            p0:
                JSON.stringify(
                    assets.map((asset) => ({
                        kind: asset.kind,
                        title: asset.title
                    }))
                ) ?? ''
        }),
        translateGlobal('components.utils.studio.storyboard.script.de088116', {p0: JSON.stringify(input) ?? ''})
    ].join('\n')
}

function jsonPayload(raw: string): unknown {
    const trimmed = raw.trim()
    const fenced = trimmed.match(/```(?:json)?\s*([\s\S]*?)```/i)?.[1]?.trim()
    const candidate = fenced || trimmed
    const start = candidate.indexOf('{')
    const end = candidate.lastIndexOf('}')
    if (start < 0 || end <= start)
        throw new Error(translateGlobal('components.utils.studio.storyboard.script.c9b4ae6e'))
    try {
        return JSON.parse(candidate.slice(start, end + 1))
    } catch {
        throw new Error(translateGlobal('components.utils.studio.storyboard.script.c967e283'))
    }
}

export function applyStoryboardSynthesisResult(
    rows: StudioStoryboardTableRow[],
    raw: string
): StudioStoryboardTableRow[] {
    const value = jsonPayload(raw)
    if (!value || typeof value !== 'object' || Array.isArray(value))
        throw new Error(translateGlobal('components.utils.studio.storyboard.script.c967e283'))
    const root = value as Record<string, unknown>
    if (Object.keys(root).length !== 1 || !Array.isArray(root.shots))
        throw new Error(translateGlobal('components.utils.studio.storyboard.script.c967e283'))
    const shots = root.shots
    if (shots.length !== rows.length)
        throw new Error(translateGlobal('components.utils.studio.storyboard.script.553ee3e8'))
    const expectedIds = new Set(rows.map((row) => row.id))
    const byId = new Map<string, Pick<StudioStoryboardTableRow, 'finalPrompt' | 'motionPrompt'>>()
    shots.forEach((item) => {
        if (!item || typeof item !== 'object')
            throw new Error(translateGlobal('components.utils.studio.storyboard.script.c967e283'))
        const source = item as Record<string, unknown>
        if (Object.keys(source).length !== 3)
            throw new Error(translateGlobal('components.utils.studio.storyboard.script.c967e283'))
        const id = text(source.id)
        const finalPrompt = text(source.finalPrompt)
        const motionPrompt = text(source.motionPrompt)
        if (!expectedIds.has(id) || byId.has(id) || !finalPrompt || !motionPrompt) {
            throw new Error(translateGlobal('components.utils.studio.storyboard.script.c60084ad'))
        }
        byId.set(id, {finalPrompt, motionPrompt})
    })
    if (byId.size !== rows.length) {
        throw new Error(translateGlobal('components.utils.studio.storyboard.script.553ee3e8'))
    }
    return rows.map((row) => ({...row, ...byId.get(row.id)!}))
}
