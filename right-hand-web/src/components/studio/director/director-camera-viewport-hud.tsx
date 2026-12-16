'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {DownOutlined, UpOutlined} from '@ant-design/icons'
import type {DirectorSceneData} from '@/types'
import {
    findDirectorCameraBody,
    findDirectorLensSeries,
    findDirectorSensorFormat
} from '@/utils/studio/director-camera-catalog'
import {resolveDirectorCameraLens} from './director-camera-state'
import {useDirectorCameraPreviewStore} from './director-camera-preview-store'

export function DirectorCameraViewportHud({scene, cameraId}: {scene: DirectorSceneData; cameraId: string}) {
    const translate = useTranslation()
    const [collapsed, setCollapsed] = useState(true)
    const previewCamera = useDirectorCameraPreviewStore((state) =>
        state.sceneId === scene.id && state.cameraId === cameraId ? state.camera : null
    )
    const previewLens = useDirectorCameraPreviewStore((state) =>
        state.sceneId === scene.id && state.cameraId === cameraId ? state.lens : null
    )
    const lens = previewLens ?? resolveDirectorCameraLens(scene, cameraId)
    const camera =
        previewCamera ??
        (cameraId === 'main-camera'
            ? scene.camera
            : scene.cameraBookmarks?.find((item) => item.id === cameraId)?.camera)
    if (!camera) return null

    const body = findDirectorCameraBody(lens.cameraBody)
    const series = findDirectorLensSeries(lens.lensSeries)
    const sensor = findDirectorSensorFormat(lens.bodyName)
    const name =
        cameraId === 'main-camera'
            ? translate('components.studio.director.director.camera.viewport.hud.bf595450')
            : (scene.cameraBookmarks?.find((item) => item.id === cameraId)?.name ??
              translate('components.studio.director.director.camera.viewport.hud.4845319e'))
    const aperture = lens.apertureF ?? series.defaultAperture

    return (
        <aside
            className={`director-camera-hud${collapsed ? ' is-collapsed' : ''}`}
            aria-label={translate('components.studio.director.director.camera.viewport.hud.8d9ff9e2', {p0: name ?? ''})}
        >
            <header className="director-camera-hud__head">
                <div className="director-camera-hud__title">
                    <strong>{translate('components.studio.director.director.camera.viewport.hud.06e3bd54')}</strong>
                    {!collapsed ? <span>{name}</span> : null}
                </div>
                {!collapsed ? <em className="director-camera-hud__fov">FOV {camera.fov.toFixed(1)}°</em> : null}
                <button
                    type="button"
                    className="director-monitor__toggle"
                    aria-label={
                        collapsed
                            ? translate('components.studio.director.director.camera.viewport.hud.df17ecc6')
                            : translate('components.studio.director.director.camera.viewport.hud.a4201beb')
                    }
                    aria-expanded={!collapsed}
                    onClick={() => setCollapsed((value) => !value)}
                >
                    {collapsed ? <DownOutlined /> : <UpOutlined />}
                </button>
            </header>

            <div className="director-camera-hud__body" hidden={collapsed}>
                <dl className="director-camera-hud__specs">
                    <div>
                        <dt>{translate('components.studio.director.director.camera.viewport.hud.0d306adf')}</dt>
                        <dd>{body.label}</dd>
                    </div>
                    <div>
                        <dt>{translate('components.studio.director.director.camera.viewport.hud.292e280c')}</dt>
                        <dd>{series.label}</dd>
                    </div>
                    <div>
                        <dt>{translate('components.studio.director.director.camera.viewport.hud.14b4f7f1')}</dt>
                        <dd>{`${lens.focalLengthMm.toFixed(0)}mm`}</dd>
                    </div>
                    <div>
                        <dt>{translate('components.studio.director.director.camera.viewport.hud.6beea392')}</dt>
                        <dd>{`f/${aperture}`}</dd>
                    </div>
                </dl>

                <p className="director-camera-hud__hint">
                    {translate('components.studio.director.director.camera.viewport.hud.c110a375', {
                        p0: sensor.label ?? ''
                    })}
                </p>
            </div>
        </aside>
    )
}
