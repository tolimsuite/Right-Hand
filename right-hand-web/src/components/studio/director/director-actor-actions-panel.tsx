'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {Button, InputNumber, Modal} from 'antd'
import {CopyOutlined, DeleteOutlined, PlusOutlined} from '@ant-design/icons'
import type {DirectorActorAction, DirectorActorActionClip, DirectorSceneData} from '@/types'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioPanelSelectTrigger} from '@/components/studio/composer/studio-panel-select-trigger'
import {
    appendDirectorActorAction,
    DIRECTOR_ACTOR_ACTIONS,
    directorActionLabel,
    removeDirectorActorAction,
    updateDirectorActorAction
} from '@/utils/studio/director-actor-actions'
import {useDirectorPlaybackStore} from './director-playback-store'
import './director-actor-actions-styles'

export function DirectorActorActionsPanel({
    scene,
    actorId,
    onChange,
    initialClipId,
    onOpenTimeline
}: {
    scene: DirectorSceneData
    actorId: string
    onChange: (scene: DirectorSceneData) => void
    initialClipId?: string
    onOpenTimeline?: () => void
}) {
    const translate = useTranslation()
    const [selectedId, setSelectedId] = useState(initialClipId)
    const [addOpen, setAddOpen] = useState(false)
    const [error, setError] = useState('')
    const actor = scene.objects.find((object) => object.id === actorId && object.kind === 'actor')
    const clips = (scene.timeline?.actionClips ?? [])
        .filter((clip) => clip.actorId === actorId)
        .sort((a, b) => a.start - b.start)
    const selected = clips.find((clip) => clip.id === selectedId) ?? clips[0]
    if (!actor) return null
    const commit = (work: () => DirectorSceneData) => {
        try {
            onChange(work())
            setError('')
        } catch (reason) {
            setError(
                reason instanceof Error
                    ? reason.message
                    : translate('components.studio.director.director.actor.actions.panel.8e6300b1')
            )
        }
    }
    const append = (action: DirectorActorAction, source?: DirectorActorActionClip) =>
        commit(() => {
            const result = appendDirectorActorAction(
                scene,
                actorId,
                action,
                useDirectorPlaybackStore.getState().playhead,
                source
            )
            setSelectedId(result.clip.id)
            useDirectorPlaybackStore.getState().setPlaying(false)
            useDirectorPlaybackStore.getState().setPlayhead(result.clip.start)
            onOpenTimeline?.()
            return result.scene
        })
    return (
        <div className="director-actor-actions">
            <p className="director-actor-actions__hint">
                {translate('components.studio.director.director.actor.actions.panel.d4cde3f3')}
            </p>
            {scene.timeline?.poseTracks?.some((track) => track.objectId === actorId && track.keyframes.length) ? (
                <p className="director-actor-actions__hint" role="status">
                    {translate('components.studio.director.director.actor.actions.panel.6e4b696e')}
                </p>
            ) : null}
            <div className="director-actor-actions__toolbar">
                <StudioCanvasDropdownPopover
                    open={addOpen && !actor.locked}
                    onOpenChange={setAddOpen}
                    placement="bottomLeft"
                    autoAdjustOverflow
                    ariaLabel={translate('components.studio.director.director.actor.actions.panel.55b26f15')}
                    items={DIRECTOR_ACTOR_ACTIONS}
                    onSelect={(key) => append(key as DirectorActorAction)}
                    trigger={
                        <StudioCanvasTooltip
                            title={
                                actor.locked
                                    ? translate('components.studio.director.director.actor.actions.panel.47d89a89')
                                    : translate('components.studio.director.director.actor.actions.panel.d34b6633')
                            }
                        >
                            <Button
                                size="small"
                                icon={<PlusOutlined />}
                                aria-label={translate(
                                    'components.studio.director.director.actor.actions.panel.67bbf07b'
                                )}
                                disabled={actor.locked}
                            >
                                {translate('components.studio.director.director.actor.actions.panel.67bbf07b')}
                            </Button>
                        </StudioCanvasTooltip>
                    }
                />
                {onOpenTimeline ? (
                    <Button size="small" onClick={onOpenTimeline}>
                        {translate('components.studio.director.director.actor.actions.panel.6aa09fc7')}
                    </Button>
                ) : null}
            </div>
            {!clips.length ? (
                <div className="director-actor-actions__empty">
                    {translate('components.studio.director.director.actor.actions.panel.c882e8d1')}
                </div>
            ) : null}
            <div
                className="director-actor-actions__list"
                role="group"
                aria-label={translate('components.studio.director.director.actor.actions.panel.4915d7f3')}
            >
                {clips.map((clip, index) => (
                    <button
                        key={clip.id}
                        type="button"
                        aria-pressed={clip.id === selected?.id}
                        className={clip.id === selected?.id ? 'is-active' : ''}
                        onClick={() => {
                            setSelectedId(clip.id)
                            setError('')
                            useDirectorPlaybackStore.getState().setPlaying(false)
                            useDirectorPlaybackStore.getState().setPlayhead(clip.start)
                        }}
                    >
                        <span>{index + 1}</span>
                        <strong>{clip.assetName ?? directorActionLabel(clip.action)}</strong>
                        <small>
                            {clip.start.toFixed(2)}–{clip.end.toFixed(2)} s
                        </small>
                    </button>
                ))}
            </div>
            {selected ? (
                <ActionClipForm
                    key={JSON.stringify([
                        selected.id,
                        selected.action,
                        selected.start,
                        selected.end,
                        selected.speed,
                        selected.intensity,
                        selected.blendIn,
                        selected.pose,
                        selected.motion?.id
                    ])}
                    clip={selected}
                    locked={Boolean(actor.locked)}
                    onSave={(patch) =>
                        commit(() =>
                            updateDirectorActorAction(scene, selected.id, {
                                ...patch,
                                ...(patch.action === 'pose' && !patch.pose ? {pose: {...actor.pose}} : {})
                            })
                        )
                    }
                    onSnapshot={() =>
                        commit(() =>
                            updateDirectorActorAction(scene, selected.id, {
                                action: 'pose',
                                pose: {...actor.pose}
                            })
                        )
                    }
                    onDuplicate={() => append(selected.action, selected)}
                    onDelete={() => commit(() => removeDirectorActorAction(scene, selected.id))}
                />
            ) : null}
            {error ? (
                <p className="director-actor-actions__error" role="alert">
                    {error}
                </p>
            ) : null}
            <p className="director-actor-actions__hint">
                {translate('components.studio.director.director.actor.actions.panel.9a5d84bc')}
            </p>
        </div>
    )
}

function ActionClipForm({
    clip,
    locked,
    onSave,
    onSnapshot,
    onDuplicate,
    onDelete
}: {
    clip: DirectorActorActionClip
    locked: boolean
    onSave: (patch: Partial<DirectorActorActionClip>) => void
    onSnapshot: () => void
    onDuplicate: () => void
    onDelete: () => void
}) {
    const translate = useTranslation()
    const [draft, setDraft] = useState(clip)
    const [open, setOpen] = useState(false)
    const field = (
        label: string,
        key: 'start' | 'end' | 'speed' | 'intensity' | 'blendIn',
        min: number,
        max: number,
        step: number
    ) => (
        <label className="director-action-field">
            <span>{label}</span>
            <InputNumber
                aria-label={label}
                min={min}
                max={max}
                step={step}
                precision={key === 'start' || key === 'end' ? 2 : undefined}
                disabled={locked}
                value={draft[key]}
                onChange={(value) => {
                    if (value !== null)
                        setDraft((current) => ({
                            ...current,
                            [key]: value
                        }))
                }}
            />
        </label>
    )
    return (
        <section
            className="director-action-form"
            aria-label={translate('components.studio.director.director.actor.actions.panel.1d3995bd')}
        >
            <div className="director-action-field director-action-field--wide">
                <span>{translate('components.studio.director.director.actor.actions.panel.a6d0daa2')}</span>
                <StudioCanvasDropdownPopover
                    open={open && !locked}
                    onOpenChange={setOpen}
                    placement="topLeft"
                    autoAdjustOverflow
                    ariaLabel={translate('components.studio.director.director.actor.actions.panel.a6d0daa2')}
                    items={
                        clip.action === 'imported'
                            ? [
                                  {
                                      key: 'imported',
                                      label:
                                          clip.assetName ??
                                          translate('components.studio.director.director.actor.actions.panel.b4ffa165')
                                  },
                                  ...DIRECTOR_ACTOR_ACTIONS
                              ]
                            : DIRECTOR_ACTOR_ACTIONS
                    }
                    activeKey={draft.action}
                    onSelect={(key) =>
                        setDraft((current) => ({
                            ...current,
                            action: key as DirectorActorAction,
                            assetId: key === 'imported' ? clip.assetId : undefined,
                            assetName: key === 'imported' ? clip.assetName : undefined,
                            motion: key === 'imported' ? clip.motion : undefined
                        }))
                    }
                    trigger={
                        <StudioPanelSelectTrigger
                            label={draft.assetName ?? directorActionLabel(draft.action)}
                            ariaLabel={translate('components.studio.director.director.actor.actions.panel.a6d0daa2')}
                            disabled={locked}
                        />
                    }
                />
            </div>
            {field(
                translate('components.studio.director.director.actor.actions.panel.a40b83e6'),
                'start',
                0,
                86400,
                1 / 30
            )}
            {field(
                translate('components.studio.director.director.actor.actions.panel.7b5d1e6d'),
                'end',
                1 / 30,
                86400,
                1 / 30
            )}
            {field(
                translate('components.studio.director.director.actor.actions.panel.7b47aebf'),
                'speed',
                0.25,
                3,
                0.25
            )}
            {field(
                translate('components.studio.director.director.actor.actions.panel.e2b881d0'),
                'intensity',
                0,
                1,
                0.1
            )}
            {field(
                translate('components.studio.director.director.actor.actions.panel.b31417a6'),
                'blendIn',
                0,
                2,
                0.05
            )}
            <div className="director-action-form__actions">
                <StudioCanvasTooltip
                    title={
                        locked
                            ? translate('components.studio.director.director.actor.actions.panel.47d89a89')
                            : translate('components.studio.director.director.actor.actions.panel.ef4b9e54')
                    }
                >
                    <Button
                        size="small"
                        type="primary"
                        aria-label={translate('components.studio.director.director.actor.actions.panel.ba058e8a')}
                        disabled={locked}
                        onClick={() => onSave(draft)}
                    >
                        {translate('components.studio.director.director.actor.actions.panel.ba058e8a')}
                    </Button>
                </StudioCanvasTooltip>
                <StudioCanvasTooltip
                    title={translate('components.studio.director.director.actor.actions.panel.47b71383')}
                >
                    <Button
                        size="small"
                        icon={<CopyOutlined />}
                        aria-label={translate('components.studio.director.director.actor.actions.panel.f5e727b1')}
                        disabled={locked}
                        onClick={onDuplicate}
                    />
                </StudioCanvasTooltip>
                <StudioCanvasTooltip
                    title={translate('components.studio.director.director.actor.actions.panel.e341bd11')}
                >
                    <Button
                        size="small"
                        danger
                        icon={<DeleteOutlined />}
                        aria-label={translate('components.studio.director.director.actor.actions.panel.c5069e8a')}
                        disabled={locked}
                        onClick={onDelete}
                    />
                </StudioCanvasTooltip>
            </div>
            <Button className="director-action-form__snapshot" size="small" disabled={locked} onClick={onSnapshot}>
                {translate('components.studio.director.director.actor.actions.panel.bc1101be')}
            </Button>
        </section>
    )
}

export function DirectorActorActionDialog({
    scene,
    clipId,
    onChange,
    onClose
}: {
    scene: DirectorSceneData
    clipId?: string
    onChange: (scene: DirectorSceneData) => void
    onClose: () => void
}) {
    const translate = useTranslation()
    const clip = scene.timeline?.actionClips?.find((item) => item.id === clipId)
    const actor = scene.objects.find((object) => object.id === clip?.actorId && object.kind === 'actor')
    return (
        <Modal
            open={Boolean(clip && actor)}
            title={translate('components.studio.director.director.actor.actions.panel.769c8f7a', {
                p0: actor?.name ?? translate('components.studio.director.director.actor.actions.panel.98540bab') ?? ''
            })}
            className="create-flow-modal director-action-modal"
            centered
            width={540}
            footer={null}
            onCancel={onClose}
            destroyOnHidden
        >
            {clip && actor ? (
                <DirectorActorActionsPanel
                    key={clip.id}
                    scene={scene}
                    actorId={actor.id}
                    initialClipId={clip.id}
                    onChange={onChange}
                />
            ) : null}
        </Modal>
    )
}
