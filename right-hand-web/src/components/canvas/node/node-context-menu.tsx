'use client'

import {useTranslation} from '@/locales'
import {createPrevizFromImage} from '@/utils/studio/director-canvas-bridge'
import {useUiStore} from '@/stores/canvas/ui'
import {CopyOutlined, DeleteOutlined, FileAddOutlined, SnippetsOutlined} from '@ant-design/icons'
import type {XYPosition} from '@xyflow/react'
import type {RefObject} from 'react'
import {useContextMenuPlacement} from '@/hooks/studio/use-context-menu-placement'

export function NodeContextMenu({
                                    boundsRef,
                                    client,
                                    nodeId,
                                    canPaste,
                                    locked = false,
                                    variant = 'default',
                                    onCopy,
                                    onDuplicate,
                                    onPaste,
                                    onDelete,
                                    onCopyToClipboard
                                }: {
    boundsRef: RefObject<HTMLElement | null>
    nodeId?: string
    client: XYPosition
    canPaste: boolean
    locked?: boolean
    variant?: 'default' | 'grid_storyboard'
    onCopy: () => void
    onDuplicate: () => void
    onPaste: () => void
    onDelete: () => void
    onCopyToClipboard: () => void
}) {
    const translate = useTranslation()
    const menuRef = useContextMenuPlacement({boundsRef, client})
    const node = useUiStore(s => s.nodes.find(n => n.id === nodeId))
    const isGrid = variant === 'grid_storyboard'
    return (
        <div
            ref={menuRef}
            className="context-menu"
            role="menu"
            aria-label={isGrid ? translate('components.canvas.node.node.context.menu.0f7223d9') : translate('components.canvas.node.node.context.menu.73c0c2f2')}
        >
            {node?.data.kind === 'image' && node.data.mediaUrl &&
                <button role="menuitem" type="button" disabled={locked}
                        onClick={() => createPrevizFromImage(nodeId)}>{translate('components.canvas.node.node.context.menu.4683132e')}</button>}
            <button role="menuitem" type="button" disabled={locked} onClick={onDuplicate}>
                <FileAddOutlined/> {isGrid ? translate('components.canvas.node.node.context.menu.3392e522') : translate('components.canvas.node.node.context.menu.eb62bb5a')}
            </button>
            <button className="is-danger" role="menuitem" type="button" disabled={locked} onClick={onDelete}>
                <DeleteOutlined/> {isGrid ? translate('components.canvas.node.node.context.menu.a0bc60eb') : translate('components.canvas.node.node.context.menu.274c0925')}
            </button>
            <button role="menuitem" type="button" disabled={locked} onClick={onCopy}>
                <CopyOutlined/> {translate('components.canvas.node.node.context.menu.16fafb4f')}</button>
            <button role="menuitem" type="button" disabled={locked || !canPaste} onClick={onPaste}>
                <SnippetsOutlined/> {translate('components.canvas.node.node.context.menu.98713386')}</button>
            {!isGrid ? (
                <button role="menuitem" type="button" disabled={locked} onClick={onCopyToClipboard}>
                    <CopyOutlined/> {translate('components.canvas.node.node.context.menu.15ad98e6')}</button>
            ) : null}
        </div>
    )
}
