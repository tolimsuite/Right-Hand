import {translate as translateGlobal} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'
import {message} from 'antd'
import type {CanvasNode} from '@/types'
import type {CanvasProjectWorkspaceRuntime} from './use-canvas-project-workspace'
import {createTask, useUiStore} from '@/stores/canvas/ui'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {exportVideo} from '@/utils/studio/video-export'

export async function runCanvasVideoAudioSeparation(
    source: CanvasNode,
    runtime: CanvasProjectWorkspaceRuntime
): Promise<boolean> {
    if (!runtime.canEdit || !source.data.mediaUrl) {
        message.error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.a797dab8'))
        return false
    }
    const store = useUiStore.getState()
    const scope = store.scopeKey
    const sourceUrl = source.data.mediaUrl
    const occupied = store.nodes.map(toNodeRect)
    const videoPosition = placeNodeWithoutOverlap(
        {x: source.position.x + 350, y: source.position.y},
        {width: 320, height: 180},
        occupied
    )
    occupied.push({x: videoPosition.x, y: videoPosition.y, width: 320, height: 180})
    const audioPosition = placeNodeWithoutOverlap(
        {x: videoPosition.x + 350, y: videoPosition.y},
        {width: 320, height: 180},
        occupied
    )
    const common = {
        zoneId: source.data.zoneId,
        storyboardId: source.data.storyboardId,
        status: 'generating' as const,
        composerHidden: true,
        canvasTransient: true,
        videoToolOptions: {sourceNodeId: source.id},
        resultSummary: translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.2d11c968')
    }
    const videoNodeId = store.addNode('video', videoPosition, {
        ...common,
        title: translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.c172c12b', {
            p0: source.data.title ?? ''
        }),
        mediaKind: 'video',
        videoPurpose: 'audio_separation',
        mediaAspectRatio: source.data.mediaAspectRatio
    })
    const audioNodeId = store.addNode('voice', audioPosition, {
        ...common,
        title: translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.7b5e1708', {
            p0: source.data.title ?? ''
        }),
        mediaKind: 'audio'
    })
    runtime.reserveGenerationNode(videoNodeId)
    runtime.reserveGenerationNode(audioNodeId)
    store.addConnection({source: source.id, target: videoNodeId, sourceHandle: null, targetHandle: null}, 'reference')
    store.addConnection({source: source.id, target: audioNodeId, sourceHandle: null, targetHandle: null}, 'reference')
    store.selectNodes([videoNodeId, audioNodeId])
    window.requestAnimationFrame(() => requestNodeToolFocus(videoNodeId))
    const task = createTask(
        translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.824ae8e7', {
            p0: source.data.title ?? ''
        }),
        {
            nodeId: videoNodeId,
            targetNodeIds: [videoNodeId, audioNodeId],
            resultKind: 'video_audio',
            status: 'running',
            stage: translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.8335f071'),
            progress: 0
        }
    )
    store.upsertTask(task)
    const controller = new AbortController()
    const live = () => {
        const current = useUiStore.getState()
        return (
            current.scopeKey === scope &&
            current.nodes.some((node) => node.id === videoNodeId) &&
            current.nodes.some((node) => node.id === audioNodeId) &&
            current.nodes.find((node) => node.id === source.id)?.data.mediaUrl === sourceUrl
        )
    }
    let outputsRegistered = false
    try {
        const result = await exportVideo({
            url: sourceUrl,
            name: translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.17d7bd5d', {
                p0: source.data.title ?? ''
            }),
            splitAudio: true,
            signal: controller.signal,
            onProgress: (percent) => {
                if (live())
                    useUiStore.getState().patchTask(task.id, {
                        progress: Math.round(percent * 0.8),
                        stage: translateGlobal(
                            'components.supporting.hooks.studio.run.canvas.video.audio.separation.8335f071'
                        )
                    })
            }
        })
        if (!result.audioFile)
            throw new Error(
                translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.bb70506e')
            )
        if (!live()) return false
        const video = await runtime.uploadResource(result.file, 'VIDEO')
        if (!live()) return false
        useUiStore.getState().patchTask(task.id, {
            progress: 90,
            stage: translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.a779f73d')
        })
        const audio = await runtime.uploadResource(result.audioFile, 'AUDIO')
        if (!live()) return false
        const current = useUiStore.getState()
        current.updateNodeData(videoNodeId, {
            status: 'success',
            canvasTransient: false,
            mediaUrl: video.resourceUrl,
            mediaKind: 'video',
            canvasPrimaryResourceId: String(video.resourceId),
            canvasResourceIds: [String(video.resourceId)],
            errorMessage: undefined,
            resultSummary: translateGlobal(
                'components.supporting.hooks.studio.run.canvas.video.audio.separation.2ec9670c'
            )
        })
        current.updateNodeData(audioNodeId, {
            status: 'success',
            canvasTransient: false,
            mediaUrl: audio.resourceUrl,
            mediaKind: 'audio',
            canvasPrimaryResourceId: String(audio.resourceId),
            canvasResourceIds: [String(audio.resourceId)],
            errorMessage: undefined,
            resultSummary: translateGlobal(
                'components.supporting.hooks.studio.run.canvas.video.audio.separation.e88f7ad0'
            )
        })
        outputsRegistered = true
        await runtime.saveNow()
        if (!live()) return false
        useUiStore.getState().patchTask(task.id, {
            status: 'succeeded',
            progress: 100,
            stage: translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.5e7b376a'),
            completedNodeIds: [videoNodeId, audioNodeId]
        })
        message.success(
            translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.c8af0141')
        )
        return true
    } catch (error) {
        const reason =
            error instanceof Error
                ? error.message
                : translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.afdb3db6')
        if (outputsRegistered) {
            if (live())
                useUiStore.getState().patchTask(task.id, {
                    status: 'waiting',
                    stage: translateGlobal(
                        'components.supporting.hooks.studio.run.canvas.video.audio.separation.ed41e493'
                    ),
                    errorMessage: reason
                })
            message.warning(
                translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.e60c8562', {
                    p0: reason ?? ''
                })
            )
            return false
        }
        if (live()) {
            const current = useUiStore.getState()
            current.updateNodeData(videoNodeId, {status: 'failed', errorMessage: reason, resultSummary: reason})
            current.updateNodeData(audioNodeId, {status: 'failed', errorMessage: reason, resultSummary: reason})
            current.patchTask(task.id, {
                status: 'failed',
                stage: translateGlobal('components.supporting.hooks.studio.run.canvas.video.audio.separation.cdf58186'),
                errorMessage: reason
            })
        }
        message.error(reason)
        return false
    } finally {
        controller.abort()
        runtime.releaseGenerationNode(videoNodeId)
        runtime.releaseGenerationNode(audioNodeId)
    }
}
