export function withAppBasePath(path: string): string {
    const p = path.startsWith('/') ? path : `/${path}`
    const base = String(process.env.NEXT_PUBLIC_BASE_PATH ?? '/')
    if (!base || base === '/') return p
    const normalized = base.endsWith('/') ? base.slice(0, -1) : base
    return `${normalized}${p}`
}
