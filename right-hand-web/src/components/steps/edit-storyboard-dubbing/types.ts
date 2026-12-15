import type {DubbingPanel, StoryboardPanel, StoryboardVideoPanel} from '@/types/creation'
import type {StoryboardRecordRow} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import type {DubbingGenHistoryItem} from '@/utils/storyboard-dubbing-gen-history'
import type {Mirrored} from './use-mirrored'

export const navKeySource = '__source__'
export const navKeyLoading = '__loading__'

export const TAB_SWITCH_SKELETON_MS = 260

export type DubbingGenItem = DubbingGenHistoryItem

export type DubbingNavEntry = { key: string; type: 'source' | 'gen' | 'loading'; url?: string }

export type DubbingDraft = {
    dialogue: string
    emotion: string
    lipSync: boolean
    voiceName: string
    voiceAvatarUrl: string
    voiceLibraryId?: number
    voiceModelId?: number
    timbreCode?: string
}

export type DubbingPendingPayload = { mode: 'tts' | 'upload'; localFile: File | null }

export type ServerVideoThumb = {
    id: string
    url: string
    title?: string
    isSelected?: boolean
    _serverRow?: StoryboardRecordRow
}

export interface DubbingModalState {
    currentSceneIndex: Mirrored<number>
    leftPanelLoading: Mirrored<boolean>
    rightPanelLoading: Mirrored<boolean>
    pendingDubbingByIndex: Mirrored<Record<number, boolean>>
    pendingPayloadByIndex: Mirrored<Record<number, DubbingPendingPayload>>
    preConfirmPanelByIndex: Mirrored<Record<number, DubbingPanel>>
    confirmedDubbingThisSession: Mirrored<Set<number>>
    genHistoryByIndex: Mirrored<Record<number, DubbingGenItem[]>>
    genLoadingByPanelKey: Mirrored<Record<string, boolean>>
    selectedNavKeyByIndex: Mirrored<Record<number, string>>
    generatingMetaByIndex: Mirrored<
        Record<number, { voice: string; emotion: string; timeLabel: string }>
    >
    lipSyncProgressHintByIndex: Mirrored<Record<number, string>>
    isSettingFinalDubbing: Mirrored<boolean>
    isDeletingDubbingRecord: Mirrored<boolean>
    serverVideoRecordsByIndex: Mirrored<Record<number, ServerVideoThumb[]>>
    draftDialogue: Mirrored<string>
    draftEmotion: Mirrored<string>
    draftLipSync: Mirrored<boolean>
    draftVoiceName: Mirrored<string>
    draftVoiceAvatarUrl: Mirrored<string>
    draftVoiceLibraryId: Mirrored<number>
    draftVoiceModelId: Mirrored<number>
    draftTimbreCode: Mirrored<string>
    draftVoiceProviderHint: Mirrored<string>
    draftByIndex: Mirrored<Record<number, DubbingDraft>>
    voicePickerOpen: Mirrored<boolean>
    emotionNameToCode: Mirrored<Map<string, string>>
    emotionLabelOptions: Mirrored<string[]>
}

export interface DubbingModalPropsSnapshot {
    open: boolean
    sceneIndex: number
    dubbingPanels: DubbingPanel[]
    storyboardVideoPanels: StoryboardVideoPanel[]
    storyboardScriptPanels: StoryboardPanel[]
    batchGeneratingIndices: number[]
    editorScopeKey: string
}

export interface DubbingModalCtx {
    props: () => DubbingModalPropsSnapshot
    emitPanelsUpdate: (panels: DubbingPanel[]) => void
    emitOpenChange: (open: boolean) => void
    state: DubbingModalState
    refreshHeaderTabs: (force?: boolean) => Promise<void>
    route: () => RouteLikeLocation
    resetHeroVideoPreviewState: () => void
    resumeDubbingFollowGen: { current: number }
    serverVideoRecordsInflightByIndex: Map<number, Promise<void>>
    prefetchComposeGenHistoryInflight: { current: Promise<void> | null }
}
