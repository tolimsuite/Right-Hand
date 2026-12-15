'use client'

import {useTranslation} from '@/locales'
import type {KeyboardEvent} from 'react'
import {NodeResizeControl, type OnResize, type OnResizeEnd, type OnResizeStart, type ShouldResize} from '@xyflow/react'

interface VerticalResizeHandlesProps {
    label: string
    minHeight: number
    maxHeight?: number
    onResizeStart?: OnResizeStart
    onResize?: OnResize
    onResizeEnd?: OnResizeEnd
    shouldResize?: ShouldResize
    onKeyboardResize: (direction: 'expand' | 'shrink' | 'widen' | 'narrow', step: number) => void
}

export function VerticalResizeHandles({
                                          label,
                                          minHeight,
                                          maxHeight,
                                          onResizeStart,
                                          onResize,
                                          onResizeEnd,
                                          shouldResize,
                                          onKeyboardResize
                                      }: VerticalResizeHandlesProps) {
    const translate = useTranslation()
    const handleKeyDown = (event: KeyboardEvent<HTMLSpanElement>) => {
        const direction = event.key === 'ArrowUp'
            ? 'expand'
            : event.key === 'ArrowDown'
                ? 'shrink'
                : null
        if (!direction) return
        event.preventDefault()
        event.stopPropagation()
        onKeyboardResize(direction, event.shiftKey ? 48 : 24)
    }

    return (['top-left', 'top-right'] as const).map((position) => (
        <NodeResizeControl
            key={position}
            position={position}
            resizeDirection="vertical"
            minHeight={minHeight}
            maxHeight={maxHeight}
            className={`vertical-resize-control vertical-resize-control--${position} nodrag nopan`}
            shouldResize={shouldResize}
            onResizeStart={onResizeStart}
            onResize={onResize}
            onResizeEnd={onResizeEnd}
        >
      <span
          role="separator"
          aria-label={translate('components.canvas.node.vertical.resize.handles.9712af82', {p0: (label) ?? ''})}
          aria-orientation="horizontal"
          tabIndex={0}
          onKeyDown={handleKeyDown}
      >
        <i aria-hidden/>
      </span>
        </NodeResizeControl>
    ))
}
