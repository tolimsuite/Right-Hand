import {translate as translateGlobal} from '@/locales'
import type {UserEpisodeRow, UserProjectRow} from '@/types/business-api'
import type {GlobalSettingData} from '@/types/creation'
import type {useCreationStore} from '@/stores/canvas/creation'
import {fetchUserProjectDetailOnce, invalidateUserProjectDetailCache} from '@/utils/user-project-detail-once'
import {normalizeScriptTypeValue, resolveProjectCreationMode} from '@/utils/global-setting-enums'
import {createInitialCreationState} from '@/stores/canvas/creation/state'

type CreationStore = ReturnType<typeof useCreationStore>

export function mapProjectAspectRatio(value?: string | null): GlobalSettingData['aspectRatio'] {
    const v = String(value || '').trim()
    if (v === '16:9' || v === '9:16' || v === '4:3' || v === '3:4' || v === '1:1' || v === '21:9') {
        return v
    }
    return '16:9'
}

export function mapProjectModelStrategy(value?: string | null): GlobalSettingData['modelStrategy'] {
    if (value === 'performance') return 'performance'
    return 'economy'
}

export function mapProjectCreationMode(
    value?: string | null,
    previous?: string | null
): GlobalSettingData['creationMode'] {
    return resolveProjectCreationMode(value, previous)
}

export function mapProjectScriptType(value?: string | null): GlobalSettingData['scriptType'] {
    const normalized = normalizeScriptTypeValue(String(value || '').trim())
    if (normalized) return normalized
    return 'plot'
}

export function buildSelectedStyleFromProjectDetail(
    detail: Pick<
        UserProjectRow,
        'id' | 'videoStyleType' | 'videoStyleValue' | 'coverUrl' | 'styleSource' | 'styleAssetId'
    >
): GlobalSettingData['selectedStyle'] {
    const type = String(detail.videoStyleType || '').trim()
    const value = String(detail.videoStyleValue || '').trim()
    if (!type && !value) return null

    const isUrl = /^https?:\/\//i.test(value)
    const name =
        type ||
        (isUrl
            ? translateGlobal('components.supporting.utils.hydrate.creation.store.from.project.detail.a76af170')
            : value) ||
        translateGlobal('components.supporting.utils.hydrate.creation.store.from.project.detail.ca070d14')
    const source = detail.styleSource === 'official' || detail.styleSource === 'custom' ? detail.styleSource : null
    const assetId = Number(detail.styleAssetId)
    const stableSource = source && Number.isFinite(assetId) && assetId > 0 ? source : null
    return {
        id: stableSource ? `${stableSource.toUpperCase()}-${assetId}` : `project-${detail.id}-style`,
        name,
        thumbnail: isUrl ? value : stableSource ? '' : String(detail.coverUrl || '').trim(),
        ...(stableSource ? {assetId, sourceFlag: stableSource} : {}),
        ...(type ? {assetName: type} : {}),
        ...(!isUrl && value ? {promptText: value} : {})
    }
}

export function buildGlobalSettingFromProjectDetail(
    detail: UserProjectRow,
    previous?: GlobalSettingData
): GlobalSettingData {
    const base = previous ?? ({} as GlobalSettingData)
    const selectedStyle = buildSelectedStyleFromProjectDetail(detail)
    return {
        ...base,
        title: detail.projectName || base.title || '',
        description: String(detail.projectDesc || '').trim(),
        aspectRatio: mapProjectAspectRatio(detail.aspectRatio),
        scriptType: mapProjectScriptType(detail.scriptType),
        modelStrategy: mapProjectModelStrategy(detail.defaultGenMode),
        creationMode: mapProjectCreationMode(detail.defaultCreationMode, base.creationMode),
        style: selectedStyle?.name || detail.videoStyleType || base.style || '',
        selectedStyle: selectedStyle ?? base.selectedStyle ?? null,
        myStyles: base.myStyles ?? [],
        styleSelectionTouched: false,
        styleLocked: detail.styleLocked === true
    }
}

export function applyProjectDetailToCreationStore(
    store: CreationStore,
    detail: UserProjectRow,
    projectId: number,
    options?: {
        explicitSeriesEpisodeId?: number | null
        preservePreviousProjectStyle?: boolean
    }
) {
    const currentSetting =
        options?.preservePreviousProjectStyle === false
            ? {
                  ...createInitialCreationState().formData.globalSetting,
                  myStyles: store.formData.globalSetting.myStyles ?? []
              }
            : store.formData.globalSetting
    const nextSetting = buildGlobalSettingFromProjectDetail(detail, currentSetting)

    store.setWorkTitle(
        detail.projectName ||
            translateGlobal('components.supporting.utils.hydrate.creation.store.from.project.detail.9a5f9082')
    )
    store.updateFormData({globalSetting: nextSetting})
    store.setCurrentProjectType(detail.projectType)
    store.setCurrentProjectContext({
        projectId,
        episodeId:
            detail.projectType === 'movie'
                ? 0
                : Number(options?.explicitSeriesEpisodeId) > 0
                  ? Number(options?.explicitSeriesEpisodeId)
                  : null
    })
    store.setCurrentMediaContext({
        projectStatus: detail.status ?? null,
        projectStatusReason: detail.statusReason ?? null,
        projectIsPublic: detail.isPublic ?? null,
        episodeStatus: detail.projectType === 'movie' ? (detail.status ?? null) : null,
        episodeStatusReason: detail.projectType === 'movie' ? (detail.statusReason ?? null) : null,
        episodeEditorId: detail.projectType === 'movie' ? (detail.episodeEditorId ?? null) : null,
        finalVideoUrl: detail.projectType === 'movie' ? (detail.finalVideoUrl ?? null) : null,
        pendingVideoUrl: detail.projectType === 'movie' ? (detail.pendingVideoUrl ?? null) : null,
        exportStatus: detail.projectType === 'movie' ? (detail.exportStatus ?? null) : null
    })
    if (detail.projectType === 'series') {
        store.setSeriesFlowEnteredStoryScript(true)
    } else {
        store.setSeriesFlowEnteredStoryScript(false)
    }
}

export function applyEpisodeRowToCreationStore(store: CreationStore, episode: UserEpisodeRow) {
    store.setCurrentMediaContext({
        episodeEditorId: episode.episodeEditorId ?? null,
        finalVideoUrl: episode.finalVideoUrl ?? null,
        pendingVideoUrl: episode.pendingVideoUrl ?? null,
        exportStatus: episode.exportStatus ?? null,
        episodeStatus: episode.status ?? null,
        episodeStatusReason: episode.statusReason ?? null
    })
}

export function resetProjectDetailHydrateCache(projectId?: number) {
    invalidateUserProjectDetailCache(projectId)
}

export async function hydrateCreationStoreFromProjectDetail(
    store: CreationStore,
    projectId: number,
    options?: {
        force?: boolean
        shouldApply?: () => boolean
        explicitSeriesEpisodeId?: number | null
        preservePreviousProjectStyle?: boolean
    }
): Promise<UserProjectRow | null> {
    const pid = Number(projectId)
    if (!Number.isFinite(pid) || pid <= 0) return null

    const detail = await fetchUserProjectDetailOnce(pid, {force: options?.force})
    if (options?.shouldApply && !options.shouldApply()) {
        return null
    }
    applyProjectDetailToCreationStore(store, detail, pid, options)
    return detail
}

export function resolveRouteProjectId(query: Record<string, unknown>): number | null {
    const raw = Number(query.projectId ?? query.id ?? query.workId)
    return Number.isFinite(raw) && raw > 0 ? raw : null
}
