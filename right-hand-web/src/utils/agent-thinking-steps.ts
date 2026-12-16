import {translate as translateGlobal} from '@/locales'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

export type AgentThinkingStepKind =
    'read_document' | 'read_skill' | 'brainstorm' | 'read_file' | 'edit_file' | 'organize' | 'analyze' | 'generic'

export type AgentThinkingStepStatus = 'active' | 'done'

export interface AgentThinkingStep {
    id: string
    kind: AgentThinkingStepKind
    label: string
    status: AgentThinkingStepStatus
    durationMs?: number
    startedAt?: string
}

export interface AgentThinkingTraceInput {
    steps?: AgentThinkingStep[]
    reasoning?: string
    live: boolean
    startedAt?: string | number | null
    completedAt?: string | number | null
}

export interface AgentThinkingTraceView {
    steps: AgentThinkingStep[]
    elapsedSeconds: number
    totalSeconds: number
    activeStep: AgentThinkingStep | null
    showOrganizing: boolean
    operationCount: number
}

const STEP_KIND_PATTERN_KEYS: Array<[string, AgentThinkingStepKind]> = [
    ['components.utils.match.agent_thinking.read_document', 'read_document'],
    ['components.utils.match.agent_thinking.read_skill', 'read_skill'],
    ['components.utils.match.agent_thinking.brainstorm', 'brainstorm'],
    ['components.utils.match.agent_thinking.edit_file', 'edit_file'],
    ['components.utils.match.agent_thinking.read_file', 'read_file'],
    ['components.utils.match.agent_thinking.organize', 'organize'],
    ['components.utils.match.agent_thinking.analyze', 'analyze']
]

export function inferAgentThinkingStepKind(label: string): AgentThinkingStepKind {
    const text = String(label || '').trim()
    for (const [key, kind] of STEP_KIND_PATTERN_KEYS) {
        if (matchesLocalizedPattern(text, key, 'i')) return kind
    }
    return 'generic'
}

export function parseReasoningToThinkingSteps(reasoning: string, live: boolean): AgentThinkingStep[] {
    const lines = String(reasoning || '')
        .split('\n')
        .map((line) => line.trim())
        .filter(Boolean)
    if (!lines.length) return []
    return lines.map((label, index) => ({
        id: `reasoning-${index}`,
        kind: inferAgentThinkingStepKind(label),
        label,
        status: live && index === lines.length - 1 ? 'active' : 'done'
    }))
}

export function resolveAgentThinkingSteps(
    steps: AgentThinkingStep[] | undefined,
    reasoning: string | undefined,
    live: boolean
): AgentThinkingStep[] {
    if (steps?.length) {
        if (!live) {
            return steps.map((step) => ({...step, status: 'done' as const}))
        }
        const activeIndex = steps.findIndex((step) => step.status === 'active')
        if (activeIndex >= 0) return steps
        return steps.map((step, index) => ({
            ...step,
            status: index === steps.length - 1 ? 'active' : 'done'
        }))
    }
    return parseReasoningToThinkingSteps(reasoning ?? '', live)
}

function toTimestamp(value: string | number | null | undefined): number | null {
    if (value == null || value === '') return null
    if (typeof value === 'number') return Number.isFinite(value) ? value : null
    const parsed = Date.parse(value)
    return Number.isFinite(parsed) ? parsed : null
}

export function formatAgentThinkingSeconds(totalMs: number): number {
    return Math.max(0, Math.round(totalMs / 1000))
}

export function resolveAgentThinkingTrace(input: AgentThinkingTraceInput): AgentThinkingTraceView {
    const steps = resolveAgentThinkingSteps(input.steps, input.reasoning, input.live)
    const startedAt = toTimestamp(input.startedAt) ?? Date.now()
    const completedAt = toTimestamp(input.completedAt)
    const now = Date.now()
    const elapsedMs = input.live ? now - startedAt : (completedAt ?? now) - startedAt
    const activeStep = input.live ? (steps.find((step) => step.status === 'active') ?? steps.at(-1) ?? null) : null
    const showOrganizing =
        input.live &&
        (!steps.length ||
            activeStep?.kind === 'organize' ||
            matchesLocalizedPattern(
                activeStep?.label ?? '',
                'components.utils.match.agent_thinking.organizing_short',
                'i'
            ))

    return {
        steps,
        elapsedSeconds: formatAgentThinkingSeconds(elapsedMs),
        totalSeconds: formatAgentThinkingSeconds(completedAt != null ? completedAt - startedAt : elapsedMs),
        activeStep,
        showOrganizing,
        operationCount: input.live ? steps.filter((step) => step.status === 'done').length : steps.length
    }
}

export function buildAgentThinkingSteps(
    content: string,
    referenceCount: number,
    generatedCount: number
): AgentThinkingStep[] {
    const subject = content.length > 28 ? `${content.slice(0, 28)}…` : content
    const steps: AgentThinkingStep[] = []
    let index = 0
    const push = (kind: AgentThinkingStepKind, label: string, status: AgentThinkingStepStatus = 'done') => {
        steps.push({id: `step-${index++}`, kind, label, status})
    }

    if (referenceCount > 0) {
        push(
            'read_document',
            translateGlobal('components.supporting.utils.agent.thinking.steps.50454c1b', {p0: referenceCount ?? ''})
        )
    }
    push('read_skill', translateGlobal('components.supporting.utils.agent.thinking.steps.22836595'))
    push('analyze', translateGlobal('components.supporting.utils.agent.thinking.steps.38e25d60', {p0: subject ?? ''}))
    if (generatedCount > 0) {
        push('brainstorm', translateGlobal('components.supporting.utils.agent.thinking.steps.e2d9728d'))
        push(
            'organize',
            translateGlobal('components.supporting.utils.agent.thinking.steps.f12f9c10', {p0: generatedCount ?? ''}),
            'active'
        )
    } else {
        push('brainstorm', translateGlobal('components.supporting.utils.agent.thinking.steps.a999f2a1'))
        push('organize', translateGlobal('components.supporting.utils.agent.thinking.steps.c9d9df01'), 'active')
    }
    return steps
}

export function buildFlowAgentPreflightStep(skillName: string): AgentThinkingStep {
    const label =
        String(skillName || '').trim() || translateGlobal('components.supporting.utils.agent.thinking.steps.5f0a8e26')
    return {
        id: 'flow-preflight-skill',
        kind: 'read_skill',
        label: translateGlobal('components.supporting.utils.agent.thinking.steps.ecb25e65', {p0: label ?? ''}),
        status: 'active'
    }
}

export function advanceAgentThinkingStep(steps: AgentThinkingStep[], nextIndex: number): AgentThinkingStep[] {
    return steps.map((step, index) => ({
        ...step,
        status: index < nextIndex ? ('done' as const) : index === nextIndex ? ('active' as const) : step.status
    }))
}
