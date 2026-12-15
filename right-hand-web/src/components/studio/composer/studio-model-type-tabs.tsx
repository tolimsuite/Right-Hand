'use client'

import { StudioSegmentedTabs } from './studio-segmented-tabs'

export function StudioModelTypeTabs<T extends string>({ options, value, onChange }: {
  options: readonly { value: T; label: string }[]
  value: T
  onChange: (value: T) => void
}) {
  return <StudioSegmentedTabs options={options} value={value} onChange={onChange}
    ariaLabel="模型类型" className="studio-model-menu__tabs" />
}
