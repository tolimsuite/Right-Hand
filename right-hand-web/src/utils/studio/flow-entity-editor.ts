import type {StoryboardPanel} from '@/types/creation'
import type {FlowBinding} from '@/types'
import {type CreateFlowStepModalKind, requestCreateFlowStepModal} from '@/utils/create-flow-step-modal-intent'
import {selectFlowNodeByBindingKey} from '@/utils/studio/flow-node-selection'
import {FLOW_ADVANCED_MODAL_EVENT, type FlowAdvancedModalDetail} from '@/utils/studio/flow-advanced-modal'

export const FLOW_RPS_ASSET_INTENT_PREFIX = 'flow-rps-asset:'
const SCP_ACTIVE_TAB_SESSION_PREFIX = 'scp-active-tab:'
const FLOW_RPS_ASSET_INTENT_TTL_MS = 2 * 60 * 1000

export interface FlowEntityEditorAction {
    step: FlowBinding['step']
    modalKind?: CreateFlowStepModalKind
    panelIndex?: number
    assetTab?: 'scene' | 'character' | 'prop'
    assetId?: number
}

export interface FlowEntityEditorDispatchDeps {
    requestStepModal?: typeof requestCreateFlowStepModal
    requestAdvancedModal?: (detail: FlowAdvancedModalDetail) => void
    selectNodeByBindingKey?: (bindingKey: string) => boolean
    writeSessionValue?: (key: string, value: string) => void
    now?: () => number
}

export function resolveFlowEntityEditorAction(
    binding: FlowBinding,
    storyboardPanels: StoryboardPanel[]
): FlowEntityEditorAction | null {
    if (binding.role !== 'item') return {step: binding.step}
    if (binding.entityType === 'rps_asset') {
        const assetId = Number(binding.serverId)
        return binding.assetType && Number.isSafeInteger(assetId) && assetId > 0
            ? {step: 'scene-character', assetTab: binding.assetType, assetId}
            : null
    }
    const modalKind =
        binding.entityType === 'storyboard'
            ? 'storyboard-image'
            : binding.entityType === 'storyboard_video'
              ? 'storyboard-video'
              : binding.entityType === 'dubbing'
                ? 'storyboard-dubbing'
                : null
    if (!modalKind) return {step: binding.step}
    const serverId = Number(binding.serverId)
    if (!Number.isFinite(serverId) || serverId <= 0) return null
    const panelIndex = storyboardPanels.findIndex((panel) => Number(panel.id) === serverId)
    if (panelIndex < 0) return null
    return {step: binding.step, modalKind, panelIndex}
}

export function openFlowBoundEntity(
    binding: FlowBinding,
    storyboardPanels: StoryboardPanel[],
    projectId: number | null | undefined,
    deps: FlowEntityEditorDispatchDeps = {}
): boolean {
    const action = resolveFlowEntityEditorAction(binding, storyboardPanels)
    if (!action) return false
    const requestStepModal = deps.requestStepModal ?? requestCreateFlowStepModal
    const requestAdvancedModal =
        deps.requestAdvancedModal ??
        ((detail) => {
            if (typeof window === 'undefined') return
            window.dispatchEvent(new CustomEvent(FLOW_ADVANCED_MODAL_EVENT, {detail}))
        })
    const selectNodeByBindingKey = deps.selectNodeByBindingKey ?? selectFlowNodeByBindingKey
    const writeSessionValue =
        deps.writeSessionValue ??
        ((key: string, value: string) => {
            if (typeof window !== 'undefined') window.sessionStorage.setItem(key, value)
        })

    selectNodeByBindingKey(binding.bindingKey)

    if (action.assetTab && action.assetId) {
        const resolvedProjectId = Number(projectId)
        if (!Number.isSafeInteger(resolvedProjectId) || resolvedProjectId <= 0) return false
        try {
            writeSessionValue(`${SCP_ACTIVE_TAB_SESSION_PREFIX}${resolvedProjectId}`, action.assetTab)
            writeSessionValue(
                flowRpsAssetIntentKey(resolvedProjectId, binding.episodeId),
                JSON.stringify({
                    assetType: action.assetTab,
                    assetId: action.assetId,
                    createdAt: (deps.now ?? Date.now)()
                })
            )
        } catch {
            return false
        }
        requestAdvancedModal({
            kind: 'scene-image',
            assetType: action.assetTab,
            assetId: action.assetId
        })
        return true
    }

    if (action.modalKind && action.panelIndex != null) {
        requestStepModal(action.modalKind, action.panelIndex)
        requestAdvancedModal({kind: action.modalKind, panelIndex: action.panelIndex})
        return true
    }

    if (binding.step === 'global-setting') {
        requestAdvancedModal({kind: 'global-setting'})
        return true
    }
    if (binding.step === 'story-script' || binding.entityType === 'story_script') {
        requestAdvancedModal({kind: 'story-script'})
        return true
    }

    return true
}

export function flowRpsAssetIntentKey(projectId: number, episodeId: number | null | undefined): string {
    const resolvedEpisodeId = Number(episodeId)
    return `${FLOW_RPS_ASSET_INTENT_PREFIX}${projectId}:episode-${
        Number.isSafeInteger(resolvedEpisodeId) && resolvedEpisodeId > 0 ? resolvedEpisodeId : 0
    }`
}

export function readFlowRpsAssetIntent(
    projectId: number,
    episodeId: number | null | undefined
): {
    assetType: 'scene' | 'character' | 'prop'
    assetId: number
} | null {
    if (typeof window === 'undefined') return null
    const key = flowRpsAssetIntentKey(projectId, episodeId)
    try {
        const raw = window.sessionStorage.getItem(key)
        if (!raw) return null
        const parsed = JSON.parse(raw) as {assetType?: unknown; assetId?: unknown; createdAt?: unknown}
        const assetId = Number(parsed.assetId)
        const createdAt = Number(parsed.createdAt)
        if (
            (parsed.assetType !== 'scene' && parsed.assetType !== 'character' && parsed.assetType !== 'prop') ||
            !Number.isSafeInteger(assetId) ||
            assetId <= 0 ||
            !Number.isFinite(createdAt) ||
            Date.now() - createdAt > FLOW_RPS_ASSET_INTENT_TTL_MS
        ) {
            window.sessionStorage.removeItem(key)
            return null
        }
        return {assetType: parsed.assetType, assetId}
    } catch {
        window.sessionStorage.removeItem(key)
        return null
    }
}

export function clearFlowRpsAssetIntent(projectId: number, episodeId: number | null | undefined): void {
    if (typeof window === 'undefined') return
    try {
        window.sessionStorage.removeItem(flowRpsAssetIntentKey(projectId, episodeId))
    } catch {}
}

export function resolveFlowRpsAssetIndex(
    intent: {assetType: 'scene' | 'character' | 'prop'; assetId: number},
    activeTab: 'scene' | 'character' | 'prop',
    assetIds: Record<number, number>
): number | null {
    if (intent.assetType !== activeTab) return null
    const entry = Object.entries(assetIds).find(([, assetId]) => Number(assetId) === intent.assetId)
    if (!entry) return null
    const index = Number(entry[0])
    return Number.isSafeInteger(index) && index >= 0 ? index : null
}
