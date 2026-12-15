export type SubmitAreaBillingView = 'none' | 'hint' | 'rule-preview'

export interface SubmitAreaBillingInput {
    modelSelected: boolean
    hasBillingRules: boolean
    hasQuoteRequest: boolean
    quoteLoading: boolean
    hasQuoteText: boolean
    quoteError: string
}

export function resolveSubmitAreaBillingView(input: SubmitAreaBillingInput): SubmitAreaBillingView {
    if (!input.modelSelected) return 'none'
    if (input.quoteLoading || input.hasQuoteText) return 'hint'
    if (input.hasBillingRules && (!input.hasQuoteRequest || Boolean(input.quoteError))) {
        return 'rule-preview'
    }
    return 'hint'
}
