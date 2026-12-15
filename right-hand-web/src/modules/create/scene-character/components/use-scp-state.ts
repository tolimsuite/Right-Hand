'use client'

import { useRef } from 'react'
import { useCreationStore } from '~/stores/creation'
import type { SceneCharacterData } from '~/types'
import type { UserTaskRow } from '~/types/business-api'
import { useMirrored } from './mirrored'
import { emptyStep3TabTaskProgress } from './scp-task-utils'
import type {
CharacterFormItem,
FormGenStatus,
PropFormItem,
ScpBaseCtx,
Step3TabTaskProgress,
TabKey
} from './types'
import type { RpsSettingEditorState } from './scp-setting-prompt-utils'

export function useScpState() {
  const activeTab = useMirrored<TabKey>('scene')
  const localValue = useMirrored<SceneCharacterData>({
    characters: [],
    scenes: [],
    props: []
  })

  const manualScenes = useMirrored<Set<number>>(() => new Set())
  const manualCharacters = useMirrored<Set<number>>(() => new Set())
  const manualProps = useMirrored<Set<number>>(() => new Set())

  const sceneAssetIds = useMirrored<Record<number, number>>({})
  const characterAssetIds = useMirrored<Record<number, number>>({})
  const propAssetIds = useMirrored<Record<number, number>>({})
  const sceneFormIdsByIndex = useMirrored<Record<number, number[]>>({})
  const characterFormIdsByIndex = useMirrored<Record<number, number[]>>({})
  const propFormIdsByIndex = useMirrored<Record<number, number[]>>({})
  const characterForms = useMirrored<Record<number, CharacterFormItem[]>>({})
  const propForms = useMirrored<Record<number, PropFormItem[]>>({})

  const sceneGenerationStatus = useMirrored<Record<number, FormGenStatus>>(() => ({
    ...useCreationStore.getState().sceneGenerationStatus
  }))
  const characterFormGenerationStatus = useMirrored<Record<string, FormGenStatus>>(() => ({
    ...useCreationStore.getState().characterFormGenerationStatus
  }))
  const propFormGenerationStatus = useMirrored<Record<string, FormGenStatus>>(() => ({
    ...useCreationStore.getState().propFormGenerationStatus
  }))

  const activeTrackedTaskIds = useMirrored<number[]>([])
  const step3TabTaskProgress = useMirrored<Record<TabKey, Step3TabTaskProgress>>(() => ({
    scene: emptyStep3TabTaskProgress(),
    character: emptyStep3TabTaskProgress(),
    prop: emptyStep3TabTaskProgress()
  }))
  const step3TaskIdToTab = useMirrored<Record<number, TabKey>>({})
  const step3TaskMetaById = useMirrored<
    Record<number, { tab: TabKey; taskType: string | null; assetIds?: number[] }>
  >({})
  const recentStep3TaskRows = useMirrored<UserTaskRow[]>([])

  const tabAssetLoading = useMirrored<Record<TabKey, boolean>>({
    scene: false,
    character: false,
    prop: false
  })

  const lastStep3VisualScopeKey = useMirrored('')

  const step3AssetBootstrapReady = useMirrored(false)
  const manualAssetAdding = useMirrored(false)

  const pendingFormGenBusy = useMirrored<Record<number, boolean>>({})
  const batchFormGenerateSubmitting = useMirrored(false)
  const batchDeleteSubmitting = useMirrored(false)
  const batchOpsDropdownOpen = useMirrored(false)
  const batchCardGenerateSubmitting = useMirrored(false)
  const settingCardGenBusyByImageId = useMirrored<Record<number, boolean>>({})
  const defaultTextModelCode = useMirrored('')
  const ongoingTasks = useMirrored<UserTaskRow[]>([])
  const ongoingTasksLoading = useMirrored(false)

  const sceneImages = useMirrored<Record<number, any[]>>({})
  const characterImages = useMirrored<Record<number, any[]>>({})
  const propImages = useMirrored<Record<number, any[]>>({})
  const characterFormImages = useMirrored<Record<string, any[]>>({})
  const propFormImages = useMirrored<Record<string, any[]>>({})

  const sceneSettings = useMirrored<Record<string, RpsSettingEditorState>>({})
  const characterSettings = useMirrored<Record<string, RpsSettingEditorState>>({})
  const propSettings = useMirrored<Record<string, RpsSettingEditorState>>({})

  const editingSceneIndex = useMirrored<number | null>(null)
  const editingSceneName = useMirrored('')
  const editingPendingFormCardKey = useMirrored<string | null>(null)
  const editingPendingFormTitle = useMirrored('')
  const editingImageTitleIndex = useMirrored<string | null>(null)
  const editingImageTitle = useMirrored('')
  const editingCharacterIndex = useMirrored<number | null>(null)
  const editingCharacterName = useMirrored('')
  const editingFormIndex = useMirrored<string | null>(null)
  const editingFormName = useMirrored('')
  const editingPropIndex = useMirrored<number | null>(null)
  const editingPropName = useMirrored('')
  const editingPropFormIndex = useMirrored<string | null>(null)
  const editingPropFormName = useMirrored('')

  const showSceneSettingModal = useMirrored(false)
  const currentSceneIndex = useMirrored(-1)
  const showImportSceneImageModal = useMirrored(false)
  const currentImportSceneIndex = useMirrored(-1)
  const showEditSceneImageModal = useMirrored(false)
  const currentEditSceneIndex = useMirrored(-1)
  const currentEditImageIndex = useMirrored<number | null>(null)
  const showCharacterSettingModal = useMirrored(false)
  const currentCharacterIndex = useMirrored(-1)
  const currentCharacterSettingFormIndex = useMirrored(-1)
  const showImportCharacterImageModal = useMirrored(false)
  const currentImportCharacterIndex = useMirrored(-1)
  const showEditCharacterImageModal = useMirrored(false)
  const currentEditCharacterIndex = useMirrored(-1)
  const currentEditCharacterImageIndex = useMirrored<number | null>(null)
  const showImportCharacterFormImageModal = useMirrored(false)
  const currentImportCharacterFormKey = useMirrored('')
  const showEditCharacterFormImageModal = useMirrored(false)
  const currentEditCharacterFormKey = useMirrored('')
  const currentEditCharacterFormImageIndex = useMirrored<number | null>(null)
  const showVoiceTimbrePickerModal = useMirrored(false)
  const currentVoiceCharacterIndex = useMirrored(-1)
  const currentVoiceFormIndex = useMirrored(-1)
  const voicePickerInitialName = useMirrored('')
  const playingVoicePreviewKey = useMirrored<string | null>(null)
  const showPropSettingModal = useMirrored(false)
  const currentPropIndex = useMirrored(-1)
  const currentPropSettingFormIndex = useMirrored(-1)
  const showImportPropImageModal = useMirrored(false)
  const currentImportPropIndex = useMirrored(-1)
  const showEditPropImageModal = useMirrored(false)
  const currentEditPropIndex = useMirrored(-1)
  const currentEditPropImageIndex = useMirrored<number | null>(null)
  const showImportPropFormImageModal = useMirrored(false)
  const currentImportPropFormKey = useMirrored('')
  const showEditPropFormImageModal = useMirrored(false)
  const currentEditPropFormKey = useMirrored('')
  const currentEditPropFormImageIndex = useMirrored<number | null>(null)
  const showBatchGenerateModal = useMirrored(false)
  const batchGenerateType = useMirrored<'scene' | 'character' | 'prop'>('scene')
  const batchGenerateMode = useMirrored<'image' | 'setting-card' | 'form' | 'delete'>('image')

  const scpContentRef = useRef<HTMLDivElement | null>(null)
  const voicePreviewAudioRef = useRef<HTMLAudioElement | null>(null)

  const instanceRef = useRef<null | {
    suppressActiveTabAssetLoadOnce: boolean
    activeTabBeforeExtractStart: TabKey | null
    singleExtractTabLock: TabKey | null
    loadAssetTabGeneration: number
    tabAssetLoadGen: Record<TabKey, number>
    activeTaskStreamClosers: Map<number, () => void>
    step3SseTabSwitchClosing: Set<number>
    step3TaskFollowGeneration: Map<number, number>
    taskFollowSession: number
    restoreTasksGeneration: number
    ongoingStep3TaskDetailRows: Map<number, UserTaskRow>
    projectAssetBootstrapEpoch: number
    projectAssetBootstrapDebounceTimer: ReturnType<typeof setTimeout> | null
    assetPageMounted: boolean
    assetRouteWatchBootstrapped: boolean
    reloadOngoingTasksPromise: Promise<boolean> | null
    restoreAndTrackOngoingTasksInFlight: Promise<void> | null
    restoreAndTrackRequestId: number
    notifyGlobalTasksDebounceTimer: ReturnType<typeof setTimeout> | null
    syncingStep3ToStore: boolean
    cancelEditSceneImageModalPreload: (() => void) | null
  }>(null)
  if (!instanceRef.current) {
    instanceRef.current = {
      suppressActiveTabAssetLoadOnce: false,
      activeTabBeforeExtractStart: null,
      singleExtractTabLock: null,
      loadAssetTabGeneration: 0,
      tabAssetLoadGen: { scene: 0, character: 0, prop: 0 },
      activeTaskStreamClosers: new Map<number, () => void>(),
      step3SseTabSwitchClosing: new Set<number>(),
      step3TaskFollowGeneration: new Map<number, number>(),
      taskFollowSession: 0,
      restoreTasksGeneration: 0,
      ongoingStep3TaskDetailRows: new Map<number, UserTaskRow>(),
      projectAssetBootstrapEpoch: 0,
      projectAssetBootstrapDebounceTimer: null,
      assetPageMounted: false,
      assetRouteWatchBootstrapped: false,
      reloadOngoingTasksPromise: null,
      restoreAndTrackOngoingTasksInFlight: null,
      restoreAndTrackRequestId: 0,
      notifyGlobalTasksDebounceTimer: null,
      syncingStep3ToStore: false,
      cancelEditSceneImageModalPreload: null
    }
  }

  const mirroredState = {
    activeTab,
    localValue,
    manualScenes,
    manualCharacters,
    manualProps,
    sceneAssetIds,
    characterAssetIds,
    propAssetIds,
    sceneFormIdsByIndex,
    characterFormIdsByIndex,
    propFormIdsByIndex,
    characterForms,
    propForms,
    sceneGenerationStatus,
    characterFormGenerationStatus,
    propFormGenerationStatus,
    activeTrackedTaskIds,
    step3TabTaskProgress,
    step3TaskIdToTab,
    step3TaskMetaById,
    recentStep3TaskRows,
    tabAssetLoading,
    lastStep3VisualScopeKey,
    step3AssetBootstrapReady,
    manualAssetAdding,
    pendingFormGenBusy,
    batchFormGenerateSubmitting,
    batchDeleteSubmitting,
    batchOpsDropdownOpen,
    batchCardGenerateSubmitting,
    settingCardGenBusyByImageId,
    defaultTextModelCode,
    ongoingTasks,
    ongoingTasksLoading,
    sceneImages,
    characterImages,
    propImages,
    characterFormImages,
    propFormImages,
    sceneSettings,
    characterSettings,
    propSettings,
    editingSceneIndex,
    editingSceneName,
    editingPendingFormCardKey,
    editingPendingFormTitle,
    editingImageTitleIndex,
    editingImageTitle,
    editingCharacterIndex,
    editingCharacterName,
    editingFormIndex,
    editingFormName,
    editingPropIndex,
    editingPropName,
    editingPropFormIndex,
    editingPropFormName,
    showSceneSettingModal,
    currentSceneIndex,
    showImportSceneImageModal,
    currentImportSceneIndex,
    showEditSceneImageModal,
    currentEditSceneIndex,
    currentEditImageIndex,
    showCharacterSettingModal,
    currentCharacterIndex,
    currentCharacterSettingFormIndex,
    showImportCharacterImageModal,
    currentImportCharacterIndex,
    showEditCharacterImageModal,
    currentEditCharacterIndex,
    currentEditCharacterImageIndex,
    showImportCharacterFormImageModal,
    currentImportCharacterFormKey,
    showEditCharacterFormImageModal,
    currentEditCharacterFormKey,
    currentEditCharacterFormImageIndex,
    showVoiceTimbrePickerModal,
    currentVoiceCharacterIndex,
    currentVoiceFormIndex,
    voicePickerInitialName,
    playingVoicePreviewKey,
    showPropSettingModal,
    currentPropIndex,
    currentPropSettingFormIndex,
    showImportPropImageModal,
    currentImportPropIndex,
    showEditPropImageModal,
    currentEditPropIndex,
    currentEditPropImageIndex,
    showImportPropFormImageModal,
    currentImportPropFormKey,
    showEditPropFormImageModal,
    currentEditPropFormKey,
    currentEditPropFormImageIndex,
    showBatchGenerateModal,
    batchGenerateType,
    batchGenerateMode,
    scpContentRef,
    voicePreviewAudioRef
  } satisfies Partial<ScpBaseCtx>

  return { mirroredState, instance: instanceRef.current }
}
