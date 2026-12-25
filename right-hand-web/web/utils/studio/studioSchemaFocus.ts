import type { UserModelListItem } from '~/types/business-api'

const STUDIO_SCHEMA_FOCUS_EVENT = 'right-hand:studio-schema-focus'

export type StudioSchemaFocusDetail = { key: string; nonce: number }

let focusSequence = 0

/** Matches the popover's schema scope, so a submit only reveals the panel of the model that blocked it. */
export function studioSchemaFocusKey(model: Pick<UserModelListItem, 'modelCode'> & { capabilityCode?: string | null }): string {
  return `${model.modelCode}\u0000${model.capabilityCode ?? ''}`
}

export function requestStudioSchemaFocus(key: string): void {
  if (typeof window === 'undefined' || !key) return
  focusSequence += 1
  window.dispatchEvent(new CustomEvent<StudioSchemaFocusDetail>(STUDIO_SCHEMA_FOCUS_EVENT, {
    detail: { key, nonce: focusSequence }
  }))
}

export function subscribeStudioSchemaFocus(handler: (detail: StudioSchemaFocusDetail) => void): () => void {
  if (typeof window === 'undefined') return () => {}
  const listener = (event: Event) => {
    const detail = (event as CustomEvent<StudioSchemaFocusDetail>).detail
    if (detail?.key) handler(detail)
  }
  window.addEventListener(STUDIO_SCHEMA_FOCUS_EVENT, listener)
  return () => window.removeEventListener(STUDIO_SCHEMA_FOCUS_EVENT, listener)
}
