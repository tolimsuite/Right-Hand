'use client'

import type { BillingQuoteVO, ModelBillingDetailVO } from "@/types/business-api"
import { billingQuoteCreditsForDisplay } from "@/utils/billing-quote-display"
import { resolveSubmitAreaBillingView } from "@/utils/submit-area-billing"
import { BillingQuoteHint } from './billing-quote-hint'
import { ModelBillingRules } from './model-billing-rules'
import "./billing-quote-hint-styles"

interface Props {
  modelSelected: boolean
  billing?: ModelBillingDetailVO | null
  hasQuoteRequest: boolean
  quote?: BillingQuoteVO | null
  loading?: boolean
  error?: string
  showQuoteError?: boolean
  idleText?: string
}

export function SubmitAreaBilling({
  modelSelected,
  billing,
  hasQuoteRequest,
  quote,
  loading = false,
  error = '',
  showQuoteError = false,
  idleText = ''
}: Props) {
  const view = resolveSubmitAreaBillingView({
    modelSelected,
    hasBillingRules: Boolean(billing?.rules?.length),
    hasQuoteRequest,
    quoteLoading: loading,
    hasQuoteText:
      Boolean(String(quote?.displayText || '').trim()) ||
      Boolean(quote?.isFree) ||
      billingQuoteCreditsForDisplay(quote) != null,
    quoteError: error
  })

  if (showQuoteError && error && !loading) {
    return <div className="billing-quote-hint is-unavailable" role="status">{error}</div>
  }

  if (view === 'rule-preview' && billing) {
    return (
      <div className="billing-quote-rule-preview">
        <span className="billing-quote-rule-preview__label">当前价格档位</span>
        <ModelBillingRules billing={billing} maxRules={1} showMore={false} />
      </div>
    )
  }

  if (view === 'hint') {
    return (
      <BillingQuoteHint
        quote={quote}
        loading={loading}
        error={error}
        active={modelSelected}
        idleText={idleText}
        className="billing-quote-hint--submit"
      />
    )
  }

  return null
}

export default SubmitAreaBilling
