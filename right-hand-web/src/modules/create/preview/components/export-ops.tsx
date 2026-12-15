import { message } from 'antd'
import { LoadingOutlined } from '@ant-design/icons'
import { useCreationStore, liveGenScopeKeyFromIds } from '~/stores/creation'
import {
  exportEpisodeVideoFromTimeline,
  fetchEpisodeExportStatusForContext,
  EpisodeExportFollowPausedError,
  followEpisodeExportViaStatus,
  shouldKeepEpisodeExportFollowTask,
  type EpisodeVideoExportOutcome
} from '~/hooks/use-episode-video-export'
import { downloadEpisodeSegmentsZipForContext } from '~/hooks/use-episode-timeline'
import { resolveEpisodeExportProgressDisplay } from '~/utils/episode-export-progress'
import { resolveStoryScriptSaveContext } from '~/utils/story-script-save-context'
import { hasPendingReauditVideo } from '~/utils/project-audit'
import { hasClipVideoUrl } from './layout-ops'
import { reloadEpisodeTimelineFromServer } from './timeline-ops'
import type { VideoPreviewCtx } from './types'


export function exportApiErr(e: unknown, fallback: string): string {
  const x = e as { msg?: string; message?: string }
  const text = String(x?.msg || x?.message || '').trim()
  return text || fallback
}

export function showEpisodeExportProgress(
  ctx: VideoPreviewCtx,
  progress: { exportProgress?: number; exportStatus?: number },
  messageKey = 'export'
) {
  const S = ctx.state
  const store = useCreationStore.getState()
  const currentScopeKey = liveGenScopeKeyFromIds(store.currentProjectId, store.currentEpisodeId)
  if (currentScopeKey !== ctx.runtime.exportProgressScopeKey) {
    ctx.runtime.exportProgressScopeKey = currentScopeKey
    S.exportProgressPercent.set(0)
  }
  const exportStatus = Number(progress.exportStatus)
  const percent = resolveEpisodeExportProgressDisplay({
    progress: progress.exportProgress,
    exportStatus,
    previousPercent: S.exportProgressPercent.get()
  })
  S.exportProgressPercent.set(percent)
  const label = exportStatus === 2 ? '视频合成完成，正在准备下载' : '视频合成中'
  const displayPercent = Math.floor(percent)
  message.open({
    key: messageKey,
    type: 'loading',
    duration: 0,
    className: 'episode-export-progress-toast-notice',
    icon: <span className="episode-export-progress-toast__hide-default-icon" aria-hidden />,
    content: (
      <div className="episode-export-progress-toast">
        <div className="episode-export-progress-toast__header">
          <span className="episode-export-progress-toast__label">
            {label}
            <LoadingOutlined spin className="episode-export-progress-toast__spin" />
          </span>
          <span className="episode-export-progress-toast__percent">{displayPercent}%</span>
        </div>
        <div
          className="episode-export-progress-toast__track"
          role="progressbar"
          aria-label={label}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={displayPercent}
        >
          <span
            className="episode-export-progress-toast__bar"
            style={{ width: `${percent}%` }}
          />
        </div>
      </div>
    )
  })
}

export async function refreshExportStatusFromServer(ctx: VideoPreviewCtx) {
  if (typeof window === 'undefined') return
  const S = ctx.state
  const store = useCreationStore.getState()
  const saveCtx = await resolveStoryScriptSaveContext(store, ctx.getRoute())
  if (!saveCtx) return
  const requestedScopeKey = liveGenScopeKeyFromIds(saveCtx.projectId, saveCtx.episodeId)
  try {
    const status = await fetchEpisodeExportStatusForContext({
      projectId: saveCtx.projectId,
      episodeId: saveCtx.episodeId,
      episodeEditorId: store.currentEpisodeEditorId
    })
    const latest = useCreationStore.getState()
    const currentScopeKey = liveGenScopeKeyFromIds(latest.currentProjectId, latest.currentEpisodeId)
    if (currentScopeKey !== requestedScopeKey) return
    latest.setCurrentMediaContext({
      episodeEditorId: status.episodeEditorId,
      finalVideoUrl: status.finalVideoUrl ?? null,
      pendingVideoUrl: status.pendingVideoUrl ?? null,
      exportStatus: status.exportStatus
    })
    S.exportNeedReaudit.set(Boolean(status.needReaudit))
    S.exportPendingVideoUrl.set(String(status.pendingVideoUrl || '').trim())
    S.exportFinalVideoUrl.set(String(status.finalVideoUrl || '').trim())
    if (Number(status.exportStatus) === 1) {
      latest.setEpisodeExportFollowTask(requestedScopeKey, {
        episodeEditorId: status.episodeEditorId,
        active: true
      })
      showEpisodeExportProgress(ctx, {
        exportProgress: status.exportProgress ?? undefined,
        exportStatus: 1
      })
      void resumeEpisodeExportFollowIfNeeded(ctx)
    }
  } catch {
    const latest = useCreationStore.getState()
    const currentScopeKey = liveGenScopeKeyFromIds(latest.currentProjectId, latest.currentEpisodeId)
    if (currentScopeKey !== requestedScopeKey) return
    S.exportNeedReaudit.set(
      hasPendingReauditVideo({
        pendingVideoUrl: latest.currentPendingVideoUrl
      })
    )
    S.exportPendingVideoUrl.set(String(latest.currentPendingVideoUrl || '').trim())
    S.exportFinalVideoUrl.set(String(latest.currentFinalVideoUrl || '').trim())
  }
}

export function pauseEpisodeExportFollow(ctx: VideoPreviewCtx) {
  const R = ctx.runtime
  R.exportFollowGeneration += 1
  try {
    R.exportFollowAbort?.abort()
  } catch {
  }
  R.exportFollowAbort = null
  R.exportFollowInFlight = null
}

function applyExportOutcomeToUi(ctx: VideoPreviewCtx, result: EpisodeVideoExportOutcome) {
  const S = ctx.state
  useCreationStore.getState().setCurrentMediaContext({
    episodeEditorId: result.episodeEditorId,
    finalVideoUrl: result.finalVideoUrl ?? null,
    pendingVideoUrl: result.pendingVideoUrl ?? null,
    exportStatus: 2
  })
  S.exportNeedReaudit.set(Boolean(result.needReaudit))
  S.exportPendingVideoUrl.set(String(result.pendingVideoUrl || '').trim())
  S.exportFinalVideoUrl.set(String(result.finalVideoUrl || '').trim())
}

function notifyExportSuccess(
  ctx: VideoPreviewCtx,
  result: EpisodeVideoExportOutcome,
  messageKey: string,
  options?: { openModal?: boolean }
) {
  applyExportOutcomeToUi(ctx, result)
  message.destroy(messageKey)
  if (options?.openModal !== false) {
    ctx.getShell()?.notifyPreviewExportSuccess(result.videoUrl)
  }
}

export async function resumeEpisodeExportFollowIfNeeded(ctx: VideoPreviewCtx) {
  if (typeof window === 'undefined') return
  const S = ctx.state
  const R = ctx.runtime
  const store = useCreationStore.getState()
  const scopeKey = liveGenScopeKeyFromIds(store.currentProjectId, store.currentEpisodeId)
  const persisted = store.getEpisodeExportFollowTask(scopeKey)
  if (!persisted) return
  if (R.exportFollowInFlight) return

  const gen = ++R.exportFollowGeneration
  const abort = new AbortController()
  R.exportFollowAbort = abort
  const key = 'export'
  S.exporting.set(true)
  showEpisodeExportProgress(ctx, { exportProgress: S.exportProgressPercent.get(), exportStatus: 1 }, key)

  const run = (async () => {
    try {
      const saveCtx = await resolveStoryScriptSaveContext(useCreationStore.getState(), ctx.getRoute())
      if (gen !== R.exportFollowGeneration || abort.signal.aborted) {
        throw new EpisodeExportFollowPausedError()
      }
      const result = await followEpisodeExportViaStatus({
        episodeEditorId: persisted.episodeEditorId ?? useCreationStore.getState().currentEpisodeEditorId,
        projectId: saveCtx?.projectId,
        episodeId: saveCtx?.episodeId,
        signal: abort.signal,
        onProgress: (progress) => {
          if (gen !== R.exportFollowGeneration) return
          showEpisodeExportProgress(ctx, progress, key)
        }
      })
      useCreationStore.getState().clearEpisodeExportFollowTask(scopeKey)
      await reloadEpisodeTimelineFromServer(ctx)
      notifyExportSuccess(ctx, result, key, { openModal: true })
    } catch (e: unknown) {
      if (shouldKeepEpisodeExportFollowTask(e) || gen !== R.exportFollowGeneration) {
        message.destroy(key)
        return
      }
      useCreationStore.getState().clearEpisodeExportFollowTask(scopeKey)
      message.error({
        content: exportApiErr(e, '导出失败'),
        key,
        duration: 4
      })
    } finally {
      if (gen === R.exportFollowGeneration) {
        S.exporting.set(false)
        if (R.exportFollowAbort === abort) R.exportFollowAbort = null
        R.exportFollowInFlight = null
      }
    }
  })()

  R.exportFollowInFlight = run
  await run
}

export async function handleExport(ctx: VideoPreviewCtx): Promise<{
  videoUrl: string
  needReaudit?: boolean
  episodeEditorId?: number
} | null> {
  if (typeof window === 'undefined') return null
  const S = ctx.state
  const R = ctx.runtime
  if (!S.videoClips.get().length) {
    message.warning('暂无可导出视频，请先同步前面步骤')
    return null
  }
  if (!S.videoClips.get().some((clip) => hasClipVideoUrl(clip))) {
    message.warning('时间轴上暂无有效视频片段，请先同步前面步骤')
    return null
  }
  if (R.exportFollowInFlight) {
    message.info('视频正在合成中，请稍候')
    return null
  }

  pauseEpisodeExportFollow(ctx)
  S.exportProgressPercent.set(0)
  const gen = ++R.exportFollowGeneration
  const abort = new AbortController()
  R.exportFollowAbort = abort
  S.exporting.set(true)
  const key = 'export'
  try {
    message.loading({ content: '保存时间轴并准备导出…', key, duration: 0 })
    try {
      const saved = await R.timelineSaver.flushNow()
      if (saved?.timeline) S.serverTimelineBaseline.set(saved.timeline)
    } catch {
    }
    if (gen !== R.exportFollowGeneration || abort.signal.aborted) {
      message.destroy(key)
      return null
    }
    const store = useCreationStore.getState()
    const scopeKey = liveGenScopeKeyFromIds(store.currentProjectId, store.currentEpisodeId)
    const followPromise = exportEpisodeVideoFromTimeline({
      store,
      route: ctx.getRoute(),
      timeline: {
        videoClips: S.videoClips.get(),
        voiceItems: S.voiceItems.get(),
        subtitleItems: S.subtitleItems.get(),
        musicItems: S.musicItems.get(),
        videoVolumePreset: S.videoVolumePreset.get(),
        globalBgm: ctx.getProps().bgm
      },
      resolution: (S.timelineResolution.get() as 'FHD') || 'FHD',
      signal: abort.signal,
      onProgress: (progress) => {
        if (gen !== R.exportFollowGeneration) return
        showEpisodeExportProgress(ctx, progress, key)
      }
    }).then(async (result) => {
      useCreationStore.getState().clearEpisodeExportFollowTask(scopeKey)
      await reloadEpisodeTimelineFromServer(ctx)
      if (gen !== R.exportFollowGeneration) {
        notifyExportSuccess(ctx, result, key, { openModal: true })
        return {
          videoUrl: result.videoUrl,
          needReaudit: Boolean(result.needReaudit),
          episodeEditorId: result.episodeEditorId
        }
      }
      notifyExportSuccess(ctx, result, key, { openModal: false })
      return {
        videoUrl: result.videoUrl,
        needReaudit: Boolean(result.needReaudit),
        episodeEditorId: result.episodeEditorId
      }
    })
    R.exportFollowInFlight = followPromise.then(() => undefined).catch(() => undefined)
    const result = await followPromise
    return result
  } catch (e: unknown) {
    if (shouldKeepEpisodeExportFollowTask(e) || gen !== R.exportFollowGeneration) {
      message.destroy(key)
      return null
    }
    message.error({ content: exportApiErr(e, '导出失败'), key, duration: 4 })
    return null
  } finally {
    if (gen === R.exportFollowGeneration) {
      S.exporting.set(false)
      if (R.exportFollowAbort === abort) R.exportFollowAbort = null
      R.exportFollowInFlight = null
    }
  }
}

export async function handleDownloadSegments(ctx: VideoPreviewCtx) {
  if (typeof window === 'undefined') return
  const S = ctx.state
  if (S.segmentsDownloading.get()) return
  S.segmentsDownloading.set(true)
  const key = 'export-segments'
  try {
    message.loading({ content: '正在打包分段素材…', key, duration: 0 })
    const { filename } = await downloadEpisodeSegmentsZipForContext(
      { store: useCreationStore.getState(), route: ctx.getRoute() },
      (msg) => {
        message.loading({ content: msg, key, duration: 0 })
      }
    )
    message.success({
      content: `已开始下载 ${filename || '分段素材.zip'}`,
      key,
      duration: 3
    })
  } catch (e: unknown) {
    message.error({ content: exportApiErr(e, '分段导出失败'), key, duration: 3 })
  } finally {
    S.segmentsDownloading.set(false)
  }
}
