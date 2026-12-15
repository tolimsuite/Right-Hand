'use client'

import {useTranslation} from '@/locales'
import {LoadingOutlined} from '@ant-design/icons'
import starlightCoinRaw from "@/assets/img/home/starlightCoin.svg"
import type {BillingQuoteVO} from "@/types/business-api"
import {assetUrl} from "@/utils/asset-url"
import {billingQuoteAmountForDisplay, billingQuoteTextForDisplay} from "@/utils/billing-quote-display"
import "./billing-quote-hint-styles"

const starlightCoinUrl = assetUrl(starlightCoinRaw)

interface Props {
    quote?: BillingQuoteVO | null
    loading?: boolean
    error?: string
    className?: string
    active?: boolean
    idleText?: string
}

export function BillingQuoteHint({
                                     quote,
                                     loading = false,
                                     error = '',
                                     className = '',
                                     active = true,
                                     idleText = ''
                                 }: Props) {
    const translate = useTranslation()
    if (!active) return null
    const classes = ['billing-quote-hint', className].filter(Boolean).join(' ')
    const serverText = billingQuoteTextForDisplay(quote)
    const credits = billingQuoteAmountForDisplay(quote)

    if (loading) {
        return (
            <div className={`${classes} is-loading`} role="status" aria-live="polite">
                <LoadingOutlined spin aria-hidden="true"/>
                <span>{translate('components.share.billing.billing.quote.hint.508ad943')}</span>
            </div>
        )
    }

    if (quote?.isFree) {
        return (
            <div
                className={`${classes} is-free`}
                role="status"
                aria-live="polite"
                title={serverText || translate('components.share.billing.billing.quote.hint.1cbbbe94')}
            >
                <img className="billing-quote-hint__coin" src={starlightCoinUrl} alt="" aria-hidden="true"/>
                <span>{translate('components.share.billing.billing.quote.hint.1cbbbe94')}</span>
            </div>
        )
    }

    if (credits != null) {
        return (
            <div
                className={`${classes}${quote?.estimated ? ' is-estimated' : ''}`}
                role="status"
                aria-live="polite"
                aria-label={serverText || translate('components.share.billing.billing.quote.hint.4f1ed910', {p0: (credits) ?? ''})}
                title={serverText || quote?.skuName || undefined}
            >
                <span
                    className="billing-quote-hint__label">{translate('components.share.billing.billing.quote.hint.44e62929')}</span>
                <img className="billing-quote-hint__coin" src={starlightCoinUrl} alt="" aria-hidden="true"/>
                <span className="billing-quote-hint__value">{credits}</span>
            </div>
        )
    }

    if (serverText) {
        return (
            <div
                className={`${classes}${quote?.estimated ? ' is-estimated' : ''}`}
                role="status"
                aria-live="polite"
                title={quote?.skuName || undefined}
            >
                <img className="billing-quote-hint__coin" src={starlightCoinUrl} alt="" aria-hidden="true"/>
                <span>{serverText}</span>
            </div>
        )
    }

    if (error) {
        return (
            <div className={`${classes} is-unavailable`} title={error}>
                {translate('components.share.billing.billing.quote.hint.8a0f4a98')}</div>
        )
    }

    if (idleText) {
        return <div className={`${classes} is-idle`}>{idleText}</div>
    }

    return null
}

export default BillingQuoteHint
