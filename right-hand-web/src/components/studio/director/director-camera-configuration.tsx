'use client'

import {useTranslation} from '@/locales'
import {Button, InputNumber, Select, Slider} from 'antd'
import {RotateLeftOutlined} from '@ant-design/icons'
import type {
    DirectorCamera,
    DirectorCameraBodyId,
    DirectorLensSeriesId,
    DirectorLensSpec,
    DirectorObject,
    DirectorSensorFormat
} from '@/types'
import {
    changeDirectorCameraBody,
    changeDirectorLensSeries,
    changeDirectorSensorFormat,
    DIRECTOR_CAMERA_BODIES,
    DIRECTOR_LENS_SERIES,
    DIRECTOR_SENSOR_FORMATS,
    findDirectorCameraBody,
    findDirectorLensSeries,
    normalizeDirectorLensSpec
} from '@/utils/studio/director-camera-catalog'
import {
    resolveDirectorAimTarget,
    resolveDirectorCameraOrientation,
    updateDirectorCameraOrientation
} from '@/utils/studio/director-camera-pose'
import {directorLensFov} from '@/utils/studio/director-lens'
import {useDirectorCameraPreviewStore} from './director-camera-preview-store'

export interface DirectorCameraConfigurationValue {
    camera: DirectorCamera
    lens: DirectorLensSpec
    aimObjectId?: string
}

const CAMERA_MOTION_HINT_KEY = 'components.studio.director.director.camera.configuration.92e546eb'
const APERTURE_LABEL_PREFIX = 'f/'

export function DirectorCameraConfiguration({
    value,
    objects,
    aspect,
    disabled = false,
    showTitle = true,
    motionPreview,
    onChange
}: {
    value: DirectorCameraConfigurationValue
    objects: DirectorObject[]
    aspect: number
    disabled?: boolean
    showTitle?: boolean
    motionPreview?: {sceneId: string; cameraId: string}
    onChange: (value: DirectorCameraConfigurationValue) => void
}) {
    const translate = useTranslation()
    const lens = normalizeDirectorLensSpec(value.lens)
    const body = findDirectorCameraBody(lens.cameraBody)
    const series = findDirectorLensSeries(lens.lensSeries)
    const orientation = resolveDirectorCameraOrientation(value.camera)
    const sensorOptions = DIRECTOR_SENSOR_FORMATS.filter((item) => body.sensorFormats.includes(item.id)).map(
        (item) => ({
            value: item.id,
            label: translate('components.studio.director.director.camera.configuration.7c266750', {
                p0: item.label,
                p1: item.sensorWidthMm
            })
        })
    )
    const focalLengths = series.focalLengths.includes(lens.focalLengthMm)
        ? series.focalLengths
        : [lens.focalLengthMm, ...series.focalLengths]

    const commitLens = (nextLens: DirectorLensSpec) => {
        const normalized = normalizeDirectorLensSpec(nextLens)
        onChange({
            ...value,
            lens: normalized,
            camera: {...value.camera, fov: directorLensFov(normalized, aspect)}
        })
    }
    const patchPosition = (index: number, next: number | null) => {
        if (next === null) return
        const position = [...value.camera.position] as DirectorCamera['position']
        position[index] = next
        onChange({...value, aimObjectId: undefined, camera: {...value.camera, position}})
    }
    const patchOrientation = (key: 'yaw' | 'pitch' | 'roll', next: number | null) => {
        if (next === null) return
        onChange({
            ...value,
            aimObjectId: undefined,
            camera: updateDirectorCameraOrientation(value.camera, {[key]: next})
        })
    }
    const selectAim = (id?: string) => {
        const object = objects.find((item) => item.id === id)
        onChange({
            ...value,
            aimObjectId: object?.id,
            camera: object ? {...value.camera, target: resolveDirectorAimTarget(object)} : value.camera
        })
    }

    return (
        <div className={`director-camera-config${disabled ? ' is-locked' : ''}`}>
            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.camera.configuration.76a012e3')}
            >
                <div className="director-section-title">
                    <div className="director-camera-config__heading">
                        {showTitle ? (
                            <strong>
                                {translate('components.studio.director.director.camera.configuration.76a012e3')}
                            </strong>
                        ) : null}
                        <span>{translate('components.studio.director.director.camera.configuration.00d7dcb7')}</span>
                    </div>
                    <em className="director-camera-config__fov">FOV {value.camera.fov.toFixed(1)}°</em>
                </div>

                <div
                    className="director-camera-config__grid"
                    role="group"
                    aria-label={translate('components.studio.director.director.camera.configuration.dc00994f')}
                >
                    <label className="director-camera-config__cell">
                        <span>{translate('components.studio.director.director.camera.configuration.aff2006a')}</span>
                        <Select
                            aria-label={translate('components.studio.director.director.camera.configuration.aff2006a')}
                            size="small"
                            disabled={disabled}
                            value={lens.cameraBody ?? 'digital-cinema'}
                            options={DIRECTOR_CAMERA_BODIES.map((item) => ({value: item.id, label: item.label}))}
                            onChange={(id) => commitLens(changeDirectorCameraBody(lens, id as DirectorCameraBodyId))}
                        />
                    </label>
                    <label className="director-camera-config__cell">
                        <span>{translate('components.studio.director.director.camera.configuration.0e23ccf2')}</span>
                        <Select
                            aria-label={translate('components.studio.director.director.camera.configuration.0e23ccf2')}
                            size="small"
                            disabled={disabled}
                            value={lens.lensSeries ?? 'cine-prime'}
                            options={DIRECTOR_LENS_SERIES.map((item) => ({value: item.id, label: item.label}))}
                            onChange={(id) => commitLens(changeDirectorLensSeries(lens, id as DirectorLensSeriesId))}
                        />
                    </label>
                    <label className="director-camera-config__cell">
                        <span>{translate('components.studio.director.director.camera.configuration.14b4f7f1')}</span>
                        <Select
                            aria-label={translate('components.studio.director.director.camera.configuration.14b4f7f1')}
                            size="small"
                            disabled={disabled}
                            value={lens.focalLengthMm}
                            options={focalLengths.map((item, index) => ({
                                value: item,
                                label:
                                    index === 0 && !series.focalLengths.includes(item)
                                        ? translate(
                                              'components.studio.director.director.camera.configuration.251b9d89',
                                              {p0: item}
                                          )
                                        : `${item}mm`
                            }))}
                            onChange={(focalLengthMm) => commitLens({...lens, focalLengthMm: Number(focalLengthMm)})}
                        />
                    </label>
                    <label className="director-camera-config__cell">
                        <span>{translate('components.studio.director.director.camera.configuration.6beea392')}</span>
                        <Select
                            aria-label={translate('components.studio.director.director.camera.configuration.6beea392')}
                            size="small"
                            disabled={disabled}
                            value={lens.apertureF ?? series.defaultAperture}
                            options={series.apertures.map((item) => ({
                                value: item,
                                label: `${APERTURE_LABEL_PREFIX}${item}`
                            }))}
                            onChange={(apertureF) => commitLens({...lens, apertureF: Number(apertureF)})}
                        />
                    </label>
                </div>

                <label className="director-field">
                    <span>{translate('components.studio.director.director.camera.configuration.a7ca6953')}</span>
                    <Select
                        aria-label={translate('components.studio.director.director.camera.configuration.a7ca6953')}
                        size="small"
                        disabled={disabled}
                        value={lens.bodyName}
                        options={sensorOptions}
                        onChange={(id) => commitLens(changeDirectorSensorFormat(lens, id as DirectorSensorFormat))}
                    />
                </label>

                <dl className="director-camera-config__specs">
                    <div>
                        <dt>{translate('components.studio.director.director.camera.configuration.483f4cb2')}</dt>
                        <dd>{body.maxResolution}</dd>
                    </div>
                    <div>
                        <dt>{translate('components.studio.director.director.camera.configuration.11f59408')}</dt>
                        <dd>{body.frameRate}</dd>
                    </div>
                    <div>
                        <dt>{translate('components.studio.director.director.camera.configuration.75122e4c')}</dt>
                        <dd>{body.nativeIso}</dd>
                    </div>
                    <div>
                        <dt>{translate('components.studio.director.director.camera.configuration.3deccda0')}</dt>
                        <dd>{body.mount}</dd>
                    </div>
                    <p>
                        {translate('components.studio.director.director.camera.configuration.475e8654', {
                            p0: body.summary,
                            p1: series.summary
                        })}
                    </p>
                </dl>
            </section>

            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.camera.configuration.bde6801b')}
            >
                <div className="director-section-title">
                    <div className="director-camera-config__heading">
                        <strong>
                            {translate('components.studio.director.director.camera.configuration.bde6801b')}
                        </strong>
                        <span>{translate('components.studio.director.director.camera.configuration.b41b5017')}</span>
                    </div>
                    <span className="director-camera-config__unit">
                        {translate('components.studio.director.director.camera.configuration.16cd4805')}
                    </span>
                </div>

                <div
                    className="director-vector-control"
                    aria-label={translate('components.studio.director.director.camera.configuration.fdad978f')}
                >
                    <span>{translate('components.studio.director.director.camera.configuration.fdad978f')}</span>
                    {(['X', 'Y', 'Z'] as const).map((axis, index) => (
                        <label key={axis}>
                            {axis}
                            <InputNumber
                                size="small"
                                step={0.1}
                                precision={2}
                                aria-label={translate(
                                    'components.studio.director.director.camera.configuration.4d56b600',
                                    {p0: axis ?? ''}
                                )}
                                value={value.camera.position[index]}
                                disabled={disabled}
                                onChange={(next) => patchPosition(index, next)}
                            />
                        </label>
                    ))}
                </div>

                <OrientationControl
                    label={translate('components.studio.director.director.camera.configuration.03f2332c')}
                    value={orientation.yaw}
                    min={-180}
                    max={180}
                    disabled={disabled}
                    onChange={(next) => patchOrientation('yaw', next)}
                />
                <OrientationControl
                    label={translate('components.studio.director.director.camera.configuration.57672efd')}
                    value={orientation.pitch}
                    min={-89}
                    max={89}
                    disabled={disabled}
                    onChange={(next) => patchOrientation('pitch', next)}
                />
                <OrientationControl
                    label={translate('components.studio.director.director.camera.configuration.fd8ad13d')}
                    value={orientation.roll}
                    min={-180}
                    max={180}
                    disabled={disabled}
                    onChange={(next) => patchOrientation('roll', next)}
                />

                <label className="director-field">
                    <span>{translate('components.studio.director.director.camera.configuration.4a0fa9b3')}</span>
                    <Select
                        aria-label={translate('components.studio.director.director.camera.configuration.37cffd3c')}
                        size="small"
                        allowClear
                        placeholder={translate('components.studio.director.director.camera.configuration.d97b355d')}
                        disabled={disabled}
                        value={value.aimObjectId}
                        options={objects.map((item) => ({value: item.id, label: item.name}))}
                        onChange={selectAim}
                    />
                </label>

                <p className="director-field__hint">
                    {motionPreview ? <CameraMotionHint {...motionPreview} /> : translate(CAMERA_MOTION_HINT_KEY)}
                </p>
            </section>
        </div>
    )
}

function CameraMotionHint({sceneId, cameraId}: {sceneId: string; cameraId: string}) {
    const translate = useTranslation()
    const camera = useDirectorCameraPreviewStore((state) =>
        state.sceneId === sceneId && state.cameraId === cameraId ? state.camera : null
    )
    if (!camera) return translate(CAMERA_MOTION_HINT_KEY)
    const {yaw, pitch} = resolveDirectorCameraOrientation(camera)
    return translate('components.studio.director.director.camera.configuration.e7b3d8f8', {
        p0: yaw.toFixed(0) ?? '',
        p1: pitch.toFixed(0) ?? '',
        p2: camera.fov.toFixed(1) ?? ''
    })
}

function OrientationControl({
    label,
    value,
    min,
    max,
    disabled,
    onChange
}: {
    label: string
    value: number
    min: number
    max: number
    disabled: boolean
    onChange: (value: number | null) => void
}) {
    const translate = useTranslation()
    return (
        <div className="director-camera-config__orient">
            <span>{label}</span>
            <Button
                type="text"
                size="small"
                aria-label={translate('components.studio.director.director.camera.configuration.d46244ad', {
                    p0: label ?? ''
                })}
                icon={<RotateLeftOutlined />}
                disabled={disabled || value === 0}
                onClick={() => onChange(0)}
            />
            <Slider
                className="director-camera-config__slider"
                min={min}
                max={max}
                step={0.1}
                value={value}
                disabled={disabled}
                onChange={onChange}
            />
            <InputNumber
                size="small"
                min={min}
                max={max}
                step={0.1}
                precision={1}
                value={value}
                disabled={disabled}
                onChange={onChange}
            />
        </div>
    )
}
