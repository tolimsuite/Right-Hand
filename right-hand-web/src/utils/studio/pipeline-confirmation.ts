import {matchesLocalizedPattern} from '@/utils/localized-text-match'

export function isStudioPipelineConfirmationReply(text: string | null | undefined): boolean {
    const value = String(text ?? '').trim()
    if (!value) return false
    return matchesLocalizedPattern(value, 'components.utils.match.pipeline_confirmation.confirmation', 'i')
}
