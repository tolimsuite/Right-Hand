export interface Metadata {
    title?: string | { default: string; template: string }
    description?: string
    keywords?: string[]
    icons?: Record<string, unknown>
    openGraph?: Record<string, unknown>
    twitter?: Record<string, unknown>
    robots?: Record<string, unknown>
    verification?: Record<string, unknown>
}

export interface Viewport {
    width?: string | number
    initialScale?: number
    viewportFit?: 'auto' | 'contain' | 'cover'
}
