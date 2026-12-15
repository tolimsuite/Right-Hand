const PUBLIC_CONFIG_STORAGE_KEY = 'auth:public-config:v3'

const PENDING_CAPTCHA_TOKEN_KEY = 'auth:pending-captcha-token'

let pendingCaptchaToken: string | null = null

export function setPendingCaptchaToken(token: string) {
    const t = String(token || '').trim()
    pendingCaptchaToken = t || null
    if (!(typeof window !== 'undefined')) return
    if (t) sessionStorage.setItem(PENDING_CAPTCHA_TOKEN_KEY, t)
    else sessionStorage.removeItem(PENDING_CAPTCHA_TOKEN_KEY)
}

export function clearPendingCaptchaToken() {
    pendingCaptchaToken = null
    if ((typeof window !== 'undefined')) sessionStorage.removeItem(PENDING_CAPTCHA_TOKEN_KEY)
}

export function takePendingCaptchaToken(): string | undefined {
    let token = pendingCaptchaToken
    pendingCaptchaToken = null
    if ((typeof window !== 'undefined')) {
        if (!token) token = sessionStorage.getItem(PENDING_CAPTCHA_TOKEN_KEY)
        sessionStorage.removeItem(PENDING_CAPTCHA_TOKEN_KEY)
    }
    return token || undefined
}

export function isBehaviorCaptchaEnabledFromCache(): boolean {
    if (!(typeof window !== 'undefined')) return false
    try {
        const raw = sessionStorage.getItem(PUBLIC_CONFIG_STORAGE_KEY)
        if (!raw) return false
        const data = JSON.parse(raw) as {
            captcha?: { enabled?: boolean; imagesReady?: boolean; applicationOk?: boolean }
        }
        const c = data?.captcha
        if (!c?.enabled) return false
        if (c.imagesReady === false || c.applicationOk === false) return false
        return true
    } catch {
        return false
    }
}

function normalizeRequestPath(url?: string): string {
    const u = String(url || '').split('?')[0] || ''
    const authIdx = u.indexOf('/auth/')
    if (authIdx >= 0) return u.slice(authIdx)
    return u.startsWith('/') ? u : `/${u}`
}

export function isCaptchaProtectedAuthPath(url?: string): boolean {
    const path = normalizeRequestPath(url)
    return path === '/auth/login' || path === '/auth/sendCode'
}
