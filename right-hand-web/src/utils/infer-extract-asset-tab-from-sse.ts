import {includesLocalizedText} from '@/utils/localized-text-match'

export type ExtractAssetTabKey = 'scene' | 'character' | 'prop'

export function inferExtractAssetTabFromSse(p: {
    stage?: string | null
    stepTitle?: string | null
    message?: string | null
}): ExtractAssetTabKey | null {
    const rawStage = String(p.stage || '')
        .trim()
        .toLowerCase()
    if (rawStage) {
        if (rawStage === 'scene' || rawStage.includes('scene')) return 'scene'
        if (rawStage === 'character' || rawStage.includes('character') || rawStage.includes('role')) return 'character'
        if (rawStage === 'prop' || rawStage.includes('prop')) return 'prop'
    }
    const text = `${String(p.stepTitle || '')} ${String(p.message || '')}`.toLowerCase()
    if (!text.trim()) return null
    if (includesLocalizedText(text, 'components.supporting.utils.character.setting.profile.core.display_prefix_scene'))
        return 'scene'
    if (
        includesLocalizedText(
            text,
            'components.supporting.utils.character.setting.profile.core.display_prefix_character'
        )
    )
        return 'character'
    if (includesLocalizedText(text, 'components.supporting.utils.character.setting.profile.core.display_prefix_prop'))
        return 'prop'
    return null
}
