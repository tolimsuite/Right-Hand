import {translate as translateGlobal} from '@/locales'
import type {UserSkillDefinition, UserSkillRuntimeResponseMode, UserSkillRuntimeRunHandle} from '@/types/user-skill'
import type {StoryScriptAgentProjectState} from '@/utils/story-script-agent-state'
import {type AgentThinkingStep, inferAgentThinkingStepKind} from '@/utils/agent-thinking-steps'
import {looksLikeScreenplayContent} from '@/utils/story-script-agent-message-presentation'

const MAX_THINKING_STEPS = 24

export function isRuntimeTerminalStatus(status: string): boolean {
    return status === 'SUCCEEDED' || status === 'FAILED' || status === 'CANCELED'
}

export function runtimeExecutionKey(runId: number, generation?: number | null): string {
    return `${runId}:${generation ?? 0}`
}

export function isScreenplayRuntimeSkill(skill: UserSkillDefinition): boolean {
    return skill.capability === 'SCRIPT_WRITING' && skill.outputKind === 'SCREENPLAY'
}

export function resolveSkillRuntimeModelCode(
    skill: UserSkillDefinition | null | undefined,
    preferredModelCode?: string | null
): string {
    const models = (skill?.models ?? []).filter((model) => String(model.modelCode || '').trim())
    const preferred = String(preferredModelCode || '').trim()
    if (preferred && models.some((model) => model.modelCode === preferred)) return preferred

    const declaredDefault = String(skill?.defaultModelCode || '').trim()
    if (declaredDefault && models.some((model) => model.modelCode === declaredDefault)) {
        return declaredDefault
    }
    return String(models.find((model) => model.defaultModel)?.modelCode || models[0]?.modelCode || '')
}

export function mergeRuntimeSkills(
    availableSkills: UserSkillDefinition[],
    stored: StoryScriptAgentProjectState | null
): UserSkillDefinition[] {
    const activeSkill = stored?.activeRun ? stored.skill : null
    if (!activeSkill || availableSkills.some((item) => item.skillCode === activeSkill.skillCode)) {
        return availableSkills
    }
    return [activeSkill, ...availableSkills]
}

export function completedStatusText(mode: UserSkillRuntimeResponseMode): string {
    if (mode === 'CHAT') return translateGlobal('components.supporting.utils.story.script.agent.runtime.efdf82fa')
    return mode === 'DIAGNOSTIC'
        ? translateGlobal('components.supporting.utils.story.script.agent.runtime.9a4fccae')
        : translateGlobal('components.supporting.utils.story.script.agent.runtime.92469eda')
}

export function runtimeResponseMode(
    handle: UserSkillRuntimeRunHandle,
    fallback: UserSkillRuntimeResponseMode
): UserSkillRuntimeResponseMode {
    if (handle.responseMode === 'DIAGNOSTIC' || handle.qualityMode === 'REVIEW_ONLY') return 'DIAGNOSTIC'
    if (handle.responseMode === 'SCREENPLAY') return 'SCREENPLAY'
    if (handle.responseMode === 'CHAT') {
        if (fallback === 'SCREENPLAY' && !isRuntimeTerminalStatus(String(handle.status || ''))) {
            return 'SCREENPLAY'
        }
        if (fallback === 'SCREENPLAY') {
            const output = String(handle.assistantMessage || handle.outputText || '')
            if (looksLikeScreenplayContent(output)) return 'SCREENPLAY'
        }
        return 'CHAT'
    }
    return fallback
}

export function runtimeStageText(stage?: string | null, message?: string | null): string {
    if (message?.trim()) return message.trim()
    const normalized = String(stage || '')
        .trim()
        .toUpperCase()
    if (normalized === 'VALIDATING')
        return translateGlobal('components.supporting.utils.story.script.agent.runtime.7af53d7a')
    if (normalized === 'PLANNING')
        return translateGlobal('components.supporting.utils.story.script.agent.runtime.b709acc6')
    if (normalized === 'WAITING_USER')
        return translateGlobal('components.supporting.utils.story.script.agent.runtime.0cb915bd')
    if (normalized === 'WRITING')
        return translateGlobal('components.supporting.utils.story.script.agent.runtime.d338aade')
    if (normalized === 'REVIEWING')
        return translateGlobal('components.supporting.utils.story.script.agent.runtime.616b5f51')
    if (normalized === 'GENERATING_MEDIA')
        return translateGlobal('components.supporting.utils.story.script.agent.runtime.af8f1d7f')
    if (normalized === 'FINALIZING')
        return translateGlobal('components.supporting.utils.story.script.agent.runtime.55efc428')
    return translateGlobal('components.supporting.utils.story.script.agent.runtime.1a68d750')
}

export function runtimeThinkingStep(
    stage?: string | null,
    message?: string | null,
    startedAt?: string | null,
    identity?: string | number | null
): AgentThinkingStep {
    const normalizedStage =
        String(stage || 'progress')
            .trim()
            .toLowerCase() || 'progress'
    const label = runtimeStageText(stage, message)
    const normalizedIdentity = String(identity ?? 'snapshot').trim() || 'snapshot'
    return {
        id: `runtime-${normalizedStage}-${normalizedIdentity}`,
        kind: inferAgentThinkingStepKind(label),
        label,
        status: 'active',
        startedAt: startedAt || new Date().toISOString()
    }
}

export function mergeRuntimeThinkingStep(
    steps: AgentThinkingStep[] | undefined,
    nextStep: AgentThinkingStep
): AgentThinkingStep[] {
    const current = steps ?? []
    const existingIndex = current.findIndex((step) => step.id === nextStep.id)
    if (existingIndex >= 0) {
        const existing = current[existingIndex]
        return [
            ...current
                .filter((_, index) => index !== existingIndex)
                .map((step) => ({...step, status: 'done' as const})),
            {...existing, ...nextStep, startedAt: existing.startedAt || nextStep.startedAt}
        ].slice(-MAX_THINKING_STEPS)
    }
    return [...current.map((step) => ({...step, status: 'done' as const})), nextStep].slice(-MAX_THINKING_STEPS)
}
