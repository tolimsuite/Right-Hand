'use client'

import {translate as translateGlobal} from '@/locales'
import {useDirectorPlaybackStore} from './director-playback-store'
import {resolveDirectorRecordCamera} from '@/utils/studio/director-record-camera'
import {applyDirectorMannequinPose, findDirectorMannequinModelRoot} from './director-mannequin-runtime'
import {applyDirectorCameraRigTransform} from './director-camera-geometry'
import type {DirectorSceneData} from '@/types'
import {applyDirectorTimelineAt} from '@/utils/studio/director-timeline'
import * as THREE from 'three'
import {resolveDirectorActiveCameraId} from './director-camera-state'
import type {IClip} from '@webav/av-cliper'

export type DirectorVideoExportView = 'director' | 'camera'

function pickMimeType(): {mimeType: string; ext: string} {
    if (typeof MediaRecorder === 'undefined') return {mimeType: '', ext: 'webm'}
    const candidates = [
        {mimeType: 'video/webm;codecs=vp8', ext: 'webm'},
        {mimeType: 'video/webm;codecs=vp9', ext: 'webm'},
        {mimeType: 'video/webm', ext: 'webm'},
        {mimeType: 'video/mp4;codecs=avc1', ext: 'mp4'}
    ]
    return (
        candidates.find((item) => {
            try {
                return MediaRecorder.isTypeSupported(item.mimeType)
            } catch {
                return false
            }
        }) ?? {mimeType: '', ext: 'webm'}
    )
}

function downloadBlob(blob: Blob, filename: string) {
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = filename
    anchor.rel = 'noopener'
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
}

function waitNextFrame(signal?: AbortSignal, count = 2): Promise<void> {
    return new Promise((resolve, reject) => {
        let frame = 0
        const abort = () => {
            cancelAnimationFrame(frame)
            signal?.removeEventListener('abort', abort)
            reject(new Error(translateGlobal('components.studio.director.director.video.export.729f0850')))
        }
        const tick = () => {
            if (--count > 0) frame = requestAnimationFrame(tick)
            else {
                signal?.removeEventListener('abort', abort)
                resolve()
            }
        }
        if (signal?.aborted) {
            abort()
            return
        }
        signal?.addEventListener('abort', abort, {once: true})
        frame = requestAnimationFrame(tick)
    })
}

export async function exportDirectorVideo(options: {
    canvas: HTMLCanvasElement
    view: DirectorVideoExportView
    duration: number
    download?: boolean
    signal?: AbortSignal
    onProgress?: (time: number) => void
    drawRealtimeFrame?: (time: number) => void
    beginCapture: (view: DirectorVideoExportView) => () => void
    renderFrame: (time: number) => Promise<ImageBitmap>
}): Promise<File> {
    const {canvas, view, duration, beginCapture, signal} = options
    const viewLabel =
        view === 'director'
            ? translateGlobal('components.studio.director.director.video.export.c2ae1446')
            : translateGlobal('components.studio.director.director.video.export.049c889d')
    const buildFilename = (ext: string) =>
        translateGlobal('components.studio.director.director.video.export.c4066ac5', {
            p0: viewLabel,
            p1: Date.now(),
            p2: ext
        })
    const assertActive = () => {
        if (signal?.aborted)
            throw new Error(translateGlobal('components.studio.director.director.video.export.729f0850'))
    }
    assertActive()
    if (!canvas.width || !canvas.height)
        throw new Error(translateGlobal('components.studio.director.director.video.export.6c97b9a5'))
    const encodedWidth = canvas.width & ~1
    const encodedHeight = canvas.height & ~1
    if (
        encodedWidth >= 2 &&
        encodedHeight >= 2 &&
        typeof VideoEncoder !== 'undefined' &&
        typeof OffscreenCanvas !== 'undefined'
    ) {
        const {Combinator, OffscreenSprite} = await import('@webav/av-cliper')
        const codec = await VideoEncoder.isConfigSupported({
            codec: 'avc1.42E032',
            width: encodedWidth,
            height: encodedHeight,
            bitrate: 5_000_000,
            framerate: 30
        })
        if (codec.supported) {
            assertActive()
            const durationUs = Math.round(duration * 1e6)
            const frameCount = Math.max(1, Math.ceil(duration * 30))
            const lastFrameTimeUs = (frameCount - 1) * Math.round(1e6 / 30)
            const finishCapture = beginCapture(view)
            const playback = useDirectorPlaybackStore.getState()
            playback.setPlaying(false)
            if (!options.drawRealtimeFrame) playback.setPlayhead(0)
            let compositor: InstanceType<typeof Combinator> | undefined
            let sprite: InstanceType<typeof OffscreenSprite> | undefined
            let abortEncoding: (() => void) | undefined
            try {
                const clip: IClip = {
                    meta: {width: canvas.width, height: canvas.height, duration: durationUs},
                    ready: Promise.resolve({width: canvas.width, height: canvas.height, duration: durationUs}),
                    tick: async (time) => {
                        assertActive()
                        if (time >= durationUs) return {state: 'done' as const}
                        const video = await options.renderFrame(time / 1e6)
                        if (signal?.aborted) {
                            video.close()
                            assertActive()
                        }
                        options.onProgress?.(time / 1e6)
                        return {state: 'success' as const, video}
                    },
                    clone: async () => clip,
                    destroy: () => {}
                }
                sprite = new OffscreenSprite(clip)
                await sprite.ready
                sprite.time = {offset: 0, duration: durationUs}
                compositor = new Combinator({width: encodedWidth, height: encodedHeight, fps: 30, audio: false})
                await compositor.addSprite(sprite, {main: true})
                const encoding = new Response(compositor.output({maxTime: lastFrameTimeUs})).blob()
                const blob = await (signal
                    ? Promise.race([
                          encoding,
                          new Promise<never>((_resolve, reject) => {
                              abortEncoding = () =>
                                  reject(
                                      new Error(
                                          translateGlobal('components.studio.director.director.video.export.729f0850')
                                      )
                                  )
                              signal.addEventListener('abort', abortEncoding, {once: true})
                              if (signal.aborted) abortEncoding()
                          })
                      ])
                    : encoding)
                assertActive()
                options.onProgress?.(duration)
                if (!blob.size)
                    throw new Error(translateGlobal('components.studio.director.director.video.export.ec2868f3'))
                const filename = buildFilename('mp4')
                if (options.download) downloadBlob(blob, filename)
                return new File([blob], filename, {type: 'video/mp4'})
            } finally {
                if (abortEncoding) signal?.removeEventListener('abort', abortEncoding)
                compositor?.destroy()
                sprite?.destroy()
                playback.setPlaying(false)
                if (!options.drawRealtimeFrame) playback.setPlayhead(playback.playhead)
                finishCapture()
            }
        }
    }
    if (typeof MediaRecorder === 'undefined') {
        throw new Error(translateGlobal('components.studio.director.director.video.export.89c05751'))
    }
    if (!canvas.width || !canvas.height)
        throw new Error(translateGlobal('components.studio.director.director.video.export.6c97b9a5'))

    const {mimeType, ext} = pickMimeType()
    const fps = 30
    const finishCapture = beginCapture(view)
    let stream: MediaStream | undefined
    try {
        stream = canvas.captureStream(fps)
    } catch (error) {
        finishCapture()
        throw error
    }
    let recorder: MediaRecorder
    try {
        recorder = new MediaRecorder(stream, mimeType ? {mimeType} : undefined)
    } catch (error) {
        stream.getTracks().forEach((track) => track.stop())
        finishCapture()
        throw error
    }
    const chunks: BlobPart[] = []
    recorder.ondataavailable = (event) => {
        if (event.data && event.data.size > 0) chunks.push(event.data)
    }

    const playback = useDirectorPlaybackStore.getState()
    playback.setPlaying(false)
    if (!options.drawRealtimeFrame) playback.setPlayhead(0)

    const stopped = new Promise<void>((resolve, reject) => {
        recorder.onstop = () => resolve()
        recorder.onerror = () =>
            reject(new Error(translateGlobal('components.studio.director.director.video.export.7ab19bec')))
    })

    try {
        options.drawRealtimeFrame?.(0)
        await waitNextFrame(signal)
        assertActive()
        recorder.start()
        await waitNextFrame(signal)
        const startedAt = performance.now()
        while (true) {
            await waitNextFrame(signal, 1)
            assertActive()
            const elapsed = Math.min(duration, (performance.now() - startedAt) / 1000)
            if (options.drawRealtimeFrame) options.drawRealtimeFrame(elapsed)
            else playback.setPlayhead(elapsed)
            options.onProgress?.(elapsed)
            if (elapsed >= duration) break
        }
        await waitNextFrame(signal)
        assertActive()
        if (recorder.state === 'recording') recorder.requestData()
        recorder.stop()
        await stopped
    } finally {
        if (recorder.state !== 'inactive') recorder.stop()
        stream.getTracks().forEach((track) => track.stop())
        playback.setPlaying(false)
        if (!options.drawRealtimeFrame) playback.setPlayhead(playback.playhead)
        finishCapture()
    }

    const blob = new Blob(chunks, {type: mimeType || 'video/webm'})
    if (!blob.size) throw new Error(translateGlobal('components.studio.director.director.video.export.9bcd1bcc'))
    const filename = buildFilename(ext)
    if (options.download) downloadBlob(blob, filename)
    return new File([blob], filename, {type: blob.type})
}

export function applyDirectorPlaybackTransforms(options: {
    sceneData: DirectorSceneData
    playhead: number
    editingObjectId: string | null
    poseEditingObjectId?: string | null
    objectRoot: THREE.Group
    cameraRoot: THREE.Group
    shotCamera: THREE.PerspectiveCamera
}) {
    const {sceneData, playhead, editingObjectId, objectRoot, cameraRoot, shotCamera} = options
    const evaluated = applyDirectorTimelineAt(sceneData, playhead)
    for (const child of objectRoot.children) {
        const object = evaluated.objects.find((o) => o.id === child.userData.objectId)
        if (!object || object.id === editingObjectId) continue
        child.position.fromArray(object.transform.position)
        child.rotation.set(...object.transform.rotation)
        child.scale.fromArray(object.transform.scale)
        const model = findDirectorMannequinModelRoot(child)
        if (model && object.kind === 'actor')
            applyDirectorMannequinPose(
                model,
                object.id === options.poseEditingObjectId
                    ? (sceneData.objects.find((item) => item.id === object.id)?.pose ?? object.pose)
                    : object.pose,
                model.userData.directorRestPose
            )
    }
    for (const child of cameraRoot.children) {
        const id = child.userData.cameraId
        if (id === editingObjectId) continue
        const camera =
            id === 'main-camera' ? evaluated.camera : evaluated.cameraBookmarks?.find((b) => b.id === id)?.camera
        if (!camera) continue
        applyDirectorCameraRigTransform(child, camera)
    }
    if (resolveDirectorActiveCameraId(evaluated) !== editingObjectId) {
        const camera = resolveDirectorRecordCamera(sceneData, playhead)
        shotCamera.position.fromArray(camera.position)
        shotCamera.lookAt(...camera.target)
        shotCamera.rotateZ(((camera.roll ?? 0) * Math.PI) / 180)
        shotCamera.fov = camera.fov
        shotCamera.updateProjectionMatrix()
    }
    const modelingFrame = objectRoot.userData.threePrevizFrame as ((time: number) => void) | undefined
    modelingFrame?.(playhead)
}
