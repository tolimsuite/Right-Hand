export function formatVideoResolutionForApi(raw?: string | null): string | undefined {
    const q = String(raw || '').trim()
    if (!q) return undefined
    if (/^\d+k$/i.test(q)) return q.toUpperCase()
    if (/^\d+p$/i.test(q)) return q.toUpperCase()
    return q
}

export function buildStoryboardVideoResolutionField(
    quality?: string | null
): { resolution: string } | Record<string, never> {
    const resolution = formatVideoResolutionForApi(quality)
    return resolution ? {resolution} : {}
}
