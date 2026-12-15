'use client'


import type {ExtractModalAutoOpenContext} from '@/hooks/use-create-flow-extract-agents'
import {useCreationStore} from '@/stores/canvas/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {buildFlowStepRequestParams, resolveFlowEpisodeIdFromRoute} from '@/utils/create-flow-project-context'
import {creationStepIndexFromPath, isSeriesEpisodeListPath, isSeriesScriptUploadPath} from '@/utils/create-flow-routes'
import type {CreationFlowStepMeta} from '@/utils/create-flow-step-meta'

export interface Box<T> {
    value: T
}

export type FlowStepStatusValue = 'completed' | 'active' | 'pending'

export type RouteLikeQuery = Record<
    string,
    string | string[] | (string | null)[] | null | undefined
>

export interface RouteStepsCtx {
    steps: CreationFlowStepMeta[]
    serverStepStatus: Box<FlowStepStatusValue[] | null>
    unlockedStepIndex: Box<number>
    stepApiLoading: Box<boolean>
    nextStepSubmitting: Box<boolean>
    serverReportedCurrentStep: Box<number>
    stepStatusLoadGeneration: Box<number>
    stepStatusPendingRerun: Box<boolean>
    pendingStepStatusAfterEmbeddedPanel: Box<boolean>
    storyScriptDetailFetchedKey: Box<string | null>
    storyScriptDetailLoading: Box<boolean>
    storyScriptDetailInFlightKey: Box<string | null>
    storyScriptLoadGeneration: Box<number>
    storyboardListFetchedKey: Box<string | null>
    storyboardListLoading: Box<boolean>
    storyboardListSyncReady: Box<boolean>
    storyboardListInFlightKey: Box<string | null>
    storyboardListLoadGeneration: Box<number>
    createStepSwapPlaceholder: Box<boolean>

    getRoute(): RouteLikeLocation

    replace(loc: { path: string; query?: RouteLikeQuery }): Promise<boolean>

    push(loc: { path: string; query?: RouteLikeQuery }): Promise<void>

    back(): void

    requestRender(): void

    openExtractAgentModalIfNeeded(context?: ExtractModalAutoOpenContext): void

    confirmIfLeavingScriptToPrepare(targetKey: string): Promise<boolean>
}

export function setBox<T>(ctx: RouteStepsCtx, box: Box<T>, value: T): void {
    box.value = value
    ctx.requestRender()
}

export function getFlowStepIndex(ctx: RouteStepsCtx): number {
    return creationStepIndexFromPath(ctx.getRoute().path)
}

export function parseRouteEpisodeId(ctx: RouteStepsCtx): number | null {
    return resolveFlowEpisodeIdFromRoute(
        ctx.getRoute(),
        useCreationStore.getState().currentProjectType
    )
}

export function getStepRequestParams(
    ctx: RouteStepsCtx
): { projectId: number; episodeId?: number } | null {
    const route = ctx.getRoute()
    const store = useCreationStore.getState()
    const routeProjectIdRaw = Number(route.query.projectId ?? route.query.id ?? route.query.workId)
    const routeProjectId =
        Number.isFinite(routeProjectIdRaw) && routeProjectIdRaw > 0 ? routeProjectIdRaw : null
    const storePid =
        store.currentProjectId != null && store.currentProjectId > 0 ? store.currentProjectId : null
    const projectId = storePid ?? routeProjectId
    if (!projectId) return null

    return buildFlowStepRequestParams({
        projectId,
        projectType: store.currentProjectType,
        storeEpisodeId: store.currentEpisodeId,
        routeEpisodeId: parseRouteEpisodeId(ctx)
    })
}

export function getProjectContextSig(ctx: RouteStepsCtx): string {
    const p = getStepRequestParams(ctx)
    return p ? `${p.projectId}:${p.episodeId ?? 'na'}` : ''
}

export function isStepStatusFetchCurrent(
    ctx: RouteStepsCtx,
    gen: number,
    contextSig: string
): boolean {
    const path = ctx.getRoute().path
    return (
        gen === ctx.stepStatusLoadGeneration.value &&
        contextSig === getProjectContextSig(ctx) &&
        !isSeriesScriptUploadPath(path) &&
        !isSeriesEpisodeListPath(path)
    )
}
