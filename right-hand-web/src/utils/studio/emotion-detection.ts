import {EMOTION_FACE_DETECTOR_MODEL_URL, emotionVisionFileset} from '@/assets/studio/emotion'
import {FaceDetector} from '@mediapipe/tasks-vision'
import {translate as translateGlobal} from '@/locales'
import type {EmotionFace} from '@/types'
import {normalizeEmotionRect} from './emotion-session'
import {loadCanvasImage} from './canvas-image-load'
import {type EmotionFaceCandidate, selectEmotionFaceRects} from './emotion-face-validation'
import {prepareVisionBrowserRuntime} from './vision-browser-runtime'

let detector: Promise<FaceDetector> | undefined
type FaceProgress = (faces: EmotionFace[]) => void
const jobs = new Map<
    string,
    {
        promise: Promise<EmotionFace[]>
        listeners: Set<FaceProgress>
        faces: EmotionFace[]
        settled: boolean
        controller: AbortController
    }
>()

function getDetector() {
    prepareVisionBrowserRuntime()
    if (!detector) {
        const pending = FaceDetector.createFromOptions(emotionVisionFileset(), {
            baseOptions: {
                modelAssetPath: EMOTION_FACE_DETECTOR_MODEL_URL,
                delegate: 'CPU'
            },
            runningMode: 'IMAGE',
            minDetectionConfidence: 0.5
        })
        detector = pending
        void pending.catch(() => {
            if (detector === pending) detector = undefined
        })
    }
    return detector
}

function toFaces(candidates: EmotionFaceCandidate[]): EmotionFace[] {
    return selectEmotionFaceRects(candidates)
        .sort((a, b) => a.x - b.x || a.y - b.y)
        .slice(0, 20)
        .map((rect, index) => ({
            id: `auto-${index}`,
            label: translateGlobal('components.utils.studio.emotion-detection.457d1a09', {p0: index + 1}),
            rect,
            source: 'auto',
            affinity: 0,
            arousal: 0
        }))
}

async function scanLocalEmotionFaces(
    sourceUrl: string,
    onProgress: FaceProgress,
    signal: AbortSignal
): Promise<EmotionFace[]> {
    const engineReady = getDetector()
    void engineReady.catch(() => undefined)
    const image = await loadCanvasImage(sourceUrl, signal)
    try {
        if (image.width < 1 || image.height < 1)
            throw new Error(translateGlobal('components.utils.studio.emotion-detection.3d99c6de'))
        const engine = await engineReady
        signal.throwIfAborted()
        const canvas = document.createElement('canvas')
        const context = canvas.getContext('2d', {willReadFrequently: true})
        if (!context) throw new Error(translateGlobal('components.utils.studio.emotion-detection.35d61c63'))
        const candidates: EmotionFaceCandidate[] = []
        const side = Math.min(image.width, image.height) * 0.8
        const steps = (extent: number) => Math.min(6, Math.max(1, Math.ceil((extent - side) / (side * 0.65))))
        const columns = steps(image.width),
            rows = steps(image.height)
        const regions = [{x: 0, y: 0, w: 1, h: 1}]
        for (let y = 0; y <= rows; y++)
            for (let x = 0; x <= columns; x++) {
                regions.push({
                    x: ((image.width - side) * x) / columns / image.width,
                    y: ((image.height - side) * y) / rows / image.height,
                    w: side / image.width,
                    h: side / image.height
                })
            }
        const fallbackScales = [0.35, 0.18]
        let fallbackIndex = 0
        let lastFaces = ''
        for (let regionId = 0; regionId < regions.length; regionId++) {
            signal.throwIfAborted()
            const region = regions[regionId]
            const width = image.width * region.w,
                height = image.height * region.h
            const scale = Math.min(1, 320 / Math.max(width, height))
            canvas.width = Math.max(1, Math.round(width * scale))
            canvas.height = Math.max(1, Math.round(height * scale))
            context.drawImage(
                image.drawable,
                image.width * region.x,
                image.height * region.y,
                width,
                height,
                0,
                0,
                canvas.width,
                canvas.height
            )
            for (const item of engine.detect(canvas)?.detections ?? []) {
                const b = item.boundingBox
                if (!b) continue
                const rect = normalizeEmotionRect({
                    x: region.x + (b.originX / canvas.width) * region.w,
                    y: region.y + (b.originY / canvas.height) * region.h,
                    w: (b.width / canvas.width) * region.w,
                    h: (b.height / canvas.height) * region.h
                })
                if (!rect) continue
                const landmarks = (item.keypoints ?? []).map((point) => ({
                    x: region.x + point.x * region.w,
                    y: region.y + point.y * region.h
                }))
                candidates.push({
                    rect,
                    landmarks,
                    score: item.categories[0]?.score ?? 0,
                    regionId,
                    imageAspectRatio: image.width / image.height
                })
            }
            const faces = toFaces(candidates)
            const serialized = JSON.stringify(faces)
            if (faces.length && serialized !== lastFaces) {
                lastFaces = serialized
                onProgress(faces)
            }
            if (
                regionId === regions.length - 1 &&
                (fallbackIndex === 0 || !faces.length) &&
                fallbackIndex < fallbackScales.length
            ) {
                const fineSide = Math.min(image.width, image.height) * fallbackScales[fallbackIndex++]
                const fineColumns = Math.min(9, Math.ceil((image.width - fineSide) / (fineSide * 0.7)))
                const fineRows = Math.min(9, Math.ceil((image.height - fineSide) / (fineSide * 0.7)))
                for (let y = 0; y <= fineRows; y++)
                    for (let x = 0; x <= fineColumns; x++) {
                        regions.push({
                            x: ((image.width - fineSide) * x) / fineColumns / image.width,
                            y: ((image.height - fineSide) * y) / fineRows / image.height,
                            w: fineSide / image.width,
                            h: fineSide / image.height
                        })
                    }
            }
            await new Promise<void>((resolve) => setTimeout(resolve, 0))
        }
        return toFaces(candidates)
    } finally {
        image.dispose()
    }
}

export function detectLocalEmotionFaces(
    sourceUrl: string,
    signal?: AbortSignal,
    onProgress?: FaceProgress
): Promise<EmotionFace[]> {
    signal?.throwIfAborted()
    let job = jobs.get(sourceUrl)
    if (!job) {
        const listeners = new Set<FaceProgress>()
        const controller = new AbortController()
        const created = {
            promise: Promise.resolve([] as EmotionFace[]),
            listeners,
            faces: [] as EmotionFace[],
            settled: false,
            controller
        }
        created.promise = scanLocalEmotionFaces(
            sourceUrl,
            (faces) => {
                created.faces = faces
                for (const listener of listeners) listener(faces)
            },
            controller.signal
        )
            .then((faces) => {
                created.faces = faces
                created.settled = true
                if (!faces.length && jobs.get(sourceUrl) === created) jobs.delete(sourceUrl)
                while (jobs.size > 8) {
                    const entry = [...jobs].find(([, value]) => value.settled)
                    if (!entry) break
                    jobs.delete(entry[0])
                }
                return faces
            })
            .catch((error: unknown) => {
                if (jobs.get(sourceUrl) === created) jobs.delete(sourceUrl)
                throw error
            })
        jobs.set(sourceUrl, created)
        job = created
    }
    const current = job
    return new Promise((resolve, reject) => {
        const progress = (faces: EmotionFace[]) => {
            if (!signal?.aborted) onProgress?.(structuredClone(faces))
        }
        const cleanup = () => {
            current.listeners.delete(progress)
            signal?.removeEventListener('abort', abort)
            if (!current.settled && !current.listeners.size)
                setTimeout(() => {
                    if (current.settled || current.listeners.size) return
                    if (jobs.get(sourceUrl) === current) jobs.delete(sourceUrl)
                    current.controller.abort()
                }, 0)
        }
        const abort = () => {
            cleanup()
            reject(signal?.reason ?? new DOMException('Aborted', 'AbortError'))
        }
        current.listeners.add(progress)
        signal?.addEventListener('abort', abort, {once: true})
        if (current.faces.length) progress(current.faces)
        void current.promise.then(
            (faces) => {
                cleanup()
                if (!signal?.aborted) resolve(structuredClone(faces))
            },
            (error: unknown) => {
                cleanup()
                reject(error)
            }
        )
    })
}
