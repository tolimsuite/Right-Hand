'use client'


import { message,Modal } from 'antd'
import { useCallback,useEffect,useRef,useState } from 'react'
import { downloadExportedFinalVideo } from '@/hooks/use-episode-video-export'
import { useCreationStore } from '@/stores/canvas/creation'
import type { PreviewExportBridge } from '@/utils/create-flow-injection'
import {
isFullVideoExportStale,
isProjectPublished,
PUBLISH_STALE_EXPORT_TIP,
resolvePublishToCasePlazaBlockReason,
shouldConfirmReplacePublishedVideo
} from '@/utils/project-audit'
import { syncFullVideoExportMediaToStore } from '@/utils/sync-full-video-export-media'
import {
retainPreviewExportBusyState,
type PreviewExportBusyState
} from '@/utils/react-update-guards'

export interface CreateFlowPublishExportOptions {
  previewIsPublished: boolean
  getActiveProjectId: () => number | null
  handleSubmit: (opts?: {
    alsoPublish?: boolean
    coverUrl?: string
    projectDesc?: string
  }) => Promise<boolean>
}

export function useCreateFlowPublishExport(options: CreateFlowPublishExportOptions) {
  const currentFinalVideoUrl = useCreationStore((s) => s.currentFinalVideoUrl)
  const currentPendingVideoUrl = useCreationStore((s) => s.currentPendingVideoUrl)
  const currentExportStatus = useCreationStore((s) => s.currentExportStatus)
  const currentProjectId = useCreationStore((s) => s.currentProjectId)
  const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
  const currentProjectType = useCreationStore((s) => s.currentProjectType)
  const currentEpisodeStatus = useCreationStore((s) => s.currentEpisodeStatus)
  const currentProjectStatus = useCreationStore((s) => s.currentProjectStatus)
  const currentProjectIsPublic = useCreationStore((s) => s.currentProjectIsPublic)
  const globalSettingDescription = useCreationStore(
    (s) => s.formData.globalSetting?.description || ''
  )

  const [exportMenuOpen, setExportMenuOpen] = useState(false)
  const replacePublishedVideoAckedUrlRef = useRef('')
  const replaceStaleExportAckedRef = useRef(false)
  const [publishBlockedUntilFreshExport, setPublishBlockedUntilFreshExport] = useState(false)
  const exportedEpisodeEditorIdRef = useRef<number | null>(null)

  const [saveExportedLocalLoading, setSaveExportedLocalLoading] = useState(false)
  const saveExportedLocalLoadingRef = useRef(false)
  const [publishFlowRunning, setPublishFlowRunning] = useState(false)
  const publishFlowRunningRef = useRef(false)
  const [publishCasePlazaModalOpen, setPublishCasePlazaModalOpen] = useState(false)
  const publishCasePlazaModalOpenRef = useRef(false)

  const [previewExportBusyState, setPreviewExportBusyState] =
    useState<PreviewExportBusyState>({ exporting: false, segmentsDownloading: false })
  const previewExportBridgeRef = useRef<PreviewExportBridge | null>(null)

  const optionsRef = useRef(options)
  optionsRef.current = options

  function getFullVideoExportState() {
    const s = useCreationStore.getState()
    return {
      finalVideoUrl: s.currentFinalVideoUrl,
      pendingVideoUrl: s.currentPendingVideoUrl,
      exportStatus: s.currentExportStatus
    }
  }

  const fullVideoExportState = {
    finalVideoUrl: currentFinalVideoUrl,
    pendingVideoUrl: currentPendingVideoUrl,
    exportStatus: currentExportStatus
  }

  const publishToCasePlazaTooltip = publishBlockedUntilFreshExport
    ? PUBLISH_STALE_EXPORT_TIP
    : resolvePublishToCasePlazaBlockReason(fullVideoExportState) || ''
  const publishToCasePlazaDisabled = Boolean(publishToCasePlazaTooltip)

  const getPublishTooltipPopupContainer = useCallback(() => document.body, [])

  function hasPublishedHistoryNow(): boolean {
    const s = useCreationStore.getState()
    if (optionsRef.current.previewIsPublished || isProjectPublished(s.currentProjectIsPublic)) {
      return true
    }
    const status =
      s.currentProjectType === 'series' ? s.currentEpisodeStatus : s.currentProjectStatus
    return status === 4
  }

  useEffect(() => {
    replaceStaleExportAckedRef.current = false
  }, [
    currentExportStatus,
    currentFinalVideoUrl,
    currentPendingVideoUrl,
    currentProjectId,
    currentEpisodeId
  ])

  const confirmReplacePublishedVideoIfNeeded = useCallback(async (): Promise<boolean> => {
    const pendingVideoUrl = String(
      useCreationStore.getState().currentPendingVideoUrl || ''
    ).trim()
    const exportState = getFullVideoExportState()
    if (
      !shouldConfirmReplacePublishedVideo({
        pendingVideoUrl,
        ackedPendingVideoUrl: replacePublishedVideoAckedUrlRef.current,
        finalVideoUrl: exportState.finalVideoUrl,
        exportStatus: exportState.exportStatus,
        hasPublishedHistory: hasPublishedHistoryNow(),
        staleExportAcked: replaceStaleExportAckedRef.current
      })
    ) {
      return true
    }
    const confirmingStale = isFullVideoExportStale(exportState)
    return new Promise((resolve) => {
      Modal.confirm({
        title: '提示',
        content: '您确定将发布的新版内容会替换旧版内容吗？',
        okText: '确定',
        cancelText: '取消',
        centered: true,
        onOk: () => {
          if (confirmingStale) {
            replaceStaleExportAckedRef.current = true
            setPublishBlockedUntilFreshExport(true)
          } else if (pendingVideoUrl) {
            replacePublishedVideoAckedUrlRef.current = pendingVideoUrl
          }
          resolve(true)
        },
        onCancel: () => resolve(false)
      })
    })

  }, [])

  const previewExportBusy =
    previewExportBusyState.exporting ||
    previewExportBusyState.segmentsDownloading ||
    publishFlowRunning ||
    saveExportedLocalLoading

  const previewExportBusyRef = useRef(previewExportBusy)
  previewExportBusyRef.current = previewExportBusy

  const onExportMenuOpenChange = useCallback(
    async (open: boolean) => {
      if (!open) {
        setExportMenuOpen(false)
        return
      }
      if (previewExportBusyRef.current) {
        setExportMenuOpen(false)
        return
      }
      try {
        await syncFullVideoExportMediaToStore(useCreationStore.getState())
      } catch {
      }
      const ok = await confirmReplacePublishedVideoIfNeeded()
      setExportMenuOpen(ok)
    },
    [confirmReplacePublishedVideoIfNeeded]
  )

  const registerPreviewExportBridge = useCallback((bridge: PreviewExportBridge | null) => {
    previewExportBridgeRef.current = bridge
    setPreviewExportBusyState((current) => retainPreviewExportBusyState(current, bridge))
    if (!bridge) {
      setExportMenuOpen(false)
    }
  }, [])

  const saveExportedVideoToLocal = useCallback(async () => {
    if (saveExportedLocalLoadingRef.current) return
    const s = useCreationStore.getState()
    const projectId = Number(s.currentProjectId)
    const episodeId = s.currentProjectType === 'movie' ? 0 : Number(s.currentEpisodeId)
    const editorId = Number(exportedEpisodeEditorIdRef.current ?? s.currentEpisodeEditorId)
    const hasEditor = Number.isFinite(editorId) && editorId > 0
    const hasProject = Number.isFinite(projectId) && projectId > 0
    if (!hasEditor && !hasProject) {
      message.warning('暂无可保存的成片')
      return
    }
    saveExportedLocalLoadingRef.current = true
    setSaveExportedLocalLoading(true)
    const messageKey = 'export'
    try {
      message.loading({ content: '正在下载中...', key: messageKey, duration: 0 })
      await downloadExportedFinalVideo({
        episodeEditorId: hasEditor ? editorId : null,
        projectId: hasProject ? projectId : null,
        episodeId: Number.isFinite(episodeId) && episodeId >= 0 ? episodeId : 0
      })
      if (String(useCreationStore.getState().currentPendingVideoUrl || '').trim()) {
        message.warning({
          content: '下载成功；新片需重新提交审核（线上仍展示旧版）',
          key: messageKey,
          duration: 4
        })
      } else {
        message.success({ content: '下载成功', key: messageKey, duration: 2 })
      }
    } catch (e: unknown) {
      const err = e as { msg?: string; message?: string }
      message.error({
        content: err?.msg || err?.message || '成片下载失败',
        key: messageKey,
        duration: 4
      })
    } finally {
      saveExportedLocalLoadingRef.current = false
      setSaveExportedLocalLoading(false)
    }
  }, [])

  const onExportFullVideo = useCallback(async () => {
    setExportMenuOpen(false)
    const bridge = previewExportBridgeRef.current
    if (!bridge) {
      message.warning('预览页尚未就绪，请稍后再试')
      return
    }
    const result = await bridge.exportFullVideo()
    if (!result?.videoUrl) return
    setPublishBlockedUntilFreshExport(false)
    const editorId = Number(result.episodeEditorId)
    exportedEpisodeEditorIdRef.current =
      Number.isFinite(editorId) && editorId > 0
        ? editorId
        : useCreationStore.getState().currentEpisodeEditorId
    await saveExportedVideoToLocal()
  }, [saveExportedVideoToLocal])

  const onExportSegments = useCallback(async () => {
    setExportMenuOpen(false)
    const bridge = previewExportBridgeRef.current
    if (!bridge) {
      message.warning('预览页尚未就绪，请稍后再试')
      return
    }
    await bridge.exportSegments()
  }, [])

  const handlePreviewExportSuccess = useCallback(
    (_videoUrl: string) => {
      if (publishFlowRunningRef.current) return
      setPublishBlockedUntilFreshExport(false)
      exportedEpisodeEditorIdRef.current = useCreationStore.getState().currentEpisodeEditorId
      void saveExportedVideoToLocal()
    },
    [saveExportedVideoToLocal]
  )

  const onPublishToCasePlaza = useCallback(() => {
    setExportMenuOpen(false)
    if (publishFlowRunningRef.current || publishCasePlazaModalOpenRef.current) return
    const s = useCreationStore.getState()
    const projectId = Number(s.currentProjectId ?? optionsRef.current.getActiveProjectId())
    if (!Number.isFinite(projectId) || projectId <= 0) {
      message.warning('缺少项目信息，无法发布')
      return
    }
    const blockReason = resolvePublishToCasePlazaBlockReason(getFullVideoExportState())
    if (blockReason) {
      message.warning(blockReason)
      return
    }
    publishCasePlazaModalOpenRef.current = true
    setPublishCasePlazaModalOpen(true)
  }, [])

  const setPublishModalOpen = useCallback((open: boolean) => {
    publishCasePlazaModalOpenRef.current = open
    setPublishCasePlazaModalOpen(open)
  }, [])

  const publishInitialProjectDesc = String(globalSettingDescription).trim()

  const onPublishCasePlazaMetaSuccess = useCallback(
    async (payload: { projectId: number; coverUrl: string; projectDesc: string }) => {
      if (publishFlowRunningRef.current) return
      const nextDesc = String(payload.projectDesc || '').trim()
      const nextCover = String(payload.coverUrl || '').trim()
      const s = useCreationStore.getState()
      if (nextDesc) {
        s.updateFormData({
          globalSetting: {
            ...s.formData.globalSetting,
            description: nextDesc
          }
        })
      }
      const blockReason = resolvePublishToCasePlazaBlockReason(getFullVideoExportState())
      if (blockReason) {
        message.warning(blockReason)
        return
      }
      publishFlowRunningRef.current = true
      setPublishFlowRunning(true)
      try {
        await optionsRef.current.handleSubmit({
          alsoPublish: true,
          coverUrl: nextCover,
          projectDesc: nextDesc
        })
      } finally {
        publishFlowRunningRef.current = false
        setPublishFlowRunning(false)
      }
    },
    []
  )

  void currentProjectIsPublic
  void currentEpisodeStatus
  void currentProjectStatus
  void currentProjectType

  return {
    exportMenuOpen,
    setExportMenuOpen,
    onExportMenuOpenChange,
    previewExportBusy,
    registerPreviewExportBridge,
    onExportFullVideo,
    onExportSegments,
    handlePreviewExportSuccess,
    publishToCasePlazaTooltip,
    publishToCasePlazaDisabled,
    getPublishTooltipPopupContainer,
    onPublishToCasePlaza,
    publishCasePlazaModalOpen,
    setPublishModalOpen,
    publishInitialProjectDesc,
    onPublishCasePlazaMetaSuccess
  }
}
