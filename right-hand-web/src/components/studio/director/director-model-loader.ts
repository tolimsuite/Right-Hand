import {translate as translateGlobal} from '@/locales'
import * as THREE from 'three'
import {FBXLoader} from 'three/examples/jsm/loaders/FBXLoader.js'
import {OBJLoader} from 'three/examples/jsm/loaders/OBJLoader.js'
import {GLTFLoader} from 'three/examples/jsm/loaders/GLTFLoader.js'
import {clone as cloneSkeleton} from 'three/examples/jsm/utils/SkeletonUtils.js'
import type {DirectorModelAsset, DirectorModelAssetKind, DirectorModelFormat, DirectorObject} from '@/types'
import {createId as studioId} from '@/utils/studio/graph'
import {isDirectorBuiltinModelUrl} from '@/utils/studio/director-model-catalog'
import {disposeDirectorObjectTree} from './director-runtime-resources'
import {loadCanvasModelBundle} from '@/utils/canvas/canvas-model-bundle'
import {DIRECTOR_MANNEQUIN_ASSET_ID} from '@/assets/director/mannequin'
import {createDirectorMannequinInstance} from './director-mannequin-runtime'

export const MAX_DIRECTOR_MODEL_FILE_BYTES = 20 * 1024 * 1024

export type DirectorModelSourceLoader = (asset: DirectorModelAsset) => Promise<THREE.Object3D>
export type DirectorModelFetcher = (url: string) => Promise<Response>

const MODEL_EXTENSION_PATTERN = /\.(fbx|obj|glb)$/i
export const DIRECTOR_MODEL_FILE_ACCEPT = '.glb,.fbx,.obj'

export function validateDirectorModelFile(file: Pick<File, 'name' | 'size'>): DirectorModelFormat {
    const extension = file.name.match(MODEL_EXTENSION_PATTERN)?.[1]?.toLowerCase()
    if (extension !== 'fbx' && extension !== 'obj' && extension !== 'glb') {
        throw new Error(translateGlobal('components.studio.director.director.model.loader.27b36336'))
    }
    if (file.size <= 0) throw new Error(translateGlobal('components.studio.director.director.model.loader.f8b983da'))
    if (file.size > MAX_DIRECTOR_MODEL_FILE_BYTES)
        throw new Error(translateGlobal('components.studio.director.director.model.loader.5f073b41'))
    return extension
}

export function createDirectorModelAsset(
    file: Pick<File, 'name' | 'size'>,
    url: string,
    kind: DirectorModelAssetKind
): DirectorModelAsset {
    const format = validateDirectorModelFile(file)
    return {
        id: studioId('director-model'),
        name: file.name.replace(MODEL_EXTENSION_PATTERN, ''),
        fileName: file.name,
        url,
        format,
        kind,
        source: 'local',
        byteSize: file.size,
        createdAt: new Date().toISOString()
    }
}

export async function validateDirectorModelContents(
    file: Pick<File, 'name' | 'size' | 'arrayBuffer' | 'text'>
): Promise<void> {
    const format = validateDirectorModelFile(file)
    let source: THREE.Object3D
    try {
        source = await parseDirectorModel(format, await file.arrayBuffer())
    } catch (error) {
        throw new Error(
            error instanceof DirectorGlbError
                ? error.message
                : translateGlobal('components.studio.director.director.model.loader.e00c007a')
        )
    }
    let hasGeometry = false
    source.traverse((child) => {
        if (child instanceof THREE.Mesh && (child.geometry.getAttribute('position')?.count ?? 0) > 0) hasGeometry = true
    })
    disposeModelObject(source)
    if (!hasGeometry) throw new Error(translateGlobal('components.studio.director.director.model.loader.bd477b62'))
}

export class DirectorModelRuntimeCache {
    private readonly sources = new Map<string, Promise<THREE.Object3D>>()
    private disposed = false

    constructor(private readonly sourceLoader: DirectorModelSourceLoader = loadModelSource) {}

    async load(asset: DirectorModelAsset, actor?: DirectorObject): Promise<THREE.Group> {
        if (this.disposed) throw new Error(translateGlobal('components.studio.director.director.model.loader.762aebd9'))
        const cacheKey = modelCacheKey(asset)
        let sourcePromise = this.sources.get(cacheKey)
        if (!sourcePromise) {
            sourcePromise = this.sourceLoader(asset)
            sourcePromise.catch(() => {
                if (this.sources.get(cacheKey) === sourcePromise) this.sources.delete(cacheKey)
            })
            this.sources.set(cacheKey, sourcePromise)
        }
        const source = await sourcePromise
        if (this.disposed) throw new Error(translateGlobal('components.studio.director.director.model.loader.762aebd9'))
        if (this.sources.get(cacheKey) !== sourcePromise)
            throw new Error(translateGlobal('components.studio.director.director.model.loader.53c177f1'))
        if (actor && asset.id === DIRECTOR_MANNEQUIN_ASSET_ID && asset.source === 'builtin')
            return createDirectorMannequinInstance(source, actor, false)
        return normalizeImportedModel(
            cloneModelSource(source),
            asset.source === 'builtin' || asset.source === 'library'
        )
    }

    retainOnly(assets: readonly DirectorModelAsset[]): void {
        if (this.disposed) return
        const retainedKeys = new Set(assets.map(modelCacheKey))
        for (const [cacheKey, source] of this.sources) {
            if (retainedKeys.has(cacheKey)) continue
            this.sources.delete(cacheKey)
            void source.then(disposeModelObject).catch(() => undefined)
        }
    }

    dispose(): void {
        if (this.disposed) return
        this.disposed = true
        this.sources.forEach((source) => {
            void source.then(disposeModelObject).catch(() => undefined)
        })
        this.sources.clear()
    }
}

async function loadModelSource(asset: DirectorModelAsset): Promise<THREE.Object3D> {
    if (asset.bundle) return loadCanvasModelBundle(asset.bundle)
    const bytes = await downloadDirectorModelBytes(asset.url)
    let source: THREE.Object3D
    try {
        source = await parseDirectorModel(asset.format, toArrayBuffer(bytes))
    } catch (error) {
        throw new Error(
            error instanceof DirectorGlbError
                ? error.message
                : translateGlobal('components.studio.director.director.model.loader.eb7ba10b')
        )
    }
    if (!hasModelGeometry(source)) {
        disposeModelObject(source)
        throw new Error(translateGlobal('components.studio.director.director.model.loader.81b62c0e'))
    }
    return source
}

function modelCacheKey(asset: DirectorModelAsset): string {
    return `${asset.format}:${asset.url}`
}

function toArrayBuffer(bytes: Uint8Array): ArrayBuffer {
    const buffer = new ArrayBuffer(bytes.byteLength)
    new Uint8Array(buffer).set(bytes)
    return buffer
}

export async function downloadDirectorModelBytes(
    url: string,
    fetcher: DirectorModelFetcher = (source) => fetch(source),
    maximumBytes = MAX_DIRECTOR_MODEL_FILE_BYTES
): Promise<Uint8Array> {
    assertRemoteModelUrl(url)
    let response: Response
    try {
        response = await fetcher(url)
    } catch {
        throw new Error(translateGlobal('components.studio.director.director.model.loader.b25f79bb'))
    }
    if (!response.ok)
        throw new Error(
            translateGlobal('components.studio.director.director.model.loader.918cf027', {p0: response.status ?? ''})
        )
    if (response.url) assertRemoteModelUrl(response.url)
    const declaredLength = Number(response.headers.get('content-length'))
    if (Number.isFinite(declaredLength) && declaredLength > maximumBytes) {
        throw new Error(translateGlobal('components.studio.director.director.model.loader.3e11271b'))
    }
    if (!response.body) {
        const bytes = new Uint8Array(await response.arrayBuffer())
        if (bytes.byteLength > maximumBytes)
            throw new Error(translateGlobal('components.studio.director.director.model.loader.3e11271b'))
        return bytes
    }
    const reader = response.body.getReader()
    const chunks: Uint8Array[] = []
    let total = 0
    try {
        while (true) {
            const {done, value} = await reader.read()
            if (done) break
            total += value.byteLength
            if (total > maximumBytes) {
                await reader.cancel()
                throw new Error(translateGlobal('components.studio.director.director.model.loader.3e11271b'))
            }
            chunks.push(value)
        }
    } finally {
        reader.releaseLock()
    }
    const bytes = new Uint8Array(total)
    let offset = 0
    chunks.forEach((chunk) => {
        bytes.set(chunk, offset)
        offset += chunk.byteLength
    })
    return bytes
}

function assertRemoteModelUrl(value: string): void {
    if (isDirectorBuiltinModelUrl(value)) return
    let url: URL
    try {
        url = new URL(value)
    } catch {
        throw new Error(translateGlobal('components.studio.director.director.model.loader.704f7533'))
    }
    if ((url.protocol !== 'http:' && url.protocol !== 'https:') || url.username || url.password) {
        throw new Error(translateGlobal('components.studio.director.director.model.loader.94990625'))
    }
}

function cloneModelSource(source: THREE.Object3D): THREE.Object3D {
    const cloned = cloneSkeleton(source)
    cloned.traverse((child) => {
        if (!(child instanceof THREE.Mesh)) return
        child.geometry = child.geometry.clone()
        child.material = Array.isArray(child.material)
            ? child.material.map(cloneMaterial)
            : cloneMaterial(child.material)
    })
    return cloned
}

function cloneMaterial(material: THREE.Material): THREE.Material {
    const cloned = material.clone()
    const record = cloned as unknown as Record<string, unknown>
    for (const [key, value] of Object.entries(record)) {
        if (value instanceof THREE.Texture) record[key] = value.clone()
    }
    return cloned
}

function normalizeImportedModel(source: THREE.Object3D, preserveScale = false): THREE.Group {
    const root = new THREE.Group()
    root.name = 'director-imported-model'
    root.add(source)

    source.traverse((child) => {
        if (!(child instanceof THREE.Mesh)) return
        child.castShadow = true
        child.receiveShadow = true
    })

    const bounds = new THREE.Box3().setFromObject(source)
    if (bounds.isEmpty()) return root
    const size = bounds.getSize(new THREE.Vector3())
    const maxDimension = Math.max(size.x, size.y, size.z)
    if (!Number.isFinite(maxDimension) || maxDimension <= 0) return root

    if (!preserveScale) source.scale.multiplyScalar(2 / maxDimension)
    const normalizedBounds = new THREE.Box3().setFromObject(source)
    const center = normalizedBounds.getCenter(new THREE.Vector3())
    source.position.add(new THREE.Vector3(-center.x, -normalizedBounds.min.y, -center.z))
    return root
}

class DirectorGlbError extends Error {}

async function parseDirectorModel(format: DirectorModelFormat, bytes: ArrayBuffer): Promise<THREE.Object3D> {
    if (format === 'fbx') return new FBXLoader().parse(bytes, '')
    if (format === 'obj') return new OBJLoader().parse(new TextDecoder().decode(bytes))
    if (format !== 'glb') throw new Error(translateGlobal('components.studio.director.director.model.loader.050ecc9e'))
    inspectDirectorGlb(bytes)
    const manager = new THREE.LoadingManager()
    manager.setURLModifier((url) => {
        if (!/^(blob:|data:)/i.test(url))
            throw new DirectorGlbError(translateGlobal('components.studio.director.director.model.loader.eaa68582'))
        return url
    })
    return (await new GLTFLoader(manager).parseAsync(bytes, '')).scene
}

export function inspectDirectorGlb(bytes: ArrayBuffer): void {
    if (bytes.byteLength < 20)
        throw new DirectorGlbError(translateGlobal('components.studio.director.director.model.loader.7f36dd35'))
    const view = new DataView(bytes)
    const jsonLength = view.getUint32(12, true)
    if (
        view.getUint32(0, true) !== 0x46546c67 ||
        view.getUint32(4, true) !== 2 ||
        view.getUint32(8, true) !== bytes.byteLength ||
        view.getUint32(16, true) !== 0x4e4f534a ||
        jsonLength < 4 ||
        jsonLength % 4 !== 0 ||
        20 + jsonLength > bytes.byteLength
    ) {
        throw new DirectorGlbError(translateGlobal('components.studio.director.director.model.loader.7f36dd35'))
    }
    const json = JSON.parse(new TextDecoder().decode(new Uint8Array(bytes, 20, jsonLength))) as {
        asset?: {version?: string}
        buffers?: Array<{uri?: string}>
        images?: Array<{uri?: string}>
        extensionsRequired?: string[]
    }
    if (json.asset?.version !== '2.0')
        throw new DirectorGlbError(translateGlobal('components.studio.director.director.model.loader.39e49ac3'))
    if (
        [...(json.buffers ?? []), ...(json.images ?? [])].some(
            (resource) => resource.uri && !/^data:/i.test(resource.uri)
        )
    ) {
        throw new DirectorGlbError(translateGlobal('components.studio.director.director.model.loader.eaa68582'))
    }
    if (
        json.extensionsRequired?.some((extension) =>
            ['KHR_draco_mesh_compression', 'KHR_texture_basisu', 'EXT_meshopt_compression'].includes(extension)
        )
    ) {
        throw new DirectorGlbError(translateGlobal('components.studio.director.director.model.loader.5c9125b2'))
    }
}

function hasModelGeometry(source: THREE.Object3D): boolean {
    let hasGeometry = false
    source.traverse((child) => {
        if (child instanceof THREE.Mesh && (child.geometry.getAttribute('position')?.count ?? 0) > 0) hasGeometry = true
    })
    return hasGeometry
}

function disposeModelObject(root: THREE.Object3D): void {
    disposeDirectorObjectTree(root)
}
