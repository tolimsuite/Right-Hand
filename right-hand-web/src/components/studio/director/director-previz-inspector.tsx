'use client'

import {useTranslation} from '@/locales'
import {directorActorHeight} from '@/utils/studio/director-scene-units'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioPanelSelectTrigger} from '@/components/studio/composer/studio-panel-select-trigger'
import {useState} from 'react'
import {App, Button, ColorPicker, InputNumber, Select, Switch} from 'antd'
import {Vector3} from 'three'
import type {DirectorActorMeta, DirectorPathClip, DirectorSceneData, DirectorTransformTuple as Vec} from '@/types'
import {directorAnchor} from '@/utils/studio/director-follow-constraints'
import {applyDirectorTimelineAt, normalizeDirectorTimeline} from '@/utils/studio/director-timeline'
import {createId as studioId} from '@/utils/studio/graph'
import {DIRECTOR_ACTOR_BODY_PRESET_IDS, directorActorBodyPresetWidth} from '@/utils/studio/director-compatibility'
import {DIRECTOR_ACTOR_BODY_PRESET_OPTIONS} from '@/utils/studio/director-label-keys'
import {useDirectorPlaybackStore} from './director-playback-store'

export function DirectorPrevizInspector({
    scene,
    selectedId,
    onChange: onSceneChange,
    variant = 'auto'
}: {
    scene: DirectorSceneData
    selectedId: string | null
    onChange: (s: DirectorSceneData) => void
    variant?: 'auto' | 'actor-motion' | 'camera-follow'
}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const [target, setTarget] = useState<string>()
    const [legacyMotionOpen, setLegacyMotionOpen] = useState(false)
    const [kind, setKind] = useState<DirectorPathClip['kind']>('follow_relative')
    const [anchor, setAnchor] = useState<'origin' | 'chest' | 'head'>('chest')
    const [continuous, setContinuous] = useState(true)
    const object = scene.objects.find((o) => o.id === selectedId)
    const bookmark = scene.cameraBookmarks?.find((b) => b.id === selectedId)
    const camera = selectedId === 'main-camera' ? scene.camera : bookmark?.camera
    const onChange = (next: DirectorSceneData) => {
        if (!object?.locked && !bookmark?.locked && !(selectedId === 'main-camera' && scene.mainCameraLocked))
            onSceneChange(next)
    }
    const actors = scene.objects.filter((o) => o.kind === 'actor')
    const addFollow = () => {
        const actor = actors.find((a) => a.id === target)
        if (!actor || !camera) {
            message.warning(translate('components.studio.director.director.previz.inspector.84c0c560'))
            return
        }
        const timeline = normalizeDirectorTimeline(scene.timeline),
            start = useDirectorPlaybackStore.getState().playhead,
            end = Math.max(start + 0.2, Math.min(timeline.duration, start + 3))
        const paths = timeline.pathClips ?? []
        const existing = paths.find((c) => c.targetId === selectedId && c.start < end && c.end > start)
        if (existing && !(kind === 'follow_track' && existing.kind === 'path')) {
            message.warning(translate('components.studio.director.director.previz.inspector.441edca6'))
            return
        }
        const evaluated = applyDirectorTimelineAt(scene, start).objects.find((o) => o.id === actor.id)!
        const offset = new Vector3(...camera.position)
            .sub(new Vector3(...directorAnchor(evaluated, anchor)))
            .applyAxisAngle(new Vector3(0, 1, 0), -evaluated.transform.rotation[1])
            .toArray()
        const point = {position: camera.position, lookAt: camera.target, fov: camera.fov}
        const clip: DirectorPathClip = {
            id: existing?.id ?? studioId('follow'),
            kind,
            targetKind: 'camera',
            targetId: selectedId!,
            start: existing?.start ?? start,
            end: existing?.end ?? end,
            waypoints: existing?.waypoints ?? [
                {...point, id: studioId('wp'), time: start},
                {...point, id: studioId('wp'), time: end}
            ],
            follow: {
                targetObjectId: actor.id,
                offset,
                anchor,
                continuousLookAt: kind === 'follow_static' || continuous,
                lockedPosition: camera.position
            },
            createdAt: new Date().toISOString()
        }
        onChange({
            ...scene,
            timeline: {
                ...timeline,
                duration: Math.max(timeline.duration, end),
                pathClips: [...paths.filter((c) => c.id !== clip.id), clip]
            }
        })
    }

    const showActor = variant === 'actor-motion' || (variant === 'auto' && object?.kind === 'actor')
    const showCamera =
        variant === 'camera-follow' || (variant === 'auto' && Boolean(camera) && object?.kind !== 'actor')
    const showLight = variant === 'auto' && Boolean(scene.lights.find((l) => l.id === selectedId))
    const bodyPresetOptions = DIRECTOR_ACTOR_BODY_PRESET_OPTIONS.map((option) => ({
        value: option.value,
        label: translate(option.labelKey)
    }))

    if (showActor && object?.kind === 'actor') {
        const meta: DirectorActorMeta = object.actorMeta ?? {
            heightMeters: directorActorHeight(object),
            locomotion: 'idle' as const,
            identifyColor: object.color
        }
        const update = (patch: Partial<typeof meta>) =>
            onChange({
                ...scene,
                objects: scene.objects.map((o) =>
                    o.id === object.id
                        ? {
                              ...o,
                              actorMeta: {...meta, ...patch},
                              ...(patch.heightMeters
                                  ? {
                                        transform: {
                                            ...o.transform,
                                            scale: o.transform.scale.map(
                                                (v) => (v * patch.heightMeters!) / directorActorHeight(o)
                                            ) as Vec
                                        }
                                    }
                                  : {}),
                              ...(patch.identifyColor ? {color: patch.identifyColor} : {})
                          }
                        : o
                )
            })
        const moving = (scene.timeline?.pathClips ?? []).some(
            (c) =>
                c.targetId === object.id &&
                c.waypoints.some(
                    (p) => new Vector3(...p.position).distanceTo(new Vector3(...c.waypoints[0].position)) > 0.5
                )
        )
        return (
            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.previz.inspector.8f22c5f1')}
            >
                <div className="director-section-title">
                    <strong>{translate('components.studio.director.director.previz.inspector.8f22c5f1')}</strong>
                </div>
                <label className="director-field">
                    <span>{translate('components.studio.director.director.previz.inspector.5860ddc7')}</span>
                    <Select
                        aria-label={translate('components.studio.director.director.previz.inspector.5860ddc7')}
                        size="small"
                        disabled={object.locked}
                        value={
                            bodyPresetOptions.some((option) => option.value === meta.bodyPreset)
                                ? meta.bodyPreset
                                : DIRECTOR_ACTOR_BODY_PRESET_IDS.standard
                        }
                        options={bodyPresetOptions}
                        onChange={(bodyPreset) => {
                            const oldWidth = directorActorBodyPresetWidth(meta.bodyPreset)
                            const width = directorActorBodyPresetWidth(bodyPreset)
                            onChange({
                                ...scene,
                                objects: scene.objects.map((o) =>
                                    o.id === object.id
                                        ? {
                                              ...o,
                                              actorMeta: {...meta, bodyPreset},
                                              transform: {
                                                  ...o.transform,
                                                  scale: [
                                                      (o.transform.scale[0] * width) / oldWidth,
                                                      o.transform.scale[1],
                                                      (o.transform.scale[2] * width) / oldWidth
                                                  ]
                                              }
                                          }
                                        : o
                                )
                            })
                        }}
                    />
                </label>
                <label className="director-field">
                    <span>{translate('components.studio.director.director.previz.inspector.a3b05a7d')}</span>
                    <InputNumber
                        size="small"
                        min={0.8}
                        max={2.2}
                        step={0.05}
                        disabled={object.locked}
                        value={directorActorHeight(object)}
                        onChange={(v) => v !== null && update({heightMeters: v})}
                    />
                </label>
                <div className="director-field">
                    <span>{translate('components.studio.director.director.previz.inspector.5ff184de')}</span>
                    <StudioCanvasDropdownPopover
                        open={
                            legacyMotionOpen &&
                            !object.locked &&
                            !scene.timeline?.actionClips?.some((clip) => clip.actorId === object.id)
                        }
                        onOpenChange={setLegacyMotionOpen}
                        placement="topRight"
                        autoAdjustOverflow
                        ariaLabel={translate('components.studio.director.director.previz.inspector.38220b97')}
                        activeKey={meta.locomotion}
                        items={[
                            {
                                key: 'idle',
                                label: translate('components.studio.director.director.previz.inspector.62ef7b38')
                            },
                            {
                                key: 'walk',
                                label: translate('components.studio.director.director.previz.inspector.8cbfa18c')
                            },
                            {
                                key: 'run',
                                label: translate('components.studio.director.director.previz.inspector.52c24a5f')
                            }
                        ]}
                        onSelect={(key) => update({locomotion: key as DirectorActorMeta['locomotion']})}
                        trigger={
                            <StudioCanvasTooltip
                                title={
                                    object.locked
                                        ? translate('components.studio.director.director.previz.inspector.1fd08d2f')
                                        : scene.timeline?.actionClips?.some((clip) => clip.actorId === object.id)
                                          ? translate('components.studio.director.director.previz.inspector.0b5d7975')
                                          : translate('components.studio.director.director.previz.inspector.2e9eeee7')
                                }
                            >
                                <StudioPanelSelectTrigger
                                    className="director-legacy-motion"
                                    ariaLabel={translate(
                                        'components.studio.director.director.previz.inspector.38220b97'
                                    )}
                                    label={
                                        meta.locomotion === 'run'
                                            ? translate('components.studio.director.director.previz.inspector.52c24a5f')
                                            : meta.locomotion === 'walk'
                                              ? translate(
                                                    'components.studio.director.director.previz.inspector.8cbfa18c'
                                                )
                                              : translate(
                                                    'components.studio.director.director.previz.inspector.62ef7b38'
                                                )
                                    }
                                    disabled={Boolean(
                                        object.locked ||
                                        scene.timeline?.actionClips?.some((clip) => clip.actorId === object.id)
                                    )}
                                />
                            </StudioCanvasTooltip>
                        }
                    />
                </div>
                <label className="director-field">
                    <span>{translate('components.studio.director.director.previz.inspector.cd83ac02')}</span>
                    <ColorPicker
                        size="small"
                        disabled={object.locked}
                        value={meta.identifyColor}
                        onChangeComplete={(v) => update({identifyColor: v.toHexString()})}
                    />
                </label>
                {moving &&
                meta.locomotion === 'idle' &&
                !scene.timeline?.actionClips?.some((clip) => clip.actorId === object.id) ? (
                    <p className="director-field__hint" role="status">
                        {translate('components.studio.director.director.previz.inspector.58c27666')}
                    </p>
                ) : null}
            </section>
        )
    }

    const light = scene.lights.find((l) => l.id === selectedId)
    if (showLight && light) {
        return (
            <section
                className="director-control-section director-control-section--flat"
                aria-label={translate('components.studio.director.director.previz.inspector.5a5972d6')}
            >
                <div className="director-section-title">
                    <strong>{light.name}</strong>
                </div>
                <label className="director-field">
                    {translate('components.studio.director.director.previz.inspector.45bb0e88')}
                    <Switch
                        size="small"
                        checked={light.enabled}
                        onChange={(enabled) =>
                            onChange({
                                ...scene,
                                lights: scene.lights.map((l) => (l.id === light.id ? {...l, enabled} : l))
                            })
                        }
                    />
                </label>
                <label className="director-field">
                    {translate('components.studio.director.director.previz.inspector.968608b7')}
                    <InputNumber
                        size="small"
                        min={0}
                        max={20}
                        step={0.1}
                        value={light.intensity}
                        onChange={(intensity) =>
                            intensity !== null &&
                            onChange({
                                ...scene,
                                lights: scene.lights.map((l) => (l.id === light.id ? {...l, intensity} : l))
                            })
                        }
                    />
                </label>
            </section>
        )
    }

    if (!showCamera || !camera) return null

    const cameraLocked = Boolean(bookmark?.locked || (selectedId === 'main-camera' && scene.mainCameraLocked))

    return (
        <section
            className={`director-control-section director-control-section--flat${cameraLocked ? ' is-locked' : ''}`}
            aria-label={translate('components.studio.director.director.previz.inspector.6f9831b6')}
        >
            <div className="director-section-title">
                <strong>{translate('components.studio.director.director.previz.inspector.6f9831b6')}</strong>
            </div>
            <label className="director-field">
                <span>{translate('components.studio.director.director.previz.inspector.bbff5ff0')}</span>
                <Select
                    aria-label={translate('components.studio.director.director.previz.inspector.289db10e')}
                    size="small"
                    placeholder={translate('components.studio.director.director.previz.inspector.5e04d117')}
                    disabled={cameraLocked}
                    value={target}
                    onChange={setTarget}
                    options={actors.map((a) => ({value: a.id, label: a.name}))}
                />
            </label>
            <label className="director-field">
                <span>{translate('components.studio.director.director.previz.inspector.e0b53f14')}</span>
                <Select
                    aria-label={translate('components.studio.director.director.previz.inspector.e0b53f14')}
                    size="small"
                    disabled={cameraLocked}
                    value={kind}
                    onChange={setKind}
                    options={[
                        {
                            value: 'follow_relative',
                            label: translate('components.studio.director.director.previz.inspector.a486fd64')
                        },
                        {
                            value: 'follow_track',
                            label: translate('components.studio.director.director.previz.inspector.20b7ee05')
                        },
                        {
                            value: 'follow_static',
                            label: translate('components.studio.director.director.previz.inspector.53d49f16')
                        }
                    ]}
                />
            </label>
            <label className="director-field">
                <span>{translate('components.studio.director.director.previz.inspector.d74e396f')}</span>
                <Select
                    aria-label={translate('components.studio.director.director.previz.inspector.d74e396f')}
                    size="small"
                    disabled={cameraLocked}
                    value={anchor}
                    onChange={setAnchor}
                    options={[
                        {
                            value: 'origin',
                            label: translate('components.studio.director.director.previz.inspector.8ff65744')
                        },
                        {
                            value: 'chest',
                            label: translate('components.studio.director.director.previz.inspector.58db9f61')
                        },
                        {
                            value: 'head',
                            label: translate('components.studio.director.director.previz.inspector.f67d8774')
                        }
                    ]}
                />
            </label>
            <label className="director-field">
                <span>{translate('components.studio.director.director.previz.inspector.879d7682')}</span>
                <Switch
                    size="small"
                    checked={kind === 'follow_static' || continuous}
                    disabled={cameraLocked || kind === 'follow_static'}
                    onChange={setContinuous}
                />
            </label>
            <Button block size="small" type="primary" disabled={cameraLocked} onClick={addFollow}>
                {translate('components.studio.director.director.previz.inspector.ab99a408')}
            </Button>
        </section>
    )
}
