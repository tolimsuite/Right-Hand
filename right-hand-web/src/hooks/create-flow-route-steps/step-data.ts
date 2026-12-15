'use client'


import {translate as translateGlobal} from '@/locales'
import {message, Modal} from 'antd'
import {applyStoryboardScriptPanelsFromApi} from '@/hooks/use-create-flow-storyboard-sync'
import {
    hydrateStoryboardVideoLiveGenFromScopes,
    waitForCreationStoreHydrated
} from '@/hooks/use-creation-store-hydration'
import {useCreationStore} from '@/stores/canvas/creation'
import type {StoryboardPanel, StoryboardVideoPanel} from '@/types/creation'
import type {UserProjectType} from '@/types/business-api'
import {userScriptDetailByProject, userStoryboardList} from '@/utils/business-api'
import {shouldSkipFlowProjectScopedApis} from '@/utils/create-flow-project-context'
import {isSeriesEpisodeListPath, routePathToCreationStep} from '@/utils/create-flow-routes'
import {
    htmlPlainTextLength,
    resolveStoryScriptEditorHtmlAfterApiLoad,
    storyScriptOriginalTextForApi
} from '@/utils/html-plain'
import {applyStoryboardImageImmediatePanelLoadingRestore} from '@/utils/storyboard-image-batch-shared'
import {mapStoryboardListRowToPanel} from '@/utils/storyboard-panel-map'
import {
    applyStoryboardVideoImmediatePanelLoadingRestore,
    applyStoryboardVideoPanelUiFromStore
} from '@/utils/storyboard-video-batch-shared'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    clearStoryScriptLocalSnapshot,
    queueStoryScriptAutoSave,
    readStoryScriptLocalSnapshot,
    setStoryScriptServerBaseline
} from '@/utils/story-script-persistence'
import {saveStoryScriptAsNewVersion} from '@/utils/story-script-version-save'
import {isPublicProjectPreviewQuery} from '@/utils/public-project-preview-navigation'
import {type RouteStepsCtx, setBox} from './types'

export function isStoryScriptContentFilled(content: unknown): boolean {
    return typeof content === 'string' && htmlPlainTextLength(content) > 0
}

function shouldRestoreStoryScriptLocalSnapshot(): Promise<boolean> {
    return new Promise((resolve) => {
        Modal.confirm({
            title: translateGlobal('components.supporting.hooks.create.flow.route.steps.step.data.43d01e88'),
            content: translateGlobal('components.supporting.hooks.create.flow.route.steps.step.data.9b752906'),
            okText: translateGlobal('components.supporting.hooks.create.flow.route.steps.step.data.7db47811'),
            cancelText: translateGlobal('components.supporting.hooks.create.flow.route.steps.step.data.4a86a1c4'),
            closable: false,
            maskClosable: false,
            onOk: () => resolve(true),
            onCancel: () => resolve(false)
        })
    })
}

export async function loadStoryScriptFromApi(ctx: RouteStepsCtx): Promise<void> {
    const route = ctx.getRoute()
    if (shouldSkipFlowProjectScopedApis(route)) return

    const stepKey = routePathToCreationStep(route.path)
    if (
        stepKey !== 'story-script' &&
        stepKey !== 'scene-character' &&
        !isSeriesEpisodeListPath(route.path)
    ) {
        return
    }

    if (typeof window !== 'undefined') {
        await waitForCreationStoreHydrated(useCreationStore.getState(), route)
    }
    const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.getRoute())
    if (!saveCtx) return

    const fetchKey = `${saveCtx.projectId}-${saveCtx.episodeId}`
    if (ctx.storyScriptDetailFetchedKey.value === fetchKey) return
    if (ctx.storyScriptDetailInFlightKey.value === fetchKey) return

    setBox(ctx, ctx.storyScriptDetailInFlightKey, fetchKey)
    setBox(ctx, ctx.storyScriptLoadGeneration, ctx.storyScriptLoadGeneration.value + 1)
    const gen = ctx.storyScriptLoadGeneration.value

    const previousEditorHtml = (
        useCreationStore.getState().formData.storyScript.content || ''
    ).trim()

    setBox(ctx, ctx.storyScriptDetailLoading, true)
    try {
        const data = await userScriptDetailByProject(saveCtx)
        if (gen !== ctx.storyScriptLoadGeneration.value) return

        const ctxAfter = await resolveStoryScriptSaveContext(
            useCreationStore.getState(),
            ctx.getRoute()
        )
        if (
            !ctxAfter ||
            ctxAfter.projectId !== saveCtx.projectId ||
            ctxAfter.episodeId !== saveCtx.episodeId
        ) {
            return
        }

        setBox(ctx, ctx.storyScriptDetailFetchedKey, fetchKey)
        const store = useCreationStore.getState()
        setStoryScriptServerBaseline(saveCtx, data)
        const serverText = String(data?.originalText ?? '')
        const isPublicPreview = isPublicProjectPreviewQuery(ctx.getRoute().query)
        const localSnapshot = isPublicPreview ? null : readStoryScriptLocalSnapshot(saveCtx)
        let editorText = serverText
        if (localSnapshot && localSnapshot.content !== serverText) {
            const restoreLocal = await shouldRestoreStoryScriptLocalSnapshot()
            if (gen !== ctx.storyScriptLoadGeneration.value) return
            if (restoreLocal) {
                editorText = localSnapshot.content
                queueStoryScriptAutoSave(saveCtx, editorText)
            } else {
                clearStoryScriptLocalSnapshot(saveCtx)
            }
        } else if (localSnapshot) {
            clearStoryScriptLocalSnapshot(saveCtx)
        }
        store.updateFormData({
            storyScript: {
                content: resolveStoryScriptEditorHtmlAfterApiLoad(editorText, previousEditorHtml)
            }
        })
    } catch (e: unknown) {
        const err = e as { msg?: string; message?: string }
        message.error(err?.msg || err?.message || translateGlobal('components.supporting.hooks.create.flow.route.steps.step.data.717bc973'))
    } finally {
        setBox(ctx, ctx.storyScriptDetailLoading, false)
        if (ctx.storyScriptDetailInFlightKey.value === fetchKey) {
            setBox(ctx, ctx.storyScriptDetailInFlightKey, null)
        }
    }
}

export async function loadStoryboardListFromApi(ctx: RouteStepsCtx): Promise<void> {
    const route = ctx.getRoute()
    if (shouldSkipFlowProjectScopedApis(route)) return

    const stepKey = routePathToCreationStep(route.path)
    if (
        stepKey !== 'storyboard-script' &&
        stepKey !== 'storyboard-video' &&
        stepKey !== 'dubbing' &&
        stepKey !== 'preview'
    ) {
        return
    }

    setBox(ctx, ctx.storyboardListSyncReady, false)
    setBox(ctx, ctx.storyboardListLoading, true)

    if (typeof window !== 'undefined') {
        await waitForCreationStoreHydrated(useCreationStore.getState(), route)
    }
    const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.getRoute())
    if (!saveCtx) {
        setBox(ctx, ctx.storyboardListLoading, false)
        setBox(ctx, ctx.storyboardListSyncReady, true)
        return
    }

    const fetchKey = `${saveCtx.projectId}-${saveCtx.episodeId}`
    const shouldForceRefresh =
        stepKey === 'storyboard-video' || stepKey === 'dubbing' || stepKey === 'preview'
    const requestKey = fetchKey
    if (ctx.storyboardListInFlightKey.value === requestKey) return
    if (!shouldForceRefresh && ctx.storyboardListFetchedKey.value === fetchKey) {
        setBox(ctx, ctx.storyboardListLoading, false)
        setBox(ctx, ctx.storyboardListSyncReady, true)
        return
    }

    setBox(ctx, ctx.storyboardListLoadGeneration, ctx.storyboardListLoadGeneration.value + 1)
    const gen = ctx.storyboardListLoadGeneration.value

    setBox(ctx, ctx.storyboardListInFlightKey, requestKey)
    try {
        const list = await userStoryboardList({
            projectId: saveCtx.projectId,
            episodeId: saveCtx.episodeId
        })
        if (gen !== ctx.storyboardListLoadGeneration.value) return

        const ctxAfter = await resolveStoryScriptSaveContext(
            useCreationStore.getState(),
            ctx.getRoute()
        )
        if (
            !ctxAfter ||
            ctxAfter.projectId !== saveCtx.projectId ||
            ctxAfter.episodeId !== saveCtx.episodeId
        ) {
            return
        }

        const sorted = [...list].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
        const panels = sorted.map((row, index) => mapStoryboardListRowToPanel(row, index))

        applyStoryboardScriptPanelsFromApi(panels)
        const storeNow = useCreationStore.getState()
        const scriptPanels = storeNow.formData.storyboardScript.panels as StoryboardPanel[]
        applyStoryboardImageImmediatePanelLoadingRestore(storeNow, ctx.getRoute(), scriptPanels)
        hydrateStoryboardVideoLiveGenFromScopes(useCreationStore.getState(), ctx.getRoute())
        const videoPanels = useCreationStore.getState().formData.storyboardVideo.panels as
            StoryboardVideoPanel[]
        applyStoryboardVideoImmediatePanelLoadingRestore(
            useCreationStore.getState(),
            ctx.getRoute(),
            scriptPanels,
            videoPanels
        )
        const nextVideoPanels = applyStoryboardVideoPanelUiFromStore(
            useCreationStore.getState(),
            scriptPanels,
            videoPanels
        )
        useCreationStore.setState((s) => ({
            formData: {
                ...s.formData,
                storyboardVideo: {...s.formData.storyboardVideo, panels: nextVideoPanels}
            }
        }))
        setBox(ctx, ctx.storyboardListFetchedKey, fetchKey)
    } catch (e: unknown) {
        const err = e as { msg?: string; message?: string }
        message.error(err?.msg || err?.message || translateGlobal('components.supporting.hooks.create.flow.route.steps.step.data.6e3be556'))
    } finally {
        if (ctx.storyboardListInFlightKey.value === requestKey) {
            setBox(ctx, ctx.storyboardListInFlightKey, null)
        }
        setBox(ctx, ctx.storyboardListLoading, false)
        setBox(ctx, ctx.storyboardListSyncReady, true)
    }
}

export async function saveStoryScriptToServer(ctx: RouteStepsCtx): Promise<boolean> {
    const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.getRoute())
    if (!saveCtx) {
        message.warning(translateGlobal('components.supporting.hooks.create.flow.route.steps.step.data.9f66fe5a'))
        return false
    }
    const originalText = storyScriptOriginalTextForApi(
        useCreationStore.getState().formData.storyScript.content || ''
    )
    try {
        queueStoryScriptAutoSave(saveCtx, originalText)
        const row = await saveStoryScriptAsNewVersion(saveCtx, originalText, (server) => {
            const serverText = String(server?.originalText ?? '')
            useCreationStore.getState().updateFormData({
                storyScript: {
                    content: resolveStoryScriptEditorHtmlAfterApiLoad(serverText, '')
                }
            })
        })
        if (!row) return false
        const store = useCreationStore.getState()
        if (row.comicVersion != null) {
            store.setScriptComicVersion(Number(row.comicVersion))
        }
        return true
    } catch (e: unknown) {
        const err = e as { msg?: string; message?: string }
        message.error(err?.msg || err?.message || translateGlobal('components.supporting.hooks.create.flow.route.steps.step.data.cfd01331'))
        return false
    }
}

export async function persistCurrentStepBeforeNext(ctx: RouteStepsCtx): Promise<boolean> {
    const stepKey = routePathToCreationStep(ctx.getRoute().path)
    if (stepKey === 'story-script') {
        return saveStoryScriptToServer(ctx)
    }
    return true
}

export function storyScriptFetchKeyFromDeps(deps: readonly unknown[]): string | null {
    const path = String(deps[0] ?? '')
    const stepKey = routePathToCreationStep(path)
    if (stepKey !== 'story-script' && stepKey !== 'scene-character') return null
    const routeProjectIdRaw = Number(deps[4] ?? deps[5] ?? deps[6])
    const storePid = Number(deps[1])
    const projectId =
        Number.isFinite(storePid) && storePid > 0
            ? storePid
            : Number.isFinite(routeProjectIdRaw) && routeProjectIdRaw > 0
                ? routeProjectIdRaw
                : null
    if (!projectId) return null
    const routeEpRaw = deps[7]
    const storeEp = deps[2]
    const routeEp =
        routeEpRaw !== undefined &&
        routeEpRaw !== '' &&
        Number.isFinite(Number(routeEpRaw)) &&
        Number(routeEpRaw) >= 0
            ? Number(routeEpRaw)
            : null
    const projectType = deps[3] as UserProjectType | null
    const storeMatchesProject = Number.isFinite(storePid) && storePid > 0 && storePid === projectId
    let episodeId: number
    if (projectType === 'movie') {
        episodeId = 0
    } else if (projectType === 'series') {
        const e =
            routeEp != null && routeEp > 0
                ? routeEp
                : storeMatchesProject && storeEp != null && Number(storeEp) > 0
                    ? Number(storeEp)
                    : null
        if (e == null) return null
        episodeId = e
    } else {
        if (!storeMatchesProject) return null
        const e = routeEp != null ? routeEp : storeEp != null && Number(storeEp) >= 0 ? Number(storeEp) : null
        if (e == null) return null
        episodeId = e
    }
    return `${projectId}-${episodeId}`
}

export function shouldLoadStoryScriptForRoute(path: string): boolean {
    const stepKey = routePathToCreationStep(path)
    return (
        stepKey === 'story-script' || stepKey === 'scene-character' || isSeriesEpisodeListPath(path)
    )
}

export function shouldLoadStoryboardListForRoute(path: string): boolean {
    const stepKey = routePathToCreationStep(path)
    return (
        stepKey === 'storyboard-script' ||
        stepKey === 'storyboard-video' ||
        stepKey === 'dubbing' ||
        stepKey === 'preview'
    )
}
