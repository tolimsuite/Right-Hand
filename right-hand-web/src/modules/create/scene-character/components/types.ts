import type { RefObject } from 'react'
import type { CreationStoreState } from '~/stores/creation'
import type { SceneCharacterData } from '~/types'
import type { UserTaskRow } from '~/types/business-api'
import type { RouteLikeLocation } from '~/types/route-like'
import type { CreateFlowShellContext } from '~/utils/create-flow-injection'
import type { Mirrored } from './mirrored'
import type { ScpAssetLoadApi } from './use-scp-asset-load'
import type { ScpBootstrapApi } from './use-scp-bootstrap'
import type { ScpCharacterCrudApi } from './use-scp-character-crud'
import type { ScpCharacterImagesApi } from './use-scp-character-images'
import type { ScpDerivedApi } from './use-scp-derived'
import type { ScpFinalizersApi } from './use-scp-finalizers'
import type { ScpGenerateActionsApi } from './use-scp-generate-actions'
import type { ScpGenStatusApi } from './use-scp-gen-status'
import type { ScpGenStatusSyncApi } from './use-scp-gen-status-sync'
import type { ScpModalSseSyncApi } from './use-scp-modal-sse-sync'
import type { ScpPropCrudApi } from './use-scp-prop-crud'
import type { ScpPropImagesApi } from './use-scp-prop-images'
import type { ScpRpsOpsApi } from './use-scp-rps-ops'
import type { ScpSceneCrudApi } from './use-scp-scene-crud'
import type { ScpSettingCardApi } from './use-scp-setting-card'
import type { ScpSubmitFieldsApi } from './use-scp-submit-fields'
import type { ScpTaskFollowApi } from './use-scp-task-follow'
import type { ScpTaskHydrateApi } from './use-scp-task-hydrate'
import type { ScpTaskProgressApi } from './use-scp-task-progress'
import type { ScpTaskRestoreApi } from './use-scp-task-restore'
import type { RpsSettingEditorState } from './scp-setting-prompt-utils'

export type TabKey = 'scene' | 'character' | 'prop'

export type CharacterFormItem = {
  name: string
  voiceover?: string
  voiceoverId?: string
  voiceoverAvatarUrl?: string
  voiceoverPreviewUrl?: string
  canAutoGenerateImage?: boolean
  createSource?: string
  setting?: RpsSettingEditorState
}

export type PropFormItem = {
  name: string
  canAutoGenerateImage?: boolean
  createSource?: string
  setting?: RpsSettingEditorState
}

export interface SceneCharacterPropProps {
  modelValue: SceneCharacterData
  storyScriptContent: string
  isExtracting?: boolean
  extractingStage?: 'scene' | 'character' | 'prop'
  extractingStages?: {
    scene: boolean
    character: boolean
    prop: boolean
  }
  onModelValueChange: (value: SceneCharacterData) => void
  onStopExtract: () => void
  onOpenExtractModal: (scope: 'scene' | 'character' | 'prop') => void
}

export type ResolvedSceneCharacterPropProps = SceneCharacterPropProps & {
  isExtracting: boolean
  extractingStage: 'scene' | 'character' | 'prop'
}

export type FormGenStatus = 'idle' | 'generating' | 'success' | 'failed'

export type Step3TabTaskProgress = {
  percent: number
  stepTitle: string
  message: string
  stepIndex: number | null
  stepTotal: number | null
}

export type UserTaskSseOutcome =
  | { type: 'complete'; data: unknown }
  | { type: 'partial_failed'; data: import('~/utils/task-partial-failed').TaskPartialFailedData | null; errorMessage: string }
  | { type: 'error'; errorMessage: string }

export type FormImageSuccessItem = {
  formId: number
  imageId?: number
  imageUrl?: string
}

export type FormGenerateBatchOutcome = {
  successCount: number
  failCount: number
  failedMessages: string[]
}

export type PendingFormCardItem = {
  assetId: number
  assetType: TabKey
  title: string
}

export const FORM_CARD_BATCH_SETTLED_EVENT = 'create-flow-form-card-batch-settled'
export const FORM_IMAGE_TASK_SETTLED_EVENT = 'create-flow-form-image-task-settled'
export const GLOBAL_TASKS_UPDATED_EVENT = 'create-flow-global-tasks-updated'
export const SCP_ACTIVE_TAB_SESSION_PREFIX = 'scp-active-tab:'

export interface ScpBaseCtx {
  props: () => ResolvedSceneCharacterPropProps
  route: () => RouteLikeLocation
  store: () => CreationStoreState
  createFlowShell: () => CreateFlowShellContext | null
  patchStore: (partial: Partial<CreationStoreState>) => void
  emitUpdateModelValue: (value: SceneCharacterData) => void
  emitStopExtract: () => void
  emitOpenExtractModal: (scope: 'scene' | 'character' | 'prop') => void

  activeTab: Mirrored<TabKey>
  localValue: Mirrored<SceneCharacterData>
  manualScenes: Mirrored<Set<number>>
  manualCharacters: Mirrored<Set<number>>
  manualProps: Mirrored<Set<number>>
  sceneAssetIds: Mirrored<Record<number, number>>
  characterAssetIds: Mirrored<Record<number, number>>
  propAssetIds: Mirrored<Record<number, number>>
  sceneFormIdsByIndex: Mirrored<Record<number, number[]>>
  characterFormIdsByIndex: Mirrored<Record<number, number[]>>
  propFormIdsByIndex: Mirrored<Record<number, number[]>>
  characterForms: Mirrored<Record<number, CharacterFormItem[]>>
  propForms: Mirrored<Record<number, PropFormItem[]>>
  sceneGenerationStatus: Mirrored<Record<number, FormGenStatus>>
  characterFormGenerationStatus: Mirrored<Record<string, FormGenStatus>>
  propFormGenerationStatus: Mirrored<Record<string, FormGenStatus>>
  activeTrackedTaskIds: Mirrored<number[]>
  step3TabTaskProgress: Mirrored<Record<TabKey, Step3TabTaskProgress>>
  step3TaskIdToTab: Mirrored<Record<number, TabKey>>
  step3TaskMetaById: Mirrored<
    Record<number, { tab: TabKey; taskType: string | null; assetIds?: number[] }>
  >
  recentStep3TaskRows: Mirrored<UserTaskRow[]>
  tabAssetLoading: Mirrored<Record<TabKey, boolean>>
  lastStep3VisualScopeKey: Mirrored<string>
  step3AssetBootstrapReady: Mirrored<boolean>
  manualAssetAdding: Mirrored<boolean>
  pendingFormGenBusy: Mirrored<Record<number, boolean>>
  batchFormGenerateSubmitting: Mirrored<boolean>
  batchDeleteSubmitting: Mirrored<boolean>
  batchOpsDropdownOpen: Mirrored<boolean>
  batchCardGenerateSubmitting: Mirrored<boolean>
  settingCardGenBusyByImageId: Mirrored<Record<number, boolean>>
  defaultTextModelCode: Mirrored<string>
  ongoingTasks: Mirrored<UserTaskRow[]>
  ongoingTasksLoading: Mirrored<boolean>

  sceneImages: Mirrored<Record<number, any[]>>
  characterImages: Mirrored<Record<number, any[]>>
  propImages: Mirrored<Record<number, any[]>>
  characterFormImages: Mirrored<Record<string, any[]>>
  propFormImages: Mirrored<Record<string, any[]>>
  sceneSettings: Mirrored<Record<string, RpsSettingEditorState>>
  characterSettings: Mirrored<Record<string, RpsSettingEditorState>>
  propSettings: Mirrored<Record<string, RpsSettingEditorState>>

  editingSceneIndex: Mirrored<number | null>
  editingSceneName: Mirrored<string>
  editingPendingFormCardKey: Mirrored<string | null>
  editingPendingFormTitle: Mirrored<string>
  editingImageTitleIndex: Mirrored<string | null>
  editingImageTitle: Mirrored<string>
  editingCharacterIndex: Mirrored<number | null>
  editingCharacterName: Mirrored<string>
  editingFormIndex: Mirrored<string | null>
  editingFormName: Mirrored<string>
  editingPropIndex: Mirrored<number | null>
  editingPropName: Mirrored<string>
  editingPropFormIndex: Mirrored<string | null>
  editingPropFormName: Mirrored<string>

  showSceneSettingModal: Mirrored<boolean>
  currentSceneIndex: Mirrored<number>
  showImportSceneImageModal: Mirrored<boolean>
  currentImportSceneIndex: Mirrored<number>
  showEditSceneImageModal: Mirrored<boolean>
  currentEditSceneIndex: Mirrored<number>
  currentEditImageIndex: Mirrored<number | null>
  showCharacterSettingModal: Mirrored<boolean>
  currentCharacterIndex: Mirrored<number>
  currentCharacterSettingFormIndex: Mirrored<number>
  showImportCharacterImageModal: Mirrored<boolean>
  currentImportCharacterIndex: Mirrored<number>
  showEditCharacterImageModal: Mirrored<boolean>
  currentEditCharacterIndex: Mirrored<number>
  currentEditCharacterImageIndex: Mirrored<number | null>
  showImportCharacterFormImageModal: Mirrored<boolean>
  currentImportCharacterFormKey: Mirrored<string>
  showEditCharacterFormImageModal: Mirrored<boolean>
  currentEditCharacterFormKey: Mirrored<string>
  currentEditCharacterFormImageIndex: Mirrored<number | null>
  showVoiceTimbrePickerModal: Mirrored<boolean>
  currentVoiceCharacterIndex: Mirrored<number>
  currentVoiceFormIndex: Mirrored<number>
  voicePickerInitialName: Mirrored<string>
  playingVoicePreviewKey: Mirrored<string | null>
  showPropSettingModal: Mirrored<boolean>
  currentPropIndex: Mirrored<number>
  currentPropSettingFormIndex: Mirrored<number>
  showImportPropImageModal: Mirrored<boolean>
  currentImportPropIndex: Mirrored<number>
  showEditPropImageModal: Mirrored<boolean>
  currentEditPropIndex: Mirrored<number>
  currentEditPropImageIndex: Mirrored<number | null>
  showImportPropFormImageModal: Mirrored<boolean>
  currentImportPropFormKey: Mirrored<string>
  showEditPropFormImageModal: Mirrored<boolean>
  currentEditPropFormKey: Mirrored<string>
  currentEditPropFormImageIndex: Mirrored<number | null>
  showBatchGenerateModal: Mirrored<boolean>
  batchGenerateType: Mirrored<'scene' | 'character' | 'prop'>
  batchGenerateMode: Mirrored<'image' | 'setting-card' | 'form' | 'delete'>

  scpContentRef: RefObject<HTMLDivElement | null>
  voicePreviewAudioRef: RefObject<HTMLAudioElement | null>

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
}

export type ScpCtx = ScpBaseCtx &
  ScpDerivedApi &
  ScpRpsOpsApi &
  ScpAssetLoadApi &
  ScpGenStatusApi &
  ScpGenStatusSyncApi &
  ScpTaskProgressApi &
  ScpTaskHydrateApi &
  ScpSubmitFieldsApi &
  ScpSettingCardApi &
  ScpFinalizersApi &
  ScpTaskFollowApi &
  ScpTaskRestoreApi &
  ScpModalSseSyncApi &
  ScpBootstrapApi &
  ScpGenerateActionsApi &
  ScpSceneCrudApi &
  ScpCharacterCrudApi &
  ScpCharacterImagesApi &
  ScpPropCrudApi &
  ScpPropImagesApi
