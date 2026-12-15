import {describe, expect, it} from 'vitest'
import {DIRECTOR_MANNEQUIN_ASSET_URL} from './director/mannequin'
import {DIRECTOR_BUILTIN_MODEL_ASSETS} from './director/model-catalog'
import {EMOTION_FACE_DETECTOR_MODEL_URL, EMOTION_HEAD_MODEL_URL, emotionVisionFileset} from './studio/emotion'

describe('bundled assets', () => {
    it('maps every director model and the mannequin to distinct asset URLs', () => {
        const urls = [
            DIRECTOR_MANNEQUIN_ASSET_URL,
            ...DIRECTOR_BUILTIN_MODEL_ASSETS.map(model => model.url)
        ]

        expect(DIRECTOR_BUILTIN_MODEL_ASSETS).toHaveLength(10)
        expect(urls.every(Boolean)).toBe(true)
        expect(new Set(urls).size).toBe(11)
    })

    it('keeps the emotion models and WASM loader paired with their binary', () => {
        const fileset = emotionVisionFileset()
        const runtime = fileset.wasmLoaderPath.includes('no-simd') ? 'no-simd' : 'simd'

        expect(EMOTION_FACE_DETECTOR_MODEL_URL).toMatch(/face-detector\.tflite/)
        expect(EMOTION_HEAD_MODEL_URL).toMatch(/head\.glb/)
        expect(fileset.wasmLoaderPath).toContain(`vision-wasm-${runtime === 'simd' ? '' : 'no-simd-'}internal.js`)
        expect(fileset.wasmBinaryPath).toContain(`vision-wasm-${runtime === 'simd' ? '' : 'no-simd-'}internal.wasm`)
    })
})
