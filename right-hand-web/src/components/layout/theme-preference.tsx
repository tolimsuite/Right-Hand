'use client'

import { MoonOutlined, SunOutlined } from '@ant-design/icons'
import { Segmented } from 'antd'
import { usePathname } from 'next/navigation'
import { supportsV10Theme } from '@/utils/v10-surface'
import { setV10Theme, useV10Theme } from '@/utils/v10-theme-preference'

const OPTIONS = [
  { label: '浅色', value: 'paper', icon: <SunOutlined aria-hidden /> },
  { label: '深色', value: 'graphite', icon: <MoonOutlined aria-hidden /> }
]

export function ThemePreference() {
  const current = useV10Theme()
  const pathname = usePathname() ?? '/'
  if (!supportsV10Theme(pathname)) return null

  return (
    <div className="user-menu-dropdown__item" role="group" aria-label="外观主题">
      <span>外观</span>
      <Segmented
        size="small"
        value={current}
        options={OPTIONS}
        aria-label="外观主题"
        onChange={(value) => setV10Theme(value === 'paper' ? 'paper' : 'graphite')}
      />
    </div>
  )
}
