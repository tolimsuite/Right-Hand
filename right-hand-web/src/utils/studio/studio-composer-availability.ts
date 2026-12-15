import type { StudioCanvasNode, StudioMode } from '@/types/studio'
import type { StudioNodeAgentDockMode } from './studio-node-agent-dock-layout'

const FREE_CANVAS_SURFACE_KINDS = new Set<StudioCanvasNode['data']['kind']>(['director', 'smart_edit'])

export function shouldHideStudioNodeComposer(
  node: StudioCanvasNode | undefined,
  dockMode: StudioNodeAgentDockMode = 'composer',
  studioMode?: StudioMode
) {
  if (dockMode !== 'composer') return false
  if (studioMode === 'free' && node && FREE_CANVAS_SURFACE_KINDS.has(node.data.kind)) return true
  return Boolean(node?.data.composerHidden && !node.data.storyboardCompositionId)
}
