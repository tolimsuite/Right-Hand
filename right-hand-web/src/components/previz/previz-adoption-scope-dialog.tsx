'use client'

import {useTranslation} from '@/locales'
import {useMemo, useState} from 'react'
import {Button, Modal} from 'antd'
import type {GlbObject} from '@/utils/previz/glb-objects'
import type {PrevizScene} from '@/types/previz'
import type {PrevizBuildOperation} from '@/utils/previz/build-adoption'

export function PrevizAdoptionScopeDialog({
    objects,
    scene,
    editorVersion,
    targetNodeId,
    onChoose
}: {
    objects: GlbObject[]
    scene: PrevizScene
    editorVersion: string
    targetNodeId?: string
    onChoose: (operation: PrevizBuildOperation | null) => void
}) {
    const translate = useTranslation()
    const [query, setQuery] = useState(''),
        [selected, setSelected] = useState<string[]>([])
    const [limit, setLimit] = useState(150)
    const parentIds = useMemo(() => new Set(objects.map((o) => o.parentId)), [objects])
    const matches = objects.filter(
        (o) =>
            !o.bone &&
            (o.mesh || parentIds.has(o.id)) &&
            (query ? `${o.name} ${o.id}`.toLocaleLowerCase().includes(query.toLocaleLowerCase()) : o.depth < 2)
    )
    const choices = matches.slice(0, limit)
    const target = scene.nodes.find((n) => n.id === targetNodeId && n.kind === 'GLB' && !n.locked)
    const choose = (kind: PrevizBuildOperation['kind']) =>
        onChoose({
            version: 1,
            kind,
            editorVersion,
            sceneDigest: 'manual-selection',
            targetNodeIds:
                kind === 'MODIFY' && target
                    ? [target.id]
                    : kind === 'REBUILD_SCENE'
                      ? scene.nodes.filter((n) => !n.parentId && !['CAMERA', 'LIGHT'].includes(n.kind)).map((n) => n.id)
                      : [],
            outputObjectIds: kind === 'MODIFY' ? [] : selected,
            baseNodes: scene.nodes
        })
    return (
        <Modal
            title={translate('components.previz.previz.adoption.scope.dialog.ffadee9f')}
            open
            centered
            rootClassName="pv-modal"
            footer={null}
            onCancel={() => onChoose(null)}
        >
            <p>{translate('components.previz.previz.adoption.scope.dialog.8278b7d5')}</p>
            <input
                aria-label={translate('components.previz.previz.adoption.scope.dialog.c7b652e6')}
                placeholder={translate('components.previz.previz.adoption.scope.dialog.89b8a51c')}
                value={query}
                onChange={(e) => {
                    setQuery(e.target.value)
                    setLimit(150)
                }}
            />
            <div className="pv-adoption-objects">
                {choices.map((object) => (
                    <label key={object.id} style={{paddingLeft: 12 + Math.min(object.depth, 8) * 12}}>
                        <input
                            type="checkbox"
                            checked={selected.includes(object.id)}
                            onChange={(event) =>
                                setSelected((current) =>
                                    event.target.checked
                                        ? [...current, object.id]
                                        : current.filter((id) => id !== object.id)
                                )
                            }
                        />
                        <span>{object.name}</span>
                    </label>
                ))}
            </div>
            {matches.length > limit ? (
                <Button onClick={() => setLimit((value) => value + 150)}>
                    {translate('components.previz.previz.adoption.scope.dialog.025ed81b', {
                        p0: choices.length ?? '',
                        p1: matches.length ?? ''
                    })}
                </Button>
            ) : null}
            <p className="pv-muted">
                {translate('components.previz.previz.adoption.scope.dialog.7354a91b', {p0: selected.length ?? ''})}
            </p>
            <div className="pv-adoption-actions">
                <Button type="primary" disabled={!selected.length} onClick={() => choose('ADD')}>
                    {translate('components.previz.previz.adoption.scope.dialog.f414519e')}
                </Button>
                {target ? (
                    <Button onClick={() => choose('MODIFY')}>
                        {translate('components.previz.previz.adoption.scope.dialog.e3596f25', {p0: target.name ?? ''})}
                    </Button>
                ) : null}
                <Button
                    danger
                    disabled={
                        !selected.length || scene.nodes.some((n) => n.locked && !['CAMERA', 'LIGHT'].includes(n.kind))
                    }
                    onClick={() => choose('REBUILD_SCENE')}
                >
                    {translate('components.previz.previz.adoption.scope.dialog.11379d66')}
                </Button>
                <Button onClick={() => onChoose(null)}>
                    {translate('components.previz.previz.adoption.scope.dialog.d75a7216')}
                </Button>
            </div>
        </Modal>
    )
}
