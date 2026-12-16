export type ComposerPopupPlacement = 'topLeft' | 'bottomLeft'
export const COMPOSER_POPUP_GAP = 8
export const COMPOSER_POPUP_MARGIN = 8

export function resolveComposerPopupPlacement(
    anchor: {top: number; height: number},
    viewport: {top: number; height: number},
    popupHeight: number
): ComposerPopupPlacement {
    const {above, below} = composerPopupSpace(anchor, viewport)
    if (popupHeight <= below) return 'bottomLeft'
    return popupHeight <= above || above >= below ? 'topLeft' : 'bottomLeft'
}

export function composerPopupSpace(anchor: {top: number; height: number}, viewport: {top: number; height: number}) {
    return {
        above: Math.max(0, anchor.top - viewport.top - COMPOSER_POPUP_GAP - COMPOSER_POPUP_MARGIN),
        below: Math.max(
            0,
            viewport.top + viewport.height - anchor.top - anchor.height - COMPOSER_POPUP_GAP - COMPOSER_POPUP_MARGIN
        )
    }
}

export function readComposerPopupViewport(trigger: HTMLElement): {top: number; height: number} {
    const win = trigger.ownerDocument.defaultView!
    const visual = win.visualViewport
    const top = visual?.offsetTop ?? 0
    const bottom = top + (visual?.height ?? win.innerHeight)
    const canvas = trigger.closest<HTMLElement>('.canvas')?.getBoundingClientRect()
    const visibleTop = Math.max(top, canvas?.top ?? top)
    return {top: visibleTop, height: Math.max(0, Math.min(bottom, canvas?.bottom ?? bottom) - visibleTop)}
}

export function readComposerPopupPlacement(trigger: HTMLElement, popupHeight: number): ComposerPopupPlacement {
    return resolveComposerPopupPlacement(
        trigger.getBoundingClientRect(),
        readComposerPopupViewport(trigger),
        popupHeight
    )
}

export function getComposerPopupContainer(trigger: HTMLElement): HTMLElement {
    const dock = trigger.closest<HTMLElement>('.node-agent-dock')
    if (dock?.dataset.placement === 'center') {
        const host = dock.parentElement?.querySelector<HTMLElement>('[data-node-composer-overlays]')
        if (host) return host
    }
    return (
        trigger.closest<HTMLElement>('[data-free-theme-scope], .canvas') ??
        trigger.closest<HTMLElement>('[data-home-theme]') ??
        document.body
    )
}
