'use client'

import {useTranslation} from '@/locales'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {DirectorPrevizInspector} from './director-previz-inspector'
import {DirectorActorActionsPanel} from './director-actor-actions-panel'
import {useDirectorPlaybackStore} from './director-playback-store'
import {normalizeDirectorTimeline, upsertDirectorPoseKeyframe} from '@/utils/studio/director-timeline'
import {useEffect, useMemo, useRef, useState} from 'react'
import {
    DeleteOutlined,
    DoubleLeftOutlined,
    DoubleRightOutlined,
    ExportOutlined,
    LockOutlined,
    SkinOutlined,
    UnlockOutlined,
    ZoomInOutlined
} from '@ant-design/icons'
import {
    Button,
    Checkbox,
    Collapse,
    ColorPicker,
    Image,
    Input,
    InputNumber,
    Modal,
    Select,
    Slider,
    Switch,
    Tooltip
} from 'antd'
import {
    applyDirectorEnvironment,
    applyDirectorLightPreset,
    applyDirectorWeather,
    createDirectorLight,
    DIRECTOR_JOINT_GROUPS,
    DIRECTOR_JOINT_LABELS,
    DIRECTOR_PROP_SHAPES,
    patchTransformAxis,
    resolveDirectorAspectRatio
} from '@/utils/studio/director-scene'
import {applyDirectorGroupedTransform} from './director-crowd-group'
import type {DirectorObject, DirectorSceneData, DirectorViewMode} from '@/types'
import {
    isDirectorCameraLocked,
    resolveDirectorCamera,
    resolveDirectorCameraAimObjectId,
    resolveDirectorCameraLens,
    updateDirectorCameraAimObjectId,
    updateDirectorCameraEntity,
    updateDirectorCameraLens
} from './director-camera-state'
import {resolveDirectorInspectorPanelKind, resolveDirectorInspectorTitle} from './director-inspector-state'
import {DIRECTOR_BATCH_SHOT_LIMIT, listDirectorBatchShotTargets} from './director-batch-shots'
import {
    DIRECTOR_PANORAMA_DEFAULT_RADIUS,
    DIRECTOR_PANORAMA_MAX_RADIUS,
    DIRECTOR_PANORAMA_MIN_RADIUS
} from './director-panorama'
import {DirectorCameraConfiguration, type DirectorCameraConfigurationValue} from './director-camera-configuration'
import {DirectorVirtualCameraPanel} from './director-virtual-camera-panel'
import {DirectorWeatherControls} from './director-weather-controls'
import {
    DIRECTOR_JOINT_GROUP_LABEL_KEYS,
    DIRECTOR_JOINT_LABEL_KEYS,
    DIRECTOR_PROP_SHAPE_LABEL_KEYS
} from '@/utils/studio/director-label-keys'
import {DIRECTOR_POSE_PRESET_DEFINITIONS, mapStoryaiControlsToDirectorPose} from '@/utils/studio/director-pose-presets'

interface DirectorInspectorProps {
    scene: DirectorSceneData
    selectedObjectId: string | null
    selectedObjectIds?: string[]
    viewMode: DirectorViewMode
    onSelect: (id: string | null) => void
    onChange: (scene: DirectorSceneData) => void
    onPreviewChange?: (scene: DirectorSceneData, cameraId: string) => void
    getLiveScene?: () => DirectorSceneData
    beforeCameraPair?: () => Promise<void>
    viewport?: React.RefObject<import('./director-viewport').DirectorViewportHandle | null>
    workspaceId?: string
    onSendCapture: (mediaUrl: string) => void
    onBatchCapture?: (cameraIds: string[], sendToCanvas: boolean) => void
    batchCapturing?: boolean
    onFocusObject?: (id: string) => void
    onAlignCameraToViewport?: (cameraId: string) => void
    onJumpToCamera?: (cameraId: string) => void
    activePoseJoint?: string | null
    onActivePoseJointChange?: (joint: string | null) => void
    onCharacterTabChange?: (tab: CharacterTab | null) => void
    onOpenTimeline?: () => void
    collapsed?: boolean
    authoringDetails?: React.ReactNode
    authoringTitle?: string
    exposureControl?: React.ReactNode
    onCollapsedChange?: (collapsed: boolean) => void
}

type CharacterTab = 'props' | 'pose' | 'actions'
type CameraTab = 'props' | 'motion' | 'captures'

export type {CharacterTab}

export function DirectorInspector({
    scene,
    selectedObjectId,
    selectedObjectIds,
    viewMode,
    onSelect,
    onChange,
    onPreviewChange,
    getLiveScene,
    beforeCameraPair,
    workspaceId = '',
    viewport,
    onSendCapture,
    onBatchCapture,
    batchCapturing = false,
    onFocusObject,
    onAlignCameraToViewport,
    onJumpToCamera,
    activePoseJoint = null,
    onActivePoseJointChange,
    onCharacterTabChange,
    onOpenTimeline,
    collapsed = false,
    authoringDetails,
    authoringTitle,
    exposureControl,
    onCollapsedChange
}: DirectorInspectorProps) {
    const translate = useTranslation()
    const resolvedSelectedIds = selectedObjectIds ?? (selectedObjectId ? [selectedObjectId] : [])
    const panelKind = resolveDirectorInspectorPanelKind(scene, selectedObjectId, viewMode)
    const selectedObject = scene.objects.find((object) => object.id === selectedObjectId)
    const multiSelected = resolvedSelectedIds.length > 1
    const [characterTab, setCharacterTab] = useState<CharacterTab>('props')
    const [cameraTab, setCameraTab] = useState<CameraTab>('props')

    useEffect(() => {
        setCharacterTab('props')
        onCharacterTabChange?.(null)
        onActivePoseJointChange?.(null)
    }, [selectedObjectId, onActivePoseJointChange, onCharacterTabChange])

    const updateObject = (objectId: string, patch: Partial<DirectorObject>) => {
        if (patch.transform && resolvedSelectedIds.length > 1) {
            onChange(
                touchScene({
                    ...scene,
                    objects: applyDirectorGroupedTransform(
                        scene.objects,
                        resolvedSelectedIds,
                        objectId,
                        patch.transform
                    )
                })
            )
            return
        }
        onChange(
            touchScene({
                ...scene,
                objects: scene.objects.map((object) => (object.id === objectId ? {...object, ...patch} : object))
            })
        )
    }
    const handleCharacterTabChange = (tab: CharacterTab) => {
        setCharacterTab(tab)
        onCharacterTabChange?.(tab)
        if (tab === 'pose' && selectedObject?.kind === 'actor') {
            onFocusObject?.(selectedObject.id)
        } else if (tab === 'props') {
            onActivePoseJointChange?.(null)
        }
    }

    const inspectorBody = (
        <>
            {panelKind === 'scene' ? (
                <SceneInspectorPanel
                    scene={scene}
                    onChange={onChange}
                    onSelect={onSelect}
                    exposureControl={exposureControl}
                />
            ) : null}
            {panelKind === 'light' && selectedObjectId ? (
                <LightPropertiesPanel
                    scene={scene}
                    lightId={selectedObjectId}
                    onChange={onChange}
                    onRemoved={() => onSelect(null)}
                />
            ) : null}

            {panelKind === 'character' && selectedObject?.kind === 'actor' ? (
                <>
                    {multiSelected ? (
                        <p className="director-inspector-crowd-hint">
                            {translate('components.studio.director.director.inspector.26fbe091', {
                                p0: resolvedSelectedIds.length ?? ''
                            })}
                        </p>
                    ) : null}
                    <nav
                        className="director-inspector-tabs"
                        aria-label={translate('components.studio.director.director.inspector.fcbc074f')}
                    >
                        <button
                            type="button"
                            className={characterTab === 'props' ? 'is-active' : ''}
                            onClick={() => handleCharacterTabChange('props')}
                        >
                            {translate('components.studio.director.director.inspector.0b2fa64b')}
                        </button>
                        <button
                            type="button"
                            className={characterTab === 'pose' ? 'is-active' : ''}
                            onClick={() => handleCharacterTabChange('pose')}
                        >
                            {translate('components.studio.director.director.inspector.c60656d5')}
                        </button>
                        <button
                            type="button"
                            className={characterTab === 'actions' ? 'is-active' : ''}
                            onClick={() => handleCharacterTabChange('actions')}
                        >
                            {translate('components.studio.director.director.inspector.b4de6d06')}
                        </button>
                    </nav>
                    {characterTab === 'props' ? (
                        <div className="director-inspector__scroll">
                            <ObjectPropertiesPanel
                                object={selectedObject}
                                onUpdate={(patch) => updateObject(selectedObject.id, patch)}
                                embedded
                            />
                            <DirectorPrevizInspector
                                scene={scene}
                                selectedId={selectedObjectId}
                                onChange={onChange}
                                variant="actor-motion"
                            />
                        </div>
                    ) : characterTab === 'actions' ? (
                        <div className="director-inspector__scroll">
                            <DirectorActorActionsPanel
                                key={selectedObject.id}
                                scene={scene}
                                actorId={selectedObject.id}
                                onChange={onChange}
                                onOpenTimeline={onOpenTimeline}
                            />
                        </div>
                    ) : (
                        <PoseInspector
                            object={selectedObject}
                            activeJoint={activePoseJoint}
                            onActiveJointChange={onActivePoseJointChange}
                            onUpdate={(patch) => updateObject(selectedObject.id, patch)}
                            onRecord={() => {
                                if (selectedObject.locked) return
                                const playback = useDirectorPlaybackStore.getState()
                                playback.setPlaying(false)
                                const pose = {
                                    ...Object.fromEntries(
                                        Object.keys(DIRECTOR_JOINT_LABELS).map((joint) => [joint, 0])
                                    ),
                                    rootHeight: 0,
                                    ...selectedObject.pose
                                }
                                onChange({
                                    ...scene,
                                    timeline: upsertDirectorPoseKeyframe(
                                        normalizeDirectorTimeline(scene.timeline),
                                        selectedObject.id,
                                        playback.playhead,
                                        pose
                                    )
                                })
                                onOpenTimeline?.()
                            }}
                        />
                    )}
                </>
            ) : null}

            {panelKind === 'prop' && selectedObject?.kind === 'prop' ? (
                <ObjectPropertiesPanel
                    object={selectedObject}
                    onUpdate={(patch) => updateObject(selectedObject.id, patch)}
                />
            ) : null}

            {panelKind === 'camera' ? (
                <>
                    <nav
                        className="director-inspector-tabs"
                        aria-label={translate('components.studio.director.director.inspector.6d1d2194')}
                    >
                        <button
                            type="button"
                            className={cameraTab === 'props' ? 'is-active' : ''}
                            onClick={() => setCameraTab('props')}
                        >
                            {translate('components.studio.director.director.inspector.0b2fa64b')}
                        </button>
                        <button
                            type="button"
                            className={cameraTab === 'motion' ? 'is-active' : ''}
                            onClick={() => setCameraTab('motion')}
                        >
                            {translate('components.studio.director.director.inspector.6723d783')}
                        </button>
                        <button
                            type="button"
                            className={cameraTab === 'captures' ? 'is-active' : ''}
                            onClick={() => setCameraTab('captures')}
                        >
                            {translate('components.studio.director.director.inspector.c1bbb2ee')}
                        </button>
                    </nav>
                    {cameraTab === 'props' ? (
                        <div className="director-inspector__scroll">
                            <CameraPropertiesPanel
                                scene={scene}
                                selectedObjectId={selectedObjectId}
                                batchCapturing={batchCapturing}
                                onChange={onChange}
                                onBatchCapture={onBatchCapture}
                                onAlignCameraToViewport={onAlignCameraToViewport}
                                onJumpToCamera={onJumpToCamera}
                                embedded
                            />
                            <DirectorPrevizInspector
                                scene={scene}
                                selectedId={selectedObjectId}
                                onChange={onChange}
                                variant="camera-follow"
                            />
                        </div>
                    ) : cameraTab === 'motion' && selectedObjectId ? (
                        <DirectorVirtualCameraPanel
                            scene={scene}
                            cameraId={selectedObjectId}
                            workspaceId={workspaceId}
                            viewport={viewport}
                            onChange={onChange}
                            beforePair={beforeCameraPair}
                            onPreviewChange={onPreviewChange ?? onChange}
                            getLiveScene={getLiveScene}
                            onSelect={(id) => onSelect(id)}
                        />
                    ) : (
                        <CameraCapturesPanel
                            scene={scene}
                            batchCapturing={batchCapturing}
                            onChange={onChange}
                            onSendCapture={onSendCapture}
                            onBatchCapture={onBatchCapture}
                        />
                    )}
                </>
            ) : null}
        </>
    )

    return (
        <aside
            className={`director-inspector${collapsed ? ' is-collapsed' : ''}`}
            aria-label={translate('components.studio.director.director.inspector.c3d22ad4')}
        >
            <section className="director-inspector__panel" aria-hidden={collapsed} inert={collapsed || undefined}>
                <header className="director-inspector__header">
                    <strong>
                        {authoringTitle ??
                            (multiSelected && selectedObject?.crowdGroupId
                                ? translate('components.studio.director.director.inspector.d4124646')
                                : resolveDirectorInspectorTitle(panelKind))}
                    </strong>
                </header>
                <div className="director-inspector__body">{authoringDetails ?? inspectorBody}</div>
            </section>
            <nav
                className="director-inspector__rail"
                aria-label={translate('components.studio.director.director.inspector.c0e231d8')}
            >
                <Tooltip
                    title={
                        collapsed
                            ? translate('components.studio.director.director.inspector.771e2561')
                            : translate('components.studio.director.director.inspector.a5254e14')
                    }
                    placement="left"
                >
                    <button
                        type="button"
                        className="director-inspector__collapse"
                        aria-label={
                            collapsed
                                ? translate('components.studio.director.director.inspector.771e2561')
                                : translate('components.studio.director.director.inspector.a5254e14')
                        }
                        aria-expanded={!collapsed}
                        onClick={() => onCollapsedChange?.(!collapsed)}
                    >
                        {collapsed ? <DoubleLeftOutlined /> : <DoubleRightOutlined />}
                    </button>
                </Tooltip>
            </nav>
        </aside>
    )
}

const SCENE_ENVIRONMENT_DEFINITIONS = [
    {value: 'day', labelKey: 'components.studio.director.director.inspector.59aec505'},
    {value: 'night', labelKey: 'components.studio.director.director.inspector.5e6035b3'},
    {value: 'studio', labelKey: 'components.studio.director.director.inspector.19299d4c'}
] as const

const LIGHT_PRESET_DEFINITIONS = [
    {value: 'cinematic', labelKey: 'components.studio.director.director.inspector.048f6866'},
    {value: 'soft', labelKey: 'components.studio.director.director.inspector.ea3c9306'},
    {value: 'night', labelKey: 'components.studio.director.director.inspector.5e6035b3'}
] as const

function SceneMeter({
    label,
    display,
    min,
    max,
    step,
    value,
    onChange
}: {
    label: string
    display: string
    min: number
    max: number
    step?: number
    value: number
    onChange: (value: number) => void
}) {
    useTranslation()
    return (
        <div className="director-scene-slider">
            <span>{label}</span>
            <em>{display}</em>
            <Slider aria-label={label} min={min} max={max} step={step} value={value} onChange={onChange} />
        </div>
    )
}

function SceneInspectorPanel({
    scene,
    onChange,
    onSelect,
    exposureControl
}: {
    scene: DirectorSceneData
    onChange: (scene: DirectorSceneData) => void
    onSelect: (id: string | null) => void
    exposureControl?: React.ReactNode
}) {
    const translate = useTranslation()
    const environment = scene.environmentPreset ?? 'studio'
    const addLight = (kind: 'point' | 'spot') => {
        const light = createDirectorLight(scene.lights.length + 1, kind)
        onChange(touchScene({...scene, lights: [...scene.lights, light]}))
        onSelect(light.id)
    }

    return (
        <div className="director-inspector__scroll">
            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.inspector.e33d280a')}
            >
                <div className="director-section-title">
                    <strong>{translate('components.studio.director.director.inspector.e33d280a')}</strong>
                </div>
                <div
                    className="director-preset-grid director-preset-grid--cards"
                    role="group"
                    aria-label={translate('components.studio.director.director.inspector.7ea30689')}
                >
                    {SCENE_ENVIRONMENT_DEFINITIONS.map((preset) => (
                        <button
                            key={preset.value}
                            type="button"
                            className={environment === preset.value ? 'is-active' : ''}
                            aria-pressed={environment === preset.value}
                            onClick={() => onChange(applyDirectorEnvironment(scene, preset.value))}
                        >
                            {translate(preset.labelKey)}
                        </button>
                    ))}
                </div>
                <DirectorWeatherControls
                    environment={environment}
                    weather={scene.weather}
                    onChange={(weather) => onChange(applyDirectorWeather(scene, weather))}
                />
                <label className="director-field">
                    <span>{translate('components.studio.director.director.inspector.38ef52b0')}</span>
                    <ColorPicker
                        size="small"
                        value={scene.environmentColor}
                        onChange={(_, css) => onChange(touchScene({...scene, environmentColor: css}))}
                    />
                </label>
                {exposureControl}
                <label className="director-field">
                    <span>{translate('components.studio.director.director.inspector.9f1513d8')}</span>
                    <Switch
                        size="small"
                        checked={scene.gridVisible ?? true}
                        onChange={(gridVisible) => onChange(touchScene({...scene, gridVisible}))}
                    />
                </label>
                <label className="director-field">
                    <span>{translate('components.studio.director.director.inspector.a62b1044')}</span>
                    <Switch
                        size="small"
                        checked={scene.gridSnap ?? false}
                        onChange={(gridSnap) => onChange(touchScene({...scene, gridSnap}))}
                    />
                </label>
                <label className="director-field">
                    <span>{translate('components.studio.director.director.inspector.eea0348e')}</span>
                    <Switch
                        size="small"
                        checked={scene.groundVisible ?? true}
                        onChange={(groundVisible) => onChange(touchScene({...scene, groundVisible}))}
                    />
                </label>
                <SceneMeter
                    label={translate('components.studio.director.director.inspector.bdd30094')}
                    display={(scene.groundOpacity ?? 0.4).toFixed(2)}
                    min={0.1}
                    max={1}
                    step={0.05}
                    value={scene.groundOpacity ?? 0.4}
                    onChange={(groundOpacity) => onChange(touchScene({...scene, groundOpacity}))}
                />
            </section>
            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.inspector.2002422c')}
            >
                <div className="director-section-title">
                    <strong>{translate('components.studio.director.director.inspector.2002422c')}</strong>
                </div>
                {scene.panoramaUrl ? (
                    <>
                        <figure className="director-reference-preview">
                            <img
                                src={scene.panoramaUrl}
                                alt={translate('components.studio.director.director.inspector.31efae05')}
                            />
                            <figcaption>
                                {translate('components.studio.director.director.inspector.c70224bf')}
                            </figcaption>
                        </figure>
                        <SceneMeter
                            label={translate('components.studio.director.director.inspector.850922bd')}
                            display={`${Math.round(scene.panoramaYaw ?? 0)}°`}
                            min={-180}
                            max={180}
                            value={scene.panoramaYaw ?? 0}
                            onChange={(panoramaYaw) => onChange(touchScene({...scene, panoramaYaw}))}
                        />
                        <SceneMeter
                            label={translate('components.studio.director.director.inspector.e41774d6')}
                            display={String(scene.panoramaRadius ?? DIRECTOR_PANORAMA_DEFAULT_RADIUS)}
                            min={DIRECTOR_PANORAMA_MIN_RADIUS}
                            max={DIRECTOR_PANORAMA_MAX_RADIUS}
                            value={scene.panoramaRadius ?? DIRECTOR_PANORAMA_DEFAULT_RADIUS}
                            onChange={(panoramaRadius) => onChange(touchScene({...scene, panoramaRadius}))}
                        />
                        <Button
                            size="small"
                            onClick={() =>
                                onChange(
                                    touchScene({
                                        ...scene,
                                        panoramaUrl: undefined
                                    })
                                )
                            }
                        >
                            {translate('components.studio.director.director.inspector.84e16f88')}
                        </Button>
                    </>
                ) : (
                    <p className="director-field__hint">
                        {translate('components.studio.director.director.inspector.c033b8d7')}
                    </p>
                )}
            </section>
            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.inspector.2e9668b3')}
            >
                <div className="director-section-title">
                    <strong>{translate('components.studio.director.director.inspector.2e9668b3')}</strong>
                </div>
                <div
                    className="director-preset-grid director-preset-grid--cards"
                    role="group"
                    aria-label={translate('components.studio.director.director.inspector.599b0c20')}
                >
                    {LIGHT_PRESET_DEFINITIONS.map((preset) => (
                        <button
                            key={preset.value}
                            type="button"
                            onClick={() => onChange(applyDirectorLightPreset(scene, preset.value))}
                        >
                            {translate(preset.labelKey)}
                        </button>
                    ))}
                </div>
                <div className="director-preset-grid director-preset-grid--cards director-preset-grid--pair">
                    <button type="button" onClick={() => addLight('point')}>
                        {translate('components.studio.director.director.inspector.0516ef64')}
                    </button>
                    <button type="button" onClick={() => addLight('spot')}>
                        {translate('components.studio.director.director.inspector.5e52c938')}
                    </button>
                </div>
                <p className="director-field__hint">
                    {translate('components.studio.director.director.inspector.bc656272')}
                </p>
            </section>
        </div>
    )
}

function LightPropertiesPanel({
    scene,
    lightId,
    onChange,
    onRemoved
}: {
    scene: DirectorSceneData
    lightId: string
    onChange: (scene: DirectorSceneData) => void
    onRemoved: () => void
}) {
    const translate = useTranslation()
    const light = scene.lights.find((item) => item.id === lightId)
    if (!light) return null
    const patch = (value: Partial<typeof light>) =>
        onChange(
            touchScene({
                ...scene,
                lights: scene.lights.map((item) => (item.id === lightId ? {...item, ...value} : item))
            })
        )
    return (
        <div className="director-inspector__scroll">
            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.inspector.ab16529c', {p0: light.name ?? ''})}
            >
                <div className="director-section-title">
                    <strong>{light.name}</strong>
                    <span>
                        {light.enabled
                            ? translate('components.studio.director.director.inspector.1b83d464')
                            : translate('components.studio.director.director.inspector.0bb1e27d')}
                    </span>
                </div>
                <label className="director-field">
                    <span>{translate('components.studio.director.director.inspector.68c7fb2b')}</span>
                    <ColorPicker
                        size="small"
                        aria-label={translate('components.studio.director.director.inspector.63b5bc87', {
                            p0: light.name ?? ''
                        })}
                        value={light.color}
                        onChange={(_, color) => patch({color})}
                    />
                </label>
                <SceneMeter
                    label={translate('components.studio.director.director.inspector.968608b7')}
                    display={light.intensity.toFixed(1)}
                    min={0}
                    max={20}
                    step={0.1}
                    value={light.intensity}
                    onChange={(intensity) => patch({intensity})}
                />
                {!['ambient', 'directional'].includes(light.kind) ? (
                    <Button
                        size="small"
                        danger
                        icon={<DeleteOutlined />}
                        aria-label={translate('components.studio.director.director.inspector.307d4e59', {
                            p0: light.name ?? ''
                        })}
                        onClick={() => {
                            onChange(
                                touchScene({
                                    ...scene,
                                    lights: scene.lights.filter((item) => item.id !== lightId)
                                })
                            )
                            onRemoved()
                        }}
                    >
                        {translate('components.studio.director.director.inspector.c906b54b')}
                    </Button>
                ) : null}
            </section>
        </div>
    )
}

function ObjectPropertiesPanel({
    object,
    onUpdate,
    embedded = false
}: {
    object: DirectorObject
    onUpdate: (patch: Partial<DirectorObject>) => void
    embedded?: boolean
}) {
    const translate = useTranslation()
    const body = (
        <section className="director-control-section director-control-section--flat">
            <label className="director-field">
                <span>{translate('components.studio.director.director.inspector.3831768b')}</span>
                <Input size="small" value={object.name} onChange={(event) => onUpdate({name: event.target.value})} />
            </label>
            <label className="director-field">
                <span>{translate('components.studio.director.director.inspector.6a6029fb')}</span>
                <Switch size="small" checked={object.visible !== false} onChange={(visible) => onUpdate({visible})} />
            </label>
            <label className="director-field">
                <span>{translate('components.studio.director.director.inspector.91c1c8ee')}</span>
                <Switch size="small" checked={object.locked === true} onChange={(locked) => onUpdate({locked})} />
            </label>
            {object.referenceImageUrl ? (
                <figure className="director-reference-preview">
                    <img
                        src={object.referenceImageUrl}
                        alt={translate('components.studio.director.director.inspector.d9e0282b', {
                            p0: object.name ?? ''
                        })}
                    />
                    <figcaption>{translate('components.studio.director.director.inspector.554c970f')}</figcaption>
                </figure>
            ) : null}
            <label className="director-field">
                <span>{translate('components.studio.director.director.inspector.68c7fb2b')}</span>
                <ColorPicker size="small" value={object.color} onChange={(_, css) => onUpdate({color: css})} />
            </label>
            {object.kind === 'prop' ? (
                <label className="director-field">
                    <span>{translate('components.studio.director.director.inspector.cdc0a363')}</span>
                    <Select
                        size="small"
                        value={object.shape}
                        options={DIRECTOR_PROP_SHAPES.map((item) => ({
                            value: item.value,
                            label: translate(DIRECTOR_PROP_SHAPE_LABEL_KEYS[item.value])
                        }))}
                        onChange={(shape) => onUpdate({shape})}
                    />
                </label>
            ) : null}
            {(['position', 'rotation', 'scale'] as const).map((field) => (
                <div key={field} className="director-vector-control">
                    <span>
                        {field === 'position'
                            ? translate('components.studio.director.director.inspector.5df35eaf')
                            : field === 'rotation'
                              ? translate('components.studio.director.director.inspector.574513bc')
                              : translate('components.studio.director.director.inspector.36701c52')}
                    </span>
                    {['X', 'Y', 'Z'].map((axis, index) => (
                        <label key={axis}>
                            {axis}
                            <InputNumber
                                size="small"
                                step={field === 'rotation' ? 0.1 : 0.05}
                                disabled={object.locked === true}
                                value={Number(object.transform[field][index].toFixed(2))}
                                onChange={(value) =>
                                    onUpdate({
                                        transform: patchTransformAxis(
                                            object.transform,
                                            field,
                                            index,
                                            Number(value ?? 0)
                                        )
                                    })
                                }
                            />
                        </label>
                    ))}
                </div>
            ))}
        </section>
    )
    return embedded ? body : <div className="director-inspector__scroll">{body}</div>
}

function PoseInspector({
    object,
    activeJoint,
    onActiveJointChange,
    onUpdate,
    onRecord
}: {
    object: DirectorObject
    activeJoint?: string | null
    onActiveJointChange?: (joint: string | null) => void
    onUpdate: (patch: Partial<DirectorObject>) => void
    onRecord: () => void
}) {
    const translate = useTranslation()
    const pose = object.pose
    const jointRefs = useRef<Record<string, HTMLLabelElement | null>>({})
    const posePresets = useMemo(
        () =>
            DIRECTOR_POSE_PRESET_DEFINITIONS.map((preset) => ({
                id: preset.id,
                label: translate(preset.labelKey),
                pose: mapStoryaiControlsToDirectorPose(preset.controls)
            })),
        [translate]
    )

    useEffect(() => {
        if (!activeJoint) return
        jointRefs.current[activeJoint]?.scrollIntoView({block: 'nearest', behavior: 'smooth'})
    }, [activeJoint])

    return (
        <div className="director-inspector__scroll">
            <p className="director-actor-actions__hint">
                {translate('components.studio.director.director.inspector.afcb908a')}
            </p>
            <StudioCanvasTooltip
                title={
                    object.locked
                        ? translate('components.studio.director.director.inspector.1fd08d2f')
                        : translate('components.studio.director.director.inspector.f6d8f7a0')
                }
            >
                <Button size="small" disabled={object.locked} onClick={onRecord}>
                    {translate('components.studio.director.director.inspector.27f229a0')}
                </Button>
            </StudioCanvasTooltip>
            <label className="director-action-field">
                <span>{translate('components.studio.director.director.inspector.22906dbc')}</span>
                <InputNumber
                    aria-label={translate('components.studio.director.director.inspector.22906dbc')}
                    disabled={object.locked}
                    step={0.02}
                    min={-1.5 * object.transform.scale[1]}
                    max={0.5 * object.transform.scale[1]}
                    value={Number(((pose.rootHeight ?? 0) * object.transform.scale[1]).toFixed(2))}
                    onChange={(value) => {
                        if (value !== null && object.transform.scale[1] > 0)
                            onUpdate({
                                pose: {
                                    ...pose,
                                    rootHeight: value / object.transform.scale[1]
                                }
                            })
                    }}
                />
            </label>
            <section className="director-control-section director-control-section--flat">
                <div className="director-section-title">
                    <strong>{translate('components.studio.director.director.inspector.23ff25e5')}</strong>
                </div>
                <div className="director-preset-grid director-preset-grid--cards">
                    {posePresets.map((preset) => (
                        <button
                            key={preset.id}
                            type="button"
                            disabled={object.locked === true}
                            onClick={() => onUpdate({pose: {...preset.pose}})}
                        >
                            {preset.label}
                        </button>
                    ))}
                </div>
            </section>
            <Collapse
                className="director-inspector-collapse director-joint-collapse"
                size="small"
                defaultActiveKey={['neck']}
                items={DIRECTOR_JOINT_GROUPS.map((group) => ({
                    key: group.joints[0],
                    label: translate(DIRECTOR_JOINT_GROUP_LABEL_KEYS[group.joints[0]]),
                    children: (
                        <div className="director-joint-list">
                            {group.joints.map((jointName) => (
                                <label
                                    key={jointName}
                                    ref={(node) => {
                                        jointRefs.current[jointName] = node
                                    }}
                                    className={activeJoint === jointName ? 'is-active' : ''}
                                    onMouseEnter={() => onActiveJointChange?.(jointName)}
                                >
                                    <span>
                                        {translate(DIRECTOR_JOINT_LABEL_KEYS[jointName])}
                                        <em>{Math.round(pose[jointName] ?? 0)}°</em>
                                    </span>
                                    <Slider
                                        min={-110}
                                        max={110}
                                        disabled={object.locked === true}
                                        value={pose[jointName] ?? 0}
                                        onChange={(value) => onUpdate({pose: {...pose, [jointName]: value}})}
                                    />
                                </label>
                            ))}
                        </div>
                    )
                }))}
            />
        </div>
    )
}

function CameraPropertiesPanel({
    scene,
    selectedObjectId,
    batchCapturing,
    onChange,
    onBatchCapture,
    onAlignCameraToViewport,
    onJumpToCamera,
    embedded = false
}: {
    scene: DirectorSceneData
    selectedObjectId: string | null
    batchCapturing: boolean
    onChange: (scene: DirectorSceneData) => void
    onBatchCapture?: (cameraIds: string[], sendToCanvas: boolean) => void
    onAlignCameraToViewport?: (cameraId: string) => void
    onJumpToCamera?: (cameraId: string) => void
    embedded?: boolean
}) {
    const translate = useTranslation()
    const bookmarks = scene.cameraBookmarks ?? []
    const activeCameraId =
        selectedObjectId === 'main-camera' || bookmarks.some((item) => item.id === selectedObjectId)
            ? selectedObjectId
            : null
    const activeCamera = activeCameraId ? resolveDirectorCamera(scene, activeCameraId) : null
    const activeCameraLocked = activeCameraId ? isDirectorCameraLocked(scene, activeCameraId) : false
    const activeBookmark = bookmarks.find((item) => item.id === activeCameraId)

    if (!activeCameraId || !activeCamera) {
        return (
            <section className="director-control-section director-control-section--flat">
                <p className="director-field__hint">
                    {translate('components.studio.director.director.inspector.04abd026')}
                </p>
            </section>
        )
    }

    const cameraConfiguration: DirectorCameraConfigurationValue = {
        camera: activeCamera,
        lens: resolveDirectorCameraLens(scene, activeCameraId),
        aimObjectId: resolveDirectorCameraAimObjectId(scene, activeCameraId)
    }
    const updateConfiguration = (value: DirectorCameraConfigurationValue) => {
        let next = updateDirectorCameraEntity(scene, activeCameraId, value.camera)
        next = updateDirectorCameraLens(next, activeCameraId, value.lens)
        next = updateDirectorCameraAimObjectId(next, activeCameraId, value.aimObjectId)
        onChange(touchScene(next))
    }

    const body = (
        <div className="flex flex-col gap-3">
            {activeBookmark ? (
                <label className="director-field">
                    <span>{translate('components.studio.director.director.inspector.3831768b')}</span>
                    <Input
                        size="small"
                        value={activeBookmark.name}
                        onChange={(event) =>
                            onChange(
                                touchScene({
                                    ...scene,
                                    cameraBookmarks: bookmarks.map((item) =>
                                        item.id === activeBookmark.id
                                            ? {
                                                  ...item,
                                                  name: event.target.value
                                              }
                                            : item
                                    )
                                })
                            )
                        }
                    />
                </label>
            ) : null}
            <DirectorCameraConfiguration
                showTitle={false}
                value={cameraConfiguration}
                objects={scene.objects}
                aspect={resolveDirectorAspectRatio(scene.aspectRatio) ?? 16 / 9}
                disabled={activeCameraLocked}
                motionPreview={{sceneId: scene.id, cameraId: activeCameraId}}
                onChange={updateConfiguration}
            />
            <div className="director-camera-lock-row">
                <span>
                    {activeCameraLocked
                        ? translate('components.studio.director.director.inspector.5ab0c9a8')
                        : translate('components.studio.director.director.inspector.5f6eb23c')}
                </span>
                <Button
                    size="small"
                    type="text"
                    icon={activeCameraLocked ? <LockOutlined /> : <UnlockOutlined />}
                    onClick={() => {
                        if (activeCameraId === 'main-camera') {
                            onChange(touchScene({...scene, mainCameraLocked: !scene.mainCameraLocked}))
                            return
                        }
                        onChange(
                            touchScene({
                                ...scene,
                                cameraBookmarks: bookmarks.map((item) =>
                                    item.id === activeCameraId
                                        ? {
                                              ...item,
                                              locked: !item.locked
                                          }
                                        : item
                                )
                            })
                        )
                    }}
                />
            </div>
            <div className="grid grid-cols-2 gap-2">
                <Button
                    size="small"
                    disabled={activeCameraLocked}
                    onClick={() => onAlignCameraToViewport?.(activeCameraId)}
                >
                    {translate('components.studio.director.director.inspector.32d1a81d')}
                </Button>
                <Button size="small" type="primary" onClick={() => onJumpToCamera?.(activeCameraId)}>
                    {translate('components.studio.director.director.inspector.11b1c23a')}
                </Button>
            </div>
            {onBatchCapture ? (
                <Button
                    size="small"
                    block
                    type="primary"
                    loading={batchCapturing}
                    onClick={() => onBatchCapture([], true)}
                >
                    {translate('components.studio.director.director.inspector.59482182')}
                </Button>
            ) : null}
        </div>
    )
    return embedded ? body : <div className="director-inspector__scroll">{body}</div>
}

function CameraCapturesPanel({
    scene,
    batchCapturing,
    onChange,
    onSendCapture,
    onBatchCapture
}: {
    scene: DirectorSceneData
    batchCapturing: boolean
    onChange: (scene: DirectorSceneData) => void
    onSendCapture: (mediaUrl: string) => void
    onBatchCapture?: (cameraIds: string[], sendToCanvas: boolean) => void
}) {
    const translate = useTranslation()
    const captures = scene.captures ?? []
    const [preview, setPreview] = useState<{name: string; mediaUrl: string} | null>(null)

    return (
        <div className="director-inspector__scroll">
            {onBatchCapture ? (
                <DirectorBatchShotActions
                    scene={scene}
                    batchCapturing={batchCapturing}
                    onBatchCapture={onBatchCapture}
                />
            ) : null}
            <section className="director-control-section director-control-section--flat">
                <div className="director-section-title">
                    <strong>
                        {translate('components.studio.director.director.inspector.ec7f3652', {
                            p0: captures.length ?? ''
                        })}
                    </strong>
                    {captures.length > 0 ? (
                        <Button
                            size="small"
                            type="text"
                            danger
                            onClick={() =>
                                onChange(
                                    touchScene({
                                        ...scene,
                                        captures: []
                                    })
                                )
                            }
                        >
                            {translate('components.studio.director.director.inspector.355d835a')}
                        </Button>
                    ) : null}
                </div>
                {captures.length > 0 ? (
                    <div className="director-capture-grid">
                        {captures.map((capture) => (
                            <article key={capture.id} className="director-capture-card">
                                <button
                                    type="button"
                                    className="director-capture-card__preview"
                                    onClick={() => setPreview({name: capture.name, mediaUrl: capture.mediaUrl})}
                                >
                                    <img src={capture.mediaUrl} alt={capture.name} />
                                    <span>
                                        <ZoomInOutlined />{' '}
                                        {translate('components.studio.director.director.inspector.c182f43f')}
                                    </span>
                                </button>
                                <div className="director-capture-card__meta">
                                    <strong>{capture.name}</strong>
                                    <div className="director-capture-card__actions">
                                        <Button
                                            size="small"
                                            type="text"
                                            icon={<ExportOutlined />}
                                            aria-label={translate(
                                                'components.studio.director.director.inspector.19de5f3a',
                                                {p0: capture.name ?? ''}
                                            )}
                                            onClick={() => onSendCapture(capture.mediaUrl)}
                                        />
                                        <Button
                                            size="small"
                                            type="text"
                                            danger
                                            icon={<DeleteOutlined />}
                                            aria-label={translate(
                                                'components.studio.director.director.inspector.bc1e4252',
                                                {p0: capture.name ?? ''}
                                            )}
                                            onClick={() =>
                                                onChange(
                                                    touchScene({
                                                        ...scene,
                                                        captures: captures.filter((item) => item.id !== capture.id)
                                                    })
                                                )
                                            }
                                        />
                                    </div>
                                </div>
                            </article>
                        ))}
                    </div>
                ) : (
                    <InspectorEmpty text={translate('components.studio.director.director.inspector.7ff78cf0')} />
                )}
            </section>
            <Modal
                className="director-capture-preview-modal"
                open={Boolean(preview)}
                title={preview?.name}
                footer={
                    preview ? (
                        <div className="director-capture-preview-modal__footer">
                            <Button onClick={() => setPreview(null)}>
                                {translate('components.studio.director.director.inspector.5d549bfd')}
                            </Button>
                            <Button
                                type="primary"
                                icon={<ExportOutlined />}
                                onClick={() => {
                                    onSendCapture(preview.mediaUrl)
                                    setPreview(null)
                                }}
                            >
                                {translate('components.studio.director.director.inspector.a2bff010')}
                            </Button>
                        </div>
                    ) : null
                }
                onCancel={() => setPreview(null)}
                width={760}
                centered
            >
                {preview ? <Image src={preview.mediaUrl} alt={preview.name} preview={false} /> : null}
            </Modal>
        </div>
    )
}

function DirectorBatchShotActions({
    scene,
    batchCapturing,
    onBatchCapture
}: {
    scene: DirectorSceneData
    batchCapturing: boolean
    onBatchCapture: (cameraIds: string[], sendToCanvas: boolean) => void
}) {
    const translate = useTranslation()
    const targets = useMemo(() => listDirectorBatchShotTargets(scene), [scene])
    const targetKey = targets.map((item) => item.id).join('|')
    const [selectedIds, setSelectedIds] = useState<string[]>(() => targets.map((item) => item.id))

    useEffect(() => {
        const available = targetKey.split('|').filter(Boolean)
        setSelectedIds((current) => {
            const kept = current.filter((id) => available.includes(id))
            return kept.length ? kept : available
        })
    }, [targetKey])

    const toggle = (id: string, checked: boolean) => {
        setSelectedIds((current) => (checked ? [...current, id] : current.filter((item) => item !== id)))
    }

    return (
        <section className="director-control-section director-control-section--flat director-batch-shots">
            <div className="director-section-title">
                <strong>{translate('components.studio.director.director.inspector.97a8d30d')}</strong>
                <Button size="small" type="text" onClick={() => setSelectedIds(targets.map((item) => item.id))}>
                    {translate('components.studio.director.director.inspector.3775f48b')}
                </Button>
            </div>
            <p className="director-batch-shots__hint">
                {translate('components.studio.director.director.inspector.b76bf7cf', {
                    p0:
                        (targets.length > DIRECTOR_BATCH_SHOT_LIMIT
                            ? translate('components.studio.director.director.inspector.ccc21977', {
                                  p0: DIRECTOR_BATCH_SHOT_LIMIT ?? '',
                                  p1: targets.length ?? ''
                              })
                            : '') ?? ''
                })}
            </p>
            <div
                className="director-batch-shots__list"
                role="group"
                aria-label={translate('components.studio.director.director.inspector.3c81b429')}
            >
                {targets.map((target) => (
                    <Checkbox
                        key={target.id}
                        checked={selectedIds.includes(target.id)}
                        onChange={(event) => toggle(target.id, event.target.checked)}
                    >
                        {target.name}
                    </Checkbox>
                ))}
            </div>
            <div className="director-batch-shots__actions">
                <Button
                    size="small"
                    type="primary"
                    loading={batchCapturing}
                    disabled={!selectedIds.length}
                    onClick={() => onBatchCapture(selectedIds, true)}
                >
                    {translate('components.studio.director.director.inspector.7913b5d5')}
                </Button>
                <Button
                    size="small"
                    loading={batchCapturing}
                    disabled={!selectedIds.length}
                    onClick={() => onBatchCapture(selectedIds, false)}
                >
                    {translate('components.studio.director.director.inspector.f9031ea7')}
                </Button>
            </div>
        </section>
    )
}

function InspectorEmpty({text}: {text: string}) {
    useTranslation()
    return (
        <div className="director-inspector-empty">
            <SkinOutlined />
            <p>{text}</p>
        </div>
    )
}

function touchScene(scene: DirectorSceneData): DirectorSceneData {
    return {...scene, updatedAt: new Date().toISOString()}
}
