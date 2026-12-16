export function resolveVideoModalSelectPopupContainer(): HTMLElement {
    return document.body
}

export function blurVideoPromptEditorIfFocused(
    activeElement:
        | {
              closest?: (selector: string) => {blur?: () => void} | null
          }
        | null
        | undefined = typeof document !== 'undefined' ? document.activeElement : null
): void {
    const editor = activeElement?.closest?.('.ql-editor')
    editor?.blur?.()
}
