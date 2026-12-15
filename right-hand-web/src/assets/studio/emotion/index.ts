import type {WasmFileset} from '@mediapipe/tasks-vision'
import faceDetectorModelUrl from './face-detector.tflite?url'
import headModelUrl from './head.glb?url'

const visionSimdLoaderUrl = new URL('./vision/vision-wasm-internal.js', import.meta.url).href
const visionSimdBinaryUrl = new URL('./vision/vision-wasm-internal.wasm', import.meta.url).href
const visionNoSimdLoaderUrl = new URL('./vision/vision-wasm-no-simd-internal.js', import.meta.url).href
const visionNoSimdBinaryUrl = new URL('./vision/vision-wasm-no-simd-internal.wasm', import.meta.url).href
const visionSimdProbe = new Uint8Array([
    0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 96, 0, 1, 123, 3, 2, 1, 0, 10, 10, 1, 8, 0, 65, 0, 253, 15,
    253, 98, 11
])
const visionSimdFileset: WasmFileset = {
    wasmLoaderPath: visionSimdLoaderUrl,
    wasmBinaryPath: visionSimdBinaryUrl
}
const visionNoSimdFileset: WasmFileset = {
    wasmLoaderPath: visionNoSimdLoaderUrl,
    wasmBinaryPath: visionNoSimdBinaryUrl
}

export const EMOTION_FACE_DETECTOR_MODEL_URL = faceDetectorModelUrl
export const EMOTION_HEAD_MODEL_URL = headModelUrl

export function emotionVisionFileset(): WasmFileset {
    return WebAssembly.validate(visionSimdProbe) ? visionSimdFileset : visionNoSimdFileset
}
