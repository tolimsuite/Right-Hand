import type {UserModelListItem} from '@/types/business-api'
import {resolveCapabilityRecord, resolveModelPromptCharacterLimit} from '@/utils/model-capability'

export function resolveStudioComposerPromptCharacterLimit(
    model: UserModelListItem | null | undefined,
    prompt: string,
    capabilityCode = model?.capabilityCode
): number {
    const presentation = model?.availableCapabilities?.find((option) => option.code === capabilityCode)?.presentation
    const selected =
        model && presentation
            ? {
                  ...model,
                  capability: {...resolveCapabilityRecord(model), ...presentation}
              }
            : model
    return resolveModelPromptCharacterLimit(selected, prompt, Number.POSITIVE_INFINITY)
}

export function canApplyStudioComposerPromptChange(
    previousPrompt: string,
    nextPrompt: string,
    resolveLimit: (prompt: string) => number
): boolean {
    return nextPrompt.length <= resolveLimit(nextPrompt) || nextPrompt.length < previousPrompt.length
}
