'use client'

import {useTranslation} from '@/locales'
import {revealCanvasChrome} from '../../chrome/canvas-chrome-motion'

import {forwardRef, memo, useCallback, useImperativeHandle, useLayoutEffect, useRef} from 'react'
import {
    BgColorsOutlined,
    BoldOutlined,
    CopyOutlined,
    ExpandAltOutlined,
    ItalicOutlined,
    MenuOutlined,
    OrderedListOutlined,
    UnorderedListOutlined
} from '@ant-design/icons'
import {useUiStore} from '@/stores/canvas/ui'
import type {TextBackgroundId} from '@/types'
import {type MediaToolbarRect, placeNodeMediaToolbar} from '@/utils/studio/node-media-toolbar'
import {dispatchTextEditorCommand} from '@/utils/studio/text-editor-events'
import {CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import {CanvasToolbarButton} from '../../chrome/canvas-toolbar-button'

export interface TextEditingToolbarHandle {
    reposition: (selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => void
}

const BACKGROUNDS: Array<{key: TextBackgroundId; labelKey: string; color: string}> = [
    {
        key: 'neutral',
        labelKey: 'components.canvas.node.text.text.editing.toolbar.1e87c839',
        color: 'var(--ant-color-bg-container)'
    },
    {key: 'paper', labelKey: 'components.canvas.node.text.text.editing.toolbar.36d8f515', color: 'var(--ant-orange-1)'},
    {key: 'mist', labelKey: 'components.canvas.node.text.text.editing.toolbar.42b791d8', color: 'var(--ant-cyan-1)'},
    {
        key: 'lavender',
        labelKey: 'components.canvas.node.text.text.editing.toolbar.73ec1e4d',
        color: 'var(--ant-purple-1)'
    },
    {key: 'sage', labelKey: 'components.canvas.node.text.text.editing.toolbar.a1e5c930', color: 'var(--ant-green-1)'}
]

export const TextEditingToolbar = memo(
    forwardRef<TextEditingToolbarHandle, {nodeId: string; exiting: boolean}>(function TextEditingToolbar(
        {nodeId, exiting},
        ref
    ) {
        const translate = useTranslation()
        const elementRef = useRef<HTMLDivElement>(null)
        const canvasMode = useUiStore((state) => state.canvasMode)
        const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
        const updateNodeData = useUiStore((state) => state.updateNodeData)
        const selectNodes = useUiStore((state) => state.selectNodes)

        const reposition = useCallback(
            (selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => {
                const element = elementRef.current
                if (exiting || !element || !node) return
                const size = {
                    width: Math.max(element.offsetWidth, element.scrollWidth, 120),
                    height: Math.max(element.offsetHeight, 36)
                }
                const entering = element.dataset.anchorNodeId !== node.id
                const position = placeNodeMediaToolbar(selectionRect, viewportRect, size)
                element.style.left = `${position.left}px`
                element.style.top = `${position.top}px`
                element.dataset.anchorNodeId = node.id
                element.dataset.placement = position.placement
                element.style.visibility = 'visible'
                element.style.pointerEvents = 'auto'
                if (entering) revealCanvasChrome(element, position.placement)
            },
            [exiting, node]
        )

        useImperativeHandle(ref, () => ({reposition}), [reposition])

        useLayoutEffect(() => {
            const element = elementRef.current
            if (!element || element.dataset.anchorNodeId === node?.id) return
            element.style.visibility = 'hidden'
            element.style.pointerEvents = 'none'
            delete element.dataset.anchorNodeId
        }, [node?.id])

        if (canvasMode !== 'free' || node?.data.kind !== 'text' || !node.data.textEditingEnabled) {
            return null
        }

        const command = (value: Parameters<typeof dispatchTextEditorCommand>[1]) => {
            dispatchTextEditorCommand(node.id, value)
        }
        const background = node.data.textBackground ?? 'neutral'

        return (
            <div
                ref={elementRef}
                className="node-media-toolbar canvas-glass-toolbar nodrag nowheel"
                role="toolbar"
                aria-hidden={exiting || undefined}
                inert={exiting}
                data-canvas-exiting={exiting ? '' : undefined}
                aria-label={translate('components.canvas.node.text.text.editing.toolbar.3015d7a5', {
                    p0: node.data.title ?? ''
                })}
                style={{left: -9999, top: 0}}
                onPointerDown={(event) => event.preventDefault()}
            >
                <CanvasDropdownPopover
                    ariaLabel={translate('components.canvas.node.text.text.editing.toolbar.aada0829')}
                    activeKey={undefined}
                    items={[
                        {key: 'p', label: translate('components.canvas.node.text.text.editing.toolbar.03e0de55')},
                        {key: 'h1', label: translate('components.canvas.node.text.text.editing.toolbar.da367063')},
                        {key: 'h2', label: translate('components.canvas.node.text.text.editing.toolbar.7ae24b49')},
                        {key: 'h3', label: translate('components.canvas.node.text.text.editing.toolbar.714e23bd')}
                    ]}
                    onSelect={(key) => command({type: 'format-block', value: key as 'p' | 'h1' | 'h2' | 'h3'})}
                    trigger={
                        <CanvasToolbarButton
                            label={translate('components.canvas.node.text.text.editing.toolbar.aada0829')}
                            showLabel
                            caret
                            icon={<MenuOutlined />}
                        />
                    }
                />
                <CanvasDropdownPopover
                    ariaLabel={translate('components.canvas.node.text.text.editing.toolbar.55e442a8')}
                    activeKey={background}
                    items={BACKGROUNDS.map((item) => ({
                        key: item.key,
                        label: translate(item.labelKey),
                        icon: (
                            <span
                                className="h-3 w-3 rounded-sm border border-[var(--ant-color-border-secondary)]"
                                style={{background: item.color}}
                            />
                        )
                    }))}
                    onSelect={(key) => {
                        updateNodeData(node.id, {textBackground: key as TextBackgroundId}, true)
                        selectNodes([node.id])
                    }}
                    trigger={
                        <CanvasToolbarButton
                            label={translate('components.canvas.node.text.text.editing.toolbar.f2e81dfb')}
                            showLabel
                            caret
                            icon={<BgColorsOutlined />}
                        />
                    }
                />
                <span className="canvas-glass-toolbar__divider" aria-hidden />
                <CanvasToolbarButton
                    label={translate('components.canvas.node.text.text.editing.toolbar.c9bba9f0')}
                    icon={<BoldOutlined />}
                    onClick={() => command({type: 'bold'})}
                />
                <CanvasToolbarButton
                    label={translate('components.canvas.node.text.text.editing.toolbar.df911520')}
                    icon={<ItalicOutlined />}
                    onClick={() => command({type: 'italic'})}
                />
                <CanvasToolbarButton
                    label={translate('components.canvas.node.text.text.editing.toolbar.dffe8774')}
                    icon={<UnorderedListOutlined />}
                    onClick={() => command({type: 'unordered-list'})}
                />
                <CanvasToolbarButton
                    label={translate('components.canvas.node.text.text.editing.toolbar.3ec93ee7')}
                    icon={<OrderedListOutlined />}
                    onClick={() => command({type: 'ordered-list'})}
                />
                <CanvasToolbarButton
                    label={translate('components.canvas.node.text.text.editing.toolbar.1e627431')}
                    icon={<span aria-hidden>—</span>}
                    onClick={() => command({type: 'divider'})}
                />
                <CanvasToolbarButton
                    label={translate('components.canvas.node.text.text.editing.toolbar.16fafb4f')}
                    icon={<CopyOutlined />}
                    onClick={() => command({type: 'copy'})}
                />
                <CanvasToolbarButton
                    label={translate('components.canvas.node.text.text.editing.toolbar.33193a16')}
                    icon={<ExpandAltOutlined />}
                    onClick={() => command({type: 'expand'})}
                />
            </div>
        )
    })
)
