import {translate as translateGlobal} from '@/locales'
import type {AssistantCapabilities, AssistantModule} from '@/types/assistant-api'

const unavailableKey = 'components.supporting.assistant.capabilities.unavailable'
const executionUnavailableKey = 'components.supporting.assistant.capabilities.execution_unavailable'
const safeReasonKeys = new Map([
    ['MODULE_AGENT_UNAVAILABLE', 'components.supporting.assistant.capabilities.module_agent_unavailable'],
    ['MODULE_EXECUTOR_UNAVAILABLE', 'components.supporting.assistant.capabilities.module_executor_unavailable'],
    ['SPATIAL_ENGINE_UNAVAILABLE', 'components.supporting.assistant.capabilities.spatial_engine_unavailable']
])

function safeReason(code: string): string | undefined {
    const key = safeReasonKeys.get(code)
    return key ? translateGlobal(key) : undefined
}

export function assistantCapabilitiesForModule(
    value: AssistantCapabilities,
    moduleCode: AssistantModule
): AssistantCapabilities {
    if (value.transport === 'MAIN' && value.moduleCapabilities === undefined) return value
    const candidates = Array.isArray(value.moduleCapabilities)
        ? value.moduleCapabilities.filter((item) => item?.moduleCode === moduleCode)
        : []
    const selected = candidates.length === 1 && value.modules.includes(moduleCode) ? candidates[0] : undefined
    const operationPolicyReady =
        moduleCode !== 'SPATIAL_PREVIS' ||
        (selected?.operationMode === 'GUIDANCE_ONLY' && selected.engineAvailable === false)
    const planningAvailable = operationPolicyReady && selected?.planningAvailable === true
    const executionAvailable = planningAvailable && selected?.executionAvailable === true
    const unavailable = translateGlobal(unavailableKey)
    const executionUnavailable = translateGlobal(executionUnavailableKey)
    return {
        ...value,
        planningAvailable,
        executionAvailable,
        planningUnavailableReason: planningAvailable
            ? undefined
            : safeReason(selected?.planningUnavailableReasonCode || '') || unavailable,
        executionUnavailableReason: executionAvailable
            ? undefined
            : safeReason(selected?.executionUnavailableReasonCode || '') ||
              (!planningAvailable ? safeReason(selected?.planningUnavailableReasonCode || '') : undefined) ||
              executionUnavailable
    }
}
