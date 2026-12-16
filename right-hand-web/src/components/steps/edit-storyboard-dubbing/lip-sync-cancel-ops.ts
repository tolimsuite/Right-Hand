import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import type {DubbingPanel} from '@/types/creation'
import {userStoryboardUnSetFinalVideo} from '@/utils/business-api'
import {clearProjectStoryboardRecordCache} from '@/utils/storyboard-record-batch'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    getCurrentPanelLipSyncKey,
    getGenHistoryForScene,
    getRightNavEntries,
    getSelectedNavKey,
    resolveActiveComposeRecordId,
    resolveComposeRecordIdFromGenItem,
    resolveStoryboardIdForIndex
} from './derived'
import {loadDraftForIndex} from './draft-ops'
import {isPanelDubbingConfigured} from './helpers'
import {refreshServerVideoRecords} from './records-ops'
import type {DubbingModalCtx} from './types'
import {navKeyLoading, navKeySource} from './types'

import {clearDubbingLipSyncLocal} from './lip-sync-primary-ops'

export function cancelPendingDubbing(ctx: DubbingModalCtx) {
    const S = ctx.state
    const i = S.currentSceneIndex.get()
    const np = {...S.pendingDubbingByIndex.get()}
    delete np[i]
    S.pendingDubbingByIndex.set(np)
    const pp = {...S.pendingPayloadByIndex.get()}
    delete pp[i]
    S.pendingPayloadByIndex.set(pp)
    loadDraftForIndex(ctx, i)
    message.success(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.cancel.ops.811f3d65'))
}

export async function onCancelDubbingSetting(ctx: DubbingModalCtx) {
    const S = ctx.state
    if (S.isSettingFinalDubbing.get()) return
    const i = S.currentSceneIndex.get()
    if (S.pendingDubbingByIndex.get()[i]) {
        cancelPendingDubbing(ctx)
        return
    }

    const storyboardId = resolveStoryboardIdForIndex(ctx, i)
    const lipKey = getCurrentPanelLipSyncKey(ctx)
    const keepNavKey = S.selectedNavKeyByIndex.get()[i] || getSelectedNavKey(ctx)
    const selectedItem =
        keepNavKey && keepNavKey !== navKeySource && keepNavKey !== navKeyLoading
            ? getGenHistoryForScene(ctx).find((x) => x.id === keepNavKey)
            : null
    const composeRecordId =
        resolveComposeRecordIdFromGenItem(ctx, selectedItem, i) ?? resolveActiveComposeRecordId(ctx, i)

    const restoreNavSelection = () => {
        if (!keepNavKey || keepNavKey === navKeyLoading) return
        const entries = getRightNavEntries(ctx)
        if (entries.some((e) => e.key === keepNavKey)) {
            S.selectedNavKeyByIndex.set({...S.selectedNavKeyByIndex.get(), [i]: keepNavKey})
            return
        }
        const url = selectedItem?.url || entries.find((e) => e.key === keepNavKey)?.url || ''
        if (url) {
            const hit = entries.find((e) => e.url === url)
            if (hit) {
                S.selectedNavKeyByIndex.set({...S.selectedNavKeyByIndex.get(), [i]: hit.key})
            }
        }
    }

    if (storyboardId && composeRecordId != null && lipKey && lipKey !== navKeySource) {
        S.isSettingFinalDubbing.set(true)
        try {
            const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.route())
            await userStoryboardUnSetFinalVideo({
                ...(saveCtx ? {projectId: saveCtx.projectId, episodeId: saveCtx.episodeId} : {}),
                storyboardId,
                recordId: composeRecordId
            })
            if (saveCtx) clearProjectStoryboardRecordCache(saveCtx)
            clearDubbingLipSyncLocal(ctx, i)
            await refreshServerVideoRecords(ctx, i, {force: true})
            restoreNavSelection()
            message.success(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.cancel.ops.0461596f'))
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.cancel.ops.b60d3159')
            )
        } finally {
            S.isSettingFinalDubbing.set(false)
        }
        return
    }

    if (lipKey === navKeySource || S.confirmedDubbingThisSession.get().has(i)) {
        if (storyboardId && composeRecordId != null) {
            S.isSettingFinalDubbing.set(true)
            try {
                const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.route())
                await userStoryboardUnSetFinalVideo({
                    ...(saveCtx ? {projectId: saveCtx.projectId, episodeId: saveCtx.episodeId} : {}),
                    storyboardId,
                    recordId: composeRecordId
                })
                if (saveCtx) clearProjectStoryboardRecordCache(saveCtx)
                await refreshServerVideoRecords(ctx, i, {force: true})
            } catch (e: unknown) {
                const err = e as {msg?: string; message?: string}
                message.error(
                    err?.msg ||
                        err?.message ||
                        translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.cancel.ops.b60d3159')
                )
                S.isSettingFinalDubbing.set(false)
                return
            } finally {
                S.isSettingFinalDubbing.set(false)
            }
        }
        const prev = S.preConfirmPanelByIndex.get()[i]
        if (prev) {
            const next = ctx.props().dubbingPanels.map((p, idx) => (idx === i ? ({...prev} as DubbingPanel) : p))
            ctx.emitPanelsUpdate(next)
        } else {
            clearDubbingLipSyncLocal(ctx, i)
        }
        const ns = new Set(S.confirmedDubbingThisSession.get())
        ns.delete(i)
        S.confirmedDubbingThisSession.set(ns)
        const pre = {...S.preConfirmPanelByIndex.get()}
        delete pre[i]
        S.preConfirmPanelByIndex.set(pre)
        restoreNavSelection()
        message.success(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.cancel.ops.0461596f'))
        return
    }

    if (isPanelDubbingConfigured(ctx.props().dubbingPanels[i])) {
        clearDubbingLipSyncLocal(ctx, i)
        restoreNavSelection()
        message.success(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.cancel.ops.0461596f'))
        return
    }
    message.info(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.cancel.ops.7c175251'))
}
