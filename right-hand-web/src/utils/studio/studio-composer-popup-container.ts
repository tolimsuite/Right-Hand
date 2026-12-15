export type StudioComposerPopupPlacement = 'topLeft' | 'bottomLeft'
export const STUDIO_COMPOSER_POPUP_GAP = 8
export const STUDIO_COMPOSER_POPUP_MARGIN = 8

export function resolveStudioComposerPopupPlacement(
  anchor: { top: number; height: number },
  viewport: { top: number; height: number },
  popupHeight: number
): StudioComposerPopupPlacement {
  const { above, below } = studioComposerPopupSpace(anchor, viewport)
  if (popupHeight <= below) return 'bottomLeft'
  return popupHeight <= above || above >= below ? 'topLeft' : 'bottomLeft'
}

export function studioComposerPopupSpace(
  anchor: { top: number; height: number },
  viewport: { top: number; height: number }
) {
  return {
    above: Math.max(0, anchor.top - viewport.top - STUDIO_COMPOSER_POPUP_GAP - STUDIO_COMPOSER_POPUP_MARGIN),
    below: Math.max(0, viewport.top + viewport.height - anchor.top - anchor.height - STUDIO_COMPOSER_POPUP_GAP - STUDIO_COMPOSER_POPUP_MARGIN)
  }
}

export function readStudioComposerPopupViewport(trigger: HTMLElement): { top: number; height: number } {
  const win = trigger.ownerDocument.defaultView!
  const visual = win.visualViewport
  const top = visual?.offsetTop ?? 0
  const bottom = top + (visual?.height ?? win.innerHeight)
  const canvas = trigger.closest<HTMLElement>('.studio-canvas')?.getBoundingClientRect()
  const visibleTop = Math.max(top, canvas?.top ?? top)
  return { top: visibleTop, height: Math.max(0, Math.min(bottom, canvas?.bottom ?? bottom) - visibleTop) }
}

export function readStudioComposerPopupPlacement(trigger: HTMLElement, popupHeight: number): StudioComposerPopupPlacement {
  return resolveStudioComposerPopupPlacement(trigger.getBoundingClientRect(), readStudioComposerPopupViewport(trigger), popupHeight)
}

export function getStudioComposerPopupContainer(trigger: HTMLElement): HTMLElement {
  const dock = trigger.closest<HTMLElement>('.studio-node-agent-dock')
  if (dock?.dataset.placement === 'center') {
    const host = dock.parentElement?.querySelector<HTMLElement>('[data-studio-node-composer-overlays]')
    if (host) return host
  }
  return trigger.closest<HTMLElement>('[data-studio-free-theme-scope], .studio-canvas')
    ?? trigger.closest<HTMLElement>('[data-home-theme]')
    ?? document.body
}
