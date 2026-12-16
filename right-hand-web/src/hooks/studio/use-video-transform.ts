'use client'

import {useTranslation} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

import {useCallback, useEffect, useRef, useState} from 'react'
import {message} from 'antd'
import {createTask, useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode, VideoClipSession} from '@/types'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {exportVideo, VideoExportCompatibilityError} from '@/utils/studio/video-export'
import {uploadVideoToOssWithToast} from '@/utils/oss-upload'
import {runVideoOperation} from './use-video-operation'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'

export function useVideoTransform(node: CanvasNode, session: VideoClipSession) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const [busy, setBusy] = useState(false)
    const [progress, setProgress] = useState(0)
    const controller = useRef<AbortController | null>(null)
    useEffect(() => () => controller.current?.abort(), [])
    const confirm = useCallback(async () => {
        if (controller.current || !node.data.mediaUrl) return
        const abort = new AbortController()
        controller.current = abort
        setBusy(true)
        setProgress(0)
        const store = useUiStore.getState()
        const scope = store.scopeKey
        const sourceUrl = node.data.mediaUrl
        const mode = session.mode === 'crop' ? 'crop' : 'trim'
        const label =
            mode === 'crop'
                ? translate('components.supporting.hooks.studio.use.video.transform.a3b0a88a')
                : translate('components.supporting.hooks.studio.use.video.transform.4dfe79b9')
        const position = placeNodeWithoutOverlap(
            {x: node.position.x + 350, y: node.position.y},
            {width: 320, height: 180},
            store.nodes.map(toNodeRect)
        )
        const targetId = store.addNode('video', position, {
            title: `${node.data.title}-${label}`,
            zoneId: node.data.zoneId,
            storyboardId: node.data.storyboardId,
            status: 'generating',
            mediaKind: 'video',
            videoPurpose: mode,
            composerHidden: true,
            canvasTransient: Boolean(canvasRuntime),
            mediaAspectRatio: node.data.mediaAspectRatio,
            videoToolOptions: {
                sourceNodeId: node.id,
                ...(mode === 'trim' ? {clipRange: session.range} : {cropRect: session.cropRect})
            },
            resultSummary: translate('components.supporting.hooks.studio.use.video.transform.5dcc4131', {
                p0: label ?? ''
            })
        })
        canvasRuntime?.reserveGenerationNode(targetId)
        store.addConnection({source: node.id, target: targetId, sourceHandle: null, targetHandle: null}, 'reference')
        store.selectNodes([node.id])
        const task = createTask(`${node.data.title} · ${label}`, {
            nodeId: targetId,
            stage: translate('components.supporting.hooks.studio.use.video.transform.035417fb'),
            status: 'running',
            progress: 0
        })
        store.upsertTask(task)
        const current = () => {
            const state = useUiStore.getState()
            return state.scopeKey === scope && state.nodes.some((item) => item.id === targetId) ? state : null
        }
        const requireSource = () => {
            abort.signal.throwIfAborted()
            const state = current()
            if (!state) throw new Error(translate('components.supporting.hooks.studio.use.video.transform.873a680c'))
            if (state.nodes.find((item) => item.id === node.id)?.data.mediaUrl !== sourceUrl) {
                throw new Error(translate('components.supporting.hooks.studio.use.video.transform.1ee0afca'))
            }
            return state
        }
        let cloudSubmitted = false
        const markCancelled = () => {
            if (cloudSubmitted) return
            current()?.updateNodeData(targetId, {
                status: 'failed',
                errorMessage: translate('components.supporting.hooks.studio.use.video.transform.44f5ec06'),
                resultSummary: translate('components.supporting.hooks.studio.use.video.transform.44f5ec06')
            })
            current()?.patchTask(task.id, {
                status: 'failed',
                stage: translate('components.supporting.hooks.studio.use.video.transform.212e800b'),
                errorMessage: translate('components.supporting.hooks.studio.use.video.transform.44f5ec06')
            })
        }
        abort.signal.addEventListener('abort', markCancelled, {once: true})
        const report = (value: number, stage: string) => {
            if (abort.signal.aborted) return
            setProgress(Math.round(value))
            current()?.patchTask(task.id, {progress: Math.round(value), stage})
        }
        try {
            let complete = false
            try {
                const result = await exportVideo({
                    url: sourceUrl,
                    name: `${node.data.title}-${label}`,
                    ...(mode === 'trim' ? {range: session.range} : {cropRect: session.cropRect}),
                    signal: abort.signal,
                    onProgress: (value) =>
                        report(
                            value * 0.85,
                            translate('components.supporting.hooks.studio.use.video.transform.035417fb')
                        )
                })
                requireSource()
                report(85, translate('components.supporting.hooks.studio.use.video.transform.d38d33f6'))
                const resource = canvasRuntime ? await canvasRuntime.uploadResource(result.file, 'VIDEO') : null
                const url =
                    resource?.resourceUrl ??
                    (await uploadVideoToOssWithToast(result.file, (value) =>
                        report(
                            85 + value * 0.15,
                            translate('components.supporting.hooks.studio.use.video.transform.d38d33f6')
                        )
                    ))
                requireSource()
                if (!url) throw new Error(translate('components.supporting.hooks.studio.use.video.transform.4bed3ccd'))
                current()?.updateNodeData(targetId, {
                    status: 'success',
                    mediaUrl: url,
                    mediaKind: 'video',
                    canvasTransient: false,
                    ...(resource
                        ? {
                              canvasPrimaryResourceId: String(resource.resourceId),
                              canvasResourceIds: [String(resource.resourceId)]
                          }
                        : {}),
                    mediaAspectRatio: result.width / result.height,
                    errorMessage: undefined,
                    resultSummary: translate('components.supporting.hooks.studio.use.video.transform.ef2212d9', {
                        p0: label ?? ''
                    })
                })
                current()?.patchTask(task.id, {
                    status: 'succeeded',
                    stage: translate('components.supporting.hooks.studio.use.video.transform.5e7b376a'),
                    progress: 100
                })
                complete = true
                if (canvasRuntime) {
                    try {
                        await canvasRuntime.saveNow()
                    } catch {
                        message.error(translate('components.supporting.hooks.studio.use.video.transform.016a2b0c'))
                    }
                }
            } catch (error) {
                abort.signal.throwIfAborted()
                if (!(error instanceof VideoExportCompatibilityError)) throw error
                if (canvasRuntime) {
                    throw new Error(translate('components.supporting.hooks.studio.use.video.transform.4167fba0'))
                }
                requireSource()
                current()?.removeTask(task.id)
                cloudSubmitted = true
                setProgress(0)
                message.info(translate('components.supporting.hooks.studio.use.video.transform.4dc7e17a'))
                complete = await runVideoOperation({
                    source: node,
                    targetNodeId: targetId,
                    label,
                    operation: mode === 'trim' ? 'TRIM' : 'CROP',
                    onProgress: (value) =>
                        report(value, translate('components.supporting.hooks.studio.use.video.transform.91949b39')),
                    ...(mode === 'trim' ? {clipRange: session.range} : {cropRect: session.cropRect})
                })
            }
            if (complete && !abort.signal.aborted) {
                const state = current()
                if (state?.videoClipSession === session) {
                    state.closeVideoClipSession(session)
                    state.selectNodes([targetId])
                    requestNodeToolFocus(targetId)
                }
            }
        } catch (error) {
            const errorMessage = abort.signal.aborted
                ? translate('components.supporting.hooks.studio.use.video.transform.44f5ec06')
                : error instanceof Error
                  ? error.message
                  : translate('components.supporting.hooks.studio.use.video.transform.e4124a8e', {p0: label ?? ''})
            current()?.updateNodeData(targetId, {status: 'failed', errorMessage, resultSummary: errorMessage})
            current()?.patchTask(task.id, {
                status: 'failed',
                stage: translate('components.supporting.hooks.studio.use.video.transform.b1f18826'),
                errorMessage
            })
            if (!abort.signal.aborted) message.error(errorMessage)
        } finally {
            canvasRuntime?.releaseGenerationNode(targetId)
            abort.signal.removeEventListener('abort', markCancelled)
            controller.current = null
            if (!abort.signal.aborted) setBusy(false)
        }
    }, [canvasRuntime, node, session, translate])
    return {busy, progress, confirm}
}
