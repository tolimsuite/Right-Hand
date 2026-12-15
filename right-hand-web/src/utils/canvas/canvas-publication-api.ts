import {translate as translateGlobal} from '@/locales'
import type {
    CanvasCopyJob,
    CanvasModelUploadResult,
    CanvasPage,
    CanvasPublicationCard,
    CanvasPublicationDetail,
    CanvasPublicationState,
    CanvasResource,
    CanvasSceneDocument,
} from '@/types/canvas-api'
import {canvasApiBaseUrl, canvasApiPost, canvasApiReadPost,} from './canvas-api-client'
import {normalizeCanvasPayload} from '@/utils/business/canvas'
import {unwrap} from '@/utils/business/shared'
import {runReadSingleFlight} from '@/utils/studio/request-single-flight'

function read<T>(path: string, data: unknown) {
    return canvasApiReadPost<T>('/api/user/canvas/publication/' + path, data)
        .then(unwrap)
        .then(normalizeCanvasPayload)
}

function write<T>(path: string, data: unknown) {
    return canvasApiPost<T>('/api/user/canvas/publication/' + path, data)
        .then(unwrap)
        .then(normalizeCanvasPayload)
}

function publicRead<T>(path: string, data: unknown = {}) {
    return runReadSingleFlight(
        () => canvasApiBaseUrl(),
        '/api/public/canvas/' + path,
        data,
        (snapshot) =>
            canvasApiPost<T>('/api/public/canvas/' + path, snapshot, {
                anonymous: true,
                requestTimeoutMs: 30000,
            })
                .then(unwrap)
                .then(normalizeCanvasPayload),
    )
}

export const canvasPublicationChannel = async () => ({
    items: [{
        code: 'CANVAS',
        name: translateGlobal('components.supporting.utils.canvas.canvas.publication.api.922a34a2'),
        enabled: false
    }]
})
export const canvasPublicationList = (data: {
    pageNum: number
    pageSize: number
    keyword?: string
}) => publicRead<CanvasPage<CanvasPublicationCard>>('list', data)
export const canvasPublicationDetail = (publicationId: string) =>
    publicRead<CanvasPublicationDetail>('detail', {publicationId})
export const canvasPublicationStatus = (projectId: string) =>
    read<CanvasPublicationState>('status', {projectId})
export const canvasPublicationVersions = (projectId: string) =>
    read<
        Array<
            CanvasPublicationCard & { reviewStatus: string; reviewReason?: string }
        >
    >('versions', {projectId})
export const canvasPublicationVersionDetail = (publicationId: string) =>
    read<CanvasPublicationDetail>('version/detail', {publicationId})
export const canvasPublicationChange = (
    projectId: string,
    expectedVersion: string | number,
    action: 'WITHDRAW' | 'DISABLE_COPY' | 'CANCEL_REVIEW',
) =>
    write<CanvasPublicationState>('change', {
        projectId,
        expectedVersion,
        action,
    })
export const canvasPublicationScenesSave = (
    projectId: string,
    expectedVersion: string | number,
    document: CanvasSceneDocument,
) =>
    write<{ sceneVersion: string | number; stateVersion: string | number }>(
        'scenes/save',
        {projectId, expectedVersion, document},
    )
export const canvasPublicationCopy = (
    publicationId: string,
    operationId: string,
    projectName?: string,
) =>
    write<CanvasCopyJob>('copy', {
        publicationId,
        operationId,
        ...(projectName ? {projectName} : {}),
    })
export const canvasPublicationCopyStatus = (operationId: string) =>
    read<CanvasCopyJob>('copy/status', {operationId})
export const canvasPublicationCopyAction = (
    operationId: string,
    action: 'cancel' | 'retry',
) => write<CanvasCopyJob>('copy/' + action, {operationId})

export async function canvasPublicationModelUpload(
    workspaceId: string,
    operationId: string,
    mediaType: 'MODEL' | 'SCENE_PACKAGE',
    rootPath: string,
    files: Array<{ path: string; file: File }>,
    sceneAsset = false,
) {
    const data = new FormData()
    for (const [key, value] of Object.entries({
        workspaceId,
        operationId,
        mediaType,
        rootPath,
    }))
        data.append(key, value)
    for (const item of files) {
        data.append('paths', item.path)
        data.append('files', item.file)
    }
    const result = await write<CanvasModelUploadResult>(sceneAsset ? 'model/scene-asset' : 'model/upload', data)
    const root = result.bundle?.files.find(
        (file) => file.path === result.bundle.rootPath,
    )
    if (
        result.workspaceId !== workspaceId ||
        !root?.resourceUrl ||
        root.resourceId !== result.resourceId
    ) {
        throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.publication.api.40e84e1c'))
    }
    return {
        ...result,
        mediaType,
        resourceUrl: root.resourceUrl,
    } satisfies CanvasResource & CanvasModelUploadResult
}
