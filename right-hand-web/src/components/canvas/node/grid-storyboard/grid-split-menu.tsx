'use client'

import { CanvasPopover } from '../../chrome/canvas-popover'
import { useMemo, useState } from 'react'
import { AppstoreOutlined, RightOutlined } from '@ant-design/icons'
import { GRID_MAX_EDGE, GRID_PRESETS } from '@/utils/studio/image-grid-session'
import '@/components/studio/composer/studio-canvas-dropdown-styles'
import '@/components/studio/composer/studio-image-ai-tools-styles'

const POPOVER_CLASS =
  'composer-popover composer-popover--canvas canvas-dropdown-popover'

export function GridSplitMenu({
  onSelect,
  onSelectRegion
}: {
  onSelect: (rows: number, columns: number) => void
  onSelectRegion?: () => void
}) {
  const [customOpen, setCustomOpen] = useState(false)
  const [hover, setHover] = useState<{ rows: number; cols: number }>({ rows: 1, cols: 1 })

  const presets = useMemo(() => GRID_PRESETS, [])

  return (
    <div className="canvas-dropdown-menu canvas-popover-scroll grid-split-menu" role="menu" aria-label="宫格切分">
      {presets.map((item) => (
        <button
          key={item.key}
          type="button"
          role="menuitem"
          className="canvas-dropdown-menu__item"
          onClick={() => onSelect(item.rows, item.columns)}
        >
          <i aria-hidden><AppstoreOutlined /></i>
          <span>{item.label}</span>
        </button>
      ))}
      <span className="grid-split-menu__divider" aria-hidden />
      {onSelectRegion ? <button type="button" role="menuitem" className="canvas-dropdown-menu__item" onClick={onSelectRegion}>
        <i aria-hidden><AppstoreOutlined /></i><span>自定义区域</span>
      </button> : null}
      <CanvasPopover
        open={customOpen}
        onOpenChange={setCustomOpen}
        trigger="hover"
        placement="rightTop"
        arrow={false}
        mouseEnterDelay={0.08}
        classNames={{ root: POPOVER_CLASS }}
        content={(
          <div className="grid-custom-panel" aria-label="自定义宫格">
            <strong>自定义宫格</strong>
            <div
              className="grid-custom-panel__board"
              style={{ gridTemplateColumns: `repeat(${GRID_MAX_EDGE}, 1fr)` }}
              onMouseLeave={() => setHover({ rows: 1, cols: 1 })}
            >
              {Array.from({ length: GRID_MAX_EDGE * GRID_MAX_EDGE }, (_, index) => {
                const row = Math.floor(index / GRID_MAX_EDGE) + 1
                const col = (index % GRID_MAX_EDGE) + 1
                const active = row <= hover.rows && col <= hover.cols
                return (
                  <button
                    key={`${row}-${col}`}
                    type="button"
                    className={`grid-custom-panel__cell${active ? ' is-active' : ''}`}
                    aria-label={`${row}×${col}`}
                    disabled={row * col < 2}
                    onMouseEnter={() => setHover({ rows: row, cols: col })}
                    onClick={() => {
                      onSelect(row, col)
                      setCustomOpen(false)
                    }}
                  />
                )
              })}
            </div>
            <span className="grid-custom-panel__hint">{hover.rows} × {hover.cols}</span>
          </div>
        )}
      >
        <button
          type="button"
          role="menuitem"
          className="canvas-dropdown-menu__item grid-split-menu__custom"
        >
          <i aria-hidden><AppstoreOutlined /></i>
          <span>自定义</span>
          <RightOutlined className="grid-split-menu__chevron" />
        </button>
      </CanvasPopover>
    </div>
  )
}
