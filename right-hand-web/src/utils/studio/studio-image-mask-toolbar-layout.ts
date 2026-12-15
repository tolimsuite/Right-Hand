import type { StudioAgentDockRect } from '@/utils/studio/studio-node-agent-dock-layout'
import { STUDIO_IMAGE_EDIT_TOOLBAR_GAP_PX } from '@/utils/studio/studio-image-edit-toolbar-layout'

const VIEWPORT_MARGIN = 16

export function placeStudioImageMaskTopToolbar(
  selection: StudioAgentDockRect,
  viewport: StudioAgentDockRect,
  size: { width: number; height: number }
): { left: number; top: number; width: number; height: number } {
  const width = Math.min(size.width, Math.max(1, viewport.width - VIEWPORT_MARGIN * 2))
  const height = size.height
  const centeredLeft = selection.left + selection.width / 2 - width / 2
  const left = Math.max(
    viewport.left + VIEWPORT_MARGIN,
    Math.min(centeredLeft, viewport.right - width - VIEWPORT_MARGIN)
  )
  const top = selection.top - STUDIO_IMAGE_EDIT_TOOLBAR_GAP_PX - height
  return { left, top, width, height }
}
