'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {Handle, type NodeProps, Position, useUpdateNodeInternals} from '@xyflow/react'
import {Modal} from 'antd'
import type {CanvasNode} from '@/types'
import {useUiStore} from '@/stores/canvas/ui'
import {nodeDimensions, rememberMediaAspectRatio} from '@/utils/studio/node-lod'
import {resolveScriptNodeText} from '@/utils/studio/script-node'
import {resolveDirectorNodePreviewUrl} from '@/utils/studio/director-scene'
import {ImagePendingPreview, NodeExternalTitle} from './node-external-title'
import {MediaPreview} from './media-preview'
import {NodeLabelDecoration} from './node-labels'

export function ReadOnlyNodeCard({id, data, selected}: NodeProps<CanvasNode>) {
    const translate = useTranslation()
    const [fullText, setFullText] = useState(false)
    const [intrinsic, setIntrinsic] = useState<{url: string; ratio: number} | null>(null)
    const edges = useUiStore((state) => state.edges)
    const directorPreview = useUiStore((state) =>
        data.kind === 'director' ? resolveDirectorNodePreviewUrl(data, state.directorScenes) : undefined
    )
    const text = resolveScriptNodeText(data)
    const mediaUrl = directorPreview || data.mediaUrl
    const dimensions = nodeDimensions({data}, intrinsic && intrinsic.url === mediaUrl ? intrinsic.ratio : null)
    const updateNodeInternals = useUpdateNodeInternals()
    useEffect(() => {
        const frame = requestAnimationFrame(() => updateNodeInternals(id))
        return () => cancelAnimationFrame(frame)
    }, [dimensions.width, dimensions.height, id, updateNodeInternals])
    const mediaKind = directorPreview
        ? 'image'
        : data.mediaKind || (data.kind === 'image' || data.kind === 'video' ? data.kind : undefined)
    const grid = data.gridStoryboard
    const media = Boolean(mediaUrl && mediaKind)
    const ports = (role: 'source' | 'target') => [
        ...new Set([
            null,
            ...edges
                .filter((edge) => edge[role] === id)
                .map((edge) => edge[role === 'source' ? 'sourceHandle' : 'targetHandle'] || null)
        ])
    ]

    return (
        <div
            className={`node-shell node-shell--titled${media ? ' node-shell--image' : ''}${selected ? ' is-selected' : ''}`}
            style={dimensions}
        >
            <NodeLabelDecoration data={data} />
            <NodeExternalTitle kind={data.kind} title={data.title} readOnly />
            <article
                className={`node-card node-card--${data.status} node-card--readonly${media ? ' node-card--image-only' : ''}${selected ? ' is-selected' : ''}`}
                style={dimensions}
                aria-label={translate('components.canvas.node.read.only.node.card.68e4a93d', {p0: data.title ?? ''})}
            >
                {grid ? (
                    <div
                        className="readonly-node__grid"
                        style={{
                            gridTemplateColumns: `repeat(${grid.columns}, minmax(0, 1fr))`,
                            gridTemplateRows: `repeat(${grid.rows}, minmax(0, 1fr))`
                        }}
                    >
                        {grid.cells.map((cell) => (
                            <div key={cell.id}>
                                {cell.mediaUrl ? (
                                    <MediaPreview
                                        kind={cell.mediaKind === 'video' ? 'video' : 'image'}
                                        mediaKind={cell.mediaKind || 'image'}
                                        mediaUrl={cell.mediaUrl}
                                        title={cell.title || data.title}
                                    />
                                ) : null}
                            </div>
                        ))}
                    </div>
                ) : media ? (
                    <MediaPreview
                        kind={data.kind}
                        mediaKind={mediaKind}
                        mediaUrl={mediaUrl!}
                        title={data.title}
                        onIntrinsicSize={(width, height) => {
                            const ratio = rememberMediaAspectRatio(mediaUrl!, width, height)
                            if (ratio)
                                setIntrinsic((previous) =>
                                    previous && previous.url === mediaUrl && previous.ratio === ratio
                                        ? previous
                                        : {
                                              url: mediaUrl!,
                                              ratio
                                          }
                                )
                        }}
                    />
                ) : text ? (
                    <div className="node-card__text-preview readonly-node__text nodrag nowheel">
                        <p>{text}</p>
                        <button type="button" onClick={() => setFullText(true)}>
                            {translate('components.canvas.node.read.only.node.card.db60792a')}
                        </button>
                    </div>
                ) : (
                    <ImagePendingPreview
                        kind={data.kind}
                        title={translate('components.canvas.node.read.only.node.card.3f187044')}
                    />
                )}
            </article>
            {(['target', 'source'] as const).flatMap((role) =>
                ports(role).map((port) => (
                    <Handle
                        key={`${role}:${port}`}
                        id={port || undefined}
                        type={role}
                        position={role === 'source' ? Position.Right : Position.Left}
                        isConnectable={false}
                        className="readonly-node__port"
                    />
                ))
            )}
            <Modal title={data.title} open={fullText} onCancel={() => setFullText(false)} footer={null} destroyOnHidden>
                <div className="readonly-node__full-text">{text}</div>
            </Modal>
        </div>
    )
}
