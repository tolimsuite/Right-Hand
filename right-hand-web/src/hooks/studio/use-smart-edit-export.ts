'use client'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useRef} from 'react'
import {useUiStore} from '@/stores/canvas/ui'
import {notifySmartEdit, useSmartEdit} from '@/stores/canvas/smart-edit'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {exportSmartEditTimeline, smartEditOutputSize, validateSmartEditExport} from '@/utils/studio/smart-edit-export'
import {buildSmartEditFcpxml} from '@/utils/studio/smart-edit-fcpxml'
import {smartEditExportFingerprint} from '@/utils/studio/smart-edit'
import {
    readSmartEditSourceSize,
    routeSmartEditCompose,
    smartEditDecodedClips
} from '@/utils/studio/smart-edit-compose-route'
import {
    cancelSmartEditCompose,
    placeSmartEditOutput,
    submitSmartEditCompose,
    syncSmartEditComposeJobs
} from '@/utils/studio/smart-edit-compose-job'
import {downloadMediaFileWithToast} from '@/utils/media-file-download'

function download(file: File) {
    const url = URL.createObjectURL(file)
    const link = document.createElement('a')
    link.href = url
    link.download = file.name
    document.body.appendChild(link)
    link.click()
    link.remove()
    setTimeout(() => URL.revokeObjectURL(url), 30000)
}

const COMPOSE_POLL_MS = 3000
const flights = new Map<string, AbortController>()

export function useSmartEditComposeWatcher(scopeKey: string) {
    const runtime = useCanvasProjectRuntime()
    const hasTicket = useUiStore(
        (state) => state.scopeKey === scopeKey && state.nodes.some((node) => node.data.smartEdit?.compose)
    )
    useEffect(() => {
        if (!runtime || !hasTicket) return
        let stopped = false,
            timer: ReturnType<typeof setTimeout> | undefined
        const tick = async () => {
            await syncSmartEditComposeJobs(runtime, scopeKey).catch(() => undefined)
            if (!stopped) timer = setTimeout(tick, COMPOSE_POLL_MS)
        }
        void tick()
        return () => {
            stopped = true
            clearTimeout(timer)
        }
    }, [hasTicket, runtime, scopeKey])
}

export function useSmartEditExport(scopeKey: string) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const owned = useRef(new Set<string>())
    useEffect(() => {
        const keys = owned.current
        return () => {
            for (const key of keys) flights.get(key)?.abort()
            keys.clear()
        }
    }, [scopeKey])
    const start = useCallback(
        async (nodeId: string, mode: 'local' | 'canvas' | 'fcpxml') => {
            const notify = (type: 'info' | 'success' | 'warning' | 'error', text: string) =>
                notifySmartEdit(nodeId, type, text, scopeKey)
            const store = useUiStore.getState()
            const node = store.nodes.find((item) => item.id === nodeId)
            if (!node?.data.smartEdit || store.scopeKey !== scopeKey) return
            const edit = node.data.smartEdit
            if (edit.jobId) {
                notify('warning', translate('components.supporting.hooks.studio.use.smart.edit.export.17ea8355'))
                return
            }
            if (runtime && !runtime.canMutate) {
                notify('warning', translate('components.supporting.hooks.studio.use.smart.edit.export.1b2a08f9'))
                return
            }
            const key = `${scopeKey}:${nodeId}`
            if (flights.has(key)) {
                notify('warning', translate('components.supporting.hooks.studio.use.smart.edit.export.2b548cb9'))
                return
            }
            const size = smartEditOutputSize(node.data.generationOptions?.aspectRatio)
            if (mode === 'fcpxml') {
                try {
                    const xml = buildSmartEditFcpxml(edit.timeline, {
                        projectName: node.data.title,
                        ...size,
                        fps: 30,
                        hiddenTracks: edit.hiddenTracks,
                        baseUrl: window.location.href
                    })
                    download(
                        new File([xml], `${node.data.title.replace(/[<>:"/\\|?*]/g, '_')}.fcpxml`, {
                            type: 'application/xml'
                        })
                    )
                    notify('info', translate('components.supporting.hooks.studio.use.smart.edit.export.cc71fdc2'))
                } catch (error) {
                    notify(
                        'error',
                        error instanceof Error
                            ? error.message
                            : translate('components.supporting.hooks.studio.use.smart.edit.export.a2e00f1a')
                    )
                }
                return
            }
            if (!runtime) {
                notify('error', translate('components.supporting.hooks.studio.use.smart.edit.export.8bd8768c'))
                return
            }
            try {
                validateSmartEditExport(edit.timeline)
            } catch (error) {
                notify(
                    'error',
                    error instanceof Error
                        ? error.message
                        : translate('components.supporting.hooks.studio.use.smart.edit.export.a2e00f1a')
                )
                return
            }
            const controller = new AbortController()
            flights.set(key, controller)
            owned.current.add(key)
            const progress = (value?: number) =>
                useSmartEdit.setState((state) => {
                    const next = {...state.exportProgress}
                    if (value === undefined) delete next[key]
                    else next[key] = value
                    return {exportProgress: next}
                })
            progress(0)
            let release: (() => Promise<void>) | undefined
            let renewal: ReturnType<typeof setInterval> | undefined
            try {
                const fingerprint = smartEditExportFingerprint(edit, node.data.generationOptions?.aspectRatio)
                const current = () => {
                    controller.signal.throwIfAborted()
                    const latest = useUiStore.getState()
                    const target = latest.nodes.find((item) => item.id === nodeId)
                    if (latest.scopeKey !== scopeKey || !target?.data.smartEdit)
                        throw new Error(translate('components.supporting.hooks.studio.use.smart.edit.export.b6faf369'))
                    if (
                        smartEditExportFingerprint(
                            target.data.smartEdit,
                            target.data.generationOptions?.aspectRatio
                        ) !== fingerprint
                    )
                        throw new Error(translate('components.supporting.hooks.studio.use.smart.edit.export.89abbc42'))
                    return target
                }
                const clips = smartEditDecodedClips(edit.timeline, edit.hiddenTracks)
                const sizes = new Map<string, number | null | undefined>()
                const missing = new Set<string>()
                for (const clip of clips) {
                    const resourceId = clip.sourceResourceId
                    const bytes = resourceId ? runtime.resourceById(resourceId)?.fileSize : null
                    if (resourceId && typeof bytes === 'number' && Number.isSafeInteger(bytes) && bytes > 0)
                        sizes.set(resourceId, bytes)
                    else missing.add(clip.sourceUrl)
                }
                const sourceSizes = new Map(
                    await Promise.all(
                        [...missing].map(
                            async (url) => [url, await readSmartEditSourceSize(url, controller.signal)] as const
                        )
                    )
                )
                current()
                const route = routeSmartEditCompose({
                    timeline: edit.timeline,
                    hiddenTracks: edit.hiddenTracks,
                    fileSizeByResourceId: sizes,
                    fileSizeBySourceUrl: sourceSizes
                })
                if (route.route === 'server') {
                    if (edit.compose)
                        throw new Error(translate('components.supporting.hooks.studio.use.smart.edit.export.46732c6d'))
                    try {
                        await submitSmartEditCompose(runtime, scopeKey, nodeId, mode)
                        notify('info', translate('components.supporting.hooks.studio.use.smart.edit.export.568680e9'))
                    } catch (error) {
                        const detail = error instanceof Error ? error.message : ''
                        if (
                            !matchesLocalizedPattern(
                                detail,
                                'components.utils.match.smart_edit_export.interface_missing',
                                'i'
                            )
                        )
                            throw error
                        throw new Error(
                            route.reason === 'over-limit'
                                ? translate('components.supporting.hooks.studio.use.smart.edit.export.5d2ab561')
                                : translate('components.supporting.hooks.studio.use.smart.edit.export.ac115204')
                        )
                    }
                    return
                }
                const lease = await runtime.acquireNodeEditLease(nodeId)
                release = lease?.release
                let renewing = false
                if (lease)
                    renewal = setInterval(() => {
                        if (renewing) return
                        renewing = true
                        void lease
                            .renew()
                            .catch(() => controller.abort())
                            .finally(() => {
                                renewing = false
                            })
                    }, 5000)
                current()
                const file = await exportSmartEditTimeline(edit.timeline, {
                    signal: controller.signal,
                    onProgress: (value) => progress(Math.round(value * 0.9)),
                    name: node.data.title,
                    ...size,
                    hiddenTracks: edit.hiddenTracks
                })
                current()
                progress(92)
                const resource = await runtime.uploadResource(file, 'VIDEO')
                current()
                placeSmartEditOutput(
                    nodeId,
                    mode,
                    {
                        resourceId: String(resource.resourceId),
                        resourceUrl: resource.resourceUrl
                    },
                    edit
                )
                progress(100)
                if (mode === 'local') download(file)
                await runtime.saveNow()
                notify(
                    'success',
                    mode === 'canvas'
                        ? translate('components.supporting.hooks.studio.use.smart.edit.export.b21e37c0')
                        : translate('components.supporting.hooks.studio.use.smart.edit.export.39730f6b')
                )
            } catch (error) {
                if (controller.signal.aborted)
                    notify('info', translate('components.supporting.hooks.studio.use.smart.edit.export.78d9ea9a'))
                else
                    notify(
                        'error',
                        error instanceof Error
                            ? error.message
                            : translate('components.supporting.hooks.studio.use.smart.edit.export.b03716d7')
                    )
            } finally {
                clearInterval(renewal)
                await release?.().catch(() => undefined)
                flights.delete(key)
                owned.current.delete(key)
                progress()
            }
        },
        [runtime, scopeKey, translate]
    )
    const cancel = useCallback(
        (nodeId: string) => {
            const local = flights.get(`${scopeKey}:${nodeId}`)
            if (local) {
                local.abort()
                return
            }
            if (runtime)
                void cancelSmartEditCompose(runtime, scopeKey, nodeId).catch((error: unknown) =>
                    notifySmartEdit(
                        nodeId,
                        'error',
                        error instanceof Error
                            ? error.message
                            : translate('components.supporting.hooks.studio.use.smart.edit.export.0221320d'),
                        scopeKey
                    )
                )
        },
        [runtime, scopeKey, translate]
    )
    const downloadLast = useCallback(
        (nodeId: string) => {
            const node = useUiStore.getState().nodes.find((item) => item.id === nodeId)
            const result = node?.data.smartEdit?.composeDownload
            if (result)
                void downloadMediaFileWithToast(
                    result.resourceUrl,
                    `${node.data.title}.mp4`,
                    translate('components.supporting.hooks.studio.use.smart.edit.export.4a1d192f')
                )
        },
        [translate]
    )
    return {start, cancel, downloadLast}
}
