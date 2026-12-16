import {createRandomUuid} from '@/utils/client-id'
import {maybeDecryptApiPayload} from '@/utils/api-crypto'
import {canvasApiBaseUrl, prepareCanvasApiPayload, resolveCanvasApiUrl} from '@/utils/canvas/canvas-api-client'
import {parseCanvasApiJson} from '@/utils/canvas/parse-canvas-api-json'
import {translate as translateGlobal} from '@/locales'
import type {DirectorSceneData} from '@/types'

export interface DirectorScope {
    projectId: string
    workspaceId?: string
}

export interface DirectorCameraRoom {
    sessionId: string
    roomEpoch: string
    state: string
    stateVersion: number
    peerEpoch: number
    bindingEpoch: number
    cameraId: string
    hostOnline: boolean
    guestOnline: boolean
    expiresAtMs: number
    serverTimeMs: number
    networkPolicy: 'LAN_DIRECT_ONLY'
    signalingPath: string
    negotiationId?: string
    negotiationUntilMs?: number
    peerBindingNonce?: string
    controlFence?: string
    pairingCode?: string
    pairingUrl?: string
    pairingExpiresAtMs?: number
    pairingRequired?: boolean
    guestGrant?: string
    wsTicket?: string
}

export interface DirectorCameraLease {
    leaseSeq: number
    expiresAtMs: number
    serverTimeMs: number
    roomEpoch: string
    peerEpoch: number
    bindingEpoch: number
    permissions: string[]
}

export class DirectorCameraError extends Error {
    constructor(
        message: string,
        readonly code?: string,
        readonly status?: number
    ) {
        super(message)
    }
}

const flights = new Map<string, Promise<unknown>>()

export function directorCameraPost<T>(
    path: string,
    body: unknown,
    guestGrant?: string | null,
    keepalive = false
): Promise<T> {
    const identity = guestGrant === undefined ? localStorage.getItem('token') : guestGrant
    const key = JSON.stringify([canvasApiBaseUrl(), path, body, identity])
    const active = flights.get(key)
    if (active) return active as Promise<T>
    const promise = (async () => {
        const enc = await prepareCanvasApiPayload(body),
            headers = {...enc.headers} as Record<string, string>
        if (guestGrant !== undefined) {
            if (guestGrant) headers['X-Virtual-Camera-Grant'] = guestGrant
        } else {
            const token = localStorage.getItem('token')
            if (!token)
                throw new DirectorCameraError(
                    translateGlobal('components.utils.studio.director-camera-api.c107a35b'),
                    'AUTH_REQUIRED',
                    401
                )
            if (token !== identity)
                throw new DirectorCameraError(
                    translateGlobal('components.utils.studio.director-camera-api.537c16d3'),
                    'AUTH_CHANGED',
                    401
                )
            headers.Authorization = `Bearer ${token}`
        }
        const abort = new AbortController()
        const timeout = setTimeout(() => abort.abort(), 15000)
        try {
            const response = await fetch(resolveCanvasApiUrl(`/api/user/studio/director/${path}`), {
                method: 'POST',
                headers,
                body: enc.body,
                cache: 'no-store',
                credentials: 'omit',
                keepalive,
                signal: abort.signal
            })
            const data = await maybeDecryptApiPayload<{
                code: number
                msg?: string
                data: T & {errorCode?: string}
            }>(parseCanvasApiJson(await response.text()), enc.aesKey, parseCanvasApiJson)
            if (guestGrant === undefined && localStorage.getItem('token') !== identity)
                throw new DirectorCameraError(
                    translateGlobal('components.utils.studio.director-camera-api.537c16d3'),
                    'AUTH_CHANGED',
                    401
                )
            if (!response.ok || data.code !== 200)
                throw new DirectorCameraError(
                    data.msg || translateGlobal('components.utils.studio.director-camera-api.a3426e85'),
                    data.data?.errorCode,
                    response.status
                )
            return data.data
        } catch (error) {
            if (abort.signal.aborted)
                throw new DirectorCameraError(
                    translateGlobal('components.utils.studio.director-camera-api.df0ac826'),
                    'REQUEST_TIMEOUT'
                )
            if (error instanceof SyntaxError)
                throw new DirectorCameraError(
                    translateGlobal('components.utils.studio.director-camera-api.7b5f52a4'),
                    'INVALID_RESPONSE'
                )
            if (error instanceof TypeError)
                throw new DirectorCameraError(
                    translateGlobal('components.utils.studio.director-camera-api.eba212d0'),
                    'NETWORK_UNAVAILABLE'
                )
            throw error
        } finally {
            clearTimeout(timeout)
        }
    })().finally(() => flights.delete(key))
    flights.set(key, promise)
    return promise
}

export const directorCameraApi = {
    create: (scope: DirectorScope, sceneId: string, cameraId: string, requestId: string) =>
        directorCameraPost<DirectorCameraRoom>('virtual-camera/session/create', {
            ...scope,
            sceneId,
            cameraId,
            requestId,
            protocolVersion: 1
        }),
    join: (sessionId: string, pairingCode: string) =>
        directorCameraPost<DirectorCameraRoom>(
            'virtual-camera/session/join',
            {
                sessionId,
                pairingCode,
                protocolVersion: 1,
                deviceName: translateGlobal('components.utils.studio.director-camera-api.964f561c')
            },
            null
        ),
    state: (sessionId: string, grant?: string) =>
        directorCameraPost<DirectorCameraRoom>('virtual-camera/session/state', {sessionId}, grant),
    ticket: (sessionId: string, grant?: string) =>
        directorCameraPost<{wsTicket: string; signalingPath: string}>(
            'virtual-camera/session/ticket',
            {sessionId},
            grant
        ),
    negotiate: (room: DirectorCameraRoom) =>
        directorCameraPost<DirectorCameraRoom>('virtual-camera/session/negotiate', {
            sessionId: room.sessionId,
            requestId: createRandomUuid(),
            expectedPeerEpoch: room.peerEpoch
        }),
    action: (room: DirectorCameraRoom, action: string, cameraId?: string) =>
        directorCameraPost<DirectorCameraRoom>('virtual-camera/session/action', {
            sessionId: room.sessionId,
            requestId: createRandomUuid(),
            expectedRoomEpoch: room.roomEpoch,
            expectedStateVersion: room.stateVersion,
            action,
            ...(cameraId ? {cameraId} : {})
        }),
    lease: (room: DirectorCameraRoom) =>
        directorCameraPost<DirectorCameraLease>('virtual-camera/session/lease', {
            sessionId: room.sessionId,
            peerEpoch: room.peerEpoch,
            bindingEpoch: room.bindingEpoch
        }),
    close: (sessionId: string) =>
        directorCameraPost<DirectorCameraRoom>('virtual-camera/session/close', {sessionId}, undefined, true),
    detail: (scope: DirectorScope, sceneId: string) =>
        directorCameraPost<{revision: number; scene: DirectorSceneData}>('scene/detail', {...scope, sceneId}),
    save: (scope: DirectorScope, scene: DirectorSceneData, requestId: string) =>
        directorCameraPost<{revision: number}>('scene/save', {
            ...scope,
            sceneId: scene.id,
            requestId,
            expectedRevision: scene.revision ?? 0,
            name: scene.name.slice(0, 100),
            scene: directorCameraScene(scene)
        })
}

export function directorCameraScene(scene: DirectorSceneData) {
    const camera = (c: DirectorSceneData['camera']) => ({
        position: c.position,
        target: c.target,
        fov: c.fov,
        roll: c.roll ?? 0
    })
    return {
        id: scene.id,
        name: scene.name,
        objects: [],
        modelAssets: [],
        lights: [],
        camera: camera(scene.camera),
        cameraBookmarks: scene.cameraBookmarks?.map((c) => ({
            id: c.id,
            camera: camera(c.camera),
            lens: c.lens,
            locked: c.locked ?? false
        })),
        mainCameraLens: scene.mainCameraLens,
        mainCameraLocked: scene.mainCameraLocked ?? false,
        activeCameraId: scene.activeCameraId,
        timeline: {
            duration: scene.timeline?.duration ?? 10,
            pathClips: (scene.timeline?.pathClips ?? []).flatMap((clip) => {
                const take = clip as typeof clip & {takeId?: string}
                return take.source === 'virtual-camera' && take.takeId
                    ? [
                          {
                              id: take.id,
                              targetKind: take.targetKind,
                              targetId: take.targetId,
                              source: take.source,
                              takeId: take.takeId,
                              sessionId: take.sessionId,
                              start: take.start,
                              end: take.end
                          }
                      ]
                    : []
            })
        },
        updatedAt: scene.updatedAt
    }
}

export function directorCameraErrorText(error: unknown) {
    const e = error as DirectorCameraError
    const key = (
        {
            INVALID_PAIRING: 'components.utils.studio.director-camera-api.98be3a76',
            INVALID_GRANT: 'components.utils.studio.director-camera-api.4a99ac09',
            GUEST_FULL: 'components.utils.studio.director-camera-api.527f6d59',
            CAPACITY_REACHED: 'components.utils.studio.director-camera-api.c23d2737',
            PEER_OFFLINE: 'components.utils.studio.director-camera-api.3d62646e',
            SESSION_EXPIRED: 'components.utils.studio.director-camera-api.466e2eab',
            SESSION_UNAVAILABLE: 'components.utils.studio.director-camera-api.3718105a',
            NETWORK_POLICY_REJECTED: 'components.utils.studio.director-camera-api.3bb1ba27',
            RTC_NEGOTIATION_FAILED: 'components.utils.studio.director-camera-api.86c46f76',
            VIDEO_NOT_READY: 'components.utils.studio.director-camera-api.921dc044',
            CAMERA_BUSY: 'components.utils.studio.director-camera-api.d035ccfb',
            FEATURE_DISABLED: 'components.utils.studio.director-camera-api.6d5ede51',
            RESOURCE_UNAVAILABLE: 'components.utils.studio.director-camera-api.d6eaa681',
            STALE_STATE: 'components.utils.studio.director-camera-api.7a428a1a',
            FENCE_EXPIRED: 'components.utils.studio.director-camera-api.a20042ca'
        } as Record<string, string>
    )[e?.code ?? '']
    return key
        ? translateGlobal(key)
        : (e?.message ?? translateGlobal('components.utils.studio.director-camera-api.343244d8'))
}
