import {translate as translateGlobal} from '@/locales'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'
import type {FlowStep, NodeKind, Template} from '@/types'

export type StudioCanvasEmptyShortcutAction =
    | {
          type: 'add-node'
          kind: NodeKind
          title?: string
          imagePurpose?: 'character' | 'scene' | 'storyboard' | 'generic'
      }
    | {type: 'apply-template'; templateId: string}
    | {type: 'open-chat'; hint?: string}
    | {type: 'open-flow-step'; step: FlowStep}

export interface StudioCanvasEmptyShortcut {
    id: string
    label: string
    tone: 'cyan' | 'rose' | 'blue' | 'violet' | 'neutral'
    badge?: string
    action: StudioCanvasEmptyShortcutAction
}

export function studioCanvasFreeShortcuts(): StudioCanvasEmptyShortcut[] {
    return [
        {
            id: 'text-to-video',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.86d14f01'),
            tone: 'cyan',
            action: {
                type: 'add-node',
                kind: 'video',
                title: translateGlobal('components.utils.studio.canvas.empty.guide.86d14f01')
            }
        },
        {
            id: 'image-background',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.a6c2844d'),
            tone: 'rose',
            action: {
                type: 'add-node',
                kind: 'image',
                title: translateGlobal('components.utils.studio.canvas.empty.guide.a6c2844d'),
                imagePurpose: 'scene'
            }
        },
        {
            id: 'first-frame-video',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.dde6077c'),
            tone: 'blue',
            action: {
                type: 'add-node',
                kind: 'image',
                title: translateGlobal('components.utils.studio.canvas.empty.guide.0cd988d2'),
                imagePurpose: 'storyboard'
            }
        },
        {
            id: 'audio-to-video',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.bd9133f3'),
            tone: 'violet',
            action: {
                type: 'add-node',
                kind: 'voice',
                title: translateGlobal('components.utils.studio.canvas.empty.guide.bd9133f3')
            }
        },
        {
            id: 'template',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.f9525c08'),
            tone: 'neutral',
            action: {type: 'apply-template', templateId: 'short-drama'}
        }
    ]
}

export function studioCanvasFlowShortcuts(): StudioCanvasEmptyShortcut[] {
    return [
        {
            id: 'story-script',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.d164294b'),
            tone: 'cyan',
            action: {type: 'open-chat', hint: 'story-script'}
        },
        {
            id: 'character-sheet',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.8747c5e1'),
            tone: 'rose',
            action: {type: 'open-chat', hint: 'character-sheet'}
        },
        {
            id: 'reference-video',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.d5a16f50'),
            tone: 'blue',
            badge: translateGlobal('components.utils.studio.canvas.empty.guide.370141e7'),
            action: {type: 'open-chat', hint: 'reference-video'}
        },
        {
            id: 'end-frame-video',
            label: translateGlobal('components.utils.studio.canvas.empty.guide.f4b0f240'),
            tone: 'violet',
            badge: translateGlobal('components.utils.studio.canvas.empty.guide.370141e7'),
            action: {type: 'open-chat', hint: 'end-frame-video'}
        }
    ]
}

export function resolveStudioCanvasTemplate(templates: Template[], templateId: string): Template | undefined {
    return templates.find((item) => item.id === templateId)
}

const FLOW_SHORTCUT_SKILL_PATTERN_KEYS: Record<string, string> = {
    'story-script': 'components.utils.match.canvas_empty_guide.story_script',
    'character-sheet': 'components.utils.match.canvas_empty_guide.character_sheet',
    'reference-video': 'components.utils.match.canvas_empty_guide.reference_video',
    'end-frame-video': 'components.utils.match.canvas_empty_guide.end_frame_video'
}

const FLOW_SHORTCUT_EMPTY_HINT_KEYS: Record<string, string> = {
    'story-script': 'components.utils.studio.canvas.empty.guide.3379061f',
    'character-sheet': 'components.utils.studio.canvas.empty.guide.cc454749',
    'reference-video': 'components.utils.studio.canvas.empty.guide.f9f67035',
    'end-frame-video': 'components.utils.studio.canvas.empty.guide.567984fc'
}

export function resolveFlowShortcutSkillCode(
    skills: Array<{skillCode: string; name?: string | null; description?: string | null; capability?: string | null}>,
    hint?: string
): string | undefined {
    const patternKey = hint ? FLOW_SHORTCUT_SKILL_PATTERN_KEYS[hint] : undefined
    if (!patternKey) return undefined
    return skills.find((skill) =>
        matchesLocalizedPattern(
            `${skill.skillCode} ${skill.name || ''} ${skill.description || ''} ${skill.capability || ''}`,
            patternKey,
            'i'
        )
    )?.skillCode
}

export function resolveFlowShortcutEmptyHint(
    skills: Array<{skillCode: string; name?: string | null; description?: string | null; capability?: string | null}>,
    selectedSkillCode: string,
    fallback: string
): string {
    const skill = skills.find((item) => item.skillCode === selectedSkillCode)
    if (!skill) return fallback
    const blob = `${skill.skillCode} ${skill.name || ''} ${skill.description || ''} ${skill.capability || ''}`
    const matchedHint = Object.entries(FLOW_SHORTCUT_SKILL_PATTERN_KEYS).find(([, patternKey]) =>
        matchesLocalizedPattern(blob, patternKey, 'i')
    )?.[0]
    const hintKey = matchedHint ? FLOW_SHORTCUT_EMPTY_HINT_KEYS[matchedHint] : undefined
    return (hintKey && translateGlobal(hintKey)) || fallback
}
