import {translate as translateGlobal} from '@/locales'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {useCreationStore} from '@/stores/canvas/creation'
import type {AssetExtractType} from '@/types/business-api'
import type {DubbingPanel, StoryboardPanel, StoryboardVideoPanel} from '@/types/creation'
import {buildAssetExtractSubmitBody} from '@/utils/asset-extract-submit-body'
import {
    userAssetExtractEstimate,
    userAssetExtractFormGenerate,
    userAssetExtractFormGenerateImage,
    userAssetExtractParallel
} from '@/utils/business-api'
import {extractSubmittedTaskId} from '@/utils/task-submission-id'
import {syncExtractedAssetsFromServer} from '@/hooks/create-flow-extract-agents/extract-runtime'
import {
    FORM_GENERATE_SCENE_CODE_BY_TYPE,
    FORM_IMAGE_SCENE_CODE_BY_TYPE,
    resolveProjectGenImageSubmitFields,
    resolveProjectGenLlmSubmitFields
} from '@/utils/project-gen-config'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    collectStudioFlowAllFormIdsMissingImages,
    collectStudioFlowAssetsMissingForms,
    collectStudioFlowFormIdsMissingImages,
    countStudioFlowRpsAssets,
    type StudioFlowRpsAssetType
} from './flow-auto-pipeline-assets'
import {maybeOpenStudioFlowRechargeFromMessage, waitStudioFlowTaskStreamDone} from './flow-auto-pipeline-task'
import {markStudioFlowRpsNodesGeneratingByFormIds, seedStudioFlowTaskFormIdTargets} from './flow-project'
import {skipsStoryboardImageGeneration} from '@/utils/creation-mode-ui-rules'
import {resolveStoryboardPanelCoverImage} from '@/utils/storyboard-image-cover'
import {panelHasStoryboardVideo} from '@/utils/storyboard-video-batch-shared'

export type StudioFlowAutoPipelineStage =
    | 'extract'
    | 'form-text'
    | 'form-image'
    | 'storyboard-script'
    | 'storyboard-image'
    | 'storyboard-video'
    | 'dubbing'
    | 'done'

export interface StudioFlowAutoPipelineProgress {
    stage: StudioFlowAutoPipelineStage
    title: string
    message: string
    percent?: number
}

export interface StudioFlowAutoPipelineRunOptions {
    projectId: number
    episodeId: number
    fromStage?: StudioFlowAutoPipelineStage
    onProgress: (progress: StudioFlowAutoPipelineProgress) => void
    shouldCancel: () => boolean
    onStageComplete?: (stage: StudioFlowAutoPipelineStage) => void | Promise<void>
    onTaskSubmitted?: (stage: StudioFlowAutoPipelineStage) => void | Promise<void>
    runStoryboardScriptBatch: (panels: StoryboardPanel[]) => Promise<{
        ok: boolean
        panels: StoryboardPanel[]
        message?: string
    }>
    runStoryboardImageBatch: (panels: StoryboardPanel[]) => Promise<{
        ok: boolean
        panels: StoryboardPanel[]
        message?: string
    }>
    runStoryboardVideoBatch: (payload: {
        scriptPanels: StoryboardPanel[]
        videoPanels: StoryboardVideoPanel[]
    }) => Promise<{
        ok: boolean
        message?: string
    }>
    runDubbingBatch: (payload: {
        scriptPanels: StoryboardPanel[]
        dubbingPanels: DubbingPanel[]
        panelIndices: number[]
    }) => Promise<{
        ok: boolean
        message?: string
    }>
}

const STAGE_TITLE_KEYS: Record<StudioFlowAutoPipelineStage, string> = {
    extract: 'components.utils.studio.flow.auto.pipeline.runner.5b753336',
    'form-text': 'components.utils.studio.flow.auto.pipeline.runner.77555c39',
    'form-image': 'components.utils.studio.flow.auto.pipeline.runner.bc3abfab',
    'storyboard-script': 'components.utils.studio.flow.auto.pipeline.runner.a77b2769',
    'storyboard-image': 'components.utils.studio.flow.auto.pipeline.runner.8d6dd413',
    'storyboard-video': 'components.utils.studio.flow.auto.pipeline.runner.dd84ad78',
    dubbing: 'components.utils.studio.flow.auto.pipeline.runner.609de123',
    done: 'components.utils.studio.flow.auto.pipeline.runner.72834965'
}

export function studioFlowAutoPipelineStageTitle(stage: StudioFlowAutoPipelineStage): string {
    return STAGE_TITLE_KEYS[stage] ? translateGlobal(STAGE_TITLE_KEYS[stage]) : stage
}

const PIPELINE_STAGE_ORDER: StudioFlowAutoPipelineStage[] = [
    'extract',
    'form-text',
    'form-image',
    'storyboard-script',
    'storyboard-image',
    'storyboard-video',
    'dubbing'
]

export function studioFlowAutoPipelineStages(creationMode?: string | null): StudioFlowAutoPipelineStage[] {
    return PIPELINE_STAGE_ORDER.filter(
        (stage) => stage !== 'storyboard-image' || !skipsStoryboardImageGeneration(creationMode)
    )
}

export function studioFlowAutoPipelineStartIndex(
    stages: StudioFlowAutoPipelineStage[],
    fromStage?: StudioFlowAutoPipelineStage
): number {
    if (!fromStage) return 0
    const exact = stages.indexOf(fromStage)
    if (exact >= 0) return exact
    const origin = PIPELINE_STAGE_ORDER.indexOf(fromStage)
    const next = stages.findIndex((stage) => PIPELINE_STAGE_ORDER.indexOf(stage) > origin)
    return next >= 0 ? next : stages.length
}

function reportProgress(
    onProgress: StudioFlowAutoPipelineRunOptions['onProgress'],
    stage: StudioFlowAutoPipelineStage,
    message: string,
    percent?: number
) {
    onProgress({
        stage,
        title: studioFlowAutoPipelineStageTitle(stage),
        message,
        percent
    })
}

async function runExtractStage(
    options: StudioFlowAutoPipelineRunOptions
): Promise<{ok: boolean; message?: string; skipped?: boolean}> {
    const store = useCreationStore.getState()
    const route = getRouteLikeSnapshot()
    const ctx = await resolveStoryScriptSaveContext(store, route)
    if (!ctx) return {ok: false, message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.f9ba76d8')}

    const existingCount = await countStudioFlowRpsAssets(ctx.projectId, ctx.episodeId)
    if (existingCount > 0) {
        reportProgress(
            options.onProgress,
            'extract',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.9642290a')
        )
        return {ok: true, skipped: true}
    }

    const extractTypes: AssetExtractType[] = ['scene', 'character', 'prop']
    reportProgress(
        options.onProgress,
        'extract',
        translateGlobal('components.utils.studio.flow.auto.pipeline.runner.6ecb30ef')
    )

    const estimate = await userAssetExtractEstimate({
        projectId: ctx.projectId,
        episodeId: ctx.episodeId,
        extractTypes
    })
    const isSeries = String(estimate?.projectType || '').toLowerCase() === 'series'
    const runOnce = async (types: AssetExtractType[]) => {
        if (!types.length) return {ok: true as const}
        const submitBody = await buildAssetExtractSubmitBody({
            store,
            route,
            extractTypes: types,
            modelCodes: store.extractModelCodes,
            overwrite: false
        })
        if (!submitBody)
            return {
                ok: false as const,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.342d3092')
            }
        const submit = await userAssetExtractParallel(submitBody)
        const taskId = extractSubmittedTaskId({
            taskId: (submit as {taskId?: number}).taskId ?? submit.id
        })
        if (!taskId)
            return {
                ok: false as const,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.3db10493')
            }

        const outcome = await waitStudioFlowTaskStreamDone(taskId, (snapshot) => {
            reportProgress(
                options.onProgress,
                'extract',
                snapshot.message ||
                    snapshot.stepTitle ||
                    translateGlobal('components.utils.studio.flow.auto.pipeline.runner.813f780b'),
                snapshot.progress
            )
        })
        if (!outcome.ok)
            return {
                ok: false as const,
                message:
                    outcome.message || translateGlobal('components.utils.studio.flow.auto.pipeline.runner.c7a98994')
            }

        await syncExtractedAssetsFromServer(ctx, types)
        return {ok: true as const}
    }

    if (
        isSeries &&
        extractTypes.includes('character') &&
        (extractTypes.includes('scene') || extractTypes.includes('prop'))
    ) {
        const characterOutcome = await runOnce(['character'])
        if (!characterOutcome.ok) return characterOutcome
        if (options.shouldCancel())
            return {
                ok: false,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.212e800b')
            }
        const rest: AssetExtractType[] = []
        if (extractTypes.includes('scene')) rest.push('scene')
        if (extractTypes.includes('prop')) rest.push('prop')
        return runOnce(rest)
    }

    return runOnce(extractTypes)
}

async function runFormTextForTab(
    options: StudioFlowAutoPipelineRunOptions,
    tab: StudioFlowRpsAssetType,
    assetIds: number[]
): Promise<{ok: boolean; message?: string}> {
    if (!assetIds.length) return {ok: true}
    const store = useCreationStore.getState()
    const projectId = store.currentProjectId
    if (!projectId)
        return {
            ok: false,
            message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.404f67c8')
        }

    const label =
        tab === 'scene'
            ? translateGlobal('components.utils.studio.flow.auto.pipeline.runner.9b3f6f21')
            : tab === 'character'
              ? translateGlobal('components.utils.studio.flow.auto.pipeline.runner.f07d3c17')
              : translateGlobal('components.utils.studio.flow.auto.pipeline.runner.fc405cb4')
    reportProgress(
        options.onProgress,
        'form-text',
        translateGlobal('components.utils.studio.flow.auto.pipeline.runner.e678ec01', {
            p0: assetIds.length ?? '',
            p1: label ?? ''
        })
    )

    const fields = await resolveProjectGenLlmSubmitFields(projectId, FORM_GENERATE_SCENE_CODE_BY_TYPE[tab])
    if (!fields.agentCode) {
        return {
            ok: false,
            message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.27853352', {p0: label ?? ''})
        }
    }

    const submit = await userAssetExtractFormGenerate({
        assetIds,
        agentCode: fields.agentCode,
        ...(fields.modelCode ? {modelCode: fields.modelCode} : {})
    })
    const taskId = extractSubmittedTaskId(submit)
    if (!taskId)
        return {
            ok: false,
            message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.90f9762a')
        }

    const outcome = await waitStudioFlowTaskStreamDone(taskId, (snapshot) => {
        reportProgress(
            options.onProgress,
            'form-text',
            snapshot.message ||
                snapshot.stepTitle ||
                translateGlobal('components.utils.studio.flow.auto.pipeline.runner.b867f094', {p0: label ?? ''}),
            snapshot.progress
        )
    })
    return outcome.ok
        ? {ok: true}
        : {
              ok: false,
              message:
                  outcome.message ||
                  translateGlobal('components.utils.studio.flow.auto.pipeline.runner.89575618', {p0: label ?? ''})
          }
}

async function runFormTextStage(
    options: StudioFlowAutoPipelineRunOptions
): Promise<{ok: boolean; message?: string; skipped?: boolean}> {
    const {projectId, episodeId} = options
    const tabs: StudioFlowRpsAssetType[] = ['scene', 'character', 'prop']
    let ranAny = false

    for (const tab of tabs) {
        if (options.shouldCancel())
            return {
                ok: false,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.212e800b')
            }
        const assetIds = await collectStudioFlowAssetsMissingForms(projectId, episodeId, tab)
        if (!assetIds.length) continue
        ranAny = true
        const outcome = await runFormTextForTab(options, tab, assetIds)
        if (!outcome.ok) return outcome
    }

    if (!ranAny) {
        reportProgress(
            options.onProgress,
            'form-text',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.f000a05f')
        )
        return {ok: true, skipped: true}
    }
    return {ok: true}
}

async function runFormImageStage(
    options: StudioFlowAutoPipelineRunOptions
): Promise<{ok: boolean; message?: string; skipped?: boolean}> {
    const {projectId, episodeId} = options
    const missingFormIds = await collectStudioFlowAllFormIdsMissingImages(projectId, episodeId)
    if (!missingFormIds.length) {
        reportProgress(
            options.onProgress,
            'form-image',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.e79010bb')
        )
        return {ok: true, skipped: true}
    }

    const store = useCreationStore.getState()
    const projectType = store.currentProjectType === 'series' ? 'series' : 'movie'
    const tabs: StudioFlowRpsAssetType[] = ['scene', 'character', 'prop']
    let ranAny = false

    for (const tab of tabs) {
        if (options.shouldCancel())
            return {
                ok: false,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.212e800b')
            }
        const tabFormIds = await collectStudioFlowFormIdsMissingImages(projectId, episodeId, tab)
        if (!tabFormIds.length) continue

        const label =
            tab === 'scene'
                ? translateGlobal('components.utils.studio.flow.auto.pipeline.runner.9b3f6f21')
                : tab === 'character'
                  ? translateGlobal('components.utils.studio.flow.auto.pipeline.runner.f07d3c17')
                  : translateGlobal('components.utils.studio.flow.auto.pipeline.runner.fc405cb4')
        reportProgress(
            options.onProgress,
            'form-image',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.3d6ac95e', {
                p0: tabFormIds.length ?? '',
                p1: label ?? ''
            })
        )

        const fields = await resolveProjectGenImageSubmitFields(
            store.currentProjectId,
            FORM_IMAGE_SCENE_CODE_BY_TYPE[tab]
        )
        if (!fields.agentCode) {
            return {
                ok: false,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.32a51a45', {
                    p0: label ?? ''
                })
            }
        }

        const submit = await userAssetExtractFormGenerateImage({
            formIds: tabFormIds,
            agentCode: fields.agentCode,
            ...(fields.modelCode ? {modelCode: fields.modelCode} : {}),
            ...(fields.resolution ? {resolution: fields.resolution} : {}),
            ...(fields.aspectRatio ? {aspectRatio: fields.aspectRatio} : {})
        })
        const taskId = extractSubmittedTaskId(submit)
        if (!taskId)
            return {
                ok: false,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.68b3690b')
            }

        ranAny = true
        seedStudioFlowTaskFormIdTargets({
            projectId,
            projectType,
            episodeId,
            taskId,
            formIds: tabFormIds,
            taskType: 'FORM_IMAGE_BATCH'
        })
        markStudioFlowRpsNodesGeneratingByFormIds(tabFormIds)
        await options.onTaskSubmitted?.('form-image')

        const outcome = await waitStudioFlowTaskStreamDone(taskId, (snapshot) => {
            reportProgress(
                options.onProgress,
                'form-image',
                snapshot.message ||
                    snapshot.stepTitle ||
                    translateGlobal('components.utils.studio.flow.auto.pipeline.runner.24a8fa85', {p0: label ?? ''}),
                snapshot.progress
            )
        })
        if (!outcome.ok)
            return {
                ok: false,
                message:
                    outcome.message ||
                    translateGlobal('components.utils.studio.flow.auto.pipeline.runner.87df9de0', {p0: label ?? ''})
            }
    }

    if (!ranAny) {
        reportProgress(
            options.onProgress,
            'form-image',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.376413e9')
        )
        return {ok: true, skipped: true}
    }
    return {ok: true}
}

async function runStoryboardScriptStage(
    options: StudioFlowAutoPipelineRunOptions
): Promise<{ok: boolean; message?: string; skipped?: boolean}> {
    const store = useCreationStore.getState()
    const panels = store.formData.storyboardScript?.panels ?? []
    reportProgress(
        options.onProgress,
        'storyboard-script',
        panels.length
            ? translateGlobal('components.utils.studio.flow.auto.pipeline.runner.6a5bb998')
            : translateGlobal('components.utils.studio.flow.auto.pipeline.runner.dcf1382a')
    )
    const result = await options.runStoryboardScriptBatch(panels)
    if (!result.ok) {
        maybeOpenStudioFlowRechargeFromMessage(result.message)
        return {
            ok: false,
            message: result.message || translateGlobal('components.utils.studio.flow.auto.pipeline.runner.6d8d12a9')
        }
    }
    store.updateFormData({storyboardScript: {panels: result.panels}})
    return {ok: true}
}

async function runStoryboardImageStage(
    options: StudioFlowAutoPipelineRunOptions
): Promise<{ok: boolean; message?: string; skipped?: boolean}> {
    const store = useCreationStore.getState()
    const creationMode = store.formData.globalSetting?.creationMode
    if (skipsStoryboardImageGeneration(creationMode)) {
        reportProgress(
            options.onProgress,
            'storyboard-image',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.bd0429d4')
        )
        return {ok: true, skipped: true}
    }
    const panels = store.formData.storyboardScript?.panels ?? []
    if (!panels.length) {
        reportProgress(
            options.onProgress,
            'storyboard-image',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.267f6baa')
        )
        return {ok: true, skipped: true}
    }
    if (panels.every((panel) => Boolean(resolveStoryboardPanelCoverImage(panel)))) {
        reportProgress(
            options.onProgress,
            'storyboard-image',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.dbaaef90')
        )
        return {ok: true, skipped: true}
    }
    reportProgress(
        options.onProgress,
        'storyboard-image',
        translateGlobal('components.utils.studio.flow.auto.pipeline.runner.81e253f3', {p0: panels.length ?? ''})
    )
    const result = await options.runStoryboardImageBatch(panels)
    if (!result.ok) {
        maybeOpenStudioFlowRechargeFromMessage(result.message)
        return {
            ok: false,
            message: result.message || translateGlobal('components.utils.studio.flow.auto.pipeline.runner.02dd55a3')
        }
    }
    store.updateFormData({storyboardScript: {panels: result.panels}})
    return {ok: true}
}

async function runStoryboardVideoStage(
    options: StudioFlowAutoPipelineRunOptions
): Promise<{ok: boolean; message?: string; skipped?: boolean}> {
    const store = useCreationStore.getState()
    const scriptPanels = store.formData.storyboardScript?.panels ?? []
    if (!scriptPanels.length) {
        reportProgress(
            options.onProgress,
            'storyboard-video',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.b40f4ff7')
        )
        return {ok: true, skipped: true}
    }
    const videoPanels = [...(store.formData.storyboardVideo?.panels ?? [])]
    const hasMissingVideo = scriptPanels.some((_, index) => {
        const panel = videoPanels[index]
        return !panel || !panelHasStoryboardVideo(panel)
    })
    if (!hasMissingVideo) {
        reportProgress(
            options.onProgress,
            'storyboard-video',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.5b86f629')
        )
        return {ok: true, skipped: true}
    }
    reportProgress(
        options.onProgress,
        'storyboard-video',
        translateGlobal('components.utils.studio.flow.auto.pipeline.runner.9933e933', {p0: scriptPanels.length ?? ''})
    )
    const result = await options.runStoryboardVideoBatch({scriptPanels, videoPanels})
    if (!result.ok) {
        maybeOpenStudioFlowRechargeFromMessage(result.message)
        return {
            ok: false,
            message: result.message || translateGlobal('components.utils.studio.flow.auto.pipeline.runner.60cc2864')
        }
    }
    return {ok: true}
}

async function runDubbingStage(
    options: StudioFlowAutoPipelineRunOptions
): Promise<{ok: boolean; message?: string; skipped?: boolean}> {
    const store = useCreationStore.getState()
    const scriptPanels = store.formData.storyboardScript?.panels ?? []
    if (!scriptPanels.length) {
        reportProgress(
            options.onProgress,
            'dubbing',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.32f27136')
        )
        return {ok: true, skipped: true}
    }
    const dubbingPanels = [...(store.formData.dubbing?.panels ?? [])]
    const panelIndices = scriptPanels
        .map((_, index) => index)
        .filter((index) => !studioFlowDubbingPanelCompleted(dubbingPanels[index]))
    if (!panelIndices.length) {
        reportProgress(
            options.onProgress,
            'dubbing',
            translateGlobal('components.utils.studio.flow.auto.pipeline.runner.6c2f56ab')
        )
        return {ok: true, skipped: true}
    }
    reportProgress(
        options.onProgress,
        'dubbing',
        translateGlobal('components.utils.studio.flow.auto.pipeline.runner.f102e504', {p0: panelIndices.length ?? ''})
    )
    const result = await options.runDubbingBatch({
        scriptPanels,
        dubbingPanels,
        panelIndices
    })
    if (!result.ok) {
        maybeOpenStudioFlowRechargeFromMessage(result.message)
        return {
            ok: false,
            message: result.message || translateGlobal('components.utils.studio.flow.auto.pipeline.runner.659acc9e')
        }
    }
    return {ok: true}
}

export function studioFlowDubbingPanelCompleted(panel: DubbingPanel | undefined): boolean {
    if (!panel) return false
    return (
        panel.status === 'done' ||
        panel.storyboardDubbingConfirmed === true ||
        Boolean(String(panel.dubbingLipSyncVideoUrl || '').trim()) ||
        Boolean(panel.dubbingGenHistory?.some((item) => String(item.url || '').trim()))
    )
}

export async function runStudioFlowAutoPipeline(
    options: StudioFlowAutoPipelineRunOptions
): Promise<{ok: boolean; failedStage?: StudioFlowAutoPipelineStage; message?: string}> {
    const stages: Array<{
        id: StudioFlowAutoPipelineStage
        run: () => Promise<{ok: boolean; message?: string; skipped?: boolean}>
    }> = [
        {id: 'extract', run: () => runExtractStage(options)},
        {id: 'form-text', run: () => runFormTextStage(options)},
        {id: 'form-image', run: () => runFormImageStage(options)},
        {id: 'storyboard-script', run: () => runStoryboardScriptStage(options)},
        {id: 'storyboard-image', run: () => runStoryboardImageStage(options)},
        {id: 'storyboard-video', run: () => runStoryboardVideoStage(options)},
        {id: 'dubbing', run: () => runDubbingStage(options)}
    ]

    const creationMode = useCreationStore.getState().formData.globalSetting?.creationMode
    const allowed = new Set(studioFlowAutoPipelineStages(creationMode))
    const runnable = stages.filter((stage) => allowed.has(stage.id))
    const fromIndex = studioFlowAutoPipelineStartIndex(
        runnable.map((stage) => stage.id),
        options.fromStage
    )
    const stagesToRun = runnable.slice(fromIndex)

    for (const stage of stagesToRun) {
        if (options.shouldCancel()) {
            return {
                ok: false,
                failedStage: stage.id,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.runner.0e548d37')
            }
        }
        reportProgress(options.onProgress, stage.id, studioFlowAutoPipelineStageTitle(stage.id))
        try {
            const outcome = await stage.run()
            if (!outcome.ok) {
                maybeOpenStudioFlowRechargeFromMessage(outcome.message)
                return {ok: false, failedStage: stage.id, message: outcome.message}
            }
            if (!outcome.skipped) {
                await options.onStageComplete?.(stage.id)
            }
        } catch (error) {
            const message =
                error instanceof Error
                    ? error.message
                    : translateGlobal('components.utils.studio.flow.auto.pipeline.runner.a6b600b0')
            maybeOpenStudioFlowRechargeFromMessage(message)
            return {ok: false, failedStage: stage.id, message}
        }
    }

    reportProgress(
        options.onProgress,
        'done',
        translateGlobal('components.utils.studio.flow.auto.pipeline.runner.c0c731af')
    )
    return {ok: true}
}
