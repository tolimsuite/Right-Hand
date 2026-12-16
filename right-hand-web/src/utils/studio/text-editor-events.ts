export type TextEditorCommand =
    | {type: 'format-block'; value: 'p' | 'h1' | 'h2' | 'h3'}
    | {type: 'bold'}
    | {type: 'italic'}
    | {type: 'ordered-list'}
    | {type: 'unordered-list'}
    | {type: 'divider'}
    | {type: 'copy'}
    | {type: 'expand'}

export const TEXT_EDITOR_COMMAND_EVENT = 'canvas:text-editor-command'
export const TEXT_EDITOR_FOCUS_EVENT = 'canvas:focus-text-editor'

let pendingTextEditorFocusId: string | null = null

export function requestTextEditorFocus(nodeId: string): void {
    pendingTextEditorFocusId = nodeId
    window.dispatchEvent(new CustomEvent(TEXT_EDITOR_FOCUS_EVENT, {detail: {nodeId}}))
}

export function consumePendingTextEditorFocus(nodeId: string): boolean {
    if (pendingTextEditorFocusId !== nodeId) return false
    pendingTextEditorFocusId = null
    return true
}

export function dispatchTextEditorCommand(nodeId: string, command: TextEditorCommand): void {
    window.dispatchEvent(
        new CustomEvent(TEXT_EDITOR_COMMAND_EVENT, {
            detail: {nodeId, command}
        })
    )
}
