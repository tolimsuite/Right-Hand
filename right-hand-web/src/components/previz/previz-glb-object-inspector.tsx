'use client'

import {useTranslation} from '@/locales'
import {useMemo, useState} from 'react'
import {Color} from 'three'
import type {PrevizAsset, PrevizCommand, PrevizNode, PrevizScene, Vec3} from '@/types/previz'
import {dataUrlBytes, inspectGlb} from '@/utils/previz/runtime'
import {Choice, NumberField} from './previz-controls'
import {PrevizKeyframeAction} from './previz-keyframe-action'
import {setKey} from '@/utils/previz/core'
import {objectEditsAt} from '@/utils/previz/object-animation'
import {glbObjectsForNode} from '@/utils/previz/glb-objects'

export function PrevizGlbObjectInspector({
    node,
    asset,
    update,
    selectedId,
    onSelect,
    scene,
    frame = 0,
    execute
}: {
    node: PrevizNode
    asset?: PrevizAsset
    update: (patch: Partial<Omit<PrevizNode, 'id'>>) => void
    selectedId?: string
    onSelect?: (id?: string) => void
    scene?: PrevizScene
    frame?: number
    execute?: (commands: PrevizCommand[]) => void
}) {
    const translate = useTranslation()
    const [selected, setSelected] = useState('')
    const model = useMemo(() => {
        try {
            if (!asset)
                return {
                    parts: [],
                    clips: [],
                    error: translate('components.previz.previz.glb.object.inspector.61037012')
                }
            const json = inspectGlb(dataUrlBytes(asset.dataUrl))
            type SourceNode = {name?: string; mesh?: number; camera?: number; extras?: {hf_id?: unknown}}
            const nodes = (json.nodes || []) as SourceNode[]
            const counts = new Map<string, number>()
            nodes.forEach((part) => {
                if (typeof part.extras?.hf_id === 'string')
                    counts.set(part.extras.hf_id, (counts.get(part.extras.hf_id) || 0) + 1)
            })
            const allowed = new Set(glbObjectsForNode(node, asset).map((part) => part.id))
            const parts = nodes.flatMap((part, index) => {
                const id = part.extras?.hf_id
                if (typeof id !== 'string' || !allowed.has(id) || !id.trim() || id.length > 200 || counts.get(id) !== 1)
                    return []
                const materialIndex =
                    part.mesh === undefined ? undefined : json.meshes?.[part.mesh]?.primitives?.[0]?.material
                const rgba =
                    materialIndex === undefined
                        ? undefined
                        : json.materials?.[materialIndex]?.pbrMetallicRoughness?.baseColorFactor
                const color =
                    Array.isArray(rgba) && rgba.length >= 3
                        ? new Color(rgba[0], rgba[1], rgba[2]).getHexString()
                        : 'ffffff'
                return [
                    {
                        id,
                        name:
                            part.name ||
                            translate('components.previz.previz.glb.object.inspector.2dc19527', {p0: index + 1}),
                        mesh: part.mesh !== undefined,
                        color: `#${color}`
                    }
                ]
            })
            const clips = ((json.animations || []) as {name?: string}[]).map((clip, index) => ({
                index,
                name:
                    clip.name?.slice(0, 120) ||
                    translate('components.previz.previz.glb.object.inspector.1a89447e', {p0: index + 1}),
                sourceName: clip.name && clip.name.length <= 200 ? clip.name : undefined
            }))
            return {parts, clips, error: ''}
        } catch {
            return {parts: [], clips: [], error: translate('components.previz.previz.glb.object.inspector.3575d428')}
        }
    }, [asset?.dataUrl, node.assetObjectIds, translate])
    const part = model.parts.find((item) => item.id === (onSelect ? selectedId : selected))
    const tracks = scene?.timeline.tracks.filter((t) => t.nodeId === node.id && t.objectId) || []
    const value = part ? objectEditsAt(node, tracks, frame)?.[part.id] || {} : {}
    const patch = (next: NonNullable<PrevizNode['assetOverrides']>[string]) => {
        if (!part || node.locked) return
        const animated: PrevizCommand[] = []
        let evolving = scene
        const staticPatch = {...next}
        for (const [key, channel] of [
            ['positionOffset', 'position'],
            ['rotationOffset', 'rotation'],
            ['scaleMultiplier', 'scale']
        ] as const) {
            if (
                next[key] &&
                evolving &&
                execute &&
                tracks.some((t) => t.objectId === part.id && t.channel === channel)
            ) {
                const command = setKey(evolving, node.id, channel, frame, next[key]!, part.id)
                animated.push(command)
                if (command.type === 'timeline.replace') evolving = {...evolving, timeline: command.timeline}
                delete staticPatch[key]
            }
        }
        if (animated.length) execute?.(animated)
        if (Object.keys(staticPatch).length)
            update({
                assetOverrides: {
                    ...node.assetOverrides,
                    [part.id]: {...node.assetOverrides?.[part.id], ...staticPatch}
                }
            })
    }
    return (
        <>
            {model.clips.length ? (
                <details className="pv-glb-object-editor">
                    <summary>
                        {translate('components.previz.previz.glb.object.inspector.3632d36d', {
                            p0: model.clips.length ?? ''
                        })}
                    </summary>
                    <Choice
                        showLabel
                        label={translate('components.previz.previz.glb.object.inspector.2a218c83')}
                        disabled={node.locked}
                        value={
                            node.assetPlayback?.clipIndex === undefined ? 'all' : String(node.assetPlayback.clipIndex)
                        }
                        items={[
                            {
                                key: 'all',
                                label: translate('components.previz.previz.glb.object.inspector.3adca94c')
                            },
                            ...model.clips.map((clip) => ({key: String(clip.index), label: clip.name}))
                        ]}
                        onChange={(value) => {
                            const clip = model.clips.find((item) => String(item.index) === value)
                            update({
                                assetPlayback: clip
                                    ? {
                                          clipIndex: clip.index,
                                          ...(clip.sourceName ? {clipName: clip.sourceName} : {}),
                                          loop: false
                                      }
                                    : undefined
                            })
                        }}
                    />
                    {node.assetPlayback ? (
                        <label className="pv-color-field">
                            {translate('components.previz.previz.glb.object.inspector.1dbdb277')}
                            <input
                                type="checkbox"
                                aria-label={translate('components.previz.previz.glb.object.inspector.3e4bc992')}
                                disabled={node.locked}
                                checked={node.assetPlayback.loop}
                                onChange={(event) =>
                                    update({assetPlayback: {...node.assetPlayback!, loop: event.target.checked}})
                                }
                            />
                        </label>
                    ) : null}
                    <p className="pv-muted">{translate('components.previz.previz.glb.object.inspector.fd6ce39c')}</p>
                </details>
            ) : null}
            <details className="pv-glb-object-editor" open={Boolean(selectedId)}>
                <summary>
                    {translate('components.previz.previz.glb.object.inspector.aa63b56a', {
                        p0: model.parts.length ?? ''
                    })}
                </summary>
                {model.error ? (
                    <p role="alert">{model.error}</p>
                ) : !model.parts.length ? (
                    <p>{translate('components.previz.previz.glb.object.inspector.e3f1c46b')}</p>
                ) : (
                    <>
                        <Choice
                            showLabel
                            label={translate('components.previz.previz.glb.object.inspector.bce0d955')}
                            value={part?.id || ''}
                            disabled={node.locked}
                            items={[
                                {
                                    key: '',
                                    label: translate('components.previz.previz.glb.object.inspector.28910ed6')
                                },
                                ...model.parts.map((item) => ({key: item.id, label: item.name}))
                            ]}
                            onChange={(value) => {
                                setSelected(value)
                                onSelect?.(value || undefined)
                            }}
                        />
                        {part ? (
                            <>
                                <p className="pv-muted">
                                    {translate('components.previz.previz.glb.object.inspector.4305b568')}
                                </p>
                                {(
                                    [
                                        [
                                            'positionOffset',
                                            translate('components.previz.previz.glb.object.inspector.e14ae6db'),
                                            [0, 0, 0]
                                        ],
                                        [
                                            'rotationOffset',
                                            translate('components.previz.previz.glb.object.inspector.04ef9851'),
                                            [0, 0, 0]
                                        ],
                                        [
                                            'scaleMultiplier',
                                            translate('components.previz.previz.glb.object.inspector.a4de715e'),
                                            [1, 1, 1]
                                        ]
                                    ] as const
                                ).map(([key, label, fallback]) => (
                                    <div key={key}>
                                        <div className="pv-property-label">
                                            <span>{label}</span>
                                            {scene && execute ? (
                                                <PrevizKeyframeAction
                                                    label={label}
                                                    disabled={node.locked}
                                                    onClick={() =>
                                                        execute([
                                                            setKey(
                                                                scene,
                                                                node.id,
                                                                key === 'positionOffset'
                                                                    ? 'position'
                                                                    : key === 'rotationOffset'
                                                                      ? 'rotation'
                                                                      : 'scale',
                                                                frame,
                                                                [...(value[key] || fallback)] as Vec3,
                                                                part.id
                                                            )
                                                        ])
                                                    }
                                                />
                                            ) : null}
                                        </div>
                                        <div className="pv-vector">
                                            {[0, 1, 2].map((axis) => (
                                                <NumberField
                                                    key={axis}
                                                    label={`${label} ${'XYZ'[axis]}`}
                                                    value={
                                                        (value[key]?.[axis] ?? fallback[axis]) *
                                                        (key === 'rotationOffset' ? 180 / Math.PI : 1)
                                                    }
                                                    min={key === 'scaleMultiplier' ? 0.01 : -1000}
                                                    max={key === 'scaleMultiplier' ? 100 : 1000}
                                                    step={key === 'rotationOffset' ? 1 : 0.1}
                                                    onChange={(number) => {
                                                        const vector = [...(value[key] || fallback)] as Vec3
                                                        vector[axis] =
                                                            number * (key === 'rotationOffset' ? Math.PI / 180 : 1)
                                                        patch({[key]: vector})
                                                    }}
                                                />
                                            ))}
                                        </div>
                                    </div>
                                ))}
                                <label className="pv-color-field">
                                    {translate('components.previz.previz.glb.object.inspector.bb5aa789')}
                                    <input
                                        type="checkbox"
                                        aria-label={translate('components.previz.previz.glb.object.inspector.a18241a3')}
                                        checked={value.visible ?? true}
                                        onChange={(event) => patch({visible: event.target.checked})}
                                    />
                                </label>
                                <label className="pv-color-field">
                                    {translate('components.previz.previz.glb.object.inspector.9f5be735')}
                                    <input
                                        type="color"
                                        aria-label={translate('components.previz.previz.glb.object.inspector.af5f6917')}
                                        value={value.color || part.color}
                                        onChange={(event) => patch({color: event.target.value})}
                                    />
                                </label>
                                <button
                                    type="button"
                                    disabled={
                                        node.locked ||
                                        (!node.assetOverrides?.[part.id] && !tracks.some((t) => t.objectId === part.id))
                                    }
                                    onClick={() => {
                                        const remaining = {...node.assetOverrides}
                                        delete remaining[part.id]
                                        if (scene && execute)
                                            execute([
                                                {
                                                    type: 'node.update',
                                                    id: node.id,
                                                    patch: {assetOverrides: remaining}
                                                },
                                                {
                                                    type: 'timeline.replace',
                                                    timeline: {
                                                        ...scene.timeline,
                                                        tracks: scene.timeline.tracks.filter(
                                                            (t) => t.nodeId !== node.id || t.objectId !== part.id
                                                        )
                                                    },
                                                    shots: scene.shots
                                                }
                                            ])
                                        else update({assetOverrides: remaining})
                                    }}
                                >
                                    {translate('components.previz.previz.glb.object.inspector.7af48a6a')}
                                </button>
                            </>
                        ) : (
                            <p className="pv-muted">
                                {translate('components.previz.previz.glb.object.inspector.ecb73bd2')}
                            </p>
                        )}
                    </>
                )}
            </details>
        </>
    )
}
