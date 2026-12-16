import {translate as translateGlobal} from '@/locales'
import type {ReactNode} from 'react'
import {DeleteOutlined} from '@ant-design/icons'
import type {AssistantSessionPickerProps} from '@/components/assistant/assistant-session-panel'
import type {CanvasDropdownItem} from './canvas-dropdown-menu'

export const ASSISTANT_HISTORY_MORE_KEY = '__assistant_more_sessions__'

export function assistantHistoryItems(
    picker: AssistantSessionPickerProps,
    icon: ReactNode,
    additionalItems: CanvasDropdownItem[] = []
): CanvasDropdownItem[] {
    const items: CanvasDropdownItem[] = [
        ...picker.options.map((item) => ({
            key: item.value,
            label: item.label,
            icon,
            disabled: picker.disabled,
            action: picker.onDelete
                ? {
                      label: translateGlobal('components.canvas.chrome.assistant.history.menu.12d9aa07', {
                          p0: item.label ?? ''
                      }),
                      icon: <DeleteOutlined />,
                      disabled: picker.disabled || picker.deleteDisabled,
                      onClick: () => picker.onDelete?.(item.value)
                  }
                : undefined
        })),
        ...additionalItems
    ]
    if (picker.hasMore && picker.onLoadMore)
        items.push({
            key: ASSISTANT_HISTORY_MORE_KEY,
            label: picker.loading
                ? translateGlobal('components.canvas.chrome.assistant.history.menu.a8ae740f')
                : picker.error
                  ? translateGlobal('components.canvas.chrome.assistant.history.menu.6983aa5e')
                  : translateGlobal('components.canvas.chrome.assistant.history.menu.b8f011ef'),
            description: picker.error
                ? translateGlobal('components.canvas.chrome.assistant.history.menu.f2e54574')
                : undefined,
            icon,
            disabled: picker.disabled,
            keepOpenOnSelect: true
        })
    return items
}
