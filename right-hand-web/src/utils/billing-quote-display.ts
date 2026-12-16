import {i18n, translate as translateGlobal} from '@/locales'
import type {BillingQuoteVO} from '@/types/business-api'
import {matchLocalizedPattern, replaceLocalizedPattern} from '@/utils/localized-text-match'

export function billingQuoteAmountForDisplay(quote: BillingQuoteVO | null | undefined): string | null {
    if (!quote) return null
    const raw = quote.preHoldAmount ?? quote.amount
    const amount =
        raw == null
            ? Number(
                  matchLocalizedPattern(
                      String(quote.displayText || ''),
                      'components.utils.match.billing_quote.amount_capture',
                      'i'
                  )?.[1] ?? NaN
              )
            : Number(raw)
    return Number.isFinite(amount)
        ? i18n.formatNumber(amount, {
              useGrouping: false,
              minimumFractionDigits: 2,
              maximumFractionDigits: 2
          })
        : null
}

export function billingQuoteTextForDisplay(quote: BillingQuoteVO | null | undefined): string {
    if (!quote) return ''
    if (quote.isFree) return translateGlobal('components.supporting.utils.billing.quote.display.1cbbbe94')
    const text = String(quote.displayText || '').trim()
    const amount = billingQuoteAmountForDisplay(quote)
    if (amount == null) return text
    return text
        ? replaceLocalizedPattern(text, 'components.utils.match.billing_quote.amount_replace', amount, 'i')
        : translateGlobal('components.supporting.utils.billing.quote.display.55a1cd39', {
              p0:
                  (quote.estimated
                      ? translateGlobal('components.supporting.utils.billing.quote.display.f7993488')
                      : '') ?? '',
              p1: amount ?? ''
          })
}

export function billingQuoteCreditsForDisplay(quote: BillingQuoteVO | null | undefined): number | null {
    if (!quote) return null
    if (quote.isFree) return 0

    const raw = quote.preHoldAmount ?? quote.amount
    if (raw != null && Number.isFinite(Number(raw))) {
        return Math.round(Number(raw))
    }

    const text = String(quote.displayText || '')
    const matched = text.match(/(\d+(?:\.\d+)?)/)
    if (!matched) return null
    const parsed = Number(matched[1])
    return Number.isFinite(parsed) ? Math.round(parsed) : null
}
