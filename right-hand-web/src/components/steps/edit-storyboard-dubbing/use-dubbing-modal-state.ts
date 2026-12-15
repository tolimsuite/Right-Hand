'use client'

import {useTranslation} from '@/locales'
import type {DubbingPanel} from '@/types/creation'
import type {DubbingDraft, DubbingGenItem, DubbingModalState, DubbingPendingPayload, ServerVideoThumb} from './types'
import {useMirrored} from './use-mirrored'

export function useDubbingModalState(): DubbingModalState {
    const translate = useTranslation()
    const currentSceneIndex = useMirrored(0)
    const leftPanelLoading = useMirrored(false)
    const rightPanelLoading = useMirrored(false)

    const pendingDubbingByIndex = useMirrored<Record<number, boolean>>({})
    const pendingPayloadByIndex = useMirrored<Record<number, DubbingPendingPayload>>({})
    const preConfirmPanelByIndex = useMirrored<Record<number, DubbingPanel>>({})
    const confirmedDubbingThisSession = useMirrored<Set<number>>(() => new Set())

    const genHistoryByIndex = useMirrored<Record<number, DubbingGenItem[]>>({})
    const genLoadingByPanelKey = useMirrored<Record<string, boolean>>({})
    const selectedNavKeyByIndex = useMirrored<Record<number, string>>({})
    const generatingMetaByIndex = useMirrored<
        Record<number, { voice: string; emotion: string; timeLabel: string }>
    >({})
    const lipSyncProgressHintByIndex = useMirrored<Record<number, string>>({})

    const isSettingFinalDubbing = useMirrored(false)
    const isDeletingDubbingRecord = useMirrored(false)
    const serverVideoRecordsByIndex = useMirrored<Record<number, ServerVideoThumb[]>>({})

    const draftDialogue = useMirrored('')
    const draftEmotion = useMirrored(translate('components.steps.edit.storyboard.dubbing.use.dubbing.modal.state.a18f2e95'))
    const draftLipSync = useMirrored(false)
    const draftVoiceName = useMirrored('')
    const draftVoiceAvatarUrl = useMirrored('')
    const draftVoiceLibraryId = useMirrored(0)
    const draftVoiceModelId = useMirrored(0)
    const draftTimbreCode = useMirrored('')
    const draftVoiceProviderHint = useMirrored('')
    const draftByIndex = useMirrored<Record<number, DubbingDraft>>({})

    const voicePickerOpen = useMirrored(false)
    const emotionNameToCode = useMirrored<Map<string, string>>(() => new Map())
    const emotionLabelOptions = useMirrored<string[]>([])

    return {
        currentSceneIndex,
        leftPanelLoading,
        rightPanelLoading,
        pendingDubbingByIndex,
        pendingPayloadByIndex,
        preConfirmPanelByIndex,
        confirmedDubbingThisSession,
        genHistoryByIndex,
        genLoadingByPanelKey,
        selectedNavKeyByIndex,
        generatingMetaByIndex,
        lipSyncProgressHintByIndex,
        isSettingFinalDubbing,
        isDeletingDubbingRecord,
        serverVideoRecordsByIndex,
        draftDialogue,
        draftEmotion,
        draftLipSync,
        draftVoiceName,
        draftVoiceAvatarUrl,
        draftVoiceLibraryId,
        draftVoiceModelId,
        draftTimbreCode,
        draftVoiceProviderHint,
        draftByIndex,
        voicePickerOpen,
        emotionNameToCode,
        emotionLabelOptions
    }
}
