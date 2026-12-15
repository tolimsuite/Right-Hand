'use client'

import { revealCanvasChrome } from '../../chrome/canvas-chrome-motion'

import { forwardRef, memo, useCallback, useImperativeHandle, useLayoutEffect, useRef } from 'react'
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
import { useUiStore } from '@/stores/canvas/ui'
import type { TextBackgroundId } from '@/types'
import { placeNodeMediaToolbar, type MediaToolbarRect } from '@/utils/studio/node-media-toolbar'
import { dispatchTextEditorCommand } from '@/utils/studio/text-editor-events'
import { CanvasDropdownPopover } from '../../chrome/canvas-dropdown-menu'
import { CanvasToolbarButton } from '../../chrome/canvas-toolbar-button'

export interface TextEditingToolbarHandle {
  reposition: (selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => void
}

const BACKGROUNDS: Array<{ key: TextBackgroundId; label: string; color: string }> = [
  { key: 'neutral', label: '默认', color: 'var(--ant-color-bg-container)' },
  { key: 'paper', label: '纸白', color: 'var(--ant-orange-1)' },
  { key: 'mist', label: '雾蓝', color: 'var(--ant-cyan-1)' },
  { key: 'lavender', label: '淡紫', color: 'var(--ant-purple-1)' },
  { key: 'sage', label: '鼠尾草', color: 'var(--ant-green-1)' }
]

export const TextEditingToolbar = memo(forwardRef<TextEditingToolbarHandle, { nodeId: string; exiting: boolean }>(
  function TextEditingToolbar({ nodeId, exiting }, ref) {
    const elementRef = useRef<HTMLDivElement>(null)
    const canvasMode = useUiStore((state) => state.canvasMode)
    const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
    const updateNodeData = useUiStore((state) => state.updateNodeData)
    const selectNodes = useUiStore((state) => state.selectNodes)

    const reposition = useCallback((selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => {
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
    }, [exiting, node])

    useImperativeHandle(ref, () => ({ reposition }), [reposition])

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
        aria-label={`${node.data.title}文本编辑工具栏`}
        style={{ left: -9999, top: 0 }}
        onPointerDown={(event) => event.preventDefault()}
      >
        <CanvasDropdownPopover
          ariaLabel="段落格式"
          activeKey={undefined}
          items={[
            { key: 'p', label: '段落' },
            { key: 'h1', label: '标题 1' },
            { key: 'h2', label: '标题 2' },
            { key: 'h3', label: '标题 3' }
          ]}
          onSelect={(key) => command({ type: 'format-block', value: key as 'p' | 'h1' | 'h2' | 'h3' })}
          trigger={<CanvasToolbarButton label="段落格式" showLabel caret icon={<MenuOutlined />} />}
        />
        <CanvasDropdownPopover
          ariaLabel="文本背景色"
          activeKey={background}
          items={BACKGROUNDS.map((item) => ({
            key: item.key,
            label: item.label,
            icon: <span className="h-3 w-3 rounded-sm border border-[var(--ant-color-border-secondary)]" style={{ background: item.color }} />
          }))}
          onSelect={(key) => {
            updateNodeData(node.id, { textBackground: key as TextBackgroundId }, true)
            selectNodes([node.id])
          }}
          trigger={<CanvasToolbarButton label="背景色" showLabel caret icon={<BgColorsOutlined />} />}
        />
        <span className="canvas-glass-toolbar__divider" aria-hidden />
        <CanvasToolbarButton label="粗体" icon={<BoldOutlined />} onClick={() => command({ type: 'bold' })} />
        <CanvasToolbarButton label="斜体" icon={<ItalicOutlined />} onClick={() => command({ type: 'italic' })} />
        <CanvasToolbarButton label="无序列表" icon={<UnorderedListOutlined />} onClick={() => command({ type: 'unordered-list' })} />
        <CanvasToolbarButton label="有序列表" icon={<OrderedListOutlined />} onClick={() => command({ type: 'ordered-list' })} />
        <CanvasToolbarButton label="分割线" icon={<span aria-hidden>—</span>} onClick={() => command({ type: 'divider' })} />
        <CanvasToolbarButton label="复制" icon={<CopyOutlined />} onClick={() => command({ type: 'copy' })} />
        <CanvasToolbarButton label="展开" icon={<ExpandAltOutlined />} onClick={() => command({ type: 'expand' })} />
      </div>
    )
  }
))
