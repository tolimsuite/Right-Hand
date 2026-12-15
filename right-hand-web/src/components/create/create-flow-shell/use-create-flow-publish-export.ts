'use client'


import {useTranslation} from '@/locales'
import {message, Modal} from 'antd'
import {useCallback, useEffect, useRef, useState} from 'react'
import {downloadExportedFinalVideo} from '@/hooks/use-episode-video-export'
import {useCreationStore} from '@/stores/canvas/creation'
import type {PreviewExportBridge} from '@/utils/create-flow-injection'
import {
    isFullVideoExportStale,
    isProjectPublished,
    PUBLISH_STALE_EXPORT_TIP_KEY,
    resolvePublishToCasePlazaBlockReason,
    shouldConfirmReplacePublishedVideo
} from '@/utils/project-audit'
import {syncFullVideoExportMediaToStore} from '@/utils/sync-full-video-export-media'
import {type PreviewExportBusyState, retainPreviewExportBusyState} from '@/utils/react-update-guards'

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
    const translate = useTranslation()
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
        useState<PreviewExportBusyState>({exporting: false, segmentsDownloading: false})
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
        ? translate(PUBLISH_STALE_EXPORT_TIP_KEY)
        : resolvePublishToCasePlazaBlockReason(fullVideoExportState, translate) || ''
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
                title: translate('components.create.create.flow.shell.use.create.flow.publish.export.480da088'),
                content: translate('components.create.create.flow.shell.use.create.flow.publish.export.a85cf5a8'),
                okText: translate('components.create.create.flow.shell.use.create.flow.publish.export.276b46df'),
                cancelText: translate('components.create.create.flow.shell.use.create.flow.publish.export.000894d0'),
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

    }, [translate])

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
            message.warning(translate('components.create.create.flow.shell.use.create.flow.publish.export.796fe8c2'))
            return
        }
        saveExportedLocalLoadingRef.current = true
        setSaveExportedLocalLoading(true)
        const messageKey = 'export'
        try {
            message.loading({
                content: translate('components.create.create.flow.shell.use.create.flow.publish.export.409729c4'),
                key: messageKey,
                duration: 0
            })
            await downloadExportedFinalVideo({
                episodeEditorId: hasEditor ? editorId : null,
                projectId: hasProject ? projectId : null,
                episodeId: Number.isFinite(episodeId) && episodeId >= 0 ? episodeId : 0
            })
            if (String(useCreationStore.getState().currentPendingVideoUrl || '').trim()) {
                message.warning({
                    content: translate('components.create.create.flow.shell.use.create.flow.publish.export.1cf372ce'),
                    key: messageKey,
                    duration: 4
                })
            } else {
                message.success({
                    content: translate('components.create.create.flow.shell.use.create.flow.publish.export.643737d9'),
                    key: messageKey,
                    duration: 2
                })
            }
        } catch (e: unknown) {
            const err = e as { msg?: string; message?: string }
            message.error({
                content: err?.msg || err?.message || translate('components.create.create.flow.shell.use.create.flow.publish.export.2da7c8a3'),
                key: messageKey,
                duration: 4
            })
        } finally {
            saveExportedLocalLoadingRef.current = false
            setSaveExportedLocalLoading(false)
        }
    }, [translate])

    const onExportFullVideo = useCallback(async () => {
        setExportMenuOpen(false)
        const bridge = previewExportBridgeRef.current
        if (!bridge) {
            message.warning(translate('components.create.create.flow.shell.use.create.flow.publish.export.dee05326'))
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
    }, [saveExportedVideoToLocal, translate])

    const onExportSegments = useCallback(async () => {
        setExportMenuOpen(false)
        const bridge = previewExportBridgeRef.current
        if (!bridge) {
            message.warning(translate('components.create.create.flow.shell.use.create.flow.publish.export.dee05326'))
            return
        }
        await bridge.exportSegments()
    }, [translate])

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
            message.warning(translate('components.create.create.flow.shell.use.create.flow.publish.export.a09edda9'))
            return
        }
        const blockReason = resolvePublishToCasePlazaBlockReason(getFullVideoExportState(), translate)
        if (blockReason) {
            message.warning(blockReason)
            return
        }
        publishCasePlazaModalOpenRef.current = true
        setPublishCasePlazaModalOpen(true)
    }, [translate])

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
            const blockReason = resolvePublishToCasePlazaBlockReason(getFullVideoExportState(), translate)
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
        [translate]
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
