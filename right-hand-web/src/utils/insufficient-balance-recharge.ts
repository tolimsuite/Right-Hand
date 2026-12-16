import {matchesLocalizedPattern} from '@/utils/localized-text-match'

export function isInsufficientBalanceMessage(msg: string): boolean {
    const text = String(msg ?? '')
    if (matchesLocalizedPattern(text, 'components.utils.match.insufficient_balance.excluded', 'i')) return false
    return matchesLocalizedPattern(text, 'components.utils.match.insufficient_balance.insufficient', 'i')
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
    const detail =
        nested && typeof nested === 'object' && !Array.isArray(nested)
            ? ({...errorData, ...nested} as NonNullable<SseRechargeErrorData>)
            : errorData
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
