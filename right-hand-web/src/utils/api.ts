import {translate as translateGlobal} from '@/locales'
import {equalsLocalizedText, matchesLocalizedPattern} from '@/utils/localized-text-match'
import type {AxiosInstance, AxiosRequestConfig, AxiosResponse, InternalAxiosRequestConfig} from 'axios'
import axios from 'axios'
import {
    applyEncryptedPayloadToAxiosConfig,
    ensureApiCryptoConfigReady,
    isApiCryptoExemptPath,
    isApiCryptoIncludedPath,
    maybeDecryptApiPayload,
    prepareEncryptedRequest,
    refreshApiCryptoConfig,
    shouldEncryptApiPath,
    takeAxiosRequestAesKey
} from '@/utils/api-crypto'
import {
    captureBrowserFailure,
    configureErrorDiagnostics,
    createDiagnosticRequest,
    type DiagnosticRequest,
    isDiagnosticUrl
} from '@/utils/error-diagnostics'
import {clearPendingCaptchaToken, isCaptchaProtectedAuthPath, takePendingCaptchaToken} from '@/utils/captcha-token'
import {resolvePublicProjectPreviewRequest} from '@/utils/public-project-preview-runtime'
import {
    isInsufficientBalanceMessage,
    shouldOpenUserRechargeFromSseError,
    type SseRechargeErrorData
} from '@/utils/insufficient-balance-recharge'
import {toApiError} from '@/utils/api-error'
import {AUTH_TOKEN_STORAGE_KEY, AUTH_USER_STORAGE_KEY} from '@/stores/canvas/storage-keys'

type ApiCryptoRetryConfig = InternalAxiosRequestConfig & {
    __diagnosticRequest?: DiagnosticRequest
    __apiCryptoPlainData?: unknown
    __apiCryptoOriginalTransformRequest?: InternalAxiosRequestConfig['transformRequest']
    __apiCryptoRetryPrepared?: boolean
    __apiCryptoExpiredRetried?: boolean
}

const API_CRYPTO_NO_RETRY = Symbol('API_CRYPTO_NO_RETRY')

const API_BASE_DEVELOPMENT = '/url'

export function resolveClientApiUrl(path: string): string {
    const p = path.startsWith('/') ? path : `/${path}`
    if (process.env.NODE_ENV === 'development') {
        return `${API_BASE_DEVELOPMENT.replace(/\/$/, '')}${p}`
    }
    if (typeof window !== 'undefined') {
        const base = `${window.location.protocol}//${window.location.host}/right-hand`
        return `${base.replace(/\/$/, '')}${p}`
    }
    return `${API_BASE_DEVELOPMENT.replace(/\/$/, '')}${p}`
}

function resolveApiBaseURL(): string {
    if (process.env.NODE_ENV === 'development') return API_BASE_DEVELOPMENT
    if (typeof window !== 'undefined') {
        return `${window.location.protocol}//${window.location.host}/right-hand`
    }
    return API_BASE_DEVELOPMENT
}

const resolvedApiBaseURL = resolveApiBaseURL()

const ANONYMOUS_USER_API_PATHS = new Set([
    '/api/user/asset/custom/page',
    '/api/user/asset/style/category/list',
    '/api/user/skill/execution/catalog'
])

function normalizeApiPath(url?: string): string {
    const raw = String(url || '').trim()
    if (!raw) return ''
    const withoutOrigin = raw.replace(/^https?:\/\/[^/]+/i, '')
    const path = withoutOrigin.split(/[?#]/, 1)[0] || ''
    return path.replace(/^\/(?:url|right-hand)(?=\/)/, '')
}

function isLoginRequiredApi(url?: string): boolean {
    const path = normalizeApiPath(url)
    if (!path || ANONYMOUS_USER_API_PATHS.has(path)) return false
    return path.startsWith('/api/user/')
}

export function redirectToLogin(): void {
    if (!(typeof window !== 'undefined')) return
    try {
        localStorage.removeItem(AUTH_TOKEN_STORAGE_KEY)
        localStorage.removeItem(AUTH_USER_STORAGE_KEY)
    } catch {}
    const path = window.location.pathname || '/'
    if (path.startsWith('/login')) return
    void import('@/stores/canvas/user').then(({useUserStore}) => {
        if (!localStorage.getItem(AUTH_TOKEN_STORAGE_KEY)) useUserStore.getState().logout()
    })
}

function extractApiMessage(data: unknown): string {
    if (!data || typeof data !== 'object') return ''
    const d = data as {msg?: string; message?: string}
    return String(d.msg ?? d.message ?? '')
}

function isApiCryptoExpiredResponse(data: unknown): boolean {
    if (!data || typeof data !== 'object') return false
    const payload = data as {code?: unknown; msg?: unknown; message?: unknown}
    const code = Number(payload.code)
    const message = String(payload.msg ?? payload.message ?? '').trim()
    return code === 400 && equalsLocalizedText(message, 'components.shared.84c7436f')
}

function removeApiCryptoHeaders(config: InternalAxiosRequestConfig) {
    const headers = config.headers as InternalAxiosRequestConfig['headers'] & {
        delete?: (name: string) => unknown
    }
    for (const name of ['X-Encrypt-Key', 'X-Encrypt-Iv', 'X-Encrypt-Ts']) {
        if (typeof headers.delete === 'function') headers.delete(name)
        else {
            delete (headers as Record<string, unknown>)[name]
            delete (headers as Record<string, unknown>)[name.toLowerCase()]
        }
    }
}

export function isLoginRequiredMessage(msg: string): boolean {
    const s = String(msg ?? '').trim()
    if (!s) return false
    return matchesLocalizedPattern(s, 'components.utils.match.api.login_required', 'i')
}

function handleLoginRequiredResponse(data?: unknown): boolean {
    if (!isLoginRequiredMessage(extractApiMessage(data))) return false
    redirectToLogin()
    return true
}

export function buildUserApiAuthHeaders(): Record<string, string> {
    if (!(typeof window !== 'undefined')) {
        return {'X-Requested-With': 'XMLHttpRequest'}
    }
    const token = localStorage.getItem(AUTH_TOKEN_STORAGE_KEY) || ''
    const h: Record<string, string> = {
        'X-Requested-With': 'XMLHttpRequest'
    }
    if (token) {
        h.Authorization = `Bearer ${token}`
    }
    return h
}

export function openRechargeModalFromInsufficientBalance(message: string) {
    if (!isInsufficientBalanceMessage(message)) return
    emitRechargeEvent()
}

export function handleSseErrorRecharge(errorData?: SseRechargeErrorData, fallbackMessage?: string) {
    if (shouldOpenUserRechargeFromSseError(errorData, fallbackMessage)) {
        emitRechargeEvent()
    }
}

function shouldOpenRecharge(data: unknown): boolean {
    if (!data || typeof data !== 'object') return false
    const payload = data as SseRechargeErrorData & {msg?: string; message?: string}
    return shouldOpenUserRechargeFromSseError(payload, String(payload.msg ?? payload.message ?? ''))
}

function emitRechargeEvent() {
    if (typeof window === 'undefined') return
    window.dispatchEvent(new CustomEvent('open-recharge-modal'))
}

function readCaptchaTokenFromHeaders(headers: InternalAxiosRequestConfig['headers']): string | undefined {
    if (!headers) return undefined
    const h = headers as Record<string, unknown> & {get?: (key: string) => unknown}
    const fromGet = typeof h.get === 'function' ? h.get('captcha-token') : undefined
    const raw = fromGet ?? h['captcha-token'] ?? h['Captcha-Token']
    const token = String(raw ?? '').trim()
    return token || undefined
}

function applyCaptchaTokenHeader(config: InternalAxiosRequestConfig, captchaToken: string) {
    const token = String(captchaToken || '').trim()
    if (!token) return
    const headers = config.headers
    if (headers && typeof (headers as {set?: (k: string, v: string) => void}).set === 'function') {
        ;(headers as {set: (k: string, v: string) => void}).set('captcha-token', token)
        return
    }
    config.headers['captcha-token'] = token
}

function attachCaptchaTokenIfNeeded(config: InternalAxiosRequestConfig) {
    if (!(typeof window !== 'undefined') || !isCaptchaProtectedAuthPath(config.url)) return
    const existing = readCaptchaTokenFromHeaders(config.headers)
    const captchaToken = existing || takePendingCaptchaToken()
    if (existing) clearPendingCaptchaToken()
    if (captchaToken) applyCaptchaTokenHeader(config, captchaToken)
}

const api: AxiosInstance = axios.create({
    baseURL: resolvedApiBaseURL,
    timeout: 60000,
    headers: {
        'Content-Type': 'application/json'
    }
})

async function retryExpiredEncryptedRequest(
    config: InternalAxiosRequestConfig,
    data: unknown,
    encryptedRequest: boolean
): Promise<unknown | typeof API_CRYPTO_NO_RETRY> {
    const retryConfig = config as ApiCryptoRetryConfig
    if (!encryptedRequest || retryConfig.__apiCryptoExpiredRetried || !isApiCryptoExpiredResponse(data)) {
        return API_CRYPTO_NO_RETRY
    }

    retryConfig.__apiCryptoExpiredRetried = true
    const refreshed = await refreshApiCryptoConfig()
    if (!refreshed) return API_CRYPTO_NO_RETRY

    retryConfig.data = retryConfig.__apiCryptoPlainData
    retryConfig.transformRequest = retryConfig.__apiCryptoOriginalTransformRequest
    removeApiCryptoHeaders(retryConfig)
    return api.request(retryConfig)
}

api.interceptors.request.use(
    async (config) => {
        const token = typeof window !== 'undefined' ? localStorage.getItem(AUTH_TOKEN_STORAGE_KEY) : ''
        const loginRequired = isLoginRequiredApi(config.url)
        if (!token && loginRequired) {
            if (!isDiagnosticUrl(config.url)) redirectToLogin()
            return Promise.reject(new axios.CanceledError('AUTH_REDIRECT'))
        }
        if (token) {
            config.headers.Authorization = `Bearer ${token}`
        }

        if (typeof FormData !== 'undefined' && config.data instanceof FormData) {
            const h = config.headers as Record<string, unknown>
            delete h['Content-Type']
        }

        if (config.method === 'get' && config.params) {
        }

        config.headers['X-Requested-With'] = 'XMLHttpRequest'

        if (typeof window !== 'undefined' && !isDiagnosticUrl(config.url)) {
            const tracked = config as ApiCryptoRetryConfig
            tracked.__diagnosticRequest ??= createDiagnosticRequest(
                config.url || '',
                config.method || 'GET',
                config.data ?? config.params
            )
            config.headers['X-Request-ID'] = tracked.__diagnosticRequest.requestId
        }

        const isFormData = typeof FormData !== 'undefined' && config.data instanceof FormData
        const isApiCryptoCandidate =
            typeof window !== 'undefined' &&
            isApiCryptoIncludedPath(config.url) &&
            !isApiCryptoExemptPath(config.url) &&
            !isFormData

        if (isApiCryptoCandidate) {
            await ensureApiCryptoConfigReady()
        }

        if (isApiCryptoCandidate && shouldEncryptApiPath(config.url)) {
            const method = (config.method || 'get').toLowerCase()
            const isGet = method === 'get' || method === 'head'
            const retryConfig = config as ApiCryptoRetryConfig
            if (!retryConfig.__apiCryptoRetryPrepared) {
                retryConfig.__apiCryptoPlainData = config.data
                retryConfig.__apiCryptoOriginalTransformRequest = config.transformRequest
                retryConfig.__apiCryptoRetryPrepared = true
            }
            const enc = await prepareEncryptedRequest({
                body: isGet ? undefined : (config.data ?? {}),
                skipBody: isGet
            })
            applyEncryptedPayloadToAxiosConfig(config, enc, {skipBody: isGet})
        }

        attachCaptchaTokenIfNeeded(config)

        return config
    },
    (error) => {
        return Promise.reject(error)
    }
)

api.interceptors.response.use(
    async (response: AxiosResponse) => {
        const aesKey = takeAxiosRequestAesKey(response.config as InternalAxiosRequestConfig)
        let data: Record<string, unknown>
        try {
            data = await maybeDecryptApiPayload<Record<string, unknown>>(response.data, aesKey)
        } catch (error) {
            captureBrowserFailure(
                (response.config as ApiCryptoRetryConfig).__diagnosticRequest,
                {status: response.status, body: response.data, encrypted: Boolean(aesKey)},
                error,
                String(response.headers['x-request-id'] || '')
            )
            throw error
        }
        response.data = data

        if (isDiagnosticUrl(response.config.url)) return data as unknown as AxiosResponse

        const retryResult = await retryExpiredEncryptedRequest(
            response.config as InternalAxiosRequestConfig,
            data,
            Boolean(aesKey)
        )
        if (retryResult !== API_CRYPTO_NO_RETRY) return retryResult as AxiosResponse

        if (data && typeof data === 'object' && data.code !== undefined) {
            const ok = data.code === 200 || data.code === 0
            if (!ok) {
                captureBrowserFailure(
                    (response.config as ApiCryptoRetryConfig).__diagnosticRequest,
                    {status: response.status, body: data},
                    undefined,
                    String(response.headers['x-request-id'] || data.requestId || '')
                )
                if (handleLoginRequiredResponse(data)) {
                    return Promise.reject(toApiError(data))
                }
                if (shouldOpenRecharge(data)) {
                    emitRechargeEvent()
                }
                console.log(translateGlobal('components.supporting.utils.api.2a92338d'), extractApiMessage(data))
                return Promise.reject(toApiError(data))
            }
        }

        return data as unknown as AxiosResponse
    },
    async (error) => {
        if (axios.isCancel(error)) {
            return Promise.reject(error)
        }
        const config = error.config as InternalAxiosRequestConfig | undefined
        const aesKey = config ? takeAxiosRequestAesKey(config) : undefined
        if (error.response) {
            try {
                if (error.response.data?.encrypted === true && !aesKey) {
                    throw new Error('API_CRYPTO_RESPONSE_KEY_MISSING')
                }
                error.response.data = await maybeDecryptApiPayload(error.response.data, aesKey)
            } catch (decryptionError) {
                captureBrowserFailure(
                    (config as ApiCryptoRetryConfig | undefined)?.__diagnosticRequest,
                    {status: error.response.status, body: error.response.data, encrypted: true},
                    decryptionError,
                    String(error.response.headers?.['x-request-id'] || '')
                )
                error.apiCryptoDecryptionFailed = true
                return Promise.reject(error)
            }
        }
        if (isDiagnosticUrl(error.config?.url)) return Promise.reject(error)
        captureBrowserFailure(
            (error.config as ApiCryptoRetryConfig | undefined)?.__diagnosticRequest,
            error.response ? {status: error.response.status, body: error.response.data} : undefined,
            {name: error.name, message: error.message, code: error.code},
            String(error.response?.headers?.['x-request-id'] || '')
        )
        if (error.response) {
            const {status, data} = error.response
            if (config) {
                const retryResult = await retryExpiredEncryptedRequest(config, data, Boolean(aesKey))
                if (retryResult !== API_CRYPTO_NO_RETRY) return retryResult
            }

            if (status === 401) {
                console.error(translateGlobal('components.supporting.utils.api.94d54baf'))
                redirectToLogin()
                return Promise.reject(error)
            }

            if (handleLoginRequiredResponse(data)) {
                return Promise.reject(error)
            }

            switch (status) {
                case 403:
                    console.error(translateGlobal('components.supporting.utils.api.3d5b0488'))
                    break
                case 404:
                    console.error(translateGlobal('components.supporting.utils.api.f9a8b39f'))
                    break
                case 500:
                    console.error(translateGlobal('components.supporting.utils.api.763fc6c0'))
                    break
                default:
                    if (shouldOpenRecharge(data)) {
                        emitRechargeEvent()
                    }
                    console.error(
                        translateGlobal('components.supporting.utils.api.e599b9fb'),
                        extractApiMessage(data) || translateGlobal('components.supporting.utils.api.afc437c3')
                    )
            }
        } else if (error.request) {
            console.error(translateGlobal('components.supporting.utils.api.d7544040'))
        } else {
            console.error(translateGlobal('components.supporting.utils.api.2d263d90'), error.message)
        }

        return Promise.reject(error)
    }
)

function asPayloadPromise<T>(promise: Promise<unknown>): Promise<T> {
    return promise as Promise<T>
}

export const request = {
    get<T = any>(url: string, params?: any, config?: AxiosRequestConfig): Promise<T> {
        const preview = resolvePublicProjectPreviewRequest('get', url, params)
        if (preview.handled) {
            return preview.error ? Promise.reject(preview.error) : Promise.resolve(preview.payload as T)
        }
        return asPayloadPromise<T>(
            api.get(url, {
                params,
                ...config
            })
        )
    },

    post<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> {
        const preview = resolvePublicProjectPreviewRequest('post', url, data)
        if (preview.handled) {
            return preview.error ? Promise.reject(preview.error) : Promise.resolve(preview.payload as T)
        }
        return asPayloadPromise<T>(api.post(url, data, config))
    },

    put<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> {
        const preview = resolvePublicProjectPreviewRequest('put', url, data)
        if (preview.handled) {
            return preview.error ? Promise.reject(preview.error) : Promise.resolve(preview.payload as T)
        }
        return asPayloadPromise<T>(api.put(url, data, config))
    },

    delete<T = any>(url: string, params?: any, config?: AxiosRequestConfig): Promise<T> {
        const preview = resolvePublicProjectPreviewRequest('delete', url, params)
        if (preview.handled) {
            return preview.error ? Promise.reject(preview.error) : Promise.resolve(preview.payload as T)
        }
        return asPayloadPromise<T>(
            api.delete(url, {
                params,
                ...config
            })
        )
    },

    patch<T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> {
        const preview = resolvePublicProjectPreviewRequest('patch', url, data)
        if (preview.handled) {
            return preview.error ? Promise.reject(preview.error) : Promise.resolve(preview.payload as T)
        }
        return asPayloadPromise<T>(api.patch(url, data, config))
    }
}

configureErrorDiagnostics((url, body) => request.post(url, body, {timeout: 10000}))

export default api
