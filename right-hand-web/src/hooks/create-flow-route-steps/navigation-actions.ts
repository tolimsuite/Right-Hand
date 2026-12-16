import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import {
    CREATE_FLOW_FROM_PANEL_WORKS,
    CREATE_FLOW_FROM_WORKS,
    CREATE_SERIES_EPISODE_LIST_PATH,
    CREATE_SERIES_SCRIPT_UPLOAD_PATH,
    isSeriesEpisodeListPath,
    isSeriesScriptUploadPath,
    resolveCreateFlowBackTarget,
    routePathToCreationStep
} from '@/utils/create-flow-routes'
import {fetchCreationStepStatusOnce} from '@/utils/creation-step-status-once'
import {creationStepAdvance} from '@/utils/business-api'
import {writeCreationStepSyncCache} from '@/utils/creation-step-sync-cache'
import type {CreationStep} from '@/types/creation'
import type {ExtractModalAutoOpenContext} from '@/hooks/use-create-flow-extract-agents'
import {getFlowStepIndex, getStepRequestParams, type RouteLikeQuery, type RouteStepsCtx, setBox} from './types'
import {persistCurrentStepBeforeNext} from './step-data'
import {applyServerStepState, reconcileAdvanceLoop} from './step-status'

export function runCreateFlowGoBack(ctx: RouteStepsCtx) {
    const route = ctx.getRoute()
    const path = route.path
    const from = String(route.query.from ?? '')
    const store = useCreationStore.getState()
    const backOptions = {projectType: store.currentProjectType}
    const navigateBack = (target: ReturnType<typeof resolveCreateFlowBackTarget>, replace = true) => {
        const location = target.type === 'path' ? {path: target.path} : {path: target.path, query: target.query}
        if (replace) void ctx.replace(location)
        else void ctx.push(location)
    }

    const inSeriesChrome = isSeriesScriptUploadPath(path) || isSeriesEpisodeListPath(path)
    const createStepKey = routePathToCreationStep(path)
    const isSeriesProject =
        store.currentProjectType === 'series' ||
        String(route.query.projectType ?? '').toLowerCase() === 'series' ||
        (Number(route.query.episodeId) > 0 && store.currentProjectType !== 'movie')
    if (isSeriesProject && createStepKey != null && !inSeriesChrome) {
        const query: RouteLikeQuery = {...route.query}
        delete query.episodeId
        delete query.stepInitAdvance
        void ctx.replace({path: CREATE_SERIES_EPISODE_LIST_PATH, query})
        return
    }
    if (inSeriesChrome && (from === CREATE_FLOW_FROM_WORKS || from === CREATE_FLOW_FROM_PANEL_WORKS)) {
        navigateBack(resolveCreateFlowBackTarget(route, backOptions))
        return
    }
    if (inSeriesChrome) {
        if (typeof window !== 'undefined' && window.history.length > 1) {
            ctx.back()
            return
        }
        if (isSeriesEpisodeListPath(path)) {
            void ctx.push({path: CREATE_SERIES_SCRIPT_UPLOAD_PATH, query: {...route.query}})
            return
        }
    }
    navigateBack(resolveCreateFlowBackTarget(route, backOptions))
}

export async function runCreateFlowNextStep(params: {
    ctx: RouteStepsCtx
    steps: typeof import('@/utils/create-flow-step-meta').CREATION_FLOW_STEPS
    pushCreateStepRoute: (step: CreationStep) => Promise<void>
    getCanSubmit: () => boolean
    handleSubmit: () => Promise<boolean>
    confirmLeave: (targetKey: string) => Promise<boolean>
    openExtractModal: (context?: ExtractModalAutoOpenContext) => void
}) {
    const {ctx, steps, pushCreateStepRoute, getCanSubmit, handleSubmit, confirmLeave, openExtractModal} = params
    if (ctx.stepApiLoading.value || ctx.nextStepSubmitting.value) return
    setBox(ctx, ctx.nextStepSubmitting, true)
    try {
        if (!(await persistCurrentStepBeforeNext(ctx))) return
        const leavingScript = routePathToCreationStep(ctx.getRoute().path) === 'story-script'
        if (leavingScript && !(await confirmLeave('scene-character'))) return

        const requestParams = getStepRequestParams(ctx)
        if (!requestParams) {
            if (getFlowStepIndex(ctx) < steps.length - 1) {
                const nextIndex = getFlowStepIndex(ctx) + 1
                await pushCreateStepRoute(steps[nextIndex]!.key)
                if (steps[nextIndex]!.key === 'scene-character') {
                    openExtractModal('after-advance-to-scene-character')
                }
            } else if (getCanSubmit()) {
                void handleSubmit()
            } else {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.navigation.actions.c7310be4')
                )
            }
            return
        }

        const localRouteStep = Math.min(Math.max(getFlowStepIndex(ctx) + 1, 1), steps.length)
        if (localRouteStep < ctx.serverReportedCurrentStep.value) {
            if (getFlowStepIndex(ctx) < steps.length - 1) {
                const nextIndex = getFlowStepIndex(ctx) + 1
                await pushCreateStepRoute(steps[nextIndex]!.key)
                writeCreationStepSyncCache(
                    requestParams.projectId,
                    requestParams.episodeId,
                    nextIndex + 1,
                    ctx.serverReportedCurrentStep.value
                )
                if (steps[nextIndex]!.key === 'scene-character') {
                    openExtractModal('after-advance-to-scene-character')
                }
            } else if (getCanSubmit()) {
                void handleSubmit()
            } else {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.navigation.actions.c7310be4')
                )
            }
            return
        }

        if (localRouteStep > ctx.serverReportedCurrentStep.value) {
            const status = await fetchCreationStepStatusOnce(requestParams)
            if (!status || !Number.isFinite(Number(status.currentStep))) {
                message.warning(
                    translateGlobal('components.supporting.hooks.create.flow.route.steps.navigation.actions.279e3f22')
                )
                return
            }
            const reconciled = await reconcileAdvanceLoop(ctx, requestParams, status)
            applyServerStepState(
                ctx,
                reconciled && Number.isFinite(Number(reconciled.currentStep)) ? reconciled : status,
                {syncRoute: true}
            )
        }

        let status = await creationStepAdvance({...requestParams, completedStep: localRouteStep})
        if (!status || !Number.isFinite(Number(status.currentStep))) {
            try {
                status = await fetchCreationStepStatusOnce(requestParams, {force: true})
            } catch {}
        }
        if (!status || !Number.isFinite(Number(status.currentStep))) {
            message.warning(
                translateGlobal('components.supporting.hooks.create.flow.route.steps.navigation.actions.742bba7a')
            )
            return
        }
        applyServerStepState(ctx, status, {syncRoute: true})
        const nextIndex = Math.min(Math.max(Number(status.currentStep) - 1, 0), steps.length - 1)
        if (steps[nextIndex]?.key === 'scene-character') {
            openExtractModal('after-advance-to-scene-character')
        }
    } catch (error: any) {
        message.warning(
            error?.msg ||
                error?.message ||
                translateGlobal('components.supporting.hooks.create.flow.route.steps.navigation.actions.dd056942')
        )
    } finally {
        setBox(ctx, ctx.nextStepSubmitting, false)
    }
}
