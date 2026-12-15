import {createContext} from 'react'
import type {ExtractModalScope} from '@/components/steps/extract-agent-modal'
import type {GlobalSettingData, StoryboardPanel} from '@/types/creation'
import type {StoryScriptFlushResult} from '@/utils/story-script-persistence'

export interface CreateFlowGlobalSettingContext {
    confirmLoading: boolean
    titleDraft: string
    projectTypeDraft: 'movie' | 'series'
    draft: GlobalSettingData
    projectTypeLocked: boolean
    showModal: boolean
    syncFromStore: () => void
    openModal: () => void
    setTitleDraft: (value: string) => void
    setProjectTypeDraft: (value: 'movie' | 'series') => void
    updateField: <K extends keyof GlobalSettingData>(key: K, value: GlobalSettingData[K]) => void
    patchStyle: (
        patch: Pick<
            GlobalSettingData,
            'selectedStyle' | 'myStyles' | 'style' | 'styleSelectionTouched' | 'styleLocked'
        >
    ) => void
    save: () => Promise<boolean>
    contentConfigLocked?: boolean
    contentConfigLockReason?: 'storyboard' | 'assets'
}

export interface PreviewExportBridge {
    exportFullVideo: () => Promise<{
        videoUrl: string
        needReaudit?: boolean
        episodeEditorId?: number
    } | null>
    exportSegments: () => Promise<void>
    exporting: boolean
    segmentsDownloading: boolean
}

export interface CreateFlowShellContext {
    goToStep: (stepIndex: number) => void
    stopExtractAssets: () => void | Promise<void>
    openExtractModalFromScp: (scope: Exclude<ExtractModalScope, 'all'>) => void
    openContinueExtractModal: () => void
    dismissScriptChangeLightBanner: () => void
    jumpToStoryboardScriptFromVideo: (panelIndex: number) => void
    clearStoryboardScriptJumpTooltip: () => void
    storyboardScriptTooltipTargetIndex: number | null
    storyboardScriptTooltipKey: number
    syncVideoAndDubbingFromScriptPanels: (panels: StoryboardPanel[]) => void
    setDubbingGenerating: (v: boolean) => void
    storyboardListLoading: boolean
    storyboardListSyncReady: boolean
    globalSetting: CreateFlowGlobalSettingContext
    openProjectGenConfig: () => void
    registerPreviewExportBridge: (bridge: PreviewExportBridge | null) => void
    notifyPreviewExportSuccess: (videoUrl: string) => void
    registerStoryScriptFlush?: (flush: (() => Promise<StoryScriptFlushResult>) | null) => void
    embeddedEpisodeId?: number | null
}

export const createFlowShellContext = createContext<CreateFlowShellContext | null>(null)
