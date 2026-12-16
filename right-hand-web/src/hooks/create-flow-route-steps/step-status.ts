'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import type {CreationStepState} from '@/types/business-api'
import type {RouteLikeNavigator} from '@/types/route-like'
import {creationStepAdvance} from '@/utils/business-api'
import {shouldSkipCreateFlowSyncRoute} from '@/utils/create-flow-nav-serialize'
import {
    clearStaleCreateFlowProjectContext,
    isProjectMissingApiError,
    shouldSkipFlowProjectScopedApis
} from '@/utils/create-flow-project-context'
import {
    creationStepToRoutePath,
    isSeriesEpisodeListPath,
    isSeriesScriptUploadPath,
    routePathToCreationStep
} from '@/utils/create-flow-routes'
import {fetchCreationStepStatusOnce} from '@/utils/creation-step-status-once'
import {writeCreationStepSyncCache} from '@/utils/creation-step-sync-cache'
import {
    type FlowStepStatusValue,
    getFlowStepIndex,
    getProjectContextSig,
    getStepRequestParams,
    isStepStatusFetchCurrent,
    type RouteLikeQuery,
    type RouteStepsCtx,
    setBox
} from './types'

export function applyServerStepState(
    ctx: RouteStepsCtx,
    payload: {currentStep?: number; steps?: Array<{step: number; status: string}>} | null | undefined,
    options?: {syncRoute?: boolean}
): void {
    const steps = ctx.steps
    const currentStepValue = Number(payload?.currentStep)
    if (!payload || !Number.isFinite(currentStepValue)) {
        return
    }
    const safeCurrentStep = Math.min(Math.max(currentStepValue, 1), steps.length)
    setBox(ctx, ctx.serverReportedCurrentStep, safeCurrentStep)
    useCreationStore.getState().setCurrentStepIndex(safeCurrentStep - 1)
    setBox(ctx, ctx.unlockedStepIndex, safeCurrentStep - 1)
    const mapped: FlowStepStatusValue[] = Array.from({length: steps.length}, () => 'pending')
    for (const item of payload?.steps ?? []) {
        const idx = Number(item?.step) - 1
        if (idx < 0 || idx >= steps.length) continue
        if (item.status === 'completed') mapped[idx] = 'completed'
        else if (item.status === 'current') mapped[idx] = 'active'
        else mapped[idx] = 'pending'
    }
    if (!mapped.includes('active')) {
        mapped[safeCurrentStep - 1] = 'active'
    }
    setBox(ctx, ctx.serverStepStatus, mapped)
    if (options?.syncRoute) {
        let stepKey = steps[safeCurrentStep - 1]?.key
        if (useCreationStore.getState().currentProjectType === 'series' && stepKey === 'global-setting') {
            stepKey = 'story-script'
        }
        if (stepKey) {
            const targetPath = creationStepToRoutePath(stepKey)
            if (
                !shouldSkipCreateFlowSyncRoute({
                    currentPath: ctx.getRoute().path,
                    targetPath
                })
            ) {
                void ctx.replace({path: targetPath, query: {...ctx.getRoute().query}})
            }
        }
    }
    const p = getStepRequestParams(ctx)
    if (p) {
        writeCreationStepSyncCache(p.projectId, p.episodeId, safeCurrentStep, safeCurrentStep)
    }
}

export async function reconcileAdvanceLoop(
    ctx: RouteStepsCtx,
    params: {projectId: number; episodeId?: number},
    statusData: CreationStepState
): Promise<CreationStepState> {
    const steps = ctx.steps
    let last = statusData
    let serv = Number(last?.currentStep ?? 1)
    if (!Number.isFinite(serv)) serv = 1
    serv = Math.min(Math.max(Math.floor(serv), 1), steps.length)
    const localRouteStep = Math.min(Math.max(getFlowStepIndex(ctx) + 1, 1), steps.length)

    let guard = 0
    try {
        while (localRouteStep > serv && guard++ < steps.length) {
            last = await creationStepAdvance({...params, completedStep: serv})
            const next = Number(last?.currentStep ?? serv + 1)
            serv = Number.isFinite(next)
                ? Math.min(Math.max(Math.floor(next), 1), steps.length)
                : Math.min(serv + 1, steps.length)
        }
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        message.warning(
            err?.msg ||
                err?.message ||
                translateGlobal('components.supporting.hooks.create.flow.route.steps.step.status.16bb2f07')
        )
        return statusData
    }
    if (last && Number.isFinite(Number(last.currentStep))) {
        return last
    }
    return statusData
}

export async function ensureRouteWithinUnlockedSteps(
    ctx: RouteStepsCtx,
    query?: RouteLikeQuery,
    gen?: number,
    contextSig?: string
): Promise<boolean> {
    const steps = ctx.steps
    const route = ctx.getRoute()
    const resolvedQuery = query ?? {...route.query}
    if (isSeriesScriptUploadPath(route.path) || isSeriesEpisodeListPath(route.path)) return false
    if (routePathToCreationStep(route.path) === null) return false
    if (getFlowStepIndex(ctx) <= ctx.unlockedStepIndex.value) return false

    let targetKey = steps[ctx.unlockedStepIndex.value]?.key
    if (useCreationStore.getState().currentProjectType === 'series' && targetKey === 'global-setting') {
        targetKey = 'story-script'
    }
    if (!targetKey) return false

    setBox(ctx, ctx.createStepSwapPlaceholder, true)
    try {
        await new Promise<void>((resolve) => setTimeout(resolve, 0))
        if (typeof window !== 'undefined') {
            await new Promise<void>((resolve) => window.requestAnimationFrame(() => resolve()))
        }
        if (gen != null && contextSig != null && !isStepStatusFetchCurrent(ctx, gen, contextSig)) {
            return false
        }
        const ok = await ctx.replace({
            path: creationStepToRoutePath(targetKey),
            query: resolvedQuery
        })
        if (!ok) return false
    } finally {
        setBox(ctx, ctx.createStepSwapPlaceholder, false)
    }
    if (gen != null && contextSig != null && !isStepStatusFetchCurrent(ctx, gen, contextSig)) {
        return true
    }
    if (targetKey === 'scene-character') {
        await new Promise<void>((resolve) => setTimeout(resolve, 0))
        ctx.openExtractAgentModalIfNeeded('after-advance-to-scene-character')
    }
    return true
}

export async function fetchCreationStepStatus(ctx: RouteStepsCtx, navigator: RouteLikeNavigator): Promise<void> {
    const steps = ctx.steps
    if (ctx.stepApiLoading.value) {
        ctx.stepStatusPendingRerun.value = true
        return
    }
    const route = ctx.getRoute()
    if (isSeriesScriptUploadPath(route.path) || isSeriesEpisodeListPath(route.path)) return
    if (shouldSkipFlowProjectScopedApis(route)) return
    const params = getStepRequestParams(ctx)
    if (!params) {
        setBox(ctx, ctx.serverStepStatus, null)
        setBox(ctx, ctx.unlockedStepIndex, useCreationStore.getState().currentStepIndex)
        return
    }
    if (
        useCreationStore.getState().currentProjectType === 'series' &&
        (params.episodeId == null || params.episodeId <= 0)
    ) {
        return
    }
    const needAdvanceBeforeStatus =
        route.query.stepInitAdvance === '1' || String(route.query.stepInitAdvance ?? '') === 'true'
    const initTarget = String(route.query.stepInitTarget ?? '')
    const cleanQuery: RouteLikeQuery = {...route.query}
    delete cleanQuery.stepInitAdvance
    delete cleanQuery.stepInitTarget

    setBox(ctx, ctx.stepApiLoading, true)
    setBox(ctx, ctx.stepStatusLoadGeneration, ctx.stepStatusLoadGeneration.value + 1)
    const gen = ctx.stepStatusLoadGeneration.value
    const contextSig = getProjectContextSig(ctx)
    try {
        let data = await fetchCreationStepStatusOnce(params)
        if (!isStepStatusFetchCurrent(ctx, gen, contextSig)) return
        if (!data || !Number.isFinite(Number(data.currentStep))) {
            message.error(translateGlobal('components.supporting.hooks.create.flow.route.steps.step.status.35ee1e9a'))
            return
        }

        const isValidStepState = (d: typeof data | null | undefined): d is typeof data =>
            !!d && Number.isFinite(Number(d.currentStep))
        const resolveStepStateAfterAdvance = async (
            adv: typeof data | null | undefined
        ): Promise<typeof data | null> => {
            if (isValidStepState(adv)) return adv
            try {
                const refreshed = await fetchCreationStepStatusOnce(params, {force: true})
                return isValidStepState(refreshed) ? refreshed : null
            } catch {
                return null
            }
        }

        if (needAdvanceBeforeStatus && Number(data.currentStep) <= 1) {
            try {
                const next = await resolveStepStateAfterAdvance(
                    await creationStepAdvance({...params, completedStep: 1})
                )
                if (next) {
                    data = next
                    setBox(
                        ctx,
                        ctx.serverReportedCurrentStep,
                        Math.min(Math.max(Math.floor(Number(next.currentStep)), 1), steps.length)
                    )
                }
            } catch (e: unknown) {
                const err = e as {msg?: string; message?: string}
                message.warning(
                    err?.msg ||
                        err?.message ||
                        translateGlobal('components.supporting.hooks.create.flow.route.steps.step.status.3437ecfa')
                )
            }
        }

        if (
            needAdvanceBeforeStatus &&
            initTarget === 'scene-character' &&
            Number(data.currentStep) === steps.findIndex((s) => s.key === 'story-script') + 1
        ) {
            try {
                const next = await resolveStepStateAfterAdvance(
                    await creationStepAdvance({
                        ...params,
                        completedStep: steps.findIndex((s) => s.key === 'story-script') + 1
                    })
                )
                if (next) {
                    data = next
                }
            } catch (e: unknown) {
                const err = e as {msg?: string; message?: string}
                message.warning(
                    err?.msg ||
                        err?.message ||
                        translateGlobal('components.supporting.hooks.create.flow.route.steps.step.status.cb24b8a7')
                )
            }
        }

        if (!isStepStatusFetchCurrent(ctx, gen, contextSig)) return

        const serverStep = Math.min(Math.max(Math.floor(Number(data.currentStep)), 1), steps.length)
        const localRouteStep = Math.min(Math.max(getFlowStepIndex(ctx) + 1, 1), steps.length)
        const merged = localRouteStep <= serverStep ? await reconcileAdvanceLoop(ctx, params, data) : data
        if (!isStepStatusFetchCurrent(ctx, gen, contextSig)) return
        const toApply = merged && Number.isFinite(Number(merged.currentStep)) ? merged : data
        applyServerStepState(ctx, toApply)
        const routeReplaced = await ensureRouteWithinUnlockedSteps(ctx, cleanQuery, gen, contextSig)

        if (needAdvanceBeforeStatus && !routeReplaced && isStepStatusFetchCurrent(ctx, gen, contextSig)) {
            const routeNow = ctx.getRoute()
            const hasInitQuery = routeNow.query.stepInitAdvance != null || routeNow.query.stepInitTarget != null
            if (hasInitQuery) {
                await ctx.replace({path: routeNow.path, query: cleanQuery})
            }
        }
    } catch (error: unknown) {
        if (!isStepStatusFetchCurrent(ctx, gen, contextSig)) return
        if (isProjectMissingApiError(error)) {
            setBox(ctx, ctx.serverStepStatus, null)
            await clearStaleCreateFlowProjectContext({
                router: navigator,
                route: ctx.getRoute(),
                store: useCreationStore.getState()
            })
            return
        }
        const err = error as {msg?: string; message?: string}
        message.error(
            err?.msg ||
                err?.message ||
                translateGlobal('components.supporting.hooks.create.flow.route.steps.step.status.6a952b9a')
        )
    } finally {
        setBox(ctx, ctx.stepApiLoading, false)
        if (ctx.stepStatusPendingRerun.value) {
            ctx.stepStatusPendingRerun.value = false
            void fetchCreationStepStatus(ctx, navigator)
        }
    }
}
