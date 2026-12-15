'use client'

import { ConfigProvider, Modal } from 'antd'
import type { ReactNode } from 'react'

interface GlobalSettingStyleDialogProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  children: ReactNode
}

export function GlobalSettingStyleDialog({
  open,
  onOpenChange,
  children
}: GlobalSettingStyleDialogProps) {
  return (
    <ConfigProvider theme={{ token: { zIndexPopupBase: 12000 } }}>
      <Modal
        open={open}
        title="更多风格"
        width={840}
        footer={null}
        centered
        destroyOnHidden
        className="global-setting global-setting-style-modal"
        wrapClassName="create-flow-modal global-setting-style-modal-wrap"
        onCancel={() => onOpenChange(false)}
      >
        {children}
      </Modal>
    </ConfigProvider>
  )
}

export default GlobalSettingStyleDialog
