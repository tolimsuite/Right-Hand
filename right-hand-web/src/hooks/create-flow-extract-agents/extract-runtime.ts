'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import type {ExtractModalScope} from '@/components/steps/extract-agent-modal'
import {useCreationStore} from '@/stores/canvas/creation'
import type {AssetExtractType} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import {userAssetRpsList} from '@/utils/business-api'
import {
    isCreateFlowEmbeddedLibraryPanel,
    isSeriesEpisodeListPath,
    routePathToCreationStep
} from '@/utils/create-flow-routes'
import {htmlPlainTextLength} from '@/utils/html-plain'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {requestCancelUserTaskById} from '@/utils/user-task-cancel-flow'
import {fetchFlowUserTaskList, filterUserTaskRowsForEpisode} from '@/utils/user-task-list-flow-once'

export interface ExtractAgentsRuntime {
    extractStopRequested: {value: boolean}
    extractActiveTaskId: {value: number | null}
    extractStreamCloser: {value: null | (() => void)}
    extractStreamScopeKey: {value: string | null}
    extractFollowSession: {value: number}
    extractResumeGeneration: {value: number}

    getRoute(): RouteLikeLocation
}

export const MIN_EXTRACTING_VISIBLE_MS = 5000

export function store() {
    return useCreationStore.getState()
}

export function isStoryScriptContentFilledForExtract(content: unknown): boolean {
    return typeof content === 'string' && htmlPlainTextLength(content) > 0
}

export function sleep(ms: number): Promise<void> {
    return new Promise((resolve) => setTimeout(resolve, ms))
}

export function parseTaskId(raw: unknown): number | null {
    const n = Number(raw)
    return Number.isFinite(n) && n > 0 ? n : null
}

export function scopeToExtractTypes(scope: ExtractModalScope): AssetExtractType[] {
    if (scope === 'scene') return ['scene']
    if (scope === 'character') return ['character']
    if (scope === 'prop') return ['prop']
    return ['scene', 'character', 'prop']
}

function shouldUseStep3CurrentTabRefresh(route: RouteLikeLocation): boolean {
    return routePathToCreationStep(route.path) === 'scene-character' && !isCreateFlowEmbeddedLibraryPanel(route.query)
}

export function extractResultRefreshTypes(
    scope: ExtractModalScope,
    types: AssetExtractType[],
    route: RouteLikeLocation
): AssetExtractType[] {
    if (shouldUseStep3CurrentTabRefresh(route)) return []
    if (scope === 'scene' || scope === 'character' || scope === 'prop') return [scope]
    return types.length ? [types[0]!] : []
}

export function getExtractAutoOpenContextKey(route: RouteLikeLocation): string {
    const q = route.query
    const s = store()
    return [
        route.path,
        String(s.currentProjectId ?? ''),
        String(s.currentEpisodeId ?? ''),
        String(q.projectId ?? ''),
        String(q.id ?? ''),
        String(q.workId ?? ''),
        String(q.episodeId ?? '')
    ].join('|')
}

export function getExtractFlowContextKey(runtime: ExtractAgentsRuntime): string {
    return getExtractAutoOpenContextKey(runtime.getRoute())
}

export function isBenignExtractStreamAbortError(e: unknown): boolean {
    const err = e as {name?: string; message?: string}
    if (err?.name === 'AbortError') return true
    const msg = String((e as Error)?.message ?? e ?? '').toLowerCase()
    if (!msg) return false
    return (
        msg.includes('abort') ||
        msg.includes('cancel') ||
        msg.includes('signal is aborted') ||
        msg.includes('ended unexpectedly') ||
        msg.includes('networkerror') ||
        msg.includes('failed to fetch') ||
        msg.includes('load failed') ||
        msg.includes('body stream')
    )
}

export function releaseExtractStreamFollow(runtime: ExtractAgentsRuntime) {
    if (runtime.extractStreamScopeKey.value) {
        store().setAssetExtractFollowTask(runtime.extractStreamScopeKey.value, null)
        runtime.extractStreamScopeKey.value = null
    }
    store().setAssetExtractShellLiveTaskId(null)
}

export function stopExtractStreamForContextChange(runtime: ExtractAgentsRuntime) {
    runtime.extractFollowSession.value++
    releaseExtractStreamFollow(runtime)
    try {
        runtime.extractStreamCloser.value?.()
    } catch {}
    runtime.extractStreamCloser.value = null
    runtime.extractActiveTaskId.value = null
}

export async function tryResumeAssetExtractTrack(runtime: ExtractAgentsRuntime) {
    if (typeof window === 'undefined') return
    const route = runtime.getRoute()
    if (isCreateFlowEmbeddedLibraryPanel(route.query)) return
    const onSceneCharacter = routePathToCreationStep(route.path) === 'scene-character'
    const onSeriesEpisodeList = isSeriesEpisodeListPath(route.path)
    if (!onSceneCharacter && !onSeriesEpisodeList) return
    if (runtime.extractStreamCloser.value) return

    const gen = ++runtime.extractResumeGeneration.value
    const scopeKey = store().step3GenVisualScopeKey()
    if (store().getAssetExtractShellLiveTaskId()) {
        store().setAssetExtractShellLiveTaskId(null)
        store().setAssetExtractFollowTask(scopeKey, null)
    }
    if (!store().isExtractingAssets) return

    const taskId = await resolveLatestOngoingAssetExtractTaskId(runtime)
    if (gen !== runtime.extractResumeGeneration.value) return
    if (!taskId) {
        store().finishAssetExtractUiForCurrentScope()
        return
    }
    await new Promise<void>((resolve) => setTimeout(resolve, 0))
    if (gen !== runtime.extractResumeGeneration.value) return
    window.dispatchEvent(
        new CustomEvent('create-flow-track-task', {
            detail: {taskId, taskType: 'asset_extract'}
        })
    )
}

export async function syncExtractedAssetsFromServer(
    ctx: {projectId: number; episodeId: number},
    extractTypes: AssetExtractType[]
) {
    const out: Array<{assetId: number; assetType: 'scene' | 'character' | 'prop'; title: string}> = []
    const listByType = await Promise.all(
        extractTypes.map(async (type) => {
            const {rows} = await userAssetRpsList({
                projectId: ctx.projectId,
                episodeId: ctx.episodeId,
                assetType: type
            })
            return {type, rows}
        })
    )
    for (const {type, rows} of listByType) {
        if (type === 'scene') {
            store().updateSceneCharacterData({
                scenes: rows.map(
                    (r, i) =>
                        (r.assetName || '').trim() ||
                        translateGlobal(
                            'components.supporting.hooks.create.flow.extract.agents.extract.runtime.af63fe21',
                            {p0: i + 1}
                        )
                )
            })
        } else if (type === 'character') {
            store().updateSceneCharacterData({
                characters: rows.map(
                    (r, i) =>
                        (r.assetName || '').trim() ||
                        translateGlobal(
                            'components.supporting.hooks.create.flow.extract.agents.extract.runtime.457d1a09',
                            {p0: i + 1}
                        )
                )
            })
        } else {
            store().updateSceneCharacterData({
                props: rows.map(
                    (r, i) =>
                        (r.assetName || '').trim() ||
                        translateGlobal(
                            'components.supporting.hooks.create.flow.extract.agents.extract.runtime.48ee80d6',
                            {p0: i + 1}
                        )
                )
            })
        }

        for (const row of rows ?? []) {
            const hasAnyForm =
                Array.isArray(row.forms) && row.forms.some((f) => Number.isFinite(Number(f?.id)) && Number(f?.id) > 0)
            if (hasAnyForm) continue
            const id = Number(row.id)
            if (!Number.isFinite(id) || id <= 0) continue
            const title =
                String(row.assetName || '').trim() ||
                translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.runtime.e62776b1')
            out.push({assetId: id, assetType: type, title})
        }
    }
    return out
}

export async function resolveLatestOngoingAssetExtractTaskId(runtime: ExtractAgentsRuntime): Promise<number | null> {
    const ctx = await resolveStoryScriptSaveContext(store(), runtime.getRoute())
    if (!ctx) return null
    try {
        const all = filterUserTaskRowsForEpisode(
            await fetchFlowUserTaskList(ctx.projectId, {intent: 'read'}),
            ctx.episodeId
        )
        const st = (s: unknown) =>
            String(s ?? '')
                .trim()
                .toUpperCase()
        const rows = all.filter((t) => {
            if (t?.taskType !== 'asset_extract') return false
            const u = st(t.status)
            return u === 'PENDING' || u === 'PROCESSING' || u === 'RUNNING' || u === 'QUEUED' || u === 'WAITING'
        })
        rows.sort((a, b) => Number(b.id || 0) - Number(a.id || 0))
        return parseTaskId(rows[0]?.id)
    } catch {
        return null
    }
}

export async function stopExtractAssets(runtime: ExtractAgentsRuntime) {
    runtime.extractStopRequested.value = true
    const close = runtime.extractStreamCloser.value

    let cancelTaskId = runtime.extractActiveTaskId.value
    if (!cancelTaskId) {
        cancelTaskId = await resolveLatestOngoingAssetExtractTaskId(runtime)
        if (!cancelTaskId) {
            await sleep(400)
            cancelTaskId = await resolveLatestOngoingAssetExtractTaskId(runtime)
        }
    }

    if (cancelTaskId) {
        try {
            await requestCancelUserTaskById(cancelTaskId)
            message.success(
                translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.runtime.eb3b4937')
            )
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.warning(
                err?.msg ||
                    err?.message ||
                    translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.runtime.4ddec492')
            )
        }
    } else {
        message.info(translateGlobal('components.supporting.hooks.create.flow.extract.agents.extract.runtime.0cd02fc5'))
    }

    close?.()
    runtime.extractStreamCloser.value = null
    runtime.extractActiveTaskId.value = null
    store().finishAssetExtractUiForCurrentScope()
    if (typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }
}
