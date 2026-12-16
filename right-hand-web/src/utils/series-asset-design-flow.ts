import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {fetchUserTaskDetailOnce, waitUserTaskSseTerminal} from '@/hooks/use-task-sse-follow'
import type {AssetExtractType, UserAssetRpsRow} from '@/types/business-api'
import {
    userAssetExtractFormGenerateImage,
    userAssetRpsCreate,
    userAssetRpsFormCreate,
    userAssetRpsFormImageCreate,
    userAssetRpsFormImageList,
    userAssetRpsUpdateMain
} from '@/utils/business-api'
import {setFormImageInUse} from '@/utils/form-image-auto-use'
import {extractSubmittedTaskId} from '@/utils/task-submission-id'
import {
    FORM_IMAGE_SCENE_CODE_BY_TYPE,
    getProjectGenConfigBySceneCode,
    resolveProjectGenImageSubmitFields
} from '@/utils/project-gen-config'

export type SeriesAssetDesignType = Extract<AssetExtractType, 'character' | 'prop'>

export interface SeriesCharacterDesignForm {
    name: string
    ageRange: string
    gender: string
    introduction: string
    backgroundStory: string
}

export interface SeriesPropDesignForm {
    name: string
    summary: string
    introduction: string
}

export type SeriesAssetDesignForm = SeriesCharacterDesignForm | SeriesPropDesignForm

export interface SeriesAssetDraftState {
    assetId: number
    formId: number
    imageId?: number | null
    imageUrl?: string | null
}

export function resolveCreatedFormImageId(created: {imgId?: number | null; id?: number | null}): number | null {
    const imgId = created?.imgId ?? created?.id
    if (imgId != null && Number.isFinite(Number(imgId))) return Number(imgId)
    return null
}

function buildCharacterUpdatePayload(form: SeriesCharacterDesignForm) {
    return {
        name: form.name.trim(),
        gender: form.gender.trim(),
        ageRange: form.ageRange.trim(),
        introduction: form.introduction.trim(),
        archetype: form.backgroundStory.trim() || undefined
    }
}

function buildPropUpdatePayload(form: SeriesPropDesignForm) {
    return {
        name: form.name.trim(),
        summary: form.summary.trim(),
        introduction: form.introduction.trim()
    }
}

export function validateSeriesAssetDesignForm(
    assetType: SeriesAssetDesignType,
    form: SeriesAssetDesignForm
): string | null {
    if (assetType === 'character') {
        const f = form as SeriesCharacterDesignForm
        if (!f.name.trim()) return translateGlobal('components.supporting.utils.series.asset.design.flow.9b221f0f')
        if (!f.gender.trim()) return translateGlobal('components.supporting.utils.series.asset.design.flow.a5f819d4')
        if (!f.ageRange.trim()) return translateGlobal('components.supporting.utils.series.asset.design.flow.643ad9bb')
        if (!f.introduction.trim())
            return translateGlobal('components.supporting.utils.series.asset.design.flow.7d99a79c')
        return null
    }
    const f = form as SeriesPropDesignForm
    if (!f.name.trim()) return translateGlobal('components.supporting.utils.series.asset.design.flow.9b221f0f')
    if (!f.summary.trim()) return translateGlobal('components.supporting.utils.series.asset.design.flow.9011e672')
    if (!f.introduction.trim()) return translateGlobal('components.supporting.utils.series.asset.design.flow.d8b9e3c5')
    return null
}

async function resolveImageSubmitFields(projectId: number, assetType: SeriesAssetDesignType) {
    const tab: AssetExtractType = assetType
    const sceneCode = FORM_IMAGE_SCENE_CODE_BY_TYPE[tab]
    const fields = await resolveProjectGenImageSubmitFields(projectId, sceneCode)
    if (!fields.agentCode) {
        const label =
            assetType === 'character'
                ? translateGlobal('components.supporting.utils.series.asset.design.flow.f07d3c17')
                : translateGlobal('components.supporting.utils.series.asset.design.flow.fc405cb4')
        throw new Error(
            translateGlobal('components.supporting.utils.series.asset.design.flow.bd6a6b83', {p0: label ?? ''})
        )
    }
    return fields
}

export async function resolveSeriesAssetImageCost(
    projectId: number,
    assetType: SeriesAssetDesignType
): Promise<number | null> {
    const tab: AssetExtractType = assetType
    const sceneCode = FORM_IMAGE_SCENE_CODE_BY_TYPE[tab]
    const cfg = await getProjectGenConfigBySceneCode(projectId, sceneCode)
    if (!cfg) return null
    const modelCode = String(cfg.modelCode || '').trim()
    const models = Array.isArray(cfg.availableModels) ? cfg.availableModels : []
    const hit = models.find((m) => String(m.modelCode || '').trim() === modelCode)
    const cost = Number(hit?.costCredits)
    return Number.isFinite(cost) && cost > 0 ? cost : null
}

async function ensureDefaultForm(
    projectId: number,
    episodeId: number,
    assetId: number,
    row: UserAssetRpsRow
): Promise<number> {
    const existing = (row.forms ?? []).find((f) => f?.id != null && Number.isFinite(Number(f.id)))
    if (existing?.id != null) return Number(existing.id)
    const created = await userAssetRpsFormCreate({
        projectId,
        episodeId,
        assetId,
        imageUrl: '',
        name: translateGlobal('components.supporting.utils.series.asset.design.flow.24d52266'),
        sourceType: 'official'
    })
    const form = (created.forms ?? []).find((f) => f?.id != null && Number.isFinite(Number(f.id)))
    if (form?.id != null) return Number(form.id)
    throw new Error(translateGlobal('components.supporting.utils.series.asset.design.flow.ef4a39b1'))
}

export async function ensureSeriesAssetDraft(payload: {
    projectId: number
    episodeId: number
    assetType: SeriesAssetDesignType
    form: SeriesAssetDesignForm
    existing?: SeriesAssetDraftState | null
}): Promise<SeriesAssetDraftState> {
    if (payload.existing?.assetId && payload.existing?.formId) {
        await userAssetRpsUpdateMain(
            {
                id: payload.existing.assetId,
                ...(payload.assetType === 'character'
                    ? buildCharacterUpdatePayload(payload.form as SeriesCharacterDesignForm)
                    : buildPropUpdatePayload(payload.form as SeriesPropDesignForm))
            },
            {isManual: true}
        )
        return payload.existing
    }

    const pendingName =
        payload.form.name.trim() ||
        (payload.assetType === 'character'
            ? translateGlobal('components.supporting.utils.series.asset.design.flow.84f742c5')
            : translateGlobal('components.supporting.utils.series.asset.design.flow.833f889a'))
    const row = await userAssetRpsCreate({
        projectId: payload.projectId,
        episodeId: payload.episodeId,
        name: pendingName,
        assetType: payload.assetType
    })
    const assetId = Number(row.id)
    if (!Number.isFinite(assetId) || assetId <= 0)
        throw new Error(translateGlobal('components.supporting.utils.series.asset.design.flow.d161a2e6'))

    await userAssetRpsUpdateMain(
        {
            id: assetId,
            ...(payload.assetType === 'character'
                ? buildCharacterUpdatePayload(payload.form as SeriesCharacterDesignForm)
                : buildPropUpdatePayload(payload.form as SeriesPropDesignForm))
        },
        {isManual: true}
    )

    const formId = await ensureDefaultForm(payload.projectId, payload.episodeId, assetId, row)

    return {
        assetId,
        formId,
        imageId: null,
        imageUrl: null
    }
}

export async function uploadSeriesAssetManualImage(payload: {
    projectId: number
    episodeId: number
    assetType: SeriesAssetDesignType
    form: SeriesAssetDesignForm
    imageUrl: string
    draft?: SeriesAssetDraftState | null
}): Promise<SeriesAssetDraftState> {
    const draft = await ensureSeriesAssetDraft({
        projectId: payload.projectId,
        episodeId: payload.episodeId,
        assetType: payload.assetType,
        form: payload.form,
        existing: payload.draft
    })

    const created = await userAssetRpsFormImageCreate({
        formId: draft.formId,
        imageUrl: payload.imageUrl,
        name:
            payload.form.name.trim() ||
            translateGlobal('components.supporting.utils.series.asset.design.flow.47e90a46'),
        sourceType: 'upload'
    })
    const imageId = resolveCreatedFormImageId(created)
    if (imageId != null) {
        await setFormImageInUse(imageId, {projectId: payload.projectId})
    }

    return {
        ...draft,
        imageId,
        imageUrl: payload.imageUrl
    }
}

async function pickLatestFormImageUrl(formId: number): Promise<string | null> {
    const list = await userAssetRpsFormImageList({formId})
    const normalized = (Array.isArray(list) ? list : []).filter((x) => x?.id != null && Number.isFinite(Number(x.id)))
    const inUse = normalized.find((x) => Number(x.isUse) === 1)
    const hit = inUse ?? normalized[normalized.length - 1]
    const url = String(hit?.imageUrl || '').trim()
    return url || null
}

export async function generateSeriesAssetImage(payload: {
    projectId: number
    episodeId: number
    assetType: SeriesAssetDesignType
    form: SeriesAssetDesignForm
    draft?: SeriesAssetDraftState | null
    onProgress?: (p: {percent?: number; message?: string}) => void
}): Promise<SeriesAssetDraftState> {
    const draft = await ensureSeriesAssetDraft({
        projectId: payload.projectId,
        episodeId: payload.episodeId,
        assetType: payload.assetType,
        form: payload.form,
        existing: payload.draft
    })

    const imageFields = await resolveImageSubmitFields(payload.projectId, payload.assetType)
    const submit = await userAssetExtractFormGenerateImage({
        formIds: [draft.formId],
        agentCode: imageFields.agentCode,
        ...(imageFields.modelCode ? {modelCode: imageFields.modelCode} : {}),
        ...(imageFields.resolution ? {resolution: imageFields.resolution} : {}),
        ...(imageFields.aspectRatio ? {aspectRatio: imageFields.aspectRatio} : {})
    })

    const taskId = extractSubmittedTaskId(submit)
    if (!taskId) throw new Error(translateGlobal('components.supporting.utils.series.asset.design.flow.3333ca82'))

    const sse = await waitUserTaskSseTerminal({
        taskId,
        onProgress: (p) => payload.onProgress?.({percent: p.percent, message: p.message})
    })

    if (sse.kind === 'timeout' || sse.kind === 'superseded') {
        const detail = await fetchUserTaskDetailOnce(taskId)
        const st = String(detail?.status || '').toUpperCase()
        if (st !== 'SUCCEEDED' && st !== 'PARTIAL_FAILED') {
            throw new Error(translateGlobal('components.supporting.utils.series.asset.design.flow.92bff717'))
        }
    } else if (sse.event.type === 'error') {
        throw new Error(
            sse.event.errorMessage || translateGlobal('components.supporting.utils.series.asset.design.flow.f133f05a')
        )
    } else if (sse.event.type === 'cancelled') {
        throw new Error(
            sse.event.message || translateGlobal('components.supporting.utils.series.asset.design.flow.44e60ec3')
        )
    } else if (sse.event.type === 'partial_failed') {
        throw new Error(translateGlobal('components.supporting.utils.series.asset.design.flow.e15b2a96'))
    }

    const imageUrl = await pickLatestFormImageUrl(draft.formId)
    if (!imageUrl) throw new Error(translateGlobal('components.supporting.utils.series.asset.design.flow.4b649af5'))

    const list = await userAssetRpsFormImageList({formId: draft.formId})
    const inUse = (Array.isArray(list) ? list : []).find((x) => Number(x.isUse) === 1)
    const last = (Array.isArray(list) ? list : [])[list.length - 1]
    const imageId = resolveCreatedFormImageId(inUse ?? last ?? {})

    if (imageId != null) {
        await setFormImageInUse(imageId, {projectId: payload.projectId})
    }

    message.success(
        payload.assetType === 'character'
            ? translateGlobal('components.supporting.utils.series.asset.design.flow.685092ae')
            : translateGlobal('components.supporting.utils.series.asset.design.flow.f04e84d5')
    )

    return {
        ...draft,
        imageId,
        imageUrl
    }
}
