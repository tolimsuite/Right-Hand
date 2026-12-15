import {translate as translateGlobal} from '@/locales'
import type {GlobalSettingData, WorkData} from '@/types/creation'
import type {UserProjectType} from '@/types/business-api'
import type {TaskPartialFailedData} from '@/utils/task-partial-failed'
import {EMPTY_COUNT_PROGRESS} from '@/utils/task-sse-progress-text'
import {DEFAULT_SHOT_DENSITY} from '@/utils/storyboard-shot-density'
import type {ContextActions} from './context-slice'
import type {ExtractActions} from './extract-slice'
import type {ModalTaskActions} from './modal-task-slice'
import type {Step3Actions} from './step3-slice'
import type {Step4Actions} from './step4-slice'
import type {
    CharacterImage,
    ExtractAgents,
    ExtractModelCodesMap,
    ExtractUiScopeSnapshot,
    OptionalModelCodesScopeSnapshot,
    PendingExtractFormAssetItem,
    SceneGenerationStatus,
    SceneImage,
    Step3GenVisualScopeMaps,
    Step4PlusLiveGenSnapshot,
    StoryboardVideoSettingsScopeSnapshot
} from './types'
import type {VideoBatchActions} from './video-batch-slice'

export function createInitialCreationState() {
    return {
        workTitle: translateGlobal('components.supporting.stores.canvas.creation.state.9a5f9082'),

        currentStepIndex: 0,

        currentProjectId: null as number | null,
        currentEpisodeId: null as number | null,
        currentProjectType: null as UserProjectType | null,
        seriesFlowEnteredStoryScript: false,
        seriesEpisodeListTotal: null as number | null,
        currentProjectStatus: null as number | null,
        currentProjectStatusReason: null as string | null,
        currentProjectIsPublic: null as string | null,
        currentEpisodeEditorId: null as number | null,
        currentFinalVideoUrl: null as string | null,
        currentPendingVideoUrl: null as string | null,
        currentExportStatus: null as number | null,
        currentEpisodeStatus: null as number | null,
        currentEpisodeStatusReason: null as string | null,

        formData: {
            globalSetting: {
                title: '',
                genre: '',
                style: '',
                description: '',
                aspectRatio: '16:9' as const,
                scriptType: 'plot' as const,
                modelStrategy: 'economy' as const,
                creationMode: 'pro' as const,
                selectedStyle: null as GlobalSettingData['selectedStyle'],
                styleSelectionTouched: false,
                styleLocked: false,
                myStyles: [] as Array<{ id: string; name: string; thumbnail: string }>
            },
            storyScript: {
                content: ''
            },
            sceneCharacter: {
                characters: [] as string[],
                scenes: [] as string[],
                props: [] as string[]
            },
            storyboardScript: {
                panels: [] as import('@/types/creation').StoryboardPanel[]
            },
            storyboardVideo: {
                panels: [] as import('@/types/creation').StoryboardVideoPanel[]
            },
            dubbing: {
                voiceActors: [] as string[],
                bgm: '',
                panels: [] as import('@/types/creation').DubbingPanel[]
            }
        } as WorkData,

        step3AssetListSyncReady: false,

        showExtractAgentModal: false,
        isExtractingAssets: false,
        extractingStage: 'scene' as 'scene' | 'character' | 'prop',
        extractingStages: {
            scene: false,
            character: false,
            prop: false
        },
        extractingTaskProgress: {
            percent: 0,
            stepTitle: '',
            message: '',
            stepIndex: null as number | null,
            stepTotal: null as number | null
        },
        extractAgents: {
            scene: {id: '', name: '', desc: '', thumbnail: ''},
            character: {id: '', name: '', desc: '', thumbnail: ''},
            prop: {id: '', name: '', desc: '', thumbnail: ''}
        } as ExtractAgents,
        extractModelCodes: {
            scene: '',
            character: '',
            prop: ''
        } as ExtractModelCodesMap,
        extractImageModelCodes: {
            scene: '',
            character: '',
            prop: ''
        } as ExtractModelCodesMap,
        optionalModelCodesByScope: {} as Record<string, OptionalModelCodesScopeSnapshot>,
        storyboardVideoSettingsByScope: {} as Record<string, StoryboardVideoSettingsScopeSnapshot>,

        sceneImages: {} as Record<number, SceneImage[]>,
        characterImages: {} as Record<number, CharacterImage[]>,
        propImages: {} as Record<number, CharacterImage[]>,
        characterFormImages: {} as Record<string, CharacterImage[]>,
        propFormImages: {} as Record<string, CharacterImage[]>,
        manualScenes: [] as number[],
        manualSceneAssetIds: [] as number[],
        manualCharacters: [] as number[],
        manualProps: [] as number[],
        manualStoryboardIds: [] as number[],
        characterForms: {} as Record<number, Array<{ name: string; voiceover?: string }>>,
        propForms: {} as Record<number, Array<{ name: string }>>,
        sceneGenerationStatus: {} as Record<number, SceneGenerationStatus>,
        characterFormGenerationStatus: {} as Record<string, SceneGenerationStatus>,
        propFormGenerationStatus: {} as Record<string, SceneGenerationStatus>,
        step3GenVisualByScope: {} as Record<string, Step3GenVisualScopeMaps>,
        extractUiByScope: {} as Record<string, ExtractUiScopeSnapshot>,
        assetExtractFollowByScope: {} as Record<string, number>,
        assetExtractShellLiveTaskId: null as number | null,
        dubbingBatchGeneratingIndices: [] as number[],
        step4PlusLiveGenByScope: {} as Record<string, Step4PlusLiveGenSnapshot>,
        storyboardAgent: {
            id: '',
            name: '',
            desc: '',
            thumbnail: ''
        },
        storyboardGenerateSettings: {
            agentId: '',
            shotDensity: DEFAULT_SHOT_DENSITY as string,
            modelCode: ''
        },
        storyboardStylistAgent: {
            id: '',
            name: '',
            desc: '',
            thumbnail: ''
        },
        storyboardStylistGenerateSettings: {
            agentId: '',
            modelCode: ''
        },
        storyboardVideoAgent: {
            id: '',
            name: '',
            desc: '',
            thumbnail: ''
        },
        storyboardVideoGenerateSettings: {
            agentId: '',
            videoModel: '',
            videoPromptModelCode: '',
            aspectRatio: '16:9' as string,
            resolution: '720p',
            durationSeconds: undefined as number | undefined,
            soundEffects: 'with-sound' as 'none' | 'with-sound'
        },
        isGeneratingStoryboard: false,
        storyboardGenerationProgress: {...EMPTY_COUNT_PROGRESS},
        storyboardGenerationError: null as string | null,
        storyboardScriptActiveTaskId: null as number | null,
        storyboardScriptPartialFailedData: null as TaskPartialFailedData | null,
        isGeneratingStoryboardImageBatch: false,
        storyboardImageBatchProgress: {...EMPTY_COUNT_PROGRESS},
        storyboardImageBatchError: null as string | null,
        storyboardImageBatchActiveTaskId: null as number | null,
        storyboardImageBatchActiveImageTaskId: null as number | null,
        storyboardPanelImageGenStatusByStoryboardId: {} as Record<string, SceneGenerationStatus>,
        storyboardImageBatchTargetStoryboardIds: [] as number[],
        isGeneratingStoryboardVideo: false,
        storyboardVideoBatchProgress: {...EMPTY_COUNT_PROGRESS},
        storyboardVideoBatchError: null as string | null,
        storyboardVideoBatchActivePromptTaskId: null as number | null,
        storyboardVideoBatchActiveVideoTaskId: null as number | null,
        storyboardPanelVideoGenStatusByStoryboardId: {} as Record<string, SceneGenerationStatus>,
        storyboardPanelVideoGenErrorByStoryboardId: {} as Record<string, string>,
        storyboardVideoBatchTargetStoryboardIds: [] as number[],

        isGeneratingStep3Visual: false,

        step3FormImageTaskFollowCount: 0,

        step3FormImageTaskFollowTaskIds: [] as number[],

        isHydrated: false,

        scriptServerHtmlBaseline: '',
        scriptComicVersion: 0,
        extractModalActionMode: 'start' as 'start' | 'continueOrReextract',
        scriptChangeLightBannerVisible: false,
        pendingOpenContinueExtractModal: false,

        pendingExtractFormAssets: [] as PendingExtractFormAssetItem[],

        taskIdsWithLocalFollowPaused: [] as number[]
    }
}

export type CreationStateData = ReturnType<typeof createInitialCreationState>

export type CreationActions = ContextActions &
    ExtractActions &
    Step3Actions &
    Step4Actions &
    ModalTaskActions &
    VideoBatchActions

export type CreationStoreState = CreationStateData & CreationActions

export type CreationSet = (
    partial:
        | Partial<CreationStoreState>
        | ((state: CreationStoreState) => Partial<CreationStoreState>)
) => void
export type CreationGet = () => CreationStoreState
