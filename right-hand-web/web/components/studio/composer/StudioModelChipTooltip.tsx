'use client'

export function StudioModelChipTooltipTitle({ label, description }: {
  label: string
  description?: string | null
}) {
  const intro = String(description || '').trim()
  if (!intro) return <>{label}</>
  return (
    <span className="studio-model-chip-tooltip">
      <strong className="studio-model-chip-tooltip__name">{label}</strong>
      <span className="studio-model-chip-tooltip__desc">{intro}</span>
    </span>
  )
}
