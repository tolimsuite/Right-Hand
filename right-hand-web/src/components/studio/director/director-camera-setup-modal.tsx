'use client'

import {useTranslation} from '@/locales'
import {type RefObject, useEffect, useRef, useState} from 'react'
import {Button, Input, Modal} from 'antd'
import {CameraOutlined, CheckOutlined} from '@ant-design/icons'
import type {DirectorCamera, DirectorSceneData} from '@/types'
import {resolveDirectorAspectRatio} from '@/utils/studio/director-scene'
import {
    createDirectorLensSpecForCamera,
    directorLensFov,
    syncDirectorLensToCameraFov
} from '@/utils/studio/director-lens'
import {useDirectorPlaybackStore} from './director-playback-store'
import {DirectorCameraConfiguration, type DirectorCameraConfigurationValue} from './director-camera-configuration'
import {createDirectorPreviewFrameClock} from '@/utils/studio/director-preview-frame-clock'
import {DirectorPrevizRenderer} from './director-previz-renderer'
import type {DirectorViewportHandle} from './director-viewport'
import {DIRECTOR_CAMERA_PRESET_LABEL_KEYS} from '@/utils/studio/director-label-keys'
import {DIRECTOR_CURRENT_VIEW_PRESET_ID} from '@/utils/studio/director-compatibility'

export interface DirectorCameraSetupRequest {
    key: number
    preset: string
    camera: DirectorCamera
}

export interface DirectorCameraSetupResult extends DirectorCameraConfigurationValue {
    name: string
    preset: string
}

export function DirectorCameraSetupModal({
    request,
    scene,
    viewport,
    onCancel,
    onCreate
}: {
    request: DirectorCameraSetupRequest
    scene: DirectorSceneData
    viewport: RefObject<DirectorViewportHandle | null>
    onCancel: () => void
    onCreate: (result: DirectorCameraSetupResult) => void
}) {
    const translate = useTranslation()
    const [host, setHost] = useState<HTMLDivElement | null>(null)
    const sceneRef = useRef(scene)
    const draftRef = useRef<DirectorCameraConfigurationValue | null>(null)
    const aspect = resolveDirectorAspectRatio(scene.aspectRatio) ?? 16 / 9
    const initialLens = createDirectorLensSpecForCamera(request.camera, aspect)
    const [name, setName] = useState(() => {
        const nextIndex = (scene.cameraBookmarks?.length ?? 0) + 1
        if (request.preset === DIRECTOR_CURRENT_VIEW_PRESET_ID) {
            return translate('components.studio.director.director.camera.setup.modal.e7847987', {p0: nextIndex})
        }
        const presetLabel = DIRECTOR_CAMERA_PRESET_LABEL_KEYS[request.preset]
            ? translate(DIRECTOR_CAMERA_PRESET_LABEL_KEYS[request.preset])
            : request.preset
        return translate('components.studio.director.director.camera.setup.modal.576b6f2b', {
            p0: presetLabel,
            p1: nextIndex
        })
    })
    const [draft, setDraft] = useState<DirectorCameraConfigurationValue>(() => ({
        camera: {
            ...structuredClone(request.camera),
            fov: directorLensFov(initialLens, aspect),
            roll: request.camera.roll ?? 0
        },
        lens: initialLens
    }))
    const [previewReady, setPreviewReady] = useState(false)
    const [previewError, setPreviewError] = useState('')

    useEffect(() => {
        sceneRef.current = scene
    }, [scene])
    useEffect(() => {
        draftRef.current = draft
    }, [draft])

    useEffect(() => {
        if (!host) return
        let runtimeRenderer: DirectorPrevizRenderer
        let lastUiUpdate = 0
        let readyReported = false
        const applyPreviewCamera = (camera: DirectorCamera, force = false) => {
            const current = draftRef.current
            if (!current) return
            const next = {
                ...current,
                camera,
                lens: syncDirectorLensToCameraFov(current.lens, camera, aspect),
                aimObjectId: undefined
            }
            draftRef.current = next
            const now = performance.now()
            if (force || now - lastUiUpdate >= 1000 / 30) {
                lastUiUpdate = now
                setDraft(next)
            }
        }
        try {
            runtimeRenderer = new DirectorPrevizRenderer({
                onStart: () => useDirectorPlaybackStore.getState().setPlaying(false),
                onCameraChange: (_cameraId, camera) => applyPreviewCamera(camera),
                onEnd: (_cameraId, camera) => applyPreviewCamera(camera, true)
            })
            runtimeRenderer.resize(960, Math.round(960 / aspect))
            runtimeRenderer.setInteractionEnabled(true)
            host.append(runtimeRenderer.previewCanvas)
        } catch (error) {
            setPreviewError(
                error instanceof Error
                    ? error.message
                    : translate('components.studio.director.director.camera.setup.modal.50d45162')
            )
            return
        }
        let animation = 0
        const frameDue = createDirectorPreviewFrameClock()
        let stopped = false
        const tick = (now: number) => {
            const currentDraft = draftRef.current
            const runtime = viewport.current?.getRuntime()
            if (currentDraft && runtime) {
                try {
                    runtimeRenderer.syncInteractiveCamera('camera-draft', currentDraft.camera)
                    const draw = frameDue(now)
                    if (runtimeRenderer.updateInteraction() || draw) {
                        runtimeRenderer.drawInteractive(
                            runtime,
                            sceneRef.current,
                            useDirectorPlaybackStore.getState().playhead,
                            false,
                            true
                        )
                        if (!readyReported) {
                            readyReported = true
                            setPreviewReady(true)
                        }
                    }
                } catch (error) {
                    stopped = true
                    setPreviewError(
                        error instanceof Error
                            ? error.message
                            : translate('components.studio.director.director.camera.setup.modal.26d3bae3')
                    )
                }
            }
            if (!stopped) animation = requestAnimationFrame(tick)
        }
        animation = requestAnimationFrame(tick)
        return () => {
            cancelAnimationFrame(animation)
            runtimeRenderer.previewCanvas.remove()
            runtimeRenderer.dispose()
        }
    }, [aspect, host, viewport])

    const create = () => {
        const cameraName = name.trim()
        if (!cameraName) return
        onCreate({...(draftRef.current ?? draft), name: cameraName, preset: request.preset})
    }

    return (
        <Modal
            open
            centered
            width="min(1080px, calc(100vw - 32px))"
            title={translate('components.studio.director.director.camera.setup.modal.39dd0f23')}
            footer={
                <div className="director-camera-setup__footer">
                    <span>{translate('components.studio.director.director.camera.setup.modal.02c20355')}</span>
                    <div className="director-camera-setup__actions">
                        <Button
                            aria-label={translate('components.studio.director.director.camera.setup.modal.000894d0')}
                            onClick={onCancel}
                        >
                            {translate('components.studio.director.director.camera.setup.modal.000894d0')}
                        </Button>
                        <Button
                            type="primary"
                            icon={<CheckOutlined aria-hidden="true" />}
                            disabled={!name.trim()}
                            onClick={create}
                        >
                            {translate('components.studio.director.director.camera.setup.modal.175b3ce7')}
                        </Button>
                    </div>
                </div>
            }
            className="director-camera-setup-modal"
            styles={{body: {padding: 0}}}
            destroyOnHidden
            mask={{closable: false}}
            onCancel={onCancel}
        >
            <div className="director-camera-setup">
                <section
                    className="director-camera-setup__stage"
                    aria-label={translate('components.studio.director.director.camera.setup.modal.4775583c')}
                >
                    <div className="director-camera-setup__preview">
                        <div ref={setHost} className="director-camera-setup__preview-host" />
                        <div className="director-camera-setup__crosshair" aria-hidden="true">
                            <i />
                            <i />
                        </div>
                        <div className="director-camera-setup__badge">
                            <CameraOutlined />
                            <span>
                                {previewError
                                    ? translate('components.studio.director.director.camera.setup.modal.3b782522')
                                    : previewReady
                                      ? translate('components.studio.director.director.camera.setup.modal.3f502aa1')
                                      : translate('components.studio.director.director.camera.setup.modal.dfae2d1a')}
                            </span>
                        </div>
                        {previewError ? (
                            <div className="director-camera-setup__preview-error">{previewError}</div>
                        ) : null}
                    </div>

                    <div className="director-camera-setup__hint">
                        <div>
                            <strong>
                                {translate('components.studio.director.director.camera.setup.modal.d5cdeb6e')}
                            </strong>
                            <p>{translate('components.studio.director.director.camera.setup.modal.40cc2e8a')}</p>
                        </div>
                        <em>{draft.camera.fov.toFixed(1)}° FOV</em>
                    </div>

                    <label className="director-camera-setup__name">
                        <span>{translate('components.studio.director.director.camera.setup.modal.78c9ee25')}</span>
                        <Input
                            value={name}
                            maxLength={60}
                            placeholder={translate('components.studio.director.director.camera.setup.modal.ca3feaa3')}
                            onChange={(event) => setName(event.target.value)}
                        />
                    </label>
                </section>

                <aside
                    className="director-camera-setup__sidebar"
                    aria-label={translate('components.studio.director.director.camera.setup.modal.342240c5')}
                >
                    <DirectorCameraConfiguration
                        value={draft}
                        objects={scene.objects}
                        aspect={aspect}
                        onChange={setDraft}
                    />
                </aside>
            </div>
        </Modal>
    )
}
