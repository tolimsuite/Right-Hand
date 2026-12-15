import type { NodeData } from '@/types'
import { STUDIO_NODE_META } from './catalog'
import { resolveScriptNodeText } from '@/utils/studio/script-node'

export const LABELS = [
  { id: 'red', name: '红色', color: '#f56573' },
  { id: 'orange', name: '橙色', color: '#ffa64d' },
  { id: 'yellow', name: '黄色', color: '#f2cf42' },
  { id: 'green', name: '绿色', color: '#4dcc82' },
  { id: 'cyan', name: '青色', color: '#42ced4' },
  { id: 'blue', name: '蓝色', color: '#49a6ff' },
  { id: 'purple', name: '紫色', color: '#ab67ed' },
  { id: 'pink', name: '粉色', color: '#ef8ac7' }
] as const
export type LabelId = typeof LABELS[number]['id']
export const findLabel = (id: unknown) => LABELS.find((label) => label.id === id)

export function nodeHasLabelContent(data: NodeData): boolean {
  if (data.flowBinding) return false
  if (data.mediaUrl?.trim()) return true
  if (data.gridStoryboard || data.directorSceneId) return true
  if (['image', 'video', 'voice'].includes(data.kind)) return false
  if (data.kind === 'text' || data.kind === 'storyboard_script') {
    return Boolean(resolveScriptNodeText(data))
  }
  return Boolean(data.resultSummary?.trim() || (data.prompt?.trim() && data.prompt !== STUDIO_NODE_META[data.kind].defaultPrompt))
}
