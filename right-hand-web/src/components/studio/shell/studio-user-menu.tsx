'use client'

import { StarFilled } from '@ant-design/icons'
import { useState } from 'react'
import { CanvasPopover as StudioCanvasPopover } from "@/components/canvas/chrome/canvas-popover"
import { LOCAL_STUDIO_CREDITS, StudioCreditMenuPanel } from './studio-credit-menu-panel'
import './studio-user-menu-styles'

export function StudioCreditMenu() {
  const [open, setOpen] = useState(false)

  return (
    <StudioCanvasPopover
      open={open}
      onOpenChange={setOpen}
      trigger="click"
      placement="bottomRight"
      arrow={false}
      content={<StudioCreditMenuPanel balance={LOCAL_STUDIO_CREDITS} />}
      classNames={{ root: 'studio-user-menu-popover' }}
    >
      <button
        type="button"
        className="studio-credit-menu__trigger"
        aria-label={`积分 ${LOCAL_STUDIO_CREDITS}`}
        aria-haspopup="dialog"
        aria-expanded={open}
      >
        <StarFilled className="studio-credit-menu__trigger-icon" aria-hidden />
        <span>{LOCAL_STUDIO_CREDITS.toLocaleString('zh-CN')}</span>
      </button>
    </StudioCanvasPopover>
  )
}
