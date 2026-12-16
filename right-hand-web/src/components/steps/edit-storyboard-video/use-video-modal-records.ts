'use client'

import {useLocale, useTranslation} from '@/locales'
import {message, Modal} from 'antd'
import {
    userStoryboardRecordDelete,
    userStoryboardSetFinalVideo,
    userStoryboardUnSetFinalVideo,
    userStoryboardUpload
} from '@/utils/business-api'
import {uploadVideoToOssWithToast} from '@/utils/oss-upload'
import {
    resolveStoryboardVideoRecordId,
    resolveStoryboardVideoRecordIdFromRows
} from '@/utils/storyboard-final-record-id'
import {clearProjectStoryboardRecordCache} from '@/utils/storyboard-record-batch'
import {mergeVideoBatchSuccessItemsIntoVideos} from '@/utils/storyboard-video-sse-fill'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {readVideoDurationSeconds} from '@/utils/video-duration'
import type {VideoModalCtx, VideoModalRecordsApi} from './types'
import {useVideoModalRecordRefreshOps} from './use-video-modal-record-refresh-ops'

function nextTick(fn: () => void) {
    setTimeout(fn, 0)
}

export function useVideoModalRecords(ctx: VideoModalCtx): void {
    const translate = useTranslation()
    const locale = useLocale()
    const {
        fetchProjectRecordsForStoryboard,
        localStoryboardImagesForScene,
        mapRecordRowToVideoItem,
        refreshStepPanelImagesForReference,
        refreshVideoRecords,
        refreshVideoRecordsFresh
    } = useVideoModalRecordRefreshOps(ctx)

    function applyTerminalVideoItemsToScene(sceneIdx: number, data: unknown) {
        const storyboardId = Number(ctx.props().scenes[sceneIdx]?.storyboardId)
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) return
        const title =
            String(ctx.props().scenes[sceneIdx]?.name || '').trim() ||
            translate('components.steps.edit.storyboard.video.use.video.modal.records.201273e6')
        const merged = mergeVideoBatchSuccessItemsIntoVideos(ctx.props().scenes[sceneIdx]?.videos, storyboardId, data, {
            title
        })
        if (!merged.changed) return
        ctx.emitUpdate(sceneIdx, {videos: merged.videos})
        if (sceneIdx !== ctx.currentSceneIndex.get()) return
        if (merged.focusIndex != null && merged.focusIndex >= 0) {
            ctx.selectedVideoIdx.set(merged.focusIndex)
            ctx.scrollVideoCanvasToIndex(sceneIdx, merged.focusIndex)
        }
    }

    async function resolveStoryboardVideoRecordIdForUnset(video: any, storyboardId: number): Promise<number | null> {
        const direct = resolveStoryboardVideoRecordId(video)
        if (direct) return direct
        const rows = await fetchProjectRecordsForStoryboard(storyboardId, 'video')
        return resolveStoryboardVideoRecordIdFromRows(video, rows)
    }

    async function persistManualStoryboardVideoUrl(videoUrl: string): Promise<number | null> {
        const url = videoUrl.trim()
        if (!url) return null

        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) return null

        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
        if (!saveCtx) return null

        const videoDuration = await readVideoDurationSeconds(url)

        const record = await userStoryboardUpload({
            projectId: saveCtx.projectId,
            episodeId: saveCtx.episodeId,
            storyboardId,
            imageUrl: url,
            mediaType: 'video',
            videoDuration
        })
        const recordId = Number(record?.id)
        return Number.isFinite(recordId) && recordId > 0 ? recordId : null
    }

    async function resolveOrPersistStoryboardVideoRecordId(video: any): Promise<number | null> {
        const existing = resolveStoryboardVideoRecordId(video)
        if (existing) return existing
        return persistManualStoryboardVideoUrl(String(video?.url || ''))
    }

    async function setAsStoryboardVideo(idx: number) {
        if (ctx.isSettingFinalVideo.get()) return

        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.e4caf04a'))
            return
        }

        const video = ctx.currentSceneVideos()[idx]
        if (!video) {
            message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.42d9da2b'))
            return
        }

        if (!String(video.url || '').trim()) {
            message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.8d7d5165'))
            return
        }

        ctx.isSettingFinalVideo.set(true)
        try {
            const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            if (!saveCtx) {
                message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.0f17bf0c'))
                return
            }

            const recordId = await resolveOrPersistStoryboardVideoRecordId(video)
            if (!recordId) {
                message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.3afbf3a2'))
                return
            }

            await userStoryboardSetFinalVideo({
                projectId: saveCtx.projectId,
                episodeId: saveCtx.episodeId,
                storyboardId,
                recordId
            })
            clearProjectStoryboardRecordCache(saveCtx)
            await ctx.refreshHeaderTabs(true)
            ctx.store().clearStoryboardPanelVideoGenError(storyboardId)
            ctx.store().clearStoryboardPanelVideoGenStatus(storyboardId)
            await refreshVideoRecords(ctx.currentSceneIndex.get())
            message.success(translate('components.steps.edit.storyboard.video.use.video.modal.records.296cdfff'))
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.edit.storyboard.video.use.video.modal.records.b999192e')
            )
        } finally {
            ctx.isSettingFinalVideo.set(false)
        }
    }

    async function unsetAsStoryboardVideo(idx: number) {
        if (ctx.isSettingFinalVideo.get()) return

        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.e4caf04a'))
            return
        }

        const video = ctx.currentSceneVideos()[idx]
        if (!video) return

        let recordId = resolveStoryboardVideoRecordId(video)
        if (!recordId) {
            recordId = await resolveStoryboardVideoRecordIdForUnset(video, storyboardId)
        }
        if (!recordId) {
            message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.e4caf04a'))
            return
        }

        ctx.isSettingFinalVideo.set(true)
        try {
            const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            await userStoryboardUnSetFinalVideo({
                ...(saveCtx ? {projectId: saveCtx.projectId, episodeId: saveCtx.episodeId} : {}),
                storyboardId,
                recordId
            })
            if (saveCtx) clearProjectStoryboardRecordCache(saveCtx)
            await ctx.refreshHeaderTabs(true)
            await refreshVideoRecords(ctx.currentSceneIndex.get())
            message.success(translate('components.steps.edit.storyboard.video.use.video.modal.records.0461596f'))
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.edit.storyboard.video.use.video.modal.records.81a3d9b8')
            )
        } finally {
            ctx.isSettingFinalVideo.set(false)
        }
    }

    async function handleSetMainFromHistory(videoIndex: number) {
        ctx.selectedVideoIdx.set(videoIndex)
        await setAsStoryboardVideo(videoIndex)
    }

    function canDeleteHistoryVideo(video: any): boolean {
        if (!video || video._generating || ctx.isDeletingRecord.get()) return false
        if (resolveStoryboardVideoRecordId(video)) return true
        return !!String(video?.url || '').trim()
    }

    function removeLocalVideo(index: number) {
        const scene = ctx.props().scenes[ctx.currentSceneIndex.get()]
        const videos = (scene?.videos || []).filter((_: any, i: number) => i !== index)
        ctx.emitUpdate(ctx.currentSceneIndex.get(), {videos})
        nextTick(() => {
            if (videos.length === 0) {
                ctx.selectedVideoIdx.set(0)
            } else if (ctx.selectedVideoIdx.get() >= videos.length) {
                ctx.selectedVideoIdx.set(videos.length - 1)
            }
        })
    }

    function handleDeleteVideo(videoIndex: number) {
        const video = ctx.currentSceneVideos()[videoIndex]
        if (!canDeleteHistoryVideo(video)) {
            message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.a128e644'))
            return
        }

        Modal.confirm({
            title: translate('components.steps.edit.storyboard.video.use.video.modal.records.4cb3632c'),
            content: translate('components.steps.edit.storyboard.video.use.video.modal.records.9db465a8'),
            okText: translate('components.steps.edit.storyboard.video.use.video.modal.records.276b46df'),
            cancelText: translate('components.steps.edit.storyboard.video.use.video.modal.records.000894d0'),
            onOk: async () => {
                const recordId = resolveStoryboardVideoRecordId(video)
                const storyboardId = ctx.currentStoryboardId()

                if (recordId && storyboardId) {
                    ctx.isDeletingRecord.set(true)
                    try {
                        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
                        await userStoryboardRecordDelete({storyboardId, recordId})
                        if (saveCtx) clearProjectStoryboardRecordCache(saveCtx)
                        await refreshVideoRecords(ctx.currentSceneIndex.get(), {force: true})
                        message.success(
                            translate('components.steps.edit.storyboard.video.use.video.modal.records.0f3020fb')
                        )
                    } catch (e: unknown) {
                        const err = e as {msg?: string; message?: string}
                        message.error(
                            err?.msg ||
                                err?.message ||
                                translate('components.steps.edit.storyboard.video.use.video.modal.records.808279a7')
                        )
                        throw e
                    } finally {
                        ctx.isDeletingRecord.set(false)
                    }
                    return
                }

                removeLocalVideo(videoIndex)
                message.success(translate('components.steps.edit.storyboard.video.use.video.modal.records.aa89f19c'))
            }
        })
    }

    function handleUploadLocalVideo() {
        const input = document.createElement('input')
        input.type = 'file'
        input.accept = 'video/*'
        input.onchange = async (e: Event) => {
            const file = (e.target as HTMLInputElement).files?.[0]
            if (!file) return

            const storyboardId = ctx.currentStoryboardId()
            if (!storyboardId) {
                message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.e4caf04a'))
                return
            }

            const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            if (!saveCtx) {
                message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.7465eb32'))
                return
            }

            const hideLoading = message.loading(
                translate('components.steps.edit.storyboard.video.use.video.modal.records.a5395b15'),
                0
            )
            try {
                const videoDuration = await readVideoDurationSeconds(file)
                const url = await uploadVideoToOssWithToast(file)
                if (!url) return

                await userStoryboardUpload({
                    projectId: saveCtx.projectId,
                    episodeId: saveCtx.episodeId,
                    storyboardId,
                    imageUrl: url,
                    mediaType: 'video',
                    videoDuration
                })
                await refreshVideoRecordsFresh(ctx.currentSceneIndex.get(), {focusLatest: true})
                message.success(translate('components.steps.edit.storyboard.video.use.video.modal.records.6b4be444'))
            } catch (err: unknown) {
                const ax = err as {msg?: string; message?: string}
                message.error(
                    ax?.msg ||
                        ax?.message ||
                        translate('components.steps.edit.storyboard.video.use.video.modal.records.4bed3ccd')
                )
            } finally {
                hideLoading()
            }
        }
        input.click()
    }

    function isVideoAsset(asset: any): boolean {
        if (!asset || typeof asset !== 'object') return false
        if (asset.type === 'video') return true
        const url = asset.url || asset.src || ''
        const name = asset.name || asset.title || ''
        if (/\.(mp4|webm|mov|avi|mkv|m4v)(\?|$)/i.test(url) || /\.(mp4|webm|mov|avi|mkv|m4v)$/i.test(name)) return true
        return false
    }

    function handleOpenVideoLibrary() {
        ctx.showVideoLibraryModal.set(true)
    }

    function handleVideoLibraryImport(asset: any) {
        if (!isVideoAsset(asset)) {
            message.error(translate('components.steps.edit.storyboard.video.use.video.modal.records.7a7a4b7a'))
            return
        }
        const url = asset.url || asset.src
        if (!url) {
            message.error(translate('components.steps.edit.storyboard.video.use.video.modal.records.6610390c'))
            return
        }

        void (async () => {
            const storyboardId = ctx.currentStoryboardId()
            if (!storyboardId) {
                message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.e4caf04a'))
                return
            }

            const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            if (!saveCtx) {
                message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.records.7465eb32'))
                return
            }

            const hideLoading = message.loading(
                translate('components.steps.edit.storyboard.video.use.video.modal.records.a71d6549'),
                0
            )
            try {
                const videoDuration = await readVideoDurationSeconds(String(url))
                await userStoryboardUpload({
                    projectId: saveCtx.projectId,
                    episodeId: saveCtx.episodeId,
                    storyboardId,
                    imageUrl: url,
                    mediaType: 'video',
                    videoDuration
                })
                await refreshVideoRecordsFresh(ctx.currentSceneIndex.get(), {focusLatest: true})
                message.success(translate('components.steps.edit.storyboard.video.use.video.modal.records.6b4be444'))
            } catch (err: unknown) {
                const ax = err as {msg?: string; message?: string}
                message.error(
                    ax?.msg ||
                        ax?.message ||
                        translate('components.steps.edit.storyboard.video.use.video.modal.records.c7a47a8e')
                )
            } finally {
                hideLoading()
            }
        })()
    }

    const formatDate = (dateString: string) => {
        if (!dateString) return ''
        const date = new Date(dateString)
        return date.toLocaleString(locale, {
            year: 'numeric',
            month: '2-digit',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit'
        })
    }

    const api: VideoModalRecordsApi = {
        mapRecordRowToVideoItem,
        fetchProjectRecordsForStoryboard,
        refreshVideoRecords,
        refreshVideoRecordsFresh,
        applyTerminalVideoItemsToScene,
        refreshStepPanelImagesForReference,
        localStoryboardImagesForScene,
        setAsStoryboardVideo,
        unsetAsStoryboardVideo,
        handleSetMainFromHistory,
        canDeleteHistoryVideo,
        handleDeleteVideo,
        handleUploadLocalVideo,
        handleOpenVideoLibrary,
        handleVideoLibraryImport,
        formatDate
    }
    Object.assign(ctx, api)
}
