import {withAppBasePath} from '@/utils/app-base-path'

export function resolveSameOriginApiUrl(path: string): string {
    const p = path.startsWith('/') ? path : `/${path}`
    if (typeof window === 'undefined') return p
    return withAppBasePath(p)
}
