export const MOBILE_ONLY_PATH = '/mobile'
export const MOBILE_DESKTOP_PATH = '/mobile/desktop'
export const VIRTUAL_CAMERA_PATH = '/studio/virtual-camera'

export function isMobileUserAgent(ua: string): boolean {
    return /Android|webOS|iPhone|iPad|iPod|BlackBerry|IEMobile|Opera Mini|Mobile|Windows Phone/i.test(
        ua
    )
}

export function isMobileClientEnvironment(): boolean {
    if (typeof window === 'undefined') return false
    return isMobileUserAgent(navigator.userAgent || '')
}

export function shouldForceMobileOnlyPath(pathname: string): boolean {
    if (pathname === MOBILE_ONLY_PATH || pathname === MOBILE_DESKTOP_PATH) return false
    if (pathname === VIRTUAL_CAMERA_PATH || pathname.startsWith(`${VIRTUAL_CAMERA_PATH}/`)) return false
    return true
}

export function shouldLeaveMobileOnlyPath(pathname: string, isMobile: boolean): boolean {
    return !isMobile && (pathname === MOBILE_ONLY_PATH || pathname === MOBILE_DESKTOP_PATH)
}
