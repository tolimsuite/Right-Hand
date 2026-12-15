import {translate as translateGlobal} from '@/locales'
import type {FlowStep, NodeKind, Template} from '@/types'

export type StudioCanvasEmptyShortcutAction =
    | {
    type: 'add-node';
    kind: NodeKind;
    title?: string;
    imagePurpose?: 'character' | 'scene' | 'storyboard' | 'generic'
}
    | { type: 'apply-template'; templateId: string }
    | { type: 'open-chat'; hint?: string }
    | { type: 'open-flow-step'; step: FlowStep }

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

export function resolveStudioCanvasTemplate(
    templates: Template[],
    templateId: string
): Template | undefined {
    return templates.find((item) => item.id === templateId)
}

const FLOW_SHORTCUT_SKILL_PATTERNS: Record<string, RegExp> = {
    'story-script': /剧本|脚本|screenplay|script_writ/i,
    'character-sheet': /角色|三视|character/i,
    'reference-video': /全能参考|参考生视频|reference/i,
    'end-frame-video': /收尾帧|首尾帧|end.?frame|edge.?video|first.?last/i
}

const FLOW_SHORTCUT_EMPTY_HINT_KEYS: Record<string, string> = {
    'story-script': 'components.utils.studio.canvas.empty.guide.3379061f',
    'character-sheet': 'components.utils.studio.canvas.empty.guide.cc454749',
    'reference-video': 'components.utils.studio.canvas.empty.guide.f9f67035',
    'end-frame-video': 'components.utils.studio.canvas.empty.guide.567984fc'
}

export function resolveFlowShortcutSkillCode(
    skills: Array<{ skillCode: string; name?: string | null; description?: string | null; capability?: string | null }>,
    hint?: string
): string | undefined {
    const pattern = hint ? FLOW_SHORTCUT_SKILL_PATTERNS[hint] : undefined
    if (!pattern) return undefined
    return skills.find((skill) =>
        pattern.test(`${skill.skillCode} ${skill.name || ''} ${skill.description || ''} ${skill.capability || ''}`)
    )?.skillCode
}

export function resolveFlowShortcutEmptyHint(
    skills: Array<{ skillCode: string; name?: string | null; description?: string | null; capability?: string | null }>,
    selectedSkillCode: string,
    fallback: string
): string {
    const skill = skills.find((item) => item.skillCode === selectedSkillCode)
    if (!skill) return fallback
    const blob = `${skill.skillCode} ${skill.name || ''} ${skill.description || ''} ${skill.capability || ''}`
    const matchedHint = Object.entries(FLOW_SHORTCUT_SKILL_PATTERNS).find(([, pattern]) => pattern.test(blob))?.[0]
    const hintKey = matchedHint ? FLOW_SHORTCUT_EMPTY_HINT_KEYS[matchedHint] : undefined
    return (hintKey && translateGlobal(hintKey)) || fallback
}
