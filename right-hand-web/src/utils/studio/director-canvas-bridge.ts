import {useUiStore} from '@/stores/canvas/ui'
import type {DirectorSceneData} from '@/types'
import {createDefaultDirectorScene} from './director-scene'
import {nodeToComposerRef} from './reference-picker'
import {translate as translateGlobal} from '@/locales'

export const DIRECTOR_FINISH_PROMPT_KEY = 'components.utils.studio.director-canvas-bridge.ac503d04'
export const directorFinishPrompt = () => translateGlobal(DIRECTOR_FINISH_PROMPT_KEY)

export function createPrevizFromImage(sourceNodeId?: string, position?: {x: number; y: number}) {
    const store = useUiStore.getState()
    const source = store.nodes.find((n) => n.id === sourceNodeId)
    store.beginGraphTransaction()
    const scene = createDefaultDirectorScene()
    scene.name = translateGlobal('components.utils.studio.director-canvas-bridge.d4d0067b')
    const id = store.addNode(
        'director',
        position ?? (source ? {x: source.position.x + 360, y: source.position.y} : undefined),
        {title: translateGlobal('components.utils.studio.director-canvas-bridge.2c6bdb8a'), directorSceneId: scene.id}
    )
    store.setDirectorScene(scene)
    if (source)
        store.addConnection({source: source.id, target: id, sourceHandle: null, targetHandle: null}, 'reference')
    store.commitGraphTransaction()
    return id
}

export function addDirectorPrevizVideo(
    nodeId: string,
    sceneId: string,
    media: {
        url: string
        mediaId: string
        width: number
        height: number
        duration: number
        recordMode: 'active_camera' | 'director'
        burnedNameplates: boolean
    }
) {
    const store = useUiStore.getState()
    const source = store.nodes.find((n) => n.id === nodeId)
    if (!source) throw new Error(translateGlobal('components.utils.studio.director-canvas-bridge.2352d5bb'))
    store.beginGraphTransaction()
    const id = store.addNode(
        'video',
        {x: source.position.x + 360, y: source.position.y + 100},
        {
            title: translateGlobal('components.utils.studio.director-canvas-bridge.d9d29566', {p0: media.duration}),
            status: 'success',
            mediaKind: 'video',
            mediaUrl: media.url,
            mediaId: media.mediaId,
            previzOfSceneId: sceneId,
            canvasResourceIds: [media.mediaId],
            canvasPrimaryResourceId: media.mediaId,
            operationOrigin: 'director_recording',
            previzOfNodeId: nodeId,
            previzRecordMode: media.recordMode,
            previzFps: 30,
            previzWidth: media.width,
            previzHeight: media.height,
            previzBurnedNameplates: media.burnedNameplates
        }
    )
    store.addConnection({source: nodeId, target: id, sourceHandle: null, targetHandle: null}, 'reference')
    store.commitGraphTransaction()
    store.selectNodes([id])
    return id
}

export function beginDirectorPrevizVideo(nodeId: string, sceneId: string) {
    const store = useUiStore.getState()
    const source = store.nodes.find((node) => node.id === nodeId)
    if (!source) throw new Error(translateGlobal('components.utils.studio.director-canvas-bridge.2352d5bb'))
    store.beginGraphTransaction()
    const id = store.addNode(
        'video',
        {x: source.position.x + 360, y: source.position.y + 100},
        {
            title: translateGlobal('components.utils.studio.director-canvas-bridge.4b09877c'),
            status: 'generating',
            mediaKind: 'video',
            canvasTransient: true,
            operationOrigin: 'director_recording',
            previzOfSceneId: sceneId,
            previzOfNodeId: nodeId
        }
    )
    store.addConnection({source: nodeId, target: id, sourceHandle: null, targetHandle: null}, 'reference')
    store.commitGraphTransaction()
    store.selectNodes([id])
    return id
}

export function findDirectorPrevizVideo(nodeId: string, sceneId: string) {
    const {nodes, edges} = useUiStore.getState()
    const outputs = new Set(
        edges.filter((edge) => edge.source === nodeId && edge.data?.kind === 'reference').map((edge) => edge.target)
    )
    return nodes.findLast((node) => {
        const data = node.data
        if (data.kind !== 'video' || data.status !== 'success' || !data.mediaUrl || data.canvasTransient) return false
        if (data.previzOfSceneId || data.previzOfNodeId) {
            return data.previzOfSceneId === sceneId && data.previzOfNodeId === nodeId
        }
        return data.operationOrigin === 'director_recording' && outputs.has(node.id)
    })
}

export function openDirectorFinishComposer(nodeId: string, scene: DirectorSceneData) {
    const store = useUiStore.getState()
    const video = findDirectorPrevizVideo(nodeId, scene.id)
    if (!video) throw new Error(translateGlobal('components.utils.studio.director-canvas-bridge.1c6e2380'))
    const image =
        store.nodes.find(
            (node) =>
                node.data.kind === 'image' &&
                node.data.mediaUrl &&
                scene.scenePackage?.sourceImageMediaIds.includes(node.data.mediaId ?? '')
        ) ??
        store.nodes.find(
            (node) => node.data.kind === 'image' && node.data.mediaUrl && scene.sourceNodeIds?.includes(node.id)
        )
    const references = image ? [video, image] : [video]
    store.beginGraphTransaction()
    const id = store.addNode(
        'video',
        {x: video.position.x + 360, y: video.position.y},
        {
            title: translateGlobal('components.utils.studio.director-canvas-bridge.2d96ad11'),
            operationOrigin: 'director_reference',
            status: 'empty',
            prompt: directorFinishPrompt(),
            generationOptions: {videoMode: 'multiParam'},
            composerRefs: references.map(nodeToComposerRef)
        }
    )
    for (const source of references) {
        store.addConnection({source: source.id, target: id, sourceHandle: null, targetHandle: null}, 'reference')
    }
    store.commitGraphTransaction()
    store.selectNodes([id])
    return {hasReferenceImage: Boolean(image)}
}
