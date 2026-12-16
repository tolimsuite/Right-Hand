import {translate as translateGlobal} from '@/locales'
import type {ConversationPlanStep, ConversationState} from '@/types'

export const DEFAULT_CONVERSATION: ConversationState = {
    phase: 'idle',
    goal: '',
    parameters: {},
    planSteps: [],
    updatedAt: new Date(0).toISOString()
}

const STANDARD_PLAN_KEYS: Array<{id: ConversationPlanStep['id']; labelKey: string; credits: number}> = [
    {id: 'screenplay', labelKey: 'components.utils.studio.conversation.3aca53b9', credits: 2},
    {id: 'assets', labelKey: 'components.utils.studio.conversation.161ab797', credits: 18},
    {id: 'storyboard', labelKey: 'components.utils.studio.conversation.5e65b445', credits: 12},
    {id: 'video', labelKey: 'components.utils.studio.conversation.051470c8', credits: 40}
]

function standardPlan(): ConversationPlanStep[] {
    return STANDARD_PLAN_KEYS.map(({id, labelKey, credits}) => ({
        id,
        label: translateGlobal(labelKey),
        status: 'pending',
        credits
    }))
}

export function beginConversation(goal: string): ConversationState {
    return {
        phase: 'clarifying',
        goal: goal.trim(),
        parameters: {},
        pendingField: 'durationSeconds',
        planSteps: [],
        updatedAt: new Date().toISOString()
    }
}

export function parseDuration(value: string): number | null {
    const chineseMinutes = value.match(/(\d+(?:\.\d+)?)\s*(?:\u5206\u949f|\u5206)/)
    const chineseSeconds = chineseMinutes ? null : value.match(/(\d+(?:\.\d+)?)\s*\u79d2/)
    const englishMinutes =
        chineseMinutes || chineseSeconds ? null : value.match(/(\d+(?:\.\d+)?)\s*(?:min(?:ute)?s?|m)\b/i)
    const englishSeconds =
        chineseMinutes || chineseSeconds || englishMinutes
            ? null
            : value.match(/(\d+(?:\.\d+)?)\s*(?:sec(?:ond)?s?|s)\b/i)
    const match = chineseMinutes ?? chineseSeconds ?? englishMinutes ?? englishSeconds
    if (!match) return null
    const amount = Number(match[1])
    if (!Number.isFinite(amount) || amount <= 0) return null
    return Math.round(amount * (chineseSeconds || englishSeconds ? 1 : 60))
}

export function answerConversation(current: ConversationState, answer: string): ConversationState {
    if (current.pendingField === 'durationSeconds') {
        const durationSeconds = parseDuration(answer)
        if (!durationSeconds) return current
        return {
            ...current,
            parameters: {...current.parameters, durationSeconds},
            pendingField: 'style',
            updatedAt: new Date().toISOString()
        }
    }
    if (current.pendingField === 'style' && answer.trim()) {
        return {
            ...current,
            phase: 'awaiting_confirmation',
            parameters: {...current.parameters, style: answer.trim()},
            pendingField: undefined,
            planSteps: standardPlan(),
            updatedAt: new Date().toISOString()
        }
    }
    return current
}
