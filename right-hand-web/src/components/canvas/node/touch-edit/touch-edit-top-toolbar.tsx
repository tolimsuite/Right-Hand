'use client'

import {useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {AimOutlined, BorderOutlined, CloseOutlined, HighlightOutlined, UndoOutlined} from '@ant-design/icons'
import {Slider} from 'antd'
import {useUiStore} from '@/stores/canvas/ui'
import type {TouchEditTool} from '@/types'
import {undoTouchEditSession} from '@/utils/studio/touch-edit-session-model'
import {CanvasTooltip} from '../../chrome/canvas-tooltip'

function ToolButton({
    label,
    active,
    onClick,
    children
}: {
    label: string
    active?: boolean
    onClick: () => void
    children: ReactNode
}) {
    useTranslation()
    return (
        <CanvasTooltip title={label} placement="bottom">
            <button
                type="button"
                className={`touch-edit-bar__tool${active ? ' is-active' : ''}`}
                aria-label={label}
                onClick={onClick}
            >
                {children}
            </button>
        </CanvasTooltip>
    )
}

export function TouchEditTopToolbar({nodeId}: {nodeId: string}) {
    const translate = useTranslation()
    const session = useUiStore((state) => state.touchEditSession)
    const patchTouchEditSession = useUiStore((state) => state.patchTouchEditSession)
    const closeTouchEditSession = useUiStore((state) => state.closeTouchEditSession)

    if (!session || session.nodeId !== nodeId) return null

    const setTool = (tool: TouchEditTool) => {
        patchTouchEditSession({tool, draft: null, menuPhase: 'action', draftInstruction: ''})
    }

    const onUndo = () => {
        const next = undoTouchEditSession(session)
        patchTouchEditSession({
            draft: next.draft,
            edits: next.edits,
            menuPhase: next.menuPhase,
            activeRegionId: next.activeRegionId,
            history: next.history,
            draftInstruction: next.draftInstruction
        })
    }

    return (
        <div
            className="touch-edit-bar"
            role="toolbar"
            aria-label={translate('components.canvas.node.touch.edit.touch.edit.top.toolbar.e22376f3')}
        >
            <button
                type="button"
                className="touch-edit-bar__text-btn"
                aria-label={translate('components.canvas.node.touch.edit.touch.edit.top.toolbar.a62bb3a4')}
                onClick={() => closeTouchEditSession()}
            >
                <CloseOutlined />
                <span>{translate('components.canvas.node.touch.edit.touch.edit.top.toolbar.629e5cac')}</span>
            </button>
            <span className="touch-edit-bar__divider" />
            <ToolButton
                label={translate('components.canvas.node.touch.edit.touch.edit.top.toolbar.15ceff5a')}
                active={session.tool === 'point'}
                onClick={() => setTool('point')}
            >
                <AimOutlined />
            </ToolButton>
            <ToolButton
                label={translate('components.canvas.node.touch.edit.touch.edit.top.toolbar.5eef35ca')}
                active={session.tool === 'marquee'}
                onClick={() => setTool('marquee')}
            >
                <BorderOutlined />
            </ToolButton>
            <ToolButton
                label={translate('components.canvas.node.touch.edit.touch.edit.top.toolbar.e5ddb044')}
                active={session.tool === 'brush'}
                onClick={() => setTool('brush')}
            >
                <HighlightOutlined />
            </ToolButton>
            {session.tool === 'brush' ? (
                <div
                    className="touch-edit-bar__brush"
                    aria-label={translate('components.canvas.node.touch.edit.touch.edit.top.toolbar.a1d1bb55')}
                >
                    <Slider
                        min={0.01}
                        max={0.12}
                        step={0.005}
                        value={session.brushSize}
                        onChange={(value) => patchTouchEditSession({brushSize: Number(value)})}
                        tooltip={{formatter: null}}
                    />
                </div>
            ) : null}
            <span className="touch-edit-bar__divider" />
            <ToolButton
                label={translate('components.canvas.node.touch.edit.touch.edit.top.toolbar.041da4d4')}
                onClick={onUndo}
            >
                <UndoOutlined />
            </ToolButton>
        </div>
    )
}
