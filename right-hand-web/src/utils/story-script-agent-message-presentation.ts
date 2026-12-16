import type {UserSkillRuntimeResponseMode} from '@/types/user-skill'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

export type StoryScriptAgentMessagePresentation = 'chat' | 'document'

export interface StoryScriptAgentContentPart {
    partSeq?: number | null
    type?: string | null
    slot?: string | null
    text?: string | null
}

export interface StoryScriptAgentPresentationInput {
    content: string
    responseMode?: UserSkillRuntimeResponseMode | string | null
    assistantContentSlot?: string | null
    status?: 'complete' | 'streaming' | 'error' | 'stopped'
    userPrompt?: string
}

const CHAT_CONTENT_SLOTS = new Set(['prompt', 'chat', 'reply', 'assistant'])

function presentationText(content: string): string {
    return String(content || '').trim()
}

export function resolveAssistantPrimaryContentSlot(parts?: StoryScriptAgentContentPart[] | null): string | null {
    const candidates = (parts || [])
        .filter((part) => part.type === 'TEXT' && part.slot !== 'thinking_trace')
        .filter((part) => String(part.text || '').trim())
    if (!candidates.length) return null
    return candidates.sort((left, right) => (left.partSeq ?? 0) - (right.partSeq ?? 0)).at(-1)?.slot ?? null
}

export function isConversationalUserPrompt(prompt: string): boolean {
    const text = String(prompt || '').trim()
    if (!text) return false
    if (matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.identity_question', 'iu')) {
        return true
    }
    if (
        /[?？]$/.test(text) &&
        text.length <= 48 &&
        !matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.task_keywords', 'iu')
    ) {
        return true
    }
    return false
}

export function looksLikeScreenplayContent(content: string): boolean {
    const text = presentationText(content)
    if (!text) return false
    if (/^\[STUDIO_MODE:SCREENPLAY\]/i.test(text)) return true
    if (matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.screenplay_scene_line', 'im'))
        return true
    if (matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.screenplay_scene_number', 'im'))
        return true
    if (matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.screenplay_scene_count', 'im'))
        return true
    if (matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.screenplay_numbered_scene', 'im'))
        return true
    if (
        /^《[^》]{1,48}》\s*[\r\n]/m.test(text) &&
        matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.screenplay_markers_basic', 'im')
    ) {
        return true
    }
    if (
        /^[\u4e00-\u9fa5A-Z（(【\[]?[\u4e00-\u9fa5A-Z·]{1,12}[\u4e00-\u9fa5A-Z）)\]】]?[\s\n:：]/m.test(text) &&
        text.length >= 180 &&
        matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.screenplay_markers_extended', 'im')
    ) {
        return true
    }
    if (
        matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.screenplay_scene_words', 'i') &&
        matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.screenplay_structure_words', 'i') &&
        text.length >= 80
    ) {
        return true
    }
    return false
}

export function looksLikeStrongConversationalAssistantContent(content: string): boolean {
    const text = presentationText(content)
    if (!text) return false
    if (matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.conversational_identity', 'iu'))
        return true
    if (matchesLocalizedPattern(text, 'components.utils.match.story_agent_message.conversational_capability', 'iu'))
        return true
    return false
}

export function looksLikeConversationalAssistantContent(content: string): boolean {
    const text = presentationText(content)
    if (!text) return false
    if (looksLikeStrongConversationalAssistantContent(text)) return true
    if (text.length <= 420 && !looksLikeScreenplayContent(text)) return true
    return false
}

export function resolveStoryScriptAgentMessagePresentation(
    input: StoryScriptAgentPresentationInput
): StoryScriptAgentMessagePresentation {
    const slot = String(input.assistantContentSlot || '')
        .trim()
        .toLowerCase()
    const content = presentationText(input.content)
    const streaming = input.status === 'streaming'
    const conversationalPrompt = isConversationalUserPrompt(input.userPrompt ?? '')

    if (input.responseMode === 'DIAGNOSTIC' || slot === 'diagnostic') return 'document'
    if (slot && CHAT_CONTENT_SLOTS.has(slot)) return 'chat'
    if (input.responseMode === 'CHAT') return 'chat'

    if (input.responseMode === 'SCREENPLAY') {
        if (streaming) {
            if (!content && conversationalPrompt) return 'chat'
            return 'document'
        }
        if (!content) return 'document'
        if (looksLikeScreenplayContent(content)) return 'document'
        if (looksLikeStrongConversationalAssistantContent(content)) return 'chat'
        return 'document'
    }

    if (slot === 'screenplay') {
        if (!content) return streaming ? 'document' : 'chat'
        return looksLikeScreenplayContent(content) ? 'document' : 'chat'
    }

    if (streaming && !content) {
        return conversationalPrompt ? 'chat' : 'document'
    }

    if (content) {
        if (looksLikeScreenplayContent(content)) return 'document'
        if (looksLikeConversationalAssistantContent(content)) return 'chat'
        return 'chat'
    }

    return conversationalPrompt ? 'chat' : 'document'
}
