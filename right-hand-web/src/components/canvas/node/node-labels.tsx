'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover} from '../chrome/canvas-popover'
import {useRef, useState} from 'react'
import {message} from 'antd'
import {CheckOutlined, DeleteOutlined, DownloadOutlined, TagOutlined} from '@ant-design/icons'
import type {CanvasNode, NodeData} from '@/types'
import {useUiStore} from '@/stores/canvas/ui'
import {useLabels} from '@/stores/canvas/labels'
import {findLabel, LABELS, nodeHasLabelContent} from '@/utils/studio/node-labels'
import {downloadMediaFile} from '@/utils/media-file-download'
import {triggerBrowserBlobDownload} from '@/utils/business/compose'
import {NodeIcon} from './node-icon'
import {CanvasTooltip} from '../chrome/canvas-tooltip'
import {resolveScriptNodeText} from '@/utils/studio/script-node'
import './node-labels-styles'

const popover = {root: 'composer-popover composer-popover--canvas label-popover'}

export function NodeLabelPicker({node}: {node: CanvasNode}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const setLabels = useUiStore((state) => state.setNodeLabels)
    const label = findLabel(node.data.labelColor)
    if (!nodeHasLabelContent(node.data) && !label) return null
    return (
        <CanvasPopover
            trigger="click"
            placement="bottom"
            arrow={false}
            open={open}
            onOpenChange={setOpen}
            classNames={popover}
            content={
                <div className="label-palette" aria-label={translate('components.canvas.node.node.labels.77a84c8a')}>
                    {LABELS.map((item) => (
                        <button
                            key={item.id}
                            type="button"
                            aria-label={item.name}
                            aria-pressed={label?.id === item.id}
                            style={{backgroundColor: item.color}}
                            onClick={() => {
                                setLabels([node.id], item.id)
                                setOpen(false)
                            }}
                        >
                            {label?.id === item.id && <CheckOutlined />}
                        </button>
                    ))}
                    {label && (
                        <button
                            className="label-clear"
                            type="button"
                            aria-label={translate('components.canvas.node.node.labels.842be805')}
                            onClick={() => {
                                setLabels([node.id])
                                setOpen(false)
                            }}
                        >
                            ×
                        </button>
                    )}
                </div>
            }
        >
            <button
                type="button"
                className="canvas-glass-toolbar__btn canvas-glass-toolbar__btn--labeled"
                aria-label={translate('components.canvas.node.node.labels.9f2e6df7')}
                aria-expanded={open}
            >
                <span className="label-icon">
                    <TagOutlined />
                    {label && <i style={{backgroundColor: label.color}} />}
                </span>
                <span>{translate('components.canvas.node.node.labels.9f2e6df7')}</span>
            </button>
        </CanvasPopover>
    )
}

export function NodeLabelDecoration({data}: {data: NodeData}) {
    const translate = useTranslation()
    const scopeKey = useUiStore((state) => state.scopeKey)
    const mode = useUiStore((state) => state.canvasMode)
    const active = useLabels((state) => (state.scopeKey === scopeKey ? state.active : null))
    const label = findLabel(data.labelColor)
    if (mode !== 'free' || data.flowBinding || !label) return null
    return (
        <>
            <CanvasTooltip title={translate('components.canvas.node.node.labels.7af2e866', {p0: label.name ?? ''})}>
                <span className="node-label-dot" style={{backgroundColor: label.color}} />
            </CanvasTooltip>
            {active === label.id && (
                <span
                    className="node-label-outline"
                    style={{
                        borderColor: label.color,
                        boxShadow: `0 0 12px ${label.color}88, inset 0 0 5px ${label.color}55`
                    }}
                />
            )}
        </>
    )
}

export function CanvasLabels() {
    const translate = useTranslation()
    const nodes = useUiStore((state) => state.nodes)
    const scopeKey = useUiStore((state) => state.scopeKey)
    const mode = useUiStore((state) => state.canvasMode)
    const active = useLabels((state) => (state.scopeKey === scopeKey ? state.active : null))
    const activate = useLabels((state) => state.activate)
    const [opened, setOpened] = useState<string | null>(null)
    const [busy, setBusy] = useState(false)
    const downloading = useRef(false)
    const download = async (group: CanvasNode[]) => {
        if (downloading.current) return
        downloading.current = true
        setBusy(true)
        let failed = 0
        try {
            for (const [index, node] of group.entries()) {
                try {
                    const name = `${index + 1}-${node.data.title}`.replace(/[<>:"/\\|?*\u0000-\u001f]/g, '_')
                    if (node.data.mediaUrl) await downloadMediaFile(node.data.mediaUrl, name)
                    else if (node.data.directorSceneId || node.data.gridStoryboard) {
                        const scene = node.data.directorSceneId
                            ? useUiStore.getState().directorScenes[node.data.directorSceneId]
                            : undefined
                        triggerBrowserBlobDownload(
                            new Blob(
                                [
                                    JSON.stringify(
                                        {
                                            node: node.data,
                                            scene
                                        },
                                        null,
                                        2
                                    )
                                ],
                                {type: 'application/json'}
                            ),
                            `${name}.json`
                        )
                    } else
                        triggerBrowserBlobDownload(
                            new Blob([resolveScriptNodeText(node.data)], {type: 'text/plain;charset=utf-8'}),
                            `${name}.txt`
                        )
                } catch {
                    failed++
                }
            }
            if (failed) message.warning(translate('components.canvas.node.node.labels.66e8f0b2', {p0: failed ?? ''}))
            else message.success(translate('components.canvas.node.node.labels.fa62ef8a'))
        } finally {
            downloading.current = false
            setBusy(false)
        }
    }
    if (mode !== 'free') return null
    return (
        <div
            className="canvas-labels nodrag nopan nowheel"
            aria-label={translate('components.canvas.node.node.labels.e7d02154')}
            onPointerDown={(event) => event.stopPropagation()}
        >
            {LABELS.map((label) => {
                const group = nodes.filter((node) => !node.data.flowBinding && node.data.labelColor === label.id)
                if (!group.length) return null
                return (
                    <CanvasPopover
                        key={label.id}
                        trigger="click"
                        placement="top"
                        arrow={false}
                        classNames={popover}
                        open={opened === `${scopeKey}:${label.id}`}
                        onOpenChange={(open) => {
                            setOpened(open ? `${scopeKey}:${label.id}` : null)
                            if (open) activate(scopeKey, label.id)
                        }}
                        content={
                            <div className="label-group">
                                <header>
                                    <i style={{backgroundColor: label.color}} />
                                    {label.name}
                                    <span>
                                        {translate('components.canvas.node.node.labels.af95d57d', {
                                            p0: group.length ?? ''
                                        })}
                                    </span>
                                </header>
                                <div className="label-group__list">
                                    {group.map((node) => (
                                        <CanvasTooltip key={node.id} title={node.data.title}>
                                            <button
                                                type="button"
                                                onClick={() => {
                                                    useUiStore.getState().setNodeFilter('all')
                                                    useUiStore.getState().selectNodes([node.id])
                                                    window.dispatchEvent(
                                                        new CustomEvent('canvas:focus-node', {
                                                            detail: {nodeId: node.id}
                                                        })
                                                    )
                                                }}
                                            >
                                                <NodeIcon kind={node.data.kind} />
                                                <span>{node.data.title}</span>
                                            </button>
                                        </CanvasTooltip>
                                    ))}
                                </div>
                                <button
                                    type="button"
                                    disabled={busy}
                                    onClick={() => {
                                        void download(group)
                                    }}
                                >
                                    <DownloadOutlined />
                                    {busy
                                        ? translate('components.canvas.node.node.labels.0e007756')
                                        : translate('components.canvas.node.node.labels.1c6125c5')}
                                </button>
                                <button
                                    type="button"
                                    className="is-danger"
                                    onClick={() => {
                                        useUiStore.getState().setNodeLabels(group.map((node) => node.id))
                                        setOpened(null)
                                        activate(scopeKey, null)
                                    }}
                                >
                                    <DeleteOutlined />
                                    {translate('components.canvas.node.node.labels.5f9f50fd')}
                                </button>
                            </div>
                        }
                    >
                        <button
                            type="button"
                            className="canvas-labels__color"
                            style={{backgroundColor: label.color}}
                            aria-label={translate('components.canvas.node.node.labels.50665e2c', {
                                p0: label.name ?? '',
                                p1: group.length ?? ''
                            })}
                            aria-pressed={active === label.id}
                        />
                    </CanvasPopover>
                )
            })}
            {active && (
                <button
                    className="canvas-labels__close"
                    type="button"
                    aria-label={translate('components.canvas.node.node.labels.aee8f75f')}
                    onClick={() => {
                        activate(scopeKey, null)
                        setOpened(null)
                    }}
                >
                    ×
                </button>
            )}
        </div>
    )
}
