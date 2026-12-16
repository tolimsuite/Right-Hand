import {translate as translateGlobal} from '@/locales'
import type {CanvasModelBundle} from '@/types/canvas-api'
import type {DirectorSceneData} from '@/types'
import type {CanvasRegisteredModelResource} from '@/utils/canvas/canvas-registered-model-resources'
import {canvasPublicationFileUrl} from '@/utils/canvas/canvas-publication-files'

type ManagedSource = {resourceId?: string; bundle?: CanvasModelBundle; url: string; format: string}

function sources(scene: DirectorSceneData): ManagedSource[] {
    return [
        ...(scene.modelAssets ?? []),
        ...(scene.scenePackage ? [scene.scenePackage] : []),
        ...(scene.scenePackages ?? [])
    ]
}

export function directorManagedResourceIds(scene: DirectorSceneData): string[] {
    const ids = new Set<string>()
    for (const source of sources(scene)) {
        if (source.resourceId) {
            if (!/^[1-9]\d{0,18}$/.test(String(source.resourceId)))
                throw new Error(
                    translateGlobal('components.studio.director.director.managed.resource.refresh.4f2e2fef')
                )
            ids.add(String(source.resourceId))
        } else if (source.bundle)
            throw new Error(translateGlobal('components.studio.director.director.managed.resource.refresh.01ac67ed'))
    }
    if (ids.size > 200)
        throw new Error(translateGlobal('components.studio.director.director.managed.resource.refresh.34641998'))
    return [...ids].sort()
}

function bundleIdentity(bundle: CanvasModelBundle): string {
    return JSON.stringify([
        bundle.format,
        bundle.rootPath,
        bundle.files.map((file) => [file.path, String(file.resourceId)]).sort(),
        bundle.references.map((ref) => [ref.ownerPath, ref.uri, ref.path]).sort()
    ])
}

function validUrl(value: string): boolean {
    if (typeof value !== 'string') return false
    try {
        const mapped = canvasPublicationFileUrl(value)
        const relativeManaged = /^\/(?:profile\/|api\/user\/canvas\/publication\/)/.test(value)
        const url = relativeManaged ? new URL(mapped, window.location.href) : new URL(value)
        return ['http:', 'https:'].includes(url.protocol) && !url.username && !url.password
    } catch {
        return false
    }
}

function freshSource<T extends ManagedSource>(source: T, row: CanvasRegisteredModelResource): T {
    const bundle = row.bundle
    if (
        !bundle ||
        bundle.format !== source.format ||
        !Array.isArray(bundle.files) ||
        !bundle.files.length ||
        bundle.files.length > 256 ||
        !Array.isArray(bundle.references) ||
        bundle.references.length > 4096 ||
        new Set(bundle.files.map((file) => file.path)).size !== bundle.files.length ||
        bundle.files.some((file) => !/^[1-9]\d{0,18}$/.test(String(file.resourceId)) || !validUrl(file.resourceUrl))
    )
        throw new Error(translateGlobal('components.studio.director.director.managed.resource.refresh.194c8cb4'))
    const root = bundle.files.find((file) => file.path === bundle.rootPath)
    if (
        !root ||
        String(root.resourceId) !== String(source.resourceId) ||
        (source.bundle && bundleIdentity(source.bundle) !== bundleIdentity(bundle))
    )
        throw new Error(translateGlobal('components.studio.director.director.managed.resource.refresh.98b09242'))
    return {...source, url: root.resourceUrl, bundle: structuredClone(bundle)}
}

export function refreshDirectorManagedResourceLinks(
    scene: DirectorSceneData,
    rows: CanvasRegisteredModelResource[],
    requestedIds = directorManagedResourceIds(scene)
): DirectorSceneData {
    const byId = new Map(rows.map((row) => [String(row.resourceId), row]))
    if (byId.size !== rows.length)
        throw new Error(translateGlobal('components.studio.director.director.managed.resource.refresh.9b7a18f8'))
    const requested = new Set(requestedIds)
    const update = <T extends ManagedSource>(source: T): T => {
        const id = source.resourceId && String(source.resourceId)
        if (!id || !requested.has(id)) return source
        const row = byId.get(id)
        if (!row)
            throw new Error(translateGlobal('components.studio.director.director.managed.resource.refresh.54327e26'))
        return freshSource(source, row)
    }
    return {
        ...scene,
        ...(scene.modelAssets ? {modelAssets: scene.modelAssets.map(update)} : {}),
        ...(scene.scenePackage ? {scenePackage: update(scene.scenePackage)} : {}),
        ...(scene.scenePackages ? {scenePackages: scene.scenePackages.map(update)} : {})
    }
}
