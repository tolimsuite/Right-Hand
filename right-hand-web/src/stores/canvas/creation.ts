import type {Mutate, StoreApi} from 'zustand'
import {create} from 'zustand'
import {CANVAS_CREATION_STORAGE_KEY} from './storage-keys'
import {persist, type PersistStorage, type StorageValue} from 'zustand/middleware'
import type {CreationStep} from '@/types/creation'
import {createInitialCreationState, type CreationStoreState} from './creation/state'
import {createContextSlice} from './creation/context-slice'
import {createExtractSlice} from './creation/extract-slice'
import {createStep3Slice} from './creation/step3-slice'
import {createStep4Slice} from './creation/step4-slice'
import {createModalTaskSlice} from './creation/modal-task-slice'
import {createVideoBatchSlice} from './creation/video-batch-slice'
import {isPublicProjectPreviewRuntimeActive} from '@/utils/public-project-preview-runtime'

const CREATION_PERSIST_PATHS = [
    'workTitle',
    'currentStepIndex',
    'currentProjectId',
    'currentEpisodeId',
    'currentProjectType',
    'formData',
    'extractAgents',
    'optionalModelCodesByScope',
    'storyboardVideoSettingsByScope',
    'manualScenes',
    'manualSceneAssetIds',
    'manualCharacters',
    'manualProps',
    'manualStoryboardIds',
    'characterForms',
    'propForms',
    'step3GenVisualByScope',
    'step4PlusLiveGenByScope',
    'sceneGenerationStatus',
    'characterFormGenerationStatus',
    'propFormGenerationStatus',
    'storyboardAgent',
    'storyboardGenerateSettings',
    'storyboardStylistAgent',
    'storyboardStylistGenerateSettings',
    'storyboardVideoAgent',
    'storyboardVideoGenerateSettings'
] as const

export type CreationPersistedState = Pick<
    CreationStoreState,
    (typeof CREATION_PERSIST_PATHS)[number]
>

function partializeCreationState(state: CreationStoreState): CreationPersistedState {
    const out: Record<string, unknown> = {}
    for (const key of CREATION_PERSIST_PATHS) {
        out[key] = state[key]
    }
    return out as CreationPersistedState
}

const creationPersistStorage: PersistStorage<CreationPersistedState> = {
    getItem: (name) => {
        if (typeof window === 'undefined') return null
        const raw = window.localStorage.getItem(name)
        if (!raw) return null
        try {
            const parsed = JSON.parse(raw) as unknown
            if (
                parsed &&
                typeof parsed === 'object' &&
                'state' in (parsed as Record<string, unknown>)
            ) {
                return parsed as StorageValue<CreationPersistedState>
            }
            return {state: parsed as CreationPersistedState, version: 0}
        } catch {
            return null
        }
    },
    setItem: (name, value) => {
        if (typeof window === 'undefined') return
        if (isPublicProjectPreviewRuntimeActive()) return
        window.localStorage.setItem(name, JSON.stringify(value))
    },
    removeItem: (name) => {
        if (typeof window === 'undefined') return
        window.localStorage.removeItem(name)
    }
}

type CreationStoreApi = Mutate<
    StoreApi<CreationStoreState>,
    [['zustand/persist', CreationPersistedState]]
>

type UseCreationStoreHook = CreationStoreApi & {
    <U>(selector: (state: CreationStoreState) => U): U
    (): CreationStoreState
}

export const useCreationStore: UseCreationStoreHook = create<CreationStoreState>()(
    persist(
        (set, get) => ({
            ...createInitialCreationState(),
            ...createContextSlice(set, get),
            ...createExtractSlice(set, get),
            ...createStep3Slice(set, get),
            ...createStep4Slice(set, get),
            ...createModalTaskSlice(set, get),
            ...createVideoBatchSlice(set, get)
        }),
        {
            name: CANVAS_CREATION_STORAGE_KEY,
            storage: creationPersistStorage,
            partialize: partializeCreationState,
            onRehydrateStorage: () => (state) => {
                if (typeof window === 'undefined') return
                state?.finalizeClientHydration()
            }
        }
    )
) as UseCreationStoreHook

export const selectCurrentStep = (state: CreationStoreState): CreationStep => {
    const steps: CreationStep[] = [
        'global-setting',
        'story-script',
        'scene-character',
        'storyboard-script',
        'storyboard-video',
        'dubbing',
        'preview'
    ]
    return steps[state.currentStepIndex] || 'global-setting'
}

export type {CreationStoreState, CreationStateData, CreationActions} from './creation/state'

export {
    liveGenScopeKeyFromIds,
    type ExtractAgentOption,
    type ExtractAgents,
    type PendingExtractFormAssetItem,
    type SceneImage,
    type CharacterImage,
    type SceneGenerationStatus,
    type ExtractUiScopeSnapshot,
    type Step3GenVisualScopeMaps,
    type SceneModalSseTaskKind,
    type SceneModalSseTaskSnapshot,
    type StoryboardModalImageGenKind,
    type StoryboardImageGenTaskSnapshot,
    type StoryboardVideoGenTaskSnapshot,
    type StoryboardDubbingGenTaskSnapshot,
    type StoryboardVideoPromptGenTaskKind,
    type StoryboardVideoPromptGenTaskSnapshot,
    type Step4PlusLiveGenSnapshot,
    type ExtractModelCodesMap,
    type OptionalModelCodesScopeSnapshot,
    type StoryboardVideoSettingsScopeSnapshot
} from './creation/types'
