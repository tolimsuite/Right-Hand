import type {NodeKind} from '@/types'
import {translate as translateGlobal} from '@/locales'
import {ADD_MENU, isAddMenuGroup, shortcutLabel} from './node-kind'

export const PANE_ADD_MENU = ADD_MENU.flatMap((entry) =>
    isAddMenuGroup(entry) || entry.kind === 'frame_breakdown' || entry.kind === 'storyboard_script' ? [] : [entry]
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
        {id: 'add', label: translateGlobal('components.utils.studio.pane.menu.d6596101'), disabled: false},
        {
            id: 'paste',
            label: translateGlobal('components.utils.studio.pane.menu.98713386'),
            shortcut: shortcutLabel('paste', input.platform),
            disabled: !input.canPaste
        },
        {
            id: 'undo',
            label: translateGlobal('components.utils.studio.pane.menu.041da4d4'),
            shortcut: shortcutLabel('undo', input.platform),
            disabled: !input.canUndo
        },
        {id: 'upload', label: translateGlobal('components.utils.studio.pane.menu.8394d9a1'), disabled: false},
        {
            id: 'save',
            label: translateGlobal(
                input.saving
                    ? 'components.utils.studio.pane.menu.d461cee9'
                    : 'components.utils.studio.pane.menu.5b4f366c'
            ),
            disabled: input.saving
        }
    ]
}
