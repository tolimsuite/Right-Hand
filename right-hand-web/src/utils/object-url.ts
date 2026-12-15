const trackedObjectUrls = new Set<string>()

export function createTrackedObjectUrl(blob: Blob): string {
    const url = URL.createObjectURL(blob)
    trackedObjectUrls.add(url)
    return url
}

export function revokeObjectUrl(url: string | null | undefined): void {
    if (!url || !url.startsWith('blob:')) return
    trackedObjectUrls.delete(url)
    try {
        URL.revokeObjectURL(url)
    } catch {
    }
}

export function revokeObjectUrls(urls: Iterable<string | null | undefined>): void {
    for (const url of urls) revokeObjectUrl(url)
}

export function trackedObjectUrlCount(): number {
    return trackedObjectUrls.size
}

export function withObjectUrl(blob: Blob, consume: (url: string) => void): void {
    const url = createTrackedObjectUrl(blob)
    try {
        consume(url)
    } finally {
        revokeObjectUrl(url)
    }
}
