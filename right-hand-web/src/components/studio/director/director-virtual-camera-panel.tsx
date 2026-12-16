'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useRef, useState} from 'react'
import {CameraOutlined, CaretRightOutlined, QuestionCircleOutlined, ReloadOutlined} from '@ant-design/icons'
import {Alert, App, Button, Image, InputNumber, Select, Space} from 'antd'
import QRCode from 'qrcode'
import type {DirectorSceneData} from '@/types'
import {useDirectorPlaybackStore} from './director-playback-store'
import {isDirectorCameraLocked, resolveDirectorCamera} from './director-camera-state'
import {DirectorPathTransformFields} from './director-path-transform-fields'
import {
    addDirectorPresetToScene,
    type DirectorPathDrawMode,
    startDirectorCameraPathDrawing,
    updateDirectorCameraClip
} from './director-motion-panel-state'
import type {DirectorCameraMovePreset} from '@/utils/studio/director-path-presets'
import type {DirectorViewportHandle} from './director-viewport'
import {DirectorPrevizRenderer} from './director-previz-renderer'
import type {DirectorCameraVideoSource} from '@/utils/studio/director-rtc-session'
import {createDirectorPreviewFrameClock} from '@/utils/studio/director-preview-frame-clock'
import {useVirtualCameraHost} from '@/hooks/studio/use-virtual-camera-host'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

const PRESET_DEFINITIONS: Array<{value: DirectorCameraMovePreset; labelKey: string}> = [
    {value: 'orbit', labelKey: 'components.studio.director.director.virtual.camera.panel.d6076d84'},
    {value: 'half-orbit', labelKey: 'components.studio.director.director.virtual.camera.panel.3fbff544'},
    {value: 'dolly-in', labelKey: 'components.studio.director.director.virtual.camera.panel.62cad4ed'},
    {value: 'dolly-out', labelKey: 'components.studio.director.director.virtual.camera.panel.b18d31d5'},
    {value: 'crane', labelKey: 'components.studio.director.director.virtual.camera.panel.80426a6e'},
    {value: 'truck', labelKey: 'components.studio.director.director.virtual.camera.panel.7cf6d385'},
    {value: 'spiral', labelKey: 'components.studio.director.director.virtual.camera.panel.24a5455c'}
]

const DRAW_MODE_DEFINITIONS: Array<{value: DirectorPathDrawMode; labelKey: string}> = [
    {value: 'stroke', labelKey: 'components.studio.director.director.virtual.camera.panel.e5b4170a'},
    {value: 'circle', labelKey: 'components.studio.director.director.virtual.camera.panel.ddf02b95'},
    {value: 'line', labelKey: 'components.studio.director.director.virtual.camera.panel.71afc10c'},
    {value: 'rect', labelKey: 'components.studio.director.director.virtual.camera.panel.21f3f679'},
    {value: 'pen', labelKey: 'components.studio.director.director.virtual.camera.panel.50cbedce'}
]

export function DirectorVirtualCameraPanel({
    scene,
    cameraId,
    onChange,
    onPreviewChange,
    getLiveScene,
    onSelect,
    beforePair,
    workspaceId,
    viewport
}: {
    scene: DirectorSceneData
    cameraId: string
    onChange: (scene: DirectorSceneData) => void
    onPreviewChange: (scene: DirectorSceneData, cameraId: string) => void
    getLiveScene?: () => DirectorSceneData
    onSelect: (cameraId: string) => void
    beforePair?: () => Promise<void>
    workspaceId: string
    viewport?: React.RefObject<DirectorViewportHandle | null>
}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const presets = useMemo(
        () =>
            PRESET_DEFINITIONS.map((item) => ({
                value: item.value,
                label: translate(item.labelKey)
            })),
        [translate]
    )
    const drawModes = useMemo(
        () =>
            DRAW_MODE_DEFINITIONS.map((item) => ({
                value: item.value,
                label: translate(item.labelKey)
            })),
        [translate]
    )
    const [video, setVideo] = useState<DirectorCameraVideoSource | null>(null)
    const [previewError, setPreviewError] = useState('')
    const latest = useRef({scene, cameraId, getLiveScene})
    useEffect(() => {
        if (!viewport) return
        let renderer: DirectorPrevizRenderer
        try {
            renderer = new DirectorPrevizRenderer()
            renderer.resize(960, 540)
            setPreviewError('')
        } catch {
            setPreviewError(translate('components.studio.director.director.virtual.camera.panel.7a5cb036'))
            return
        }
        const listeners = new Set<() => void>()
        let frame = 0
        const frameDue = createDirectorPreviewFrameClock()
        const tick = (now: number) => {
            frame = 0
            if (!listeners.size) return
            if (!document.hidden && frameDue(now)) {
                const runtime = viewport.current?.getRuntime()
                const current = latest.current
                const scene = current.getLiveScene?.() ?? current.scene
                const camera = resolveDirectorCamera(scene, current.cameraId)
                if (runtime && camera) {
                    renderer.syncInteractiveCamera(current.cameraId, camera)
                    renderer.drawInteractive(runtime, scene, useDirectorPlaybackStore.getState().playhead, false)
                    listeners.forEach((listener) => listener())
                }
            }
            frame = requestAnimationFrame(tick)
        }
        setVideo({
            canvas: renderer.previewCanvas,
            subscribeFrames: (listener) => {
                listeners.add(listener)
                if (!frame) frame = requestAnimationFrame(tick)
                return () => {
                    listeners.delete(listener)
                    if (!listeners.size) {
                        cancelAnimationFrame(frame)
                        frame = 0
                    }
                }
            }
        })
        return () => {
            cancelAnimationFrame(frame)
            listeners.clear()
            renderer.dispose()
        }
    }, [viewport])
    const [duration, setDuration] = useState(3)
    const [selectedClipId, setSelectedClipId] = useState<string>()
    const [qrImage, setQrImage] = useState<{url: string; data: string}>()
    const [expiredPairingDeadline, setExpiredPairingDeadline] = useState<number>()
    const locked = isDirectorCameraLocked(scene, cameraId)
    const host = useVirtualCameraHost({
        workspaceId,
        video,
        scene,
        cameraId,
        beforePair,
        getLiveScene,
        onPreviewChange,
        onCommitChange: onChange,
        onCameraRejected: onSelect,
        onError: (text) => message.warning(text)
    })
    const boundCameraId = host.session?.cameraId ?? cameraId
    useEffect(() => {
        latest.current = {scene, cameraId: boundCameraId, getLiveScene}
    }, [scene, boundCameraId, getLiveScene])
    const clips = useMemo(
        () =>
            (scene.timeline?.pathClips ?? []).filter(
                (clip) => clip.targetKind === 'camera' && clip.targetId === cameraId
            ),
        [cameraId, scene.timeline?.pathClips]
    )
    const pairingDeadline = host.connection === 'waiting' ? host.session?.pairingExpiresAtMs : undefined
    const pairingExpired = pairingDeadline !== undefined && pairingDeadline === expiredPairingDeadline
    useEffect(() => {
        if (pairingDeadline === undefined) return
        const timer = window.setTimeout(
            () => setExpiredPairingDeadline(pairingDeadline),
            Math.max(0, pairingDeadline - Date.now())
        )
        return () => window.clearTimeout(timer)
    }, [pairingDeadline])
    const selectedClip = clips.find((clip) => clip.id === selectedClipId)

    useEffect(() => {
        if (selectedClipId && clips.some((clip) => clip.id === selectedClipId)) return
        setSelectedClipId(clips.at(-1)?.id)
    }, [clips, selectedClipId])

    useEffect(() => {
        let disposed = false
        if (!host.qrUrl || host.connection !== 'waiting') return
        const url = host.qrUrl
        void QRCode.toDataURL(url, {width: 196, margin: 1, color: {dark: '#111820', light: '#ffffff'}})
            .then((value) => {
                if (!disposed) setQrImage({url, data: value})
            })
            .catch(() => {
                if (!disposed) setQrImage(undefined)
            })
        return () => {
            disposed = true
        }
    }, [host.connection, host.qrUrl])

    const runPreset = (value: string) => {
        const [mode, preset] = value.split(':') as ['replace' | 'append', DirectorCameraMovePreset]
        try {
            const next = addDirectorPresetToScene(
                scene,
                cameraId,
                preset,
                mode,
                duration,
                useDirectorPlaybackStore.getState().playhead
            )
            onChange(next)
            setSelectedClipId(next.timeline?.pathClips?.filter((clip) => clip.targetId === cameraId).at(-1)?.id)
        } catch (error) {
            message.warning((error as Error).message)
        }
    }

    const recordLabel = host.recording
        ? translate('components.studio.director.director.virtual.camera.panel.20428921')
        : host.recordingStatus === 'error' && host.recordingTake
          ? translate('components.studio.director.director.virtual.camera.panel.9c65a408')
          : translate('components.studio.director.director.virtual.camera.panel.923a8121')
    const recordDisabled =
        host.connection !== 'connected' ||
        locked ||
        host.recordingBusy ||
        (!host.recording && !!host.recordingStartBlockedReason)
    const recordHint = host.recordingBusy
        ? translate('components.studio.director.director.virtual.camera.panel.edf2aed1')
        : host.recording
          ? translate('components.studio.director.director.virtual.camera.panel.a326f773')
          : locked
            ? translate('components.studio.director.director.virtual.camera.panel.a21ff1e9')
            : host.recordingStartBlockedReason ||
              translate('components.studio.director.director.virtual.camera.panel.7aad05dd')
    const pairLabel =
        host.connection === 'error'
            ? translate('components.studio.director.director.virtual.camera.panel.29a37e32')
            : host.session?.guestOnline
              ? translate('components.studio.director.director.virtual.camera.panel.27f04dfe')
              : translate('components.studio.director.director.virtual.camera.panel.95744545')
    const pairBlockedReason =
        previewError ||
        (host.recording || host.recordingBusy
            ? translate('components.studio.director.director.virtual.camera.panel.9af4cb31')
            : host.connection === 'creating'
              ? translate('components.studio.director.director.virtual.camera.panel.1dd2052e')
              : '')
    const pairHint =
        pairBlockedReason ||
        (host.session?.guestOnline
            ? translate('components.studio.director.director.virtual.camera.panel.f6bab255')
            : translate('components.studio.director.director.virtual.camera.panel.126ffaa5'))
    const recordStatus =
        host.recordingStatus === 'starting'
            ? translate('components.studio.director.director.virtual.camera.panel.fd5aba29')
            : host.recordingStatus === 'saving'
              ? translate('components.studio.director.director.virtual.camera.panel.b57bb689')
              : host.recordingTake && host.recordingStatus === 'recording'
                ? translate('components.studio.director.director.virtual.camera.panel.8ad4b922', {
                      p0: host.recordingTake.frameCount ?? ''
                  })
                : ''
    const savedTakes = host.recordingDrafts.filter((take) => take.state !== 'DISCARDED')

    return (
        <div className="director-inspector__scroll director-motion-panel">
            <section
                className="director-control-section director-control-section--flat director-virtual-camera"
                aria-label={translate('components.studio.director.director.virtual.camera.panel.09e5d2e9')}
            >
                <div className="director-section-title">
                    <span className="director-virtual-camera__heading">
                        <strong>
                            {translate('components.studio.director.director.virtual.camera.panel.09e5d2e9')}
                        </strong>
                        <StudioCanvasTooltip
                            title={translate('components.studio.director.director.virtual.camera.panel.eeb41605')}
                        >
                            <button
                                type="button"
                                className="director-virtual-camera__help"
                                aria-label={translate(
                                    'components.studio.director.director.virtual.camera.panel.c4ae179a'
                                )}
                            >
                                <QuestionCircleOutlined />
                            </button>
                        </StudioCanvasTooltip>
                    </span>
                    <span
                        className={`director-virtual-camera__status${host.connection === 'connected' ? ' is-connected' : ''}`}
                    >
                        <i />
                        {previewError
                            ? translate('components.studio.director.director.virtual.camera.panel.52d65d88')
                            : host.connection === 'connected'
                              ? translate('components.studio.director.director.virtual.camera.panel.1c4b83b8')
                              : host.connection === 'creating'
                                ? translate('components.studio.director.director.virtual.camera.panel.69744a48')
                                : host.connection === 'error'
                                  ? translate('components.studio.director.director.virtual.camera.panel.86658ddb')
                                  : translate('components.studio.director.director.virtual.camera.panel.fbb682b7')}
                    </span>
                </div>
                {host.connection === 'connected' ? (
                    <div role="status" className="director-virtual-camera__connected">
                        {translate('components.studio.director.director.virtual.camera.panel.26f70633')}
                    </div>
                ) : host.connection === 'waiting' &&
                  !host.session?.guestOnline &&
                  !pairingExpired &&
                  host.qrUrl &&
                  qrImage?.url === host.qrUrl ? (
                    <div className="director-virtual-camera__qr">
                        <Image
                            preview={false}
                            src={qrImage.data}
                            alt={translate('components.studio.director.director.virtual.camera.panel.4b30479f')}
                        />
                    </div>
                ) : (
                    <div role="status" className="director-virtual-camera__connected">
                        {previewError ||
                            (host.connection === 'error'
                                ? host.connectionError ||
                                  translate('components.studio.director.director.virtual.camera.panel.d1050120')
                                : host.connection === 'creating'
                                  ? translate('components.studio.director.director.virtual.camera.panel.5d364ec1')
                                  : host.session?.guestOnline
                                    ? translate('components.studio.director.director.virtual.camera.panel.9fff7c79')
                                    : pairingExpired
                                      ? translate('components.studio.director.director.virtual.camera.panel.b6ff0afd')
                                      : !host.session?.pairingCode
                                        ? translate('components.studio.director.director.virtual.camera.panel.e81d3e18')
                                        : !host.qrUrl
                                          ? translate(
                                                'components.studio.director.director.virtual.camera.panel.6b10ae9e'
                                            )
                                          : translate(
                                                'components.studio.director.director.virtual.camera.panel.3c2f7fca'
                                            ))}
                    </div>
                )}
                <div className="director-virtual-camera__actions">
                    <StudioCanvasTooltip title={recordHint}>
                        <span tabIndex={recordDisabled ? 0 : undefined}>
                            <Button
                                size="small"
                                icon={<CameraOutlined />}
                                danger={host.recording}
                                loading={host.recordingBusy}
                                disabled={recordDisabled}
                                onClick={host.toggleRecording}
                            >
                                {recordLabel}
                            </Button>
                        </span>
                    </StudioCanvasTooltip>
                    <StudioCanvasTooltip title={pairHint}>
                        <span tabIndex={pairBlockedReason ? 0 : undefined}>
                            <Button
                                size="small"
                                icon={<ReloadOutlined />}
                                loading={host.refreshing}
                                disabled={!!pairBlockedReason}
                                onClick={host.refreshQr}
                            >
                                {pairLabel}
                            </Button>
                        </span>
                    </StudioCanvasTooltip>
                </div>
                {recordStatus && (
                    <div role="status" className="director-virtual-camera__record-status">
                        {recordStatus}
                    </div>
                )}
                {host.recordingError && <Alert type="warning" showIcon message={host.recordingError} />}
                <details className="director-virtual-camera__history">
                    <summary>
                        <CaretRightOutlined aria-hidden />
                        {translate('components.studio.director.director.virtual.camera.panel.8d078511')}
                        {savedTakes.length > 0 && <span>{savedTakes.length}</span>}
                    </summary>
                    <div className="director-virtual-camera__history-tools">
                        <StudioCanvasTooltip
                            title={translate('components.studio.director.director.virtual.camera.panel.c07ecd8c')}
                        >
                            <button
                                type="button"
                                className="director-virtual-camera__help"
                                aria-label={translate(
                                    'components.studio.director.director.virtual.camera.panel.58b847d8'
                                )}
                            >
                                <QuestionCircleOutlined />
                            </button>
                        </StudioCanvasTooltip>
                        <Button
                            size="small"
                            type="text"
                            loading={host.recordingsLoading}
                            disabled={host.recordingBusy}
                            onClick={() => void host.refreshRecordings()}
                        >
                            {translate('components.studio.director.director.virtual.camera.panel.97689c85')}
                        </Button>
                    </div>
                    {savedTakes.map((take) => (
                        <div key={take.takeId} className="director-virtual-camera__take">
                            <div>
                                {translate('components.studio.director.director.virtual.camera.panel.afe845de', {
                                    p0: (take.durationMs / 1000).toFixed(1) ?? '',
                                    p1: take.frameCount ?? '',
                                    p2:
                                        (take.state === 'APPLIED'
                                            ? translate(
                                                  'components.studio.director.director.virtual.camera.panel.47106df5'
                                              )
                                            : take.state === 'READY'
                                              ? translate(
                                                    'components.studio.director.director.virtual.camera.panel.9dba6d3e'
                                                )
                                              : translate(
                                                    'components.studio.director.director.virtual.camera.panel.cbd1fae9'
                                                )) ?? '',
                                    p3:
                                        (take.recovered
                                            ? translate(
                                                  'components.studio.director.director.virtual.camera.panel.86f2a44a'
                                              )
                                            : '') ?? ''
                                })}
                            </div>
                            <Space wrap>
                                <StudioCanvasTooltip
                                    title={
                                        take.state !== 'APPLIED' && host.connection !== 'connected'
                                            ? translate(
                                                  'components.studio.director.director.virtual.camera.panel.8eaacc8a'
                                              )
                                            : undefined
                                    }
                                >
                                    <span>
                                        <Button
                                            size="small"
                                            disabled={
                                                host.recordingBusy ||
                                                host.recording ||
                                                (take.state !== 'APPLIED' && host.connection !== 'connected')
                                            }
                                            onClick={() => host.recoverRecording(take)}
                                        >
                                            {take.state === 'APPLIED'
                                                ? translate(
                                                      'components.studio.director.director.virtual.camera.panel.4b57a5a6'
                                                  )
                                                : translate(
                                                      'components.studio.director.director.virtual.camera.panel.14d76217'
                                                  )}
                                        </Button>
                                    </span>
                                </StudioCanvasTooltip>
                                {take.state !== 'APPLIED' && (
                                    <Button
                                        danger
                                        size="small"
                                        disabled={host.recordingBusy || host.recording}
                                        onClick={() => host.discardRecording(take)}
                                    >
                                        {translate('components.studio.director.director.virtual.camera.panel.304dfea9')}
                                    </Button>
                                )}
                            </Space>
                        </div>
                    ))}
                    {!savedTakes.length && !host.recordingsLoading && (
                        <p className="director-virtual-camera__record-status">
                            {translate('components.studio.director.director.virtual.camera.panel.8c25904e')}
                        </p>
                    )}
                    {host.recordingCursor && (
                        <Button
                            size="small"
                            loading={host.recordingsLoading}
                            onClick={() => void host.refreshRecordings(host.recordingCursor!)}
                        >
                            {translate('components.studio.director.director.virtual.camera.panel.4e8e2761')}
                        </Button>
                    )}
                </details>
            </section>

            <section
                className={`director-control-section director-control-section--flat${locked ? ' is-locked' : ''}`}
                aria-label={translate('components.studio.director.director.virtual.camera.panel.fb9daa15')}
            >
                <div className="director-section-title">
                    <strong>{translate('components.studio.director.director.virtual.camera.panel.fb9daa15')}</strong>
                </div>
                <label className="director-field">
                    <span>{translate('components.studio.director.director.virtual.camera.panel.89508d9b')}</span>
                    <Space.Compact>
                        <InputNumber
                            size="small"
                            min={0.2}
                            step={0.1}
                            value={duration}
                            disabled={locked}
                            onChange={(value) => value !== null && setDuration(Math.max(0.2, value))}
                        />
                        <span className="director-field-unit">
                            {translate('components.studio.director.director.virtual.camera.panel.5de8eb9e')}
                        </span>
                    </Space.Compact>
                </label>
                <Select<string>
                    aria-label={translate('components.studio.director.director.virtual.camera.panel.03a85448')}
                    placeholder={translate('components.studio.director.director.virtual.camera.panel.cd4eeecc')}
                    disabled={locked}
                    value={null}
                    onChange={runPreset}
                    options={[
                        {
                            label: translate('components.studio.director.director.virtual.camera.panel.a7c77784'),
                            options: presets.map((item) => ({value: `replace:${item.value}`, label: item.label}))
                        },
                        {
                            label: translate('components.studio.director.director.virtual.camera.panel.2f729115'),
                            options: presets.map((item) => ({value: `append:${item.value}`, label: item.label}))
                        }
                    ]}
                />
            </section>

            <section
                className={`director-control-section director-control-section--flat${locked ? ' is-locked' : ''}`}
                aria-label={translate('components.studio.director.director.virtual.camera.panel.269d32e1')}
            >
                <div className="director-section-title">
                    <strong>{translate('components.studio.director.director.virtual.camera.panel.269d32e1')}</strong>
                </div>
                <Select<DirectorPathDrawMode>
                    aria-label={translate('components.studio.director.director.virtual.camera.panel.b9f41c47')}
                    placeholder={translate('components.studio.director.director.virtual.camera.panel.d484d479')}
                    disabled={locked}
                    value={null}
                    options={drawModes}
                    onChange={(mode) => {
                        try {
                            onChange(startDirectorCameraPathDrawing(scene, cameraId, mode))
                        } catch (error) {
                            message.warning((error as Error).message)
                        }
                    }}
                />
            </section>

            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.virtual.camera.panel.e70a6246')}
            >
                <div className="director-section-title">
                    <strong>{translate('components.studio.director.director.virtual.camera.panel.2a5b44ce')}</strong>
                </div>
                <Select
                    aria-label={translate('components.studio.director.director.virtual.camera.panel.e70a6246')}
                    placeholder={translate('components.studio.director.director.virtual.camera.panel.d0904f54')}
                    value={selectedClipId}
                    options={clips.map((clip, index) => ({
                        value: clip.id,
                        label: translate('components.studio.director.director.virtual.camera.panel.a20f94e0', {
                            p0: index + 1,
                            p1: clip.preset
                                ? presets.find((item) => item.value === clip.preset)?.label
                                : translate('components.studio.director.director.virtual.camera.panel.ad316aaf'),
                            p2: clip.start.toFixed(1),
                            p3: clip.end.toFixed(1)
                        })
                    }))}
                    onChange={setSelectedClipId}
                />
            </section>

            <DirectorPathTransformFields
                clip={selectedClip}
                disabled={locked}
                onChange={(clip) => {
                    try {
                        onChange(updateDirectorCameraClip(scene, clip))
                    } catch (error) {
                        message.warning((error as Error).message)
                    }
                }}
            />
        </div>
    )
}
