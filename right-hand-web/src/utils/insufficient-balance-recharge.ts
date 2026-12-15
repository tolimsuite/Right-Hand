export function isInsufficientBalanceMessage(msg: string): boolean {
    const text = String(msg ?? '')
    if (/模型.*(?:额度|余额)|服务额度不足|(?:供应商|上游|商户|平台).*(?:额度|余额)|(?:预算|授权).*(?:不足|耗尽|超出|余额)/.test(text)) return false
    return /余额不足|积分不足|算力不足|额度不足|请先充值/.test(text)
}

export type SseRechargeErrorData = {
    errorCode?: string
    data?: unknown
    needRecharge?: boolean
    rechargeOwner?: string
    userMessage?: string
    errorMessage?: string
} | null

export function isUserBalanceErrorCode(code: unknown): boolean {
    return code === 'USER_PREHOLD_BALANCE_NOT_ENOUGH' || code === 'USER_BALANCE_NOT_ENOUGH'
}

export function shouldOpenUserRechargeFromSseError(
    errorData?: SseRechargeErrorData,
    fallbackMessage?: string
): boolean {
    const nested = errorData?.data
    const detail = nested && typeof nested === 'object' && !Array.isArray(nested)
        ? {...errorData, ...nested} as NonNullable<SseRechargeErrorData> : errorData
    const owner = String(detail?.rechargeOwner || '')
        .trim()
        .toUpperCase()
    if (owner && owner !== 'USER') return false
    if (detail?.needRecharge != null && typeof detail.needRecharge !== 'boolean') return false
    if (detail?.needRecharge === false) return false
    if (detail?.errorCode) return isUserBalanceErrorCode(detail.errorCode)
    if (typeof detail?.needRecharge === 'boolean') return detail.needRecharge && owner === 'USER'
    const msg = detail?.userMessage || detail?.errorMessage || fallbackMessage || ''
    return isInsufficientBalanceMessage(msg)
}
