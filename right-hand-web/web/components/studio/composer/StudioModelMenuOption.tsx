'use client'

import type { UserModelListItem } from '@/types/business-api'
import { resolveUserModelProviderLogo } from '@/utils/userModelOption'
import { StudioModelProviderIcon } from './StudioModelProviderIcon'
import './studio-canvas-dropdown.css'

export function StudioModelMenuOption({ item, selected, onSelect }: {
  item: UserModelListItem
  selected: boolean
  onSelect: () => void
}) {
  const name = String(item.modelName || '').trim() || item.modelCode
  const intro = String(item.description || '').trim()
  return (
    <button type="button" role="option" aria-selected={selected} className={selected ? 'is-active' : ''}
      data-model-code={item.modelCode} title={name}
      onClick={(event) => { event.stopPropagation(); onSelect() }}>
      <i aria-hidden><StudioModelProviderIcon logo={resolveUserModelProviderLogo(item)} name={name} /></i>
      <span className="studio-model-menu__text">
        <strong>{name}</strong>
        {intro ? <small title={intro}>{intro}</small> : null}
      </span>
    </button>
  )
}
