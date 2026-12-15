import { Button, ConfigProvider } from 'antd'
import { ReloadOutlined } from '@ant-design/icons'
import type { ReactNode } from 'react'

export function CollectionToolbar({ children, trailing, active, onReset, label }: {
  children: ReactNode
  trailing?: ReactNode
  active?: boolean
  onReset?: () => void
  label?: string
}) {
  return (
    <section className="collection-toolbar" aria-label={label ?? '搜索与筛选'}>
      <ConfigProvider select={{ variant: 'filled' }}>
        <div className="collection-toolbar-controls">{children}</div>
      </ConfigProvider>
      <div className="collection-toolbar-actions">
        {active && onReset ? (
          <Button type="text" icon={<ReloadOutlined />} onClick={onReset}>
            重置
          </Button>
        ) : null}
        {trailing}
      </div>
    </section>
  )
}
