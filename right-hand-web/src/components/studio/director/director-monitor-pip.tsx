'use client'
import {useTranslation} from '@/locales'
import {type RefObject, useEffect, useRef, useState} from 'react'
import {App, Button, Checkbox, Select} from 'antd'
import {DirectorRecordingDialogs} from './director-recording-dialogs'
import {DownOutlined, UpOutlined} from '@ant-design/icons'
import type {DirectorCamera, DirectorSceneData} from '@/types'
import {beginDirectorPrevizVideo} from '@/utils/studio/director-canvas-bridge'
import {applyDirectorTimelineAt} from '@/utils/studio/director-timeline'
import {directorModelingCameraResolver} from '@/utils/studio/director-modeling-camera'
import {generatedCameraChoices} from '@/utils/previz/generated-cameras'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {createDirectorPreviewFrameClock} from '@/utils/studio/director-preview-frame-clock'
import {DirectorPrevizRenderer} from './director-previz-renderer'
import {exportDirectorVideo} from './director-video-export'
import type {DirectorViewportHandle} from './director-viewport'
import {useDirectorPlaybackStore} from './director-playback-store'
import {
    isDirectorCameraLocked,
    listDirectorAuthoredCameras,
    resolveDirectorActiveCamera,
    resolveDirectorCamera,
    resolveDirectorMonitorCameraId
} from './director-camera-state'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {directorRecordingDimensions} from '@/utils/studio/director-recording-resolution'

export function DirectorMonitorPip({
    viewport,
    scene,
    getLiveScene,
    nodeId,
    ready,
    selectedCameraId,
    motionDuration,
    recordingOpen,
    captureBusy,
    onRecordingOpenChange,
    modelingView,
    onRecording,
    onCameraSelect,
    onModelingCameraSelect,
    onCameraPreview,
    onCameraCommit
}: {
    viewport: RefObject<DirectorViewportHandle | null>
    scene: DirectorSceneData
    getLiveScene: () => DirectorSceneData
    nodeId: string
    ready: boolean
    selectedCameraId: string | null
    motionDuration: number
    recordingOpen: boolean
    captureBusy: boolean
    onRecordingOpenChange: (open: boolean) => void
    modelingView?: string | null
    onRecording: (value: boolean) => void
    onCameraSelect: (cameraId: string | null) => void
    onModelingCameraSelect: (cameraId: string | null) => void
    onCameraPreview: (cameraId: string, camera: DirectorCamera) => void
    onCameraCommit: (cameraId: string, camera: DirectorCamera) => void
}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const canvasRuntime = useCanvasProjectRuntime()
    const host = useRef<HTMLDivElement>(null)
    const renderer = useRef<DirectorPrevizRenderer | null>(null)
    const [rendererAvailable, setRendererAvailable] = useState(false)
    const onCameraPreviewRef = useRef(onCameraPreview)
    const onCameraCommitRef = useRef(onCameraCommit)
    const abort = useRef<AbortController | null>(null)
    const uploadLock = useRef(false)
    const [collapsed, setCollapsed] = useState(false),
        [labels, setLabels] = useState(false),
        [frame, setFrame] = useState(true)
    const [mode, setMode] = useState<'active_camera' | 'director'>('active_camera')
    const [resolution, setResolution] = useState(''),
        [burn, setBurn] = useState(false),
        [recording, setRecording] = useState(false),
        [uploading, setUploading] = useState(false),
        [progress, setProgress] = useState(0)
    const [pending, setPending] = useState<{
        blob: Blob
        duration: number
        width: number
        height: number
        mode: 'active_camera' | 'director'
        burn: boolean
        scope: string
        targetNodeId: string
    }>()
    useEffect(() => {
        onCameraPreviewRef.current = onCameraPreview
        onCameraCommitRef.current = onCameraCommit
    }, [onCameraCommit, onCameraPreview])
    useEffect(() => {
        setRendererAvailable(false)
        if (!ready) return
        let r: DirectorPrevizRenderer
        try {
            r = new DirectorPrevizRenderer({
                onStart: (cameraId) => {
                    useDirectorPlaybackStore.getState().setPlaying(false)
                    useDirectorPlaybackStore.getState().setEditingObjectId(cameraId)
                },
                onEnd: (cameraId, camera) => {
                    useDirectorPlaybackStore.getState().setEditingObjectId(null)
                    onCameraCommitRef.current(cameraId, camera)
                },
                onCameraChange: (cameraId, camera) => onCameraPreviewRef.current(cameraId, camera)
            })
            r.setInteractionEnabled(false)
            r.resize(640, 360)
            renderer.current = r
            r.nameplateCanvas.className = 'director-monitor__overlay'
            r.canvas.className = 'director-monitor__overlay'
            r.nameplateCanvas.hidden = true
            r.canvas.hidden = true
            host.current?.append(r.previewCanvas, r.nameplateCanvas, r.canvas)
            setRendererAvailable(true)
        } catch {
            message.warning(translate('components.studio.director.director.monitor.pip.9a7f727a'))
            return
        }
        return () => {
            abort.current?.abort()
            r.previewCanvas.remove()
            r.nameplateCanvas.remove()
            r.canvas.remove()
            r.dispose()
            renderer.current = null
        }
    }, [ready, message])
    useEffect(() => {
        if (recording || collapsed) renderer.current?.setInteractionEnabled(false)
    }, [collapsed, recording])
    useEffect(() => {
        const current = renderer.current
        if (!current) return
        current.nameplateCanvas.hidden = !labels || recording
        current.canvas.hidden = !recording
    }, [labels, ready, recording])
    useEffect(() => {
        if (!ready || recording || collapsed) return
        const frameDue = createDirectorPreviewFrameClock()
        let animation = 0
        let evaluated: {scene: DirectorSceneData; time: number; value: DirectorSceneData} | undefined
        let cameraScene: DirectorSceneData | undefined
        let modelingCameraAt: (time: number) => string | undefined = () => undefined
        const tick = (now: number) => {
            const runtime = viewport.current?.getRuntime()
            const currentRenderer = renderer.current
            if (runtime && currentRenderer && !document.hidden) {
                const currentScene = getLiveScene()
                const playback = useDirectorPlaybackStore.getState()
                const playhead = playback.playhead
                if (cameraScene !== currentScene) {
                    cameraScene = currentScene
                    modelingCameraAt = directorModelingCameraResolver(currentScene, modelingView)
                }
                const nativeCameraId = modelingCameraAt(playhead)
                const cameraId = resolveDirectorMonitorCameraId(currentScene, selectedCameraId)
                const canEdit = Boolean(selectedCameraId) && !isDirectorCameraLocked(currentScene, cameraId)
                const draw = frameDue(now)
                if (nativeCameraId) {
                    currentRenderer.setInteractionEnabled(false)
                    if (draw)
                        currentRenderer.draw(runtime, currentScene, playhead, 'active_camera', labels, nativeCameraId)
                } else {
                    if (draw) {
                        let camera =
                            resolveDirectorCamera(currentScene, cameraId) ?? resolveDirectorActiveCamera(currentScene)
                        if (playback.editingObjectId !== cameraId) {
                            if (evaluated?.scene !== currentScene || evaluated.time !== playhead)
                                evaluated = {
                                    scene: currentScene,
                                    time: playhead,
                                    value: applyDirectorTimelineAt(currentScene, playhead)
                                }
                            camera = resolveDirectorCamera(evaluated.value, cameraId) ?? camera
                        }
                        currentRenderer.syncInteractiveCamera(cameraId, camera, playback.isPlaying)
                        currentRenderer.setInteractionEnabled(canEdit)
                    }
                    const interactionChanged = currentRenderer.updateInteraction()
                    if (interactionChanged || draw)
                        currentRenderer.drawInteractive(runtime, currentScene, playhead, labels)
                }
            }
            animation = requestAnimationFrame(tick)
        }
        animation = requestAnimationFrame(tick)
        return () => cancelAnimationFrame(animation)
    }, [ready, recording, collapsed, viewport, getLiveScene, labels, selectedCameraId, modelingView])
    const selectedCameraLocked = selectedCameraId ? isDirectorCameraLocked(scene, selectedCameraId) : false
    const authoredCameraOptions = listDirectorAuthoredCameras(scene).map(({id, name}) => ({value: id, label: name}))
    const modelCameras = scene.modeling ? generatedCameraChoices(scene.modeling.project.scene) : []
    const cameraOptions = [
        ...authoredCameraOptions,
        ...modelCameras.map((camera) => ({
            value: camera.id,
            label: camera.name
        })),
        ...(modelCameras.length
            ? [
                  {
                      value: '@sequence',
                      label: translate('components.studio.director.director.monitor.pip.bdbb4fc1')
                  }
              ]
            : [])
    ]
    const selectedModelView =
        modelingView ??
        (!authoredCameraOptions.length && modelCameras.length
            ? directorModelingCameraResolver(scene)(useDirectorPlaybackStore.getState().playhead)
            : undefined)
    const upload = async (result: NonNullable<typeof pending>) => {
        if (uploadLock.current) return
        uploadLock.current = true
        setUploading(true)
        try {
            const file = new File([result.blob], result.blob.type.includes('mp4') ? 'previz.mp4' : 'previz.webm', {
                type: result.blob.type
            })
            if (!canvasRuntime) throw new Error(translate('components.studio.director.director.monitor.pip.5a60c00c'))
            if (useStudioUiStore.getState().scopeKey !== result.scope)
                throw new Error(translate('components.studio.director.director.monitor.pip.2ea42903'))
            if (!useStudioUiStore.getState().nodes.some((node) => node.id === result.targetNodeId))
                throw new Error(translate('components.studio.director.director.monitor.pip.d8238dc8'))
            const resource = await canvasRuntime.uploadResource(file, 'VIDEO')
            const asset = {mediaId: String(resource.resourceId), url: resource.resourceUrl}
            if (useStudioUiStore.getState().scopeKey !== result.scope) return
            if (!asset.mediaId || !asset.url)
                throw new Error(translate('components.studio.director.director.monitor.pip.a0a4ef3a'))
            const store = useStudioUiStore.getState()
            if (!store.nodes.some((node) => node.id === result.targetNodeId)) return
            store.updateNodeData(result.targetNodeId, {
                title: translate('components.studio.director.director.monitor.pip.d9d29566', {
                    p0: result.duration ?? ''
                }),
                status: 'success',
                canvasTransient: false,
                mediaUrl: asset.url,
                mediaId: asset.mediaId,
                canvasResourceIds: [asset.mediaId],
                canvasPrimaryResourceId: asset.mediaId,
                previzRecordMode: result.mode,
                previzFps: 30,
                previzWidth: result.width,
                previzHeight: result.height,
                previzBurnedNameplates: result.burn,
                errorMessage: undefined
            })
            setPending(undefined)
            message.success(translate('components.studio.director.director.monitor.pip.fb5794c4'))
        } catch (error) {
            if (useStudioUiStore.getState().scopeKey === result.scope)
                useStudioUiStore.getState().updateNodeData(result.targetNodeId, {
                    status: 'failed',
                    errorMessage: (error as Error).message
                })
            message.error((error as Error).message)
        } finally {
            uploadLock.current = false
            setUploading(false)
        }
    }
    const start = async () => {
        if (captureBusy || abort.current || uploadLock.current || pending || !ready || !canvasRuntime?.canEdit) return
        const runtime = viewport.current?.getRuntime(),
            r = renderer.current
        if (!runtime || !r) return
        const duration = Math.min(120, motionDuration)
        if (duration <= 0) {
            message.warning(translate('components.studio.director.director.monitor.pip.c3a4bead'))
            return
        }
        const snapshot = structuredClone(getLiveScene())
        const scope = useStudioUiStore.getState().scopeKey
        let targetNodeId: string
        let modelingCameraAt: (time: number) => string | undefined
        try {
            modelingCameraAt = directorModelingCameraResolver(snapshot, modelingView)
            targetNodeId = beginDirectorPrevizVideo(nodeId, scene.id)
        } catch (error) {
            message.error(
                error instanceof Error
                    ? error.message
                    : translate('components.studio.director.director.monitor.pip.dae9d23e')
            )
            return
        }
        const controller = new AbortController()
        abort.current = controller
        r.setInteractionEnabled(false)
        onRecordingOpenChange(false)
        setProgress(0)
        setRecording(true)
        onRecording(true)
        useDirectorPlaybackStore.getState().setPlaying(false)
        const hidden = () => {
            if (document.hidden) controller.abort()
        }
        document.addEventListener('visibilitychange', hidden)
        try {
            let {width, height} = directorRecordingDimensions(resolution)
            try {
                r.resize(width, height)
                r.draw(runtime, snapshot, 0, mode, burn, modelingCameraAt?.(0))
            } catch (error) {
                if (height !== 1080) throw error
                height = 720
                width = 1280
                r.resize(width, height)
                message.warning(translate('components.studio.director.director.monitor.pip.499fa174'))
            }
            const drawFrame = (time: number) => r.draw(runtime, snapshot, time, mode, burn, modelingCameraAt?.(time))
            const blob = await exportDirectorVideo({
                canvas: r.canvas,
                view: mode === 'director' ? 'director' : 'camera',
                duration,
                signal: controller.signal,
                onProgress: setProgress,
                beginCapture: () => () => {},
                renderFrame: async (time) => {
                    drawFrame(time)
                    return createImageBitmap(r.canvas)
                },
                drawRealtimeFrame: drawFrame
            })
            if (!blob.size || blob.size > 500 * 1024 * 1024)
                throw new Error(translate('components.studio.director.director.monitor.pip.0b0c88c4'))
            const result = {blob, width, height, duration, mode, burn, scope, targetNodeId}
            setPending(result)
            await upload(result)
        } catch (error) {
            if (useStudioUiStore.getState().scopeKey === scope)
                useStudioUiStore.getState().updateNodeData(targetNodeId, {
                    status: 'failed',
                    errorMessage: controller.signal.aborted
                        ? translate('components.studio.director.director.monitor.pip.729f0850')
                        : (error as Error).message
                })
            if (!controller.signal.aborted) message.error((error as Error).message)
        } finally {
            document.removeEventListener('visibilitychange', hidden)
            r.resize(640, 360)
            setRecording(false)
            onRecording(false)
            abort.current = null
        }
    }
    return (
        <div className={`director-monitor${collapsed ? ' is-collapsed' : ''}`}>
            <div className="director-monitor__head">
                <strong className={recording ? 'is-recording' : undefined}>
                    {recording
                        ? translate('components.studio.director.director.monitor.pip.61e19907')
                        : translate('components.studio.director.director.monitor.pip.4b34d33b')}
                </strong>
                <div className="director-monitor__head-actions">
                    <button
                        type="button"
                        className="director-monitor__toggle"
                        aria-label={
                            collapsed
                                ? translate('components.studio.director.director.monitor.pip.372fae8b')
                                : translate('components.studio.director.director.monitor.pip.ae33a050')
                        }
                        aria-expanded={!collapsed}
                        onClick={() => setCollapsed((v) => !v)}
                    >
                        {collapsed ? <DownOutlined /> : <UpOutlined />}
                    </button>
                </div>
            </div>
            <div className="director-monitor__body" hidden={collapsed}>
                {cameraOptions.length ? (
                    <Select
                        className="director-monitor__select"
                        aria-label={translate('components.studio.director.director.monitor.pip.61d776a2')}
                        size="small"
                        value={selectedModelView ?? selectedCameraId ?? undefined}
                        placeholder={translate('components.studio.director.director.monitor.pip.515c34b2')}
                        allowClear
                        options={cameraOptions}
                        onChange={(cameraId) => {
                            if (cameraId === '@sequence' || modelCameras.some((camera) => camera.id === cameraId))
                                onModelingCameraSelect(cameraId)
                            else {
                                onModelingCameraSelect(null)
                                onCameraSelect(cameraId ?? null)
                            }
                        }}
                    />
                ) : null}
                <div
                    className={`director-monitor__preview${frame ? ' is-framed' : ''}${!selectedModelView && (!selectedCameraId || selectedCameraLocked) ? ' is-disabled' : ''}`}
                >
                    <div ref={host} className="director-monitor__surface" />
                    {!selectedModelView && (!selectedCameraId || selectedCameraLocked) ? (
                        <div className="director-monitor__gate">
                            {selectedCameraLocked
                                ? translate('components.studio.director.director.monitor.pip.f2c54ba0')
                                : translate('components.studio.director.director.monitor.pip.83ae263e')}
                        </div>
                    ) : null}
                </div>
                <p className="director-monitor__hint">
                    {selectedModelView
                        ? translate('components.studio.director.director.monitor.pip.0320f51c')
                        : selectedCameraId && !selectedCameraLocked
                          ? translate('components.studio.director.director.monitor.pip.4f89f130')
                          : translate('components.studio.director.director.monitor.pip.106d4d4c')}
                </p>
                <div className="director-monitor__options">
                    <Checkbox checked={labels} onChange={(e) => setLabels(e.target.checked)}>
                        {translate('components.studio.director.director.monitor.pip.ab074ecf')}
                    </Checkbox>
                    <Checkbox checked={frame} onChange={(e) => setFrame(e.target.checked)}>
                        {translate('components.studio.director.director.monitor.pip.ee884f50')}
                    </Checkbox>
                </div>
            </div>
            {pending ? (
                <div className="director-monitor__actions">
                    <Button size="small" loading={uploading} onClick={() => void upload(pending)}>
                        {uploading
                            ? translate('components.studio.director.director.monitor.pip.171b1ccb')
                            : translate('components.studio.director.director.monitor.pip.ae7b6489')}
                    </Button>
                    <Button size="small" disabled={uploading} onClick={() => setPending(undefined)}>
                        {translate('components.studio.director.director.monitor.pip.28248495')}
                    </Button>
                </div>
            ) : null}
            <DirectorRecordingDialogs
                open={recordingOpen}
                recording={recording}
                duration={motionDuration}
                progress={progress}
                mode={mode}
                resolution={resolution}
                burn={burn}
                disabledReason={
                    !canvasRuntime?.canEdit
                        ? translate('components.studio.director.director.monitor.pip.367502e3')
                        : !ready || !rendererAvailable
                          ? translate('components.studio.director.director.monitor.pip.c952a345')
                          : uploading
                            ? translate('components.studio.director.director.monitor.pip.ab582103')
                            : pending
                              ? translate('components.studio.director.director.monitor.pip.6129c21c')
                              : ''
                }
                onClose={() => onRecordingOpenChange(false)}
                onModeChange={setMode}
                onResolutionChange={setResolution}
                onBurnChange={setBurn}
                onStart={() => void start()}
                onAbort={() => abort.current?.abort()}
            />
        </div>
    )
}
