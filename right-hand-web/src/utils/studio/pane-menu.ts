import type { NodeKind } from '@/types'
import { isAddMenuGroup, ADD_MENU, shortcutLabel } from './node-kind'

export const PANE_ADD_MENU = ADD_MENU.flatMap((entry) =>
  isAddMenuGroup(entry) || entry.kind === 'frame_breakdown' || entry.kind === 'storyboard_script'
    ? [] : [entry]
)

export function isPaneAddableKind(kind: NodeKind): boolean {
  return PANE_ADD_MENU.some((item) => item.kind === kind)
}

export type PaneMenuItemId = 'add' | 'paste' | 'undo' | 'upload' | 'save'

export interface PaneMenuItem {
  id: PaneMenuItemId
  label: string
  shortcut?: string
  disabled: boolean
}

export function paneMenuItems(input: {
  canPaste: boolean
  canUndo: boolean
  saving: boolean
  platform: 'mac' | 'win'
}): PaneMenuItem[] {
  return [
    { id: 'add', label: '添加', disabled: false },
    { id: 'paste', label: '粘贴', shortcut: shortcutLabel('paste', input.platform), disabled: !input.canPaste },
    { id: 'undo', label: '撤销', shortcut: shortcutLabel('undo', input.platform), disabled: !input.canUndo },
    { id: 'upload', label: '上传', disabled: false },
    { id: 'save', label: input.saving ? '保存中' : '保存', disabled: input.saving }
  ]
}
