import type {CanvasNode, Mode} from '@/types'
import type {NodeAgentDockMode} from './node-agent-dock-layout'

const FREE_CANVAS_SURFACE_KINDS = new Set<CanvasNode['data']['kind']>(['director', 'smart_edit'])

export function shouldHideNodeComposer(
    node: CanvasNode | undefined,
    dockMode: NodeAgentDockMode = 'composer',
    canvasMode?: Mode
) {
    if (dockMode !== 'composer') return false
    if (canvasMode === 'free' && node && FREE_CANVAS_SURFACE_KINDS.has(node.data.kind)) return true
    return Boolean(node?.data.composerHidden && !node.data.storyboardCompositionId)
}
