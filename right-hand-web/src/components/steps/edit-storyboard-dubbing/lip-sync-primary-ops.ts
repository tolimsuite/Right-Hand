import {translate as translateGlobal} from '@/locales'
import {message, Modal} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import type {DubbingPanel} from '@/types/creation'
import {userStoryboardRecordDelete, userStoryboardSetFinal} from '@/utils/business-api'
import {notifyEpisodeTimelineRebuildRequested} from '@/utils/episode-timeline-rebuild-signal'
import {htmlToPlainText} from '@/utils/html-plain'
import {clearProjectStoryboardRecordCache} from '@/utils/storyboard-record-batch'
import {confirmDubbingGeneration} from '@/utils/confirm-dubbing-generation'
import {getPanelStoryboardVideoUrl} from '@/utils/storyboard-video-cover'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    canDeleteHistoryDubbing,
    canSetMainFromHistory,
    getGenHistoryForScene,
    getSelectedNavKey,
    getVideoUrl,
    onRightNavClick,
    resolveComposeRecordIdFromGenItem,
    resolveStoryboardIdForIndex
} from './derived'
import {persistCurrentDraft} from './draft-ops'
import {runDubbingGenerateForScene} from './generate-ops'
import {refreshServerVideoRecords, removeLocalDubbingHistoryItem} from './records-ops'
import type {DubbingGenItem, DubbingModalCtx, DubbingNavEntry} from './types'
import {navKeyLoading, navKeySource} from './types'

export function patchDubbingPanelAsLipSync(
    ctx: DubbingModalCtx,
    sceneIdx: number,
    patch: Partial<DubbingPanel>,
    snapshot = true
) {
    const S = ctx.state
    const panel = ctx.props().dubbingPanels[sceneIdx]
    if (!panel) return
    if (snapshot) {
        S.preConfirmPanelByIndex.set({
            ...S.preConfirmPanelByIndex.get(),
            [sceneIdx]: JSON.parse(JSON.stringify(panel)) as DubbingPanel
        })
    }
    const history = S.genHistoryByIndex.get()[sceneIdx] || panel.dubbingGenHistory || []
    const next = ctx.props().dubbingPanels.map((p, idx) =>
        idx !== sceneIdx
            ? p
            : {
                  ...p,
                  ...patch,
                  dubbingGenHistory: history,
                  status: 'done' as const,
                  storyboardDubbingConfirmed: true as const
              }
    )
    ctx.emitPanelsUpdate(next)
    S.confirmedDubbingThisSession.set(new Set([...S.confirmedDubbingThisSession.get(), sceneIdx]))
}

export function clearDubbingLipSyncLocal(ctx: DubbingModalCtx, sceneIdx: number) {
    const S = ctx.state
    const next = ctx.props().dubbingPanels.map((x, idx) =>
        idx === sceneIdx
            ? {
                  ...x,
                  dubbingLipSyncVideoUrl: undefined,
                  dubbingLipSyncKey: undefined,
                  storyboardDubbingConfirmed: false,
                  status: (x.dialogue && String(x.dialogue).trim() ? 'done' : 'pending') as 'done' | 'pending'
              }
            : x
    )
    ctx.emitPanelsUpdate(next)
    const ns = new Set(S.confirmedDubbingThisSession.get())
    ns.delete(sceneIdx)
    S.confirmedDubbingThisSession.set(ns)
    const pre = {...S.preConfirmPanelByIndex.get()}
    delete pre[sceneIdx]
    S.preConfirmPanelByIndex.set(pre)
}

export async function onStartDubbingPrepare(
    ctx: DubbingModalCtx,
    payload: {mode: 'tts' | 'upload'; localFile: File | null; referenceAudioId?: number}
) {
    const S = ctx.state
    persistCurrentDraft(ctx)
    const i = S.currentSceneIndex.get()
    if (payload.mode === 'upload') {
        const referenceAudioId = payload.referenceAudioId
        if (referenceAudioId) {
            confirmDubbingGeneration(() => runDubbingGenerateForScene(ctx, i, {referenceAudioId}), {useRecording: true})
            return
        }
        S.pendingDubbingByIndex.set({...S.pendingDubbingByIndex.get(), [i]: true})
        S.pendingPayloadByIndex.set({...S.pendingPayloadByIndex.get(), [i]: payload})
        message.info(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.0ab3a6ec'))
        return
    }
    const plain = htmlToPlainText(S.draftDialogue.get()).trim()
    if (!plain) {
        message.warning(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.5361a3bb'))
        return
    }
    if (S.draftVoiceLibraryId.get() <= 0 && S.draftVoiceModelId.get() <= 0) {
        message.warning(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.5c899183'))
        return
    }
    const vp = ctx.props().storyboardVideoPanels
    const vPanel = vp[i]
    const src = getPanelStoryboardVideoUrl(vPanel) || getVideoUrl(ctx, i)
    if (!src) {
        message.warning(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.06cb8088'))
        return
    }
    confirmDubbingGeneration(() => runDubbingGenerateForScene(ctx, i))
}

export async function confirmSetLipSync(ctx: DubbingModalCtx) {
    const S = ctx.state
    const i = S.currentSceneIndex.get()
    const panel = ctx.props().dubbingPanels[i]
    if (!panel) return

    const payload = S.pendingPayloadByIndex.get()[i]
    if (!payload || payload.mode !== 'upload') {
        message.warning(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.1ab3f237'))
        return
    }

    let dubbingUploadedAudioUrl: string | undefined
    if (payload.localFile) {
        const {uploadAudioToOssWithToast} = await import('@/utils/oss-upload')
        const url = await uploadAudioToOssWithToast(payload.localFile)
        if (!url) return
        dubbingUploadedAudioUrl = url
    }

    S.preConfirmPanelByIndex.set({
        ...S.preConfirmPanelByIndex.get(),
        [i]: JSON.parse(JSON.stringify(panel)) as DubbingPanel
    })

    const next = ctx.props().dubbingPanels.map((p, idx) => {
        if (idx !== i) return p
        return {
            ...p,
            dubbingEmotion: S.draftEmotion.get(),
            dubbingLipSync: S.draftLipSync.get(),
            dubbingVoiceName:
                S.draftVoiceName.get() ||
                translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.65abf5eb'),
            dubbingVoiceAvatarUrl: S.draftVoiceAvatarUrl.get() || undefined,
            dubbingUploadedAudioUrl,
            status: 'done' as const,
            storyboardDubbingConfirmed: true as const,
            dialogue:
                p.dialogue ||
                translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.01c0b593', {
                    p0:
                        (payload.localFile?.name ||
                            translateGlobal(
                                'components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.4ff8df03'
                            )) ??
                        ''
                })
        }
    })
    ctx.emitPanelsUpdate(next)
    const np = {...S.pendingDubbingByIndex.get()}
    delete np[i]
    S.pendingDubbingByIndex.set(np)
    const pp = {...S.pendingPayloadByIndex.get()}
    delete pp[i]
    S.pendingPayloadByIndex.set(pp)
    S.confirmedDubbingThisSession.set(new Set([...S.confirmedDubbingThisSession.get(), i]))
    message.success(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.38fada60'))
}

export async function applyLipSyncFromPreview(ctx: DubbingModalCtx) {
    const k = getSelectedNavKey(ctx)
    if (!k || k === navKeyLoading || k === navKeySource) return
    const item = getGenHistoryForScene(ctx).find((x) => x.id === k)
    if (item) await applyGeneratedLipSync(ctx, item)
}

export async function applyGeneratedLipSync(ctx: DubbingModalCtx, item: DubbingGenItem, opts?: {silent?: boolean}) {
    const S = ctx.state
    const i = S.currentSceneIndex.get()
    const panel = ctx.props().dubbingPanels[i]
    if (!panel) return

    const storyboardId = resolveStoryboardIdForIndex(ctx, i)
    if (!storyboardId) {
        if (!opts?.silent)
            message.warning(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.e4caf04a'))
        return
    }

    if (!String(item.url || '').trim()) {
        if (!opts?.silent)
            message.warning(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.8d7d5165'))
        return
    }

    if (S.isSettingFinalDubbing.get() && !opts?.silent) return

    const run = async () => {
        let recordId = resolveComposeRecordIdFromGenItem(ctx, item, i)
        if (recordId == null) {
            await refreshServerVideoRecords(ctx, i, {force: true})
            const hist = S.genHistoryByIndex.get()[i] || []
            const refreshed = hist.find((h) => h.id === item.id) || hist.find((h) => h.url === item.url) || item
            recordId = resolveComposeRecordIdFromGenItem(ctx, refreshed, i)
        }
        if (recordId == null) {
            if (opts?.silent) {
                patchDubbingPanelAsLipSync(ctx, i, {
                    dialogue: item.dialogue,
                    dubbingVoiceName: item.voiceName,
                    dubbingEmotion: item.emotion,
                    dubbingLipSync: S.draftLipSync.get(),
                    dubbingVoiceAvatarUrl: S.draftVoiceAvatarUrl.get() || undefined,
                    dubbingLipSyncVideoUrl: item.url,
                    dubbingLipSyncKey: item.id
                })
                return
            }
            message.warning(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.3ecd0e12'))
            return
        }

        await userStoryboardSetFinal({
            storyboardId,
            recordId,
            recordType: 'video'
        })
        const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.route())
        if (saveCtx) clearProjectStoryboardRecordCache(saveCtx)
        void ctx.refreshHeaderTabs(true)

        const keepKey = S.selectedNavKeyByIndex.get()[i] || item.id
        await refreshServerVideoRecords(ctx, i, {force: true})

        const hist = S.genHistoryByIndex.get()[i] || []
        const synced = hist.find((h) => h.id === `compose-${recordId}`) || hist.find((h) => h.url === item.url) || item
        const nextKey = synced.id.startsWith('compose-') ? synced.id : `compose-${recordId}`
        patchDubbingPanelAsLipSync(ctx, i, {
            dialogue: synced.dialogue || item.dialogue,
            dubbingVoiceName: synced.voiceName || item.voiceName,
            dubbingEmotion: synced.emotion || item.emotion,
            dubbingLipSync: S.draftLipSync.get(),
            dubbingVoiceAvatarUrl: S.draftVoiceAvatarUrl.get() || undefined,
            dubbingLipSyncVideoUrl: synced.url || item.url,
            dubbingLipSyncKey: nextKey
        })
        const still = hist.some((h) => h.id === keepKey) || keepKey === nextKey || keepKey === navKeySource
        S.selectedNavKeyByIndex.set({
            ...S.selectedNavKeyByIndex.get(),
            [i]: still ? (hist.some((h) => h.id === nextKey) ? nextKey : keepKey) : nextKey
        })
        if (!opts?.silent)
            message.success(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.296cdfff'))
        notifyEpisodeTimelineRebuildRequested()
    }

    if (opts?.silent) {
        try {
            await run()
        } catch {
            patchDubbingPanelAsLipSync(ctx, i, {
                dialogue: item.dialogue,
                dubbingVoiceName: item.voiceName,
                dubbingEmotion: item.emotion,
                dubbingLipSync: S.draftLipSync.get(),
                dubbingVoiceAvatarUrl: S.draftVoiceAvatarUrl.get() || undefined,
                dubbingLipSyncVideoUrl: item.url,
                dubbingLipSyncKey: item.id
            })
        }
        return
    }

    S.isSettingFinalDubbing.set(true)
    try {
        await run()
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        message.error(
            err?.msg ||
                err?.message ||
                translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.30c9890a')
        )
    } finally {
        S.isSettingFinalDubbing.set(false)
    }
}

export async function handleSetMainFromHistory(ctx: DubbingModalCtx, nav: DubbingNavEntry) {
    if (!canSetMainFromHistory(ctx, nav) || ctx.state.isSettingFinalDubbing.get()) return
    onRightNavClick(ctx, nav.key)
    await new Promise((resolve) => setTimeout(resolve, 0))
    await applyLipSyncFromPreview(ctx)
}

export function handleDeleteHistoryDubbing(ctx: DubbingModalCtx, nav: DubbingNavEntry) {
    const S = ctx.state
    if (!canDeleteHistoryDubbing(ctx, nav)) {
        message.warning(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.a128e644'))
        return
    }
    const sceneIdx = S.currentSceneIndex.get()
    const item = getGenHistoryForScene(ctx).find((x) => x.id === nav.key)
    if (!item) return

    Modal.confirm({
        title: translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.4cb3632c'),
        content: translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.9db465a8'),
        okText: translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.276b46df'),
        cancelText: translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.000894d0'),
        onOk: async () => {
            const recordId = resolveComposeRecordIdFromGenItem(ctx, item, sceneIdx)
            const storyboardId = resolveStoryboardIdForIndex(ctx, sceneIdx)

            if (recordId && storyboardId) {
                S.isDeletingDubbingRecord.set(true)
                try {
                    const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.route())
                    await userStoryboardRecordDelete({storyboardId, recordId})
                    if (saveCtx) clearProjectStoryboardRecordCache(saveCtx)
                    removeLocalDubbingHistoryItem(ctx, sceneIdx, item.id)
                    await refreshServerVideoRecords(ctx, sceneIdx, {force: true})
                    void ctx.refreshHeaderTabs(true)
                    message.success(
                        translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.0f3020fb')
                    )
                } catch (e: unknown) {
                    const err = e as {msg?: string; message?: string}
                    message.error(
                        err?.msg ||
                            err?.message ||
                            translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.808279a7')
                    )
                    throw e
                } finally {
                    S.isDeletingDubbingRecord.set(false)
                }
                return
            }

            removeLocalDubbingHistoryItem(ctx, sceneIdx, item.id)
            message.success(translateGlobal('components.steps.edit.storyboard.dubbing.lip.sync.primary.ops.aa89f19c'))
        }
    })
}
