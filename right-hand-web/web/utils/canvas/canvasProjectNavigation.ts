import { writeCanvasHomeAssistantDraft, writeCanvasHomeAssistantLaunch, type CanvasHomeAssistantLaunch } from './canvasHomeAssistantDraft'

export const CANVAS_PROJECT_PAGE_TARGET = '_blank'
export const CANVAS_PROJECT_PAGE_REL = 'noopener noreferrer'
export const CANVAS_OPENING_TARGET_KEY = 'right-hand:canvas-opening-target'
export const CANVAS_OPENING_TRANSFER_PREFIX = 'right-hand:canvas-opening-transfer:v1:'

export function canvasProjectHref(projectId: string): string {
  const query = new URLSearchParams({ studioMode: 'free', projectId: String(projectId) })
  return `/create/studio/?${query.toString()}`
}

export function canvasProjectPageUrl(projectId: string, origin?: string): string {
  const path = canvasProjectHref(projectId)
  const base = origin ?? (typeof window === 'undefined' ? '' : window.location.origin)
  return base ? new URL(path, base).toString() : path
}

/** 已有项目与异步创建共用同一新标签流程，避免误判 noopener 的空句柄。 */
export function openCanvasProjectPage(projectId: string): boolean {
  const href = canvasProjectHref(projectId)
  let tab: Window | null = null
  try { tab = window.open(href, CANVAS_PROJECT_PAGE_TARGET) } catch { return false }
  if (!tab) {
    // Embedded browsers may open the approved popup in their own pane without returning
    // a WindowProxy. The source page must stay where it is even when no handle is available.
    return false
  }
  try { tab.opener = null } catch { /* ignore locked opener */ }
  return true
}

/**
 * 创建等异步动作必须在用户手势里先占住标签，await 后再写入地址。
 * 不能在 await 之后再 window.open，否则会被浏览器当弹窗拦截。
 */
export function reserveCanvasProjectPage(): {
  assign: (projectId: string, assistantDraft?: string | CanvasHomeAssistantLaunch) => boolean
  cancel: () => void
} {
  if (typeof window === 'undefined') {
    return { assign() { return false }, cancel() {} }
  }
  const openingId = `opening_${Date.now().toString(36)}_${Math.random().toString(36).slice(2)}`
  const transferKey = `${CANVAS_OPENING_TRANSFER_PREFIX}${openingId}`
  let tab: Window | null = null
  try { tab = window.open(`/canvas-opening.html?opening=${encodeURIComponent(openingId)}`, CANVAS_PROJECT_PAGE_TARGET) } catch { /* handled below */ }
  if (tab) {
    try { tab.opener = null } catch { /* ignore locked opener */ }
  }
  let finished = false
  return {
    assign(projectId, assistantDraft) {
      if (finished) return false
      const href = canvasProjectPageUrl(projectId)
      const targetTab = tab && !tab.closed ? tab : null
      if (assistantDraft && targetTab) {
        const storage = targetTab.sessionStorage
        if (typeof assistantDraft === 'string') writeCanvasHomeAssistantDraft(storage, projectId, assistantDraft)
        else writeCanvasHomeAssistantLaunch(storage, assistantDraft)
      }
      if (targetTab) {
        // The opening tab also polls this value itself. If a browser ignores the opener's
        // location.replace, the placeholder can still finish the navigation on its own.
        let signaled = false
        try {
          targetTab.sessionStorage.setItem(CANVAS_OPENING_TARGET_KEY, href)
          signaled = true
        } catch { /* fall back to the primary location assignment below */ }
        try {
          targetTab.location.replace(href)
          finished = true
          return true
        } catch { /* the shared opening channel below does not depend on a window handle */ }
        if (signaled) {
          finished = true
          return true
        }
      }
      // Electron/webview hosts can open the popup in a separate pane and return null.
      // Hand the target to that same-origin placeholder without navigating the source tab.
      try {
        window.localStorage.setItem(transferKey, JSON.stringify({ href, createdAt: Date.now() }))
        finished = true
        return true
      } catch {
        if (targetTab) { try { targetTab.close() } catch { /* ignore close restrictions */ } }
        return false
      }
    },
    cancel() {
      finished = true
      try { window.localStorage.removeItem(transferKey) } catch { /* no shared transfer was written */ }
      if (tab && !tab.closed) tab.close()
    }
  }
}
