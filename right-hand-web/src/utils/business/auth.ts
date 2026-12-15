import {translate as translateGlobal} from '@/locales'
import type {
    AccountBindRequest,
    AccountCancelRequest,
    AccountLoginHistoryData,
    AccountLoginHistoryRequest,
    AccountPasswordChangeRequest,
    AccountPasswordSetRequest,
    AccountRebindRequest,
    AccountSecurityData,
    AccountUnbindRequest,
    ApiEnvelope,
    ApiListEnvelopeData,
    AuthPublicConfigData,
    InviteCodeCheckRequest,
    InviteCodeCheckVO,
    InvitedUserVO,
    InviteInfoVO,
    InviteRebateItemVO,
    InviteRebatesRequest,
    InviteUsersRequest,
    LoginData,
    LoginRequest,
    RealAuthStatusData,
    RealAuthVerifyRequest,
    ResetPasswordRequest,
    SendCodeRequest,
    UserBalanceFromApi,
    UserInfoFromApi,
    WechatBindCheckData,
    WechatLoginCheckData,
    WechatLoginSuccessData,
    WechatNotifyPreferenceData,
    WechatQrcodeData
} from '@/types/business-api'
import {request, resolveClientApiUrl} from '@/utils/api'
import {unwrap} from '@/utils/business/shared'
import {LOCAL_AUTH_PUBLIC_CONFIG} from '@/utils/local-public-api'
import {AUTH_TOKEN_STORAGE_KEY} from '@/stores/canvas/storage-keys'

export async function authPublicConfig(): Promise<AuthPublicConfigData> {
    return LOCAL_AUTH_PUBLIC_CONFIG
}

export async function authLogin(body: LoginRequest, captchaToken?: string): Promise<LoginData> {
    const headers = captchaToken ? {'captcha-token': captchaToken} : undefined
    const inviteCode = String(body.inviteCode || '').trim()
    const payload: LoginRequest = {...body}
    if (inviteCode) payload.inviteCode = inviteCode
    else delete payload.inviteCode
    const res = await request.post<ApiEnvelope<LoginData>>('/auth/login', payload, {headers})
    return unwrap(res)
}

export async function authLogout(): Promise<void> {
    await request.post<ApiEnvelope>('/auth/logout')
}

export async function authSendCode(body: SendCodeRequest, captchaToken?: string): Promise<void> {
    const headers = captchaToken ? {'captcha-token': captchaToken} : undefined
    const inviteCode = String(body.inviteCode || '').trim()
    const payload: SendCodeRequest = {...body}
    if (inviteCode) payload.inviteCode = inviteCode
    else delete payload.inviteCode
    await request.post<ApiEnvelope>('/auth/sendCode', payload, {headers})
}

export async function authResetPassword(body: ResetPasswordRequest): Promise<void> {
    await request.post<ApiEnvelope>('/auth/resetPassword', body)
}

export async function wechatLoginQrcode(inviteCode?: string): Promise<WechatQrcodeData> {
    const code = String(inviteCode || '').trim()
    const res = await request.get<ApiEnvelope<WechatQrcodeData>>(
        '/auth/wechat/qrcode',
        code ? {inviteCode: code} : undefined
    )
    return unwrap(res)
}

export async function wechatLoginCheck(sceneStr: string): Promise<ApiEnvelope<WechatLoginCheckData>> {
    return request.get<ApiEnvelope<WechatLoginCheckData>>('/auth/wechat/check', {sceneStr})
}

export async function wechatBindQrcode(): Promise<WechatQrcodeData> {
    const res = await request.get<ApiEnvelope<WechatQrcodeData>>('/auth/wechat/bind/qrcode')
    return unwrap(res)
}

export async function wechatBindCheck(
    sceneStr: string
): Promise<ApiEnvelope<WechatBindCheckData>> {
    return request.get<ApiEnvelope<WechatBindCheckData>>('/auth/wechat/bind/check', {sceneStr})
}

export async function accountSecurity(): Promise<AccountSecurityData> {
    const res = await request.post<ApiEnvelope<AccountSecurityData>>(
        '/api/user/account/security',
        {}
    )
    return unwrap(res)
}

export async function accountPasswordSet(body: AccountPasswordSetRequest): Promise<void> {
    await request.post<ApiEnvelope>('/api/user/account/password/set', body)
}

export async function accountPasswordChange(body: AccountPasswordChangeRequest): Promise<void> {
    await request.post<ApiEnvelope>('/api/user/account/password/change', body)
}

export async function accountBind(body: AccountBindRequest): Promise<void> {
    await request.post<ApiEnvelope>('/auth/bind', body)
}

export async function accountUnbind(body: AccountUnbindRequest): Promise<void> {
    await request.post<ApiEnvelope>('/auth/unbind', body)
}

export async function accountRebind(body: AccountRebindRequest): Promise<void> {
    await request.post<ApiEnvelope>('/api/user/account/rebind', body)
}

export async function accountLogoutOthers(): Promise<number> {
    const res = await request.post<ApiEnvelope<number>>(
        '/api/user/account/session/logout-others',
        {}
    )
    return Number(unwrap(res)) || 0
}

export async function accountLogoutAll(): Promise<number> {
    const res = await request.post<ApiEnvelope<number>>(
        '/api/user/account/session/logout-all',
        {}
    )
    return Number(unwrap(res)) || 0
}

export async function accountLoginHistory(
    body: AccountLoginHistoryRequest
): Promise<AccountLoginHistoryData> {
    const res = await request.post<ApiEnvelope<AccountLoginHistoryData>>(
        '/api/user/account/login-history',
        body
    )
    return unwrap(res)
}

export async function accountCancel(body: AccountCancelRequest): Promise<void> {
    await request.post<ApiEnvelope>('/auth/cancel', body)
}

export async function realAuthVerify(body: RealAuthVerifyRequest): Promise<unknown> {
    const res = await request.post<ApiEnvelope<unknown>>('/realAuth/verify', body)
    return unwrap(res)
}

export async function realAuthStatus(): Promise<RealAuthStatusData> {
    const res = await request.get<ApiEnvelope<RealAuthStatusData>>('/realAuth/status')
    return unwrap(res)
}

let userProfileInflight: { scope: string; promise: Promise<ApiEnvelope<UserInfoFromApi>> } | null = null
const userProfileScope = () => JSON.stringify([resolveClientApiUrl('/api/user/profile'), typeof window === 'undefined' ? '' : window.localStorage.getItem(AUTH_TOKEN_STORAGE_KEY) || ''])

export function userProfileResponse(): Promise<ApiEnvelope<UserInfoFromApi>> {
    if (typeof window === 'undefined') return request.post<ApiEnvelope<UserInfoFromApi>>('/api/user/profile', {})
    const scope = userProfileScope()
    if (userProfileInflight?.scope === scope) return userProfileInflight.promise
    const promise = request
        .post<ApiEnvelope<UserInfoFromApi>>('/api/user/profile', {})
        .then((res) => {
            if (scope !== userProfileScope()) throw new Error(translateGlobal('components.supporting.utils.business.auth.eb3bd313'))
            return res
        })
        .finally(() => {
            if (userProfileInflight?.promise === promise) {
                userProfileInflight = null
            }
        })
    userProfileInflight = {scope, promise}
    return promise
}

export function userProfile(): Promise<UserInfoFromApi> {
    return userProfileResponse().then(unwrap)
}

let userBalanceInflight: Promise<UserBalanceFromApi> | null = null

export function userBalance(): Promise<UserBalanceFromApi> {
    if (userBalanceInflight) return userBalanceInflight
    const promise = request
        .post<ApiEnvelope<UserBalanceFromApi>>('/api/user/balance', {})
        .then((res) => unwrap(res))
        .finally(() => {
            if (userBalanceInflight === promise) {
                userBalanceInflight = null
            }
        })
    userBalanceInflight = promise
    return promise
}

export async function wechatNotifyPreference(): Promise<WechatNotifyPreferenceData> {
    const res = await request.post<ApiEnvelope<WechatNotifyPreferenceData>>(
        '/api/user/wechat-notify/preference',
        {}
    )
    return unwrap(res)
}

export async function wechatNotifyEnable(): Promise<WechatNotifyPreferenceData> {
    const res = await request.post<ApiEnvelope<WechatNotifyPreferenceData>>(
        '/api/user/wechat-notify/enable',
        {}
    )
    return unwrap(res)
}

export async function wechatNotifyDisable(): Promise<WechatNotifyPreferenceData> {
    const res = await request.post<ApiEnvelope<WechatNotifyPreferenceData>>(
        '/api/user/wechat-notify/disable',
        {}
    )
    return unwrap(res)
}

export async function userInviteCheck(body: InviteCodeCheckRequest): Promise<InviteCodeCheckVO> {
    const res = await request.post<ApiEnvelope<InviteCodeCheckVO>>('/api/user/invite/check', body)
    return unwrap(res)
}

export async function userInviteInfo(): Promise<InviteInfoVO> {
    const res = await request.post<ApiEnvelope<InviteInfoVO>>('/api/user/invite/info', {})
    return unwrap(res)
}

export async function userInviteUsers(
    body: InviteUsersRequest = {}
): Promise<{ data: InvitedUserVO[]; total: number }> {
    const res = await request.post<ApiListEnvelopeData<InvitedUserVO>>(
        '/api/user/invite/users',
        body
    )
    return {data: Array.isArray(res.data) ? res.data : [], total: Number(res.total) || 0}
}

export async function userInviteRebates(
    body: InviteRebatesRequest = {}
): Promise<{ data: InviteRebateItemVO[]; total: number }> {
    const res = await request.post<ApiListEnvelopeData<InviteRebateItemVO>>(
        '/api/user/invite/rebates',
        body
    )
    return {data: Array.isArray(res.data) ? res.data : [], total: Number(res.total) || 0}
}

export type {WechatLoginSuccessData}
