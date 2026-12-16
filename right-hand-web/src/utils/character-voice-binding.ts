import type {RoleVoiceBindingVO} from '@/types/business-api'

export type CharacterFormVoiceFields = {
    voiceover?: string
    voiceoverId?: string
    voiceoverAvatarUrl?: string
    voiceoverPreviewUrl?: string
}

export function roleVoiceBindingToFormFields(binding?: RoleVoiceBindingVO | null): CharacterFormVoiceFields {
    if (!(binding?.personalAudioAssetId || binding?.voiceLibraryId) || !String(binding.voiceName || '').trim()) {
        return {
            voiceover: undefined,
            voiceoverId: undefined,
            voiceoverAvatarUrl: undefined,
            voiceoverPreviewUrl: undefined
        }
    }
    return {
        voiceover: String(binding.voiceName || '').trim(),
        voiceoverId: binding.personalAudioAssetId
            ? 'personal:' + binding.personalAudioAssetId
            : String(binding.voiceLibraryId),
        voiceoverAvatarUrl: String(binding.avatarUrl || '').trim() || undefined,
        voiceoverPreviewUrl: String(binding.sampleUrl || '').trim() || undefined
    }
}

export function applyVoiceFieldsToCharacterForms<T extends CharacterFormVoiceFields>(
    forms: T[],
    fields: CharacterFormVoiceFields
): void {
    for (const form of forms) {
        form.voiceover = fields.voiceover
        form.voiceoverId = fields.voiceoverId
        form.voiceoverAvatarUrl = fields.voiceoverAvatarUrl
        form.voiceoverPreviewUrl = fields.voiceoverPreviewUrl
    }
}
