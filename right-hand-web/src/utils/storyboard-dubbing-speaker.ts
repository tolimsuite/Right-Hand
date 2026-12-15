import {translate as translateGlobal} from '@/locales'
import type {UserStoryboardListRow, UserStoryboardSpeakerVoice} from '@/types/business-api'

export function formatStoryboardSpeakerRoles(roles: string[] | null | undefined): string {
    const list = (Array.isArray(roles) ? roles : [])
        .map((r) => String(r ?? '').trim())
        .filter(Boolean)
    return list.length
        ? list.join(translateGlobal('components.shared.bac0ba03'))
        : translateGlobal('components.supporting.utils.storyboard.dubbing.speaker.cf2c0f87')
}

export function resolveStoryboardPrimarySpeakerVoice(
    voices: UserStoryboardSpeakerVoice[] | null | undefined
): UserStoryboardSpeakerVoice | null {
    if (!Array.isArray(voices) || !voices.length) return null
    const boundWithName = voices.find(
        (v) => v != null && v.voiceBound && String(v.voiceName ?? '').trim()
    )
    if (boundWithName) return boundWithName
    const bound = voices.find((v) => v != null && v.voiceBound)
    if (bound) return bound
    return voices.find((v) => v != null) ?? null
}

export function resolveStoryboardDubbingVoiceDisplayName(
    voice: UserStoryboardSpeakerVoice | null | undefined
): string {
    if (!voice) return translateGlobal('components.supporting.utils.storyboard.dubbing.speaker.424c3afa')
    const name = String(voice.voiceName ?? '').trim()
    if (name) return name
    if (voice.voiceBound) return translateGlobal('components.supporting.utils.storyboard.dubbing.speaker.e62776b1')
    return translateGlobal('components.supporting.utils.storyboard.dubbing.speaker.424c3afa')
}

export function resolveBatchDubbingCardSpeakerMeta(input: {
    speakerRoles?: string[] | null
    speakerVoices?: UserStoryboardSpeakerVoice[] | null
    fallbackSpeakerRole?: string | null
    fallbackVoiceName?: string | null
}): { speakerRole: string; voiceName: string } {
    let speakerRole = formatStoryboardSpeakerRoles(input.speakerRoles)
    if (speakerRole === translateGlobal('components.supporting.utils.storyboard.dubbing.speaker.cf2c0f87')) {
        const fallback = String(input.fallbackSpeakerRole ?? '').trim()
        if (fallback) speakerRole = fallback
    }
    const primaryVoice = resolveStoryboardPrimarySpeakerVoice(input.speakerVoices)
    let voiceName = resolveStoryboardDubbingVoiceDisplayName(primaryVoice)
    if (voiceName === translateGlobal('components.supporting.utils.storyboard.dubbing.speaker.424c3afa')) {
        const fallback = String(input.fallbackVoiceName ?? '').trim()
        if (fallback) voiceName = fallback
    }
    return {speakerRole, voiceName}
}

export function storyboardRowHasDubbingDialogue(row: UserStoryboardListRow | null | undefined): boolean {
    if (!row) return false
    const dialogue = String(row.dialogueText ?? '').trim()
    if (dialogue) return true
    const voiceType = String(row.voiceType ?? '').trim()
    return !!voiceType
}

export function storyboardRowNeedsNoDubbing(
    row: UserStoryboardListRow | null | undefined
): boolean {
    if (!row) return false
    const hasSpeakerRole = Array.isArray(row.speakerRoles) && row.speakerRoles.length > 0
    const hasSpeakerVoice = Array.isArray(row.speakerVoices) && row.speakerVoices.length > 0
    return !hasSpeakerRole && !hasSpeakerVoice
}
