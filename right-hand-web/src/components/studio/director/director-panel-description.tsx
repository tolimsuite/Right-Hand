import type { ReactNode } from 'react'

export function DirectorPanelDescription({ children }: { children: ReactNode }) {
  return <p className="director-panel-description">{children}</p>
}
