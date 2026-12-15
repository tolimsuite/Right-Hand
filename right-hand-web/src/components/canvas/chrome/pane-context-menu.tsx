'use client'

import {useTranslation} from '@/locales'
import {type RefObject, useState} from 'react'
import {
    AppstoreAddOutlined,
    CloudUploadOutlined,
    RightOutlined,
    RollbackOutlined,
    SaveOutlined,
    SnippetsOutlined
} from '@ant-design/icons'
import type {NodeKind} from '@/types'
import {allowedConnectionKinds} from '@/utils/studio/library-link'
import {PANE_ADD_MENU, type PaneMenuItemId, paneMenuItems} from '@/utils/studio/pane-menu'
import {useContextMenuPlacement} from '@/hooks/studio/use-context-menu-placement'
import {AddNodeMenuLabel} from './add-node-menu-label'

export interface PaneContextMenuProps {
    boundsRef: RefObject<HTMLElement | null>
    client: { x: number; y: number }
    canPaste: boolean
    canUndo: boolean
    saving: boolean
    sourceKind?: NodeKind
    connectionRole?: 'source' | 'target'
    platform: 'mac' | 'win'
    mode?: 'full' | 'add-only'
    canvasMode?: 'flow' | 'free'
    onAdd: (kind: NodeKind) => void
    onPaste: () => void
    onUndo: () => void
    onUpload: () => void
    onSave: () => void
    onClose: () => void
}

const MENU_ICON: Record<PaneMenuItemId, React.ReactNode> = {
    add: <AppstoreAddOutlined/>,
    paste: <SnippetsOutlined/>,
    undo: <RollbackOutlined/>,
    upload: <CloudUploadOutlined/>,
    save: <SaveOutlined/>
}

export function PaneContextMenu({
                                    boundsRef,
                                    client,
                                    canPaste,
                                    canUndo,
                                    saving,
                                    sourceKind,
                                    connectionRole = 'source',
                                    platform,
                                    mode = 'full',
                                    canvasMode = 'free',
                                    onAdd,
                                    onPaste,
                                    onUndo,
                                    onUpload,
                                    onSave,
                                    onClose
                                }: PaneContextMenuProps) {
    const translate = useTranslation()
    const [addOpen, setAddOpen] = useState(mode === 'add-only')
    const menuRef = useContextMenuPlacement({boundsRef, client})
    const flyoutRef = useContextMenuPlacement({
        boundsRef,
        anchorRef: menuRef,
        enabled: addOpen && mode === 'full'
    })
    const allowed = new Set(
        canvasMode === 'flow'
            ? ([] as NodeKind[])
            : allowedConnectionKinds(sourceKind, connectionRole, canvasMode)
    )
    const entries = PANE_ADD_MENU.filter((item) => allowed.has(item.kind))
    const command = (id: PaneMenuItemId) => {
        if (id === 'add') {
            if (canvasMode === 'flow') return
            setAddOpen((open) => !open)
            return
        }
        if (id === 'paste') onPaste()
        if (id === 'undo') onUndo()
        if (id === 'upload') onUpload()
        if (id === 'save') onSave()
        onClose()
    }

    return (
        <div
            ref={menuRef}
            className={`pane-context-menu${mode === 'add-only' ? ' pane-context-menu--add-only' : ''}`}
            role={mode === 'full' ? 'menu' : 'dialog'}
            aria-label={mode === 'full' ? translate('components.canvas.chrome.pane.context.menu.84254401') : translate('components.canvas.chrome.pane.context.menu.5bb97f7b')}
        >
            {mode === 'full' ? (
                <div className="pane-context-menu__root">
                    {paneMenuItems({canPaste, canUndo, saving, platform})
                        .filter((item) => {
                            if (canvasMode === 'flow' && (item.id === 'add' || item.id === 'upload')) return false
                            return true
                        })
                        .map((item) => (
                            <button
                                key={item.id}
                                type="button"
                                role="menuitem"
                                disabled={item.disabled}
                                aria-haspopup={item.id === 'add' ? 'menu' : undefined}
                                aria-expanded={item.id === 'add' ? addOpen : undefined}
                                onClick={() => command(item.id)}
                            >
                                <i>{MENU_ICON[item.id]}</i>
                                <span>{item.label}</span>
                                {item.shortcut ? <small>{item.shortcut}</small> : null}
                                {item.id === 'add' ? <RightOutlined className="pane-context-menu__arrow"/> : null}
                            </button>
                        ))}
                </div>
            ) : null}

            {addOpen && canvasMode === 'free' ? (
                <div ref={flyoutRef} className="pane-context-menu__flyout"
                     aria-label={translate('components.canvas.chrome.pane.context.menu.1a4335a1')}>
                    {entries.map(({kind}) => (
                        <button key={kind} type="button" onClick={() => onAdd(kind)}>
                            <AddNodeMenuLabel kind={kind}/>
                        </button>
                    ))}
                </div>
            ) : null}
        </div>
    )
}
