'use client'
import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, Input, Modal} from 'antd'
import {DeleteOutlined, DownloadOutlined, ImportOutlined, PlusOutlined, SearchOutlined} from '@ant-design/icons'
import type {DirectorActorActionClip, DirectorSceneData} from '@/types'
import {appendDirectorActorAction, DIRECTOR_ACTOR_ACTIONS} from '@/utils/studio/director-actor-actions'
import {downloadDirectorActionTemplate, readDirectorActionFile} from '@/utils/studio/director-action-library'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {StudioPanelSelectTrigger} from '@/components/studio/composer/studio-panel-select-trigger'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {useDirectorPlaybackStore} from './director-playback-store'
import {serializeDirectorProject} from './director-project-io'
import {DirectorActionPreview} from './director-action-preview'
import './director-action-library-styles'

type Category = 'all' | 'move' | 'daily' | 'emotion' | 'sport'
const groups: Record<string, Category> = {
    walk: 'move',
    run: 'move',
    crouch: 'move',
    sit: 'move',
    kneel: 'move',
    reach: 'move',
    stretch: 'move',
    crouch_cry: 'emotion',
    cheer: 'emotion',
    bow: 'emotion',
    wave: 'emotion',
    nod: 'emotion',
    shake_head: 'emotion',
    march: 'move',
    tiptoe: 'move',
    wave_both: 'emotion',
    jump: 'sport',
    squat_repeat: 'sport',
    lunge: 'sport',
    punch: 'sport',
    kick: 'sport',
    throw: 'sport',
    push: 'sport',
    pull: 'sport',
    dance: 'sport'
}

export function DirectorActionLibraryDialog({
    open,
    scene,
    actorId,
    onChange,
    onClose,
    onApplied
}: {
    open: boolean
    scene: DirectorSceneData
    actorId?: string | null
    onChange: (scene: DirectorSceneData) => void
    onClose: () => void
    onApplied: (id: string) => void
}) {
    const translate = useTranslation()
    return (
        <Modal
            open={open}
            centered
            width={1040}
            title={
                <span>
                    {translate('components.studio.director.director.action.library.dialog.a90080bb')}
                    <small className="director-motion-subtitle">
                        {translate('components.studio.director.director.action.library.dialog.9bb11a42')}
                    </small>
                </span>
            }
            className="create-flow-modal director-motion-modal"
            footer={null}
            onCancel={onClose}
            destroyOnHidden
        >
            {open ? <ActionLibrary scene={scene} actorId={actorId} onChange={onChange} onApplied={onApplied} /> : null}
        </Modal>
    )
}

function ActionLibrary({
    scene,
    actorId,
    onChange,
    onApplied
}: Omit<Parameters<typeof DirectorActionLibraryDialog>[0], 'open' | 'onClose'>) {
    const translate = useTranslation()
    const [source, setSource] = useState<'official' | 'imported'>('official'),
        [category, setCategory] = useState<Category>('all'),
        [search, setSearch] = useState(''),
        [selected, setSelected] = useState('walk'),
        [speed, setSpeed] = useState(1),
        [target, setTarget] = useState(actorId ?? ''),
        [menu, setMenu] = useState(false),
        [busy, setBusy] = useState(false),
        [error, setError] = useState('')
    const input = useRef<HTMLInputElement>(null),
        flight = useRef(false),
        live = useRef(scene),
        alive = useRef(true)
    useEffect(() => {
        alive.current = true
        return () => {
            alive.current = false
        }
    }, [])
    useEffect(() => {
        live.current = scene
    }, [scene])
    const actors = scene.objects.filter((o) => o.kind === 'actor'),
        actor = actors.find((o) => o.id === target) ?? actors.find((o) => !o.locked)
    const library = scene.actionLibrary ?? [],
        asset = library.find((a) => a.id === selected)
    const official = DIRECTOR_ACTOR_ACTIONS.filter((a) => a.key !== 'pose'),
        action = official.find((a) => a.key === selected)
    const label =
            asset?.name ??
            action?.label ??
            translate('components.studio.director.director.action.library.dialog.f185cdeb'),
        duration = asset?.duration ?? 6
    const clip: DirectorActorActionClip = {
        id: 'preview',
        actorId: 'preview',
        action: asset ? 'imported' : (action?.key ?? 'stand'),
        start: 0,
        end: duration,
        speed,
        intensity: 1,
        blendIn: 0,
        ...(asset ? {motion: asset, assetId: asset.id, assetName: asset.name} : {})
    }
    const choose = (id: string) => {
        setSelected(id)
        setError('')
    }
    const importFile = async (file?: File) => {
        if (!file || flight.current) return
        flight.current = true
        setBusy(true)
        setError('')
        try {
            const asset = await readDirectorActionFile(file)
            if (!alive.current) return
            const current = live.current
            if ((current.actionLibrary?.length ?? 0) >= 32)
                throw new Error(translate('components.studio.director.director.action.library.dialog.52c22ab8'))
            const next = {...current, actionLibrary: [...(current.actionLibrary ?? []), asset]}
            serializeDirectorProject(next)
            onChange(next)
            setSource('imported')
            choose(asset.id)
        } catch (e) {
            if (alive.current)
                setError(
                    e instanceof Error
                        ? e.message
                        : translate('components.studio.director.director.action.library.dialog.7d22fefe')
                )
        } finally {
            flight.current = false
            if (alive.current) setBusy(false)
        }
    }
    const reason = !actor
        ? translate('components.studio.director.director.action.library.dialog.5cd6087a')
        : actor.locked
          ? translate('components.studio.director.director.action.library.dialog.7aa4f6be')
          : ''
    const add = () => {
        if (!actor || reason) return
        try {
            const source = asset ? {...clip, end: asset.duration, speed: 1} : undefined
            const result = appendDirectorActorAction(
                scene,
                actor.id,
                clip.action,
                useDirectorPlaybackStore.getState().playhead,
                source
            )
            serializeDirectorProject(result.scene)
            onChange(result.scene)
            useDirectorPlaybackStore.getState().setPlaying(false)
            useDirectorPlaybackStore.getState().setPlayhead(result.clip.start)
            onApplied(actor.id)
            setError('')
        } catch (e) {
            setError((e as Error).message)
        }
    }
    const list =
        source === 'official'
            ? official
                  .filter(
                      (a) =>
                          (category === 'all' || (groups[a.key] ?? 'daily') === category) &&
                          [a.label, a.description].some((s) => s.includes(search.trim()))
                  )
                  .map((a) => ({
                      id: a.key,
                      name: a.label,
                      detail: a.description,
                      tag: translate('components.studio.director.director.action.library.dialog.793f2545')
                  }))
            : library
                  .filter((a) => a.name.includes(search.trim()))
                  .map((a) => ({
                      id: a.id,
                      name: a.name,
                      detail: translate('components.studio.director.director.action.library.dialog.d5efa86f', {
                          p0: a.duration.toFixed(1) ?? '',
                          p1: a.frames.length ?? ''
                      }),
                      tag: a.source.toUpperCase()
                  }))
    return (
        <div className="director-motion-library">
            <section
                className="director-motion-browser"
                aria-label={translate('components.studio.director.director.action.library.dialog.fb34ec79')}
            >
                <div
                    className="director-motion-tabs"
                    role="tablist"
                    aria-label={translate('components.studio.director.director.action.library.dialog.bd629cdd')}
                >
                    {(['official', 'imported'] as const).map((s) => (
                        <button
                            type="button"
                            role="tab"
                            aria-selected={source === s}
                            key={s}
                            onClick={() => {
                                setSource(s)
                                setSearch('')
                            }}
                        >
                            {s === 'official'
                                ? translate('components.studio.director.director.action.library.dialog.b75e6345')
                                : translate('components.studio.director.director.action.library.dialog.c4fb0b8f')}
                            <span>{s === 'official' ? official.length : library.length}</span>
                        </button>
                    ))}
                </div>
                <div className="director-motion-search">
                    <Input
                        prefix={<SearchOutlined />}
                        placeholder={translate('components.studio.director.director.action.library.dialog.e2eca474')}
                        aria-label={translate('components.studio.director.director.action.library.dialog.e2eca474')}
                        value={search}
                        onChange={(e) => setSearch(e.target.value)}
                        allowClear
                    />
                    <StudioCanvasTooltip
                        title={translate('components.studio.director.director.action.library.dialog.50f15a13')}
                    >
                        <Button
                            icon={<ImportOutlined />}
                            aria-label={translate('components.studio.director.director.action.library.dialog.b4ffa165')}
                            loading={busy}
                            onClick={() => input.current?.click()}
                        />
                    </StudioCanvasTooltip>
                    <input
                        hidden
                        type="file"
                        accept=".bvh,.json"
                        ref={input}
                        onChange={(e) => {
                            void importFile(e.target.files?.[0])
                            e.target.value = ''
                        }}
                    />
                </div>
                {source === 'official' ? (
                    <div
                        className="director-motion-categories"
                        role="tablist"
                        aria-label={translate('components.studio.director.director.action.library.dialog.65d13407')}
                    >
                        {(
                            [
                                {
                                    id: 'all',
                                    label: translate(
                                        'components.studio.director.director.action.library.dialog.a163379e'
                                    )
                                },
                                {
                                    id: 'move',
                                    label: translate(
                                        'components.studio.director.director.action.library.dialog.80c87bf1'
                                    )
                                },
                                {
                                    id: 'daily',
                                    label: translate(
                                        'components.studio.director.director.action.library.dialog.4f182ba8'
                                    )
                                },
                                {
                                    id: 'emotion',
                                    label: translate(
                                        'components.studio.director.director.action.library.dialog.fac807bf'
                                    )
                                },
                                {
                                    id: 'sport',
                                    label: translate(
                                        'components.studio.director.director.action.library.dialog.9c39b9f2'
                                    )
                                }
                            ] as const
                        ).map((c) => (
                            <button
                                key={c.id}
                                type="button"
                                role="tab"
                                aria-selected={category === c.id}
                                onClick={() => setCategory(c.id)}
                            >
                                {c.label}
                            </button>
                        ))}
                    </div>
                ) : null}
                <div className="director-motion-grid">
                    {list.map((a) => (
                        <button
                            key={a.id}
                            type="button"
                            aria-pressed={selected === a.id}
                            className={selected === a.id ? 'is-selected' : ''}
                            onClick={() => choose(a.id)}
                        >
                            <strong>{a.name}</strong>
                            <small>{a.detail}</small>
                            <em>
                                {selected === a.id
                                    ? translate('components.studio.director.director.action.library.dialog.55e7d7c4')
                                    : source === 'official'
                                      ? translate('components.studio.director.director.action.library.dialog.b040e510')
                                      : a.tag}
                            </em>
                        </button>
                    ))}
                    {!list.length ? (
                        <div className="director-motion-empty">
                            <ImportOutlined />
                            <strong>
                                {search
                                    ? translate('components.studio.director.director.action.library.dialog.7a5745b1')
                                    : translate('components.studio.director.director.action.library.dialog.71fd02c1')}
                            </strong>
                            <p>{translate('components.studio.director.director.action.library.dialog.1b859077')}</p>
                            <Button onClick={() => input.current?.click()}>
                                {translate('components.studio.director.director.action.library.dialog.b4ffa165')}
                            </Button>
                        </div>
                    ) : null}
                </div>
                <footer>
                    <p>{translate('components.studio.director.director.action.library.dialog.78fe80d0')}</p>
                    <Button
                        type="text"
                        size="small"
                        icon={<DownloadOutlined />}
                        onClick={downloadDirectorActionTemplate}
                    >
                        {translate('components.studio.director.director.action.library.dialog.13e3ffd3')}
                    </Button>
                </footer>
            </section>
            <section
                className="director-motion-player"
                aria-label={translate('components.studio.director.director.action.library.dialog.1c6f5bdd')}
            >
                <header>
                    <span>{translate('components.studio.director.director.action.library.dialog.28f09a1a')}</span>
                    <strong>{label}</strong>
                    {asset ? (
                        <StudioCanvasTooltip
                            title={translate('components.studio.director.director.action.library.dialog.f10dca1e')}
                        >
                            <Button
                                type="text"
                                size="small"
                                icon={<DeleteOutlined />}
                                aria-label={translate(
                                    'components.studio.director.director.action.library.dialog.240de83a'
                                )}
                                onClick={() => {
                                    onChange({...scene, actionLibrary: library.filter((a) => a.id !== asset.id)})
                                    choose('walk')
                                    setSource('official')
                                }}
                            />
                        </StudioCanvasTooltip>
                    ) : (
                        <small>{translate('components.studio.director.director.action.library.dialog.b75e6345')}</small>
                    )}
                </header>
                <DirectorActionPreview clip={clip} />
                <div className="director-motion-speed">
                    <span>{translate('components.studio.director.director.action.library.dialog.86b63431')}</span>
                    {[0.5, 1, 1.5].map((s) => (
                        <button type="button" key={s} aria-pressed={speed === s} onClick={() => setSpeed(s)}>
                            {s}×
                        </button>
                    ))}
                </div>
            </section>
            <footer className="director-motion-apply">
                <div className="director-motion-target">
                    <span>{translate('components.studio.director.director.action.library.dialog.c995e518')}</span>
                    <StudioCanvasDropdownPopover
                        open={menu}
                        onOpenChange={setMenu}
                        ariaLabel={translate('components.studio.director.director.action.library.dialog.aacf0d19')}
                        placement="topLeft"
                        items={actors.map((a) => ({key: a.id, label: a.name}))}
                        onSelect={setTarget}
                        trigger={
                            <StudioPanelSelectTrigger
                                label={
                                    actor?.name ??
                                    translate('components.studio.director.director.action.library.dialog.4eaa22e3')
                                }
                                ariaLabel={translate(
                                    'components.studio.director.director.action.library.dialog.aacf0d19'
                                )}
                            />
                        }
                    />
                </div>
                <StudioCanvasTooltip
                    title={
                        reason ||
                        translate('components.studio.director.director.action.library.dialog.d1bc2e1c', {
                            p0: label ?? ''
                        })
                    }
                >
                    <Button type="primary" icon={<PlusOutlined />} disabled={Boolean(reason)} onClick={add}>
                        {translate('components.studio.director.director.action.library.dialog.99312f34')}
                    </Button>
                </StudioCanvasTooltip>
            </footer>
            {error ? (
                <div className="director-motion-error" role="alert">
                    {error}
                </div>
            ) : null}
        </div>
    )
}
