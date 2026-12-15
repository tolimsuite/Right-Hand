import type { ReactNode } from 'react'
import { useStudioUiStore } from '@/stores/studio-ui'
import { StudioIconGlyph, type StudioIconName } from './studio-icon-glyph'

export type StudioChromeIconName = StudioIconName

export function StudioChromeIcon({
  name,
  fallback,
  className,
  size = 16
}: {
  name: StudioChromeIconName
  fallback: ReactNode
  className?: string
  size?: number | string
}) {
  const mode = useStudioUiStore((state) => state.studioMode)
  if (mode !== 'free') return fallback
  return <StudioIconGlyph name={name} width={size} height={size} className={className} />
}
