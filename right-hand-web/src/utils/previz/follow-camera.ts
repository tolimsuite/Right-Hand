import {translate as translateGlobal} from '@/locales'
import {Vector3} from 'three'
import type {PrevizCommand, PrevizNode, PrevizScene, Vec3} from '@/types/previz'
import {applyCommands, aspectNumber, createNode, uid} from './core'
import {glbObjectsForNode} from './glb-objects'
import {glbObject} from './glb-object-overrides'
import {visibleObjectBounds} from './object-bounds'
import {buildRuntime, dataUrlBytes, inspectGlb} from './runtime'
import {PREVIZ_DIRECTOR_VIEW_ID} from './native-cameras'

export type FollowCameraSubject = {nodeId: string; objectId?: string}
export type FollowCameraOptions = {
    subject: FollowCameraSubject
    view?: Pick<PrevizNode, 'localTransform' | 'camera'>
    shotId?: string
    signal: AbortSignal
    onProgress?: (progress: number) => void
    assertCurrent?: () => void
}

export function followCameraSubjects(scene: PrevizScene, node: PrevizNode, selectedObjectId?: string) {
    const asset = scene.assets.find((asset) => asset.id === node.assetId)
    const parts = glbObjectsForNode(node, asset)
    const byId = new Map(parts.map((part) => [part.id, part]))
    const renderable = new Set<string>()
    for (const part of parts.filter((part) => part.mesh)) {
        let current: typeof part | undefined = part
        while (current) {
            renderable.add(current.id)
            current = current.parentId ? byId.get(current.parentId) : undefined
        }
    }
    const choices = parts.filter((part) => !part.bone && renderable.has(part.id))
    const items: {key: string; label: string; objectId?: string}[] = [
        {
            key: '@whole',
            label: translateGlobal('components.supporting.utils.previz.follow.camera.1d4551f4', {p0: node.name ?? ''})
        },
        ...choices.map((part) => ({key: `part:${part.id}`, label: part.name, objectId: part.id}))
    ]
    if (selectedObjectId && choices.some((part) => part.id === selectedObjectId))
        return {
            items,
            suggested: `part:${selectedObjectId}`
        }
    if (node.kind !== 'GLB' || !asset) return {items, suggested: '@whole'}
    if (
        scene.timeline.tracks.some(
            (track) => track.nodeId === node.id && !track.objectId && track.channel === 'position'
        )
    )
        return {
            items,
            suggested: '@whole'
        }
    const document = inspectGlb(dataUrlBytes(asset.dataUrl)) as {
        animations?: {channels?: {target?: {node?: number; path?: string}}[]}[]
    }
    const moving = new Set(
        scene.timeline.tracks
            .filter((track) => track.nodeId === node.id && track.objectId && track.channel === 'position')
            .map((track) => track.objectId!)
    )
    const clips = node.assetPlayback
        ? [document.animations?.[node.assetPlayback.clipIndex]]
        : (document.animations ?? [])
    for (const clip of clips)
        for (const channel of clip?.channels ?? []) {
            if (channel.target?.path !== 'translation') continue
            const part = choices.find((part) => part.index === channel.target?.node)
            if (part) moving.add(part.id)
        }
    const roots = choices.filter((part) => {
        if (!moving.has(part.id)) return false
        let parent = part.parentId ? byId.get(part.parentId) : undefined
        while (parent) {
            if (moving.has(parent.id)) return false
            parent = parent.parentId ? byId.get(parent.parentId) : undefined
        }
        return true
    })
    return {
        items,
        suggested:
            roots.length === 1
                ? `part:${roots[0].id}`
                : choices.length <= 1
                  ? choices[0]
                      ? `part:${choices[0].id}`
                      : '@whole'
                  : ''
    }
}

export async function createFollowCamera(scene: PrevizScene, options: FollowCameraOptions) {
    const check = () => {
        options.signal.throwIfAborted()
        options.assertCurrent?.()
    }
    check()
    const source = scene.nodes.find((node) => node.id === options.subject.nodeId)
    if (!source || ['CAMERA', 'LIGHT', 'PLANE'].includes(source.kind))
        throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.179d9299'))
    if (scene.timeline.frameCount > 1800)
        throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.313a7804'))
    if (
        options.subject.objectId &&
        !followCameraSubjects(scene, source).items.some((item) => item.objectId === options.subject.objectId)
    )
        throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.7ae1700b'))
    const runtime = await buildRuntime(scene, {batch: false, skipEnvironment: true})
    try {
        check()
        const root = runtime.objects.get(source.id)!
        const subject = options.subject.objectId ? glbObject(root, options.subject.objectId) : root
        if (!subject) throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.ca286907'))
        const centers: Vec3[] = []
        let radius = 0
        for (let frame = 0; frame < scene.timeline.frameCount; frame++) {
            check()
            runtime.frame(frame)
            for (let ancestor = subject; ancestor; ancestor = ancestor.parent!)
                if (!ancestor.visible)
                    throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.5003fd9f'))
            const bounds = visibleObjectBounds(subject)
            if (bounds.isEmpty())
                throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.01bc2095'))
            const center = bounds.getCenter(new Vector3()),
                size = bounds.getSize(new Vector3())
            if (![...center.toArray(), ...size.toArray()].every(Number.isFinite))
                throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.e58c3d8b'))
            centers.push(center.toArray())
            radius = Math.max(radius, size.length() / 2)
            if (frame % 12 === 0) {
                options.onProgress?.(frame / scene.timeline.frameCount)
                await new Promise<void>((resolve) => setTimeout(resolve, 0))
            }
        }
        check()
        const first = new Vector3(...centers[0])
        if (!centers.some((center) => first.distanceToSquared(new Vector3(...center)) > 0.000001))
            throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.1f949d3b'))
        const direction = options.view?.camera
            ? new Vector3(...options.view.localTransform.position).sub(new Vector3(...options.view.camera.target))
            : new Vector3(1, 0.6, 1.5)
        if (!direction.toArray().every(Number.isFinite) || direction.lengthSq() < 0.000001) direction.set(1, 0.6, 1.5)
        const fov = Math.max(15, Math.min(90, options.view?.camera?.fov ?? 45))
        const halfFov = Math.min(
            (fov * Math.PI) / 360,
            Math.atan(Math.tan((fov * Math.PI) / 360) * aspectNumber(scene.aspectRatio))
        )
        const distance = Math.max(1, (radius / Math.sin(halfFov)) * 1.15)
        if (!Number.isFinite(distance) || distance + radius >= 10000)
            throw new Error(translateGlobal('components.supporting.utils.previz.follow.camera.ce35d8dd'))
        const offset = direction.normalize().multiplyScalar(distance)
        const label = options.subject.objectId
            ? glbObjectsForNode(
                  source,
                  scene.assets.find((asset) => asset.id === source.assetId)
              ).find((part) => part.id === options.subject.objectId)?.name
            : source.name
        const camera = createNode(
            'CAMERA',
            translateGlobal('components.supporting.utils.previz.follow.camera.fdb0f9a2', {
                p0: (label || source.name) ?? ''
            }).slice(0, 120)
        )
        camera.camera = {
            ...camera.camera!,
            fov,
            far: Math.min(10000, Math.max(200, (distance + radius) * 4)),
            target: centers[0]
        }
        camera.localTransform.position = first.add(offset).toArray()
        const tracks = (['position', 'target'] as const).map((channel) => ({
            id: uid(),
            nodeId: camera.id,
            channel,
            interpolation: 'linear' as const,
            keys: centers.map((value, frame) => ({
                frame,
                value: channel === 'target' ? value : (new Vector3(...value).add(offset).toArray() as Vec3)
            }))
        }))
        const commands: PrevizCommand[] = [
            {type: 'node.add', node: camera},
            {
                type: 'timeline.replace',
                timeline: {...scene.timeline, tracks: [...scene.timeline.tracks, ...tracks]},
                shots: scene.shots.map((shot) =>
                    shot.id === options.shotId && shot.cameraId === PREVIZ_DIRECTOR_VIEW_ID
                        ? {
                              ...shot,
                              cameraId: camera.id
                          }
                        : shot
                )
            }
        ]
        applyCommands(scene, commands)
        check()
        options.onProgress?.(1)
        return {cameraId: camera.id, commands}
    } finally {
        runtime.dispose()
    }
}
