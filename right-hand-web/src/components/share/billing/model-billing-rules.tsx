import {type Locale, type MessageParams, useLocale, useTranslation} from '@/locales'
import type {BillingRuleItemVO, ModelBillingDetailVO} from '@/types/business-api'
import './model-billing-rules-styles'

type Translate = (key: string, params?: MessageParams) => string

interface Props {
    billing?: ModelBillingDetailVO | null
    maxRules?: number
    className?: string
    showMore?: boolean
}

const CONDITION_LABEL_KEYS: Record<string, string> = {
    resolution: 'components.share.billing.model.billing.rules.d6f38374',
    generateMode: 'components.share.billing.model.billing.rules.0f1acc5f',
    duration: 'components.share.billing.model.billing.rules.89508d9b',
    durationSeconds: 'components.share.billing.model.billing.rules.89508d9b',
    inputTokens: 'components.share.billing.model.billing.rules.03f0423e',
    referenceImageCount: 'components.share.billing.model.billing.rules.044b17cd',
    inputVideoCount: 'components.share.billing.model.billing.rules.20d9008f',
    audio: 'components.share.billing.model.billing.rules.4ff8df03',
    audioMode: 'components.share.billing.model.billing.rules.4ff8df03'
}

const VALUE_LABEL_KEYS: Record<string, string> = {
    TEXT_TO_IMAGE: 'components.share.billing.model.billing.rules.e2925727',
    IMAGE_TO_IMAGE: 'components.share.billing.model.billing.rules.e58cf130',
    IMAGE_EDIT: 'components.share.billing.model.billing.rules.8fe324b6',
    TEXT_TO_VIDEO: 'components.share.billing.model.billing.rules.1cf4d965',
    IMAGE_TO_VIDEO: 'components.share.billing.model.billing.rules.50a2e36d',
    REFERENCE_TO_VIDEO: 'components.share.billing.model.billing.rules.369eb8c4',
    FIRST_LAST_FRAME_TO_VIDEO: 'components.share.billing.model.billing.rules.f137d9af',
    TRUE: 'components.share.billing.model.billing.rules.48216bbb',
    FALSE: 'components.share.billing.model.billing.rules.2312c5e3'
}

function parseChoices(value: unknown): unknown[] {
    if (Array.isArray(value)) return value
    if (typeof value !== 'string') return [value]
    const text = value.trim()
    if (text.startsWith('[') && text.endsWith(']')) {
        try {
            const parsed = JSON.parse(text)
            if (Array.isArray(parsed)) return parsed
        } catch {}
    }
    return [text]
}

function displayChoice(value: unknown, translate: Translate): string {
    const choices = parseChoices(value)
        .filter((item) => item != null && String(item).trim())
        .map((item) => {
            const raw = String(item).trim()
            const key = VALUE_LABEL_KEYS[raw.toUpperCase()]
            return key ? translate(key) : raw
        })
    const normalized = new Set(choices.map((item) => item.toUpperCase()))
    if (choices.length === 3 && normalized.has('SD') && normalized.has('1K') && normalized.has('2K')) {
        return translate('components.share.billing.model.billing.rules.b7be4b2d')
    }
    return choices.join(translate('components.share.billing.model.billing.rules.list_separator'))
}

function fallbackRuleName(value: unknown, translate: Translate): string {
    const name = String(value || '').trim()
    if (!name) return translate('components.share.billing.model.billing.rules.fbb22177')
    return /fallback|default|\u515c\u5e95/i.test(name)
        ? translate('components.share.billing.model.billing.rules.24175b02')
        : name
}

function displayNumber(value: unknown, locale: Locale): string {
    if (value == null || value === '') return ''
    const numeric = Number(value)
    if (!Number.isFinite(numeric)) return String(value)
    return new Intl.NumberFormat(locale, {maximumFractionDigits: 6}).format(numeric)
}

function displayRange(min: unknown, max: unknown, locale: Locale, unit = ''): string {
    const lower = displayNumber(min, locale)
    const upper = displayNumber(max, locale)
    if (lower && upper && lower !== upper) return `${lower}-${upper}${unit}`
    return `${lower || upper}${unit}`
}

function ruleConditions(rule: BillingRuleItemVO, translate: Translate, locale: Locale): string {
    const parts: string[] = []
    if (rule.resolution)
        parts.push(
            translate('components.share.billing.model.billing.rules.a9631e42', {
                p0: displayChoice(rule.resolution, translate) ?? ''
            })
        )
    if (rule.generateMode)
        parts.push(
            translate('components.share.billing.model.billing.rules.a097cad2', {
                p0: displayChoice(rule.generateMode, translate) ?? ''
            })
        )
    if (rule.durationMin != null || rule.durationMax != null) {
        parts.push(
            displayRange(
                rule.durationMin,
                rule.durationMax,
                locale,
                translate('components.share.billing.model.billing.rules.5de8eb9e')
            )
        )
    }
    if (rule.inputTokensMin != null || rule.inputTokensMax != null) {
        parts.push(
            translate('components.share.billing.model.billing.rules.7aff1fed', {
                p0: displayRange(rule.inputTokensMin, rule.inputTokensMax, locale) ?? ''
            })
        )
    }
    if (rule.referenceImageCountMin != null || rule.referenceImageCountMax != null) {
        parts.push(
            translate('components.share.billing.model.billing.rules.44dbc4ee', {
                p0:
                    displayRange(
                        rule.referenceImageCountMin,
                        rule.referenceImageCountMax,
                        locale,
                        translate('components.share.billing.model.billing.rules.78a9c81d')
                    ) ?? ''
            })
        )
    }
    if (rule.inputVideoCountMin != null || rule.inputVideoCountMax != null) {
        parts.push(
            translate('components.share.billing.model.billing.rules.b55b2b2b', {
                p0:
                    displayRange(
                        rule.inputVideoCountMin,
                        rule.inputVideoCountMax,
                        locale,
                        translate('components.share.billing.model.billing.rules.b96333e1')
                    ) ?? ''
            })
        )
    }
    if (rule.audioMode)
        parts.push(
            translate('components.share.billing.model.billing.rules.fba0f49d', {
                p0: displayChoice(rule.audioMode, translate) ?? ''
            })
        )

    const known = new Set([
        'resolution',
        'generateMode',
        'duration',
        'durationSeconds',
        'durationMin',
        'durationMax',
        'inputTokens',
        'inputTokensMin',
        'inputTokensMax',
        'referenceImageCount',
        'referenceImageCountMin',
        'referenceImageCountMax',
        'inputVideoCount',
        'inputVideoCountMin',
        'inputVideoCountMax',
        'audio',
        'audioMode'
    ])
    for (const [key, value] of Object.entries(rule.matchConditions || {})) {
        if (known.has(key) || value == null || value === '') continue
        const rendered = displayChoice(value, translate)
        const label = CONDITION_LABEL_KEYS[key]
        parts.push(`${label ? translate(label) : key} ${rendered}`)
    }
    return [...new Set(parts)].join(' · ') || fallbackRuleName(rule.skuName, translate)
}

function rulePrice(rule: BillingRuleItemVO, creditUnit: string, translate: Translate, locale: Locale): string {
    const meterType = String(rule.meterType || '').toUpperCase()
    if (meterType === 'TOKEN' || rule.inputPricePerMillion != null || rule.outputPricePerMillion != null) {
        const input = displayNumber(rule.inputPricePerMillion, locale)
        const output = displayNumber(rule.outputPricePerMillion, locale)
        const tokenPrices = [
            input ? translate('components.share.billing.model.billing.rules.195b4199', {p0: input ?? ''}) : '',
            output ? translate('components.share.billing.model.billing.rules.0ed22bd0', {p0: output ?? ''}) : ''
        ]
            .filter(Boolean)
            .join(' / ')
        return tokenPrices
            ? translate('components.share.billing.model.billing.rules.3c7a9481', {
                  p0: tokenPrices ?? '',
                  p1: creditUnit ?? ''
              })
            : translate('components.share.billing.model.billing.rules.b9f619a1')
    }
    if (rule.pricePerSecond != null)
        return translate('components.share.billing.model.billing.rules.4151daaa', {
            p0: displayNumber(rule.pricePerSecond, locale) ?? '',
            p1: creditUnit ?? ''
        })
    if (rule.packagePrice != null)
        return `${displayNumber(rule.packagePrice, locale)} ${creditUnit}/${rule.unitName || translate('components.share.billing.model.billing.rules.9cf071e5')}`
    if (rule.unitPrice != null)
        return `${displayNumber(rule.unitPrice, locale)} ${creditUnit}/${rule.unitName || translate('components.share.billing.model.billing.rules.9cf071e5')}`
    return translate('components.share.billing.model.billing.rules.b9f619a1')
}

export function ModelBillingRules({billing, maxRules = 2, className = '', showMore = true}: Props) {
    const translate = useTranslation()
    const locale = useLocale()
    const rules = Array.isArray(billing?.rules) ? billing.rules : []
    if (!rules.length) return null
    const visible = rules.slice(0, Math.max(1, maxRules))
    const rawCreditUnit = String(billing?.creditUnit || 'Credits').trim()
    const creditUnit = /^credits?$/i.test(rawCreditUnit)
        ? translate('components.share.billing.model.billing.rules.26750350')
        : rawCreditUnit
    const imageInputPrice =
        billing?.inputPricing?.imageUnitPrice != null
            ? billing.inputPricing.imageUnitPrice
            : rules.find((rule) => rule.inputImagePrice != null)?.inputImagePrice
    const imageFreeCount =
        billing?.inputPricing?.imageFreeCount != null
            ? billing.inputPricing.imageFreeCount
            : rules.find((rule) => rule.inputImageFreeCount != null)?.inputImageFreeCount
    const videoInputPrice =
        billing?.inputPricing?.videoUnitPrice != null
            ? billing.inputPricing.videoUnitPrice
            : rules.find((rule) => rule.inputVideoPricePerSecond != null)?.inputVideoPricePerSecond
    return (
        <div className={['model-billing-rules', className].filter(Boolean).join(' ')}>
            {visible.map((rule, index) => (
                <div className="model-billing-rules__row" key={rule.skuCode || `${rule.skuName || 'rule'}-${index}`}>
                    <span className="model-billing-rules__condition" title={ruleConditions(rule, translate, locale)}>
                        {ruleConditions(rule, translate, locale)}
                    </span>
                    <span className="model-billing-rules__price">{rulePrice(rule, creditUnit, translate, locale)}</span>
                </div>
            ))}
            {showMore && rules.length > visible.length ? (
                <span className="model-billing-rules__more">
                    {translate('components.share.billing.model.billing.rules.5d12c4fb', {
                        p0: rules.length - visible.length
                    })}
                </span>
            ) : null}
            {imageInputPrice != null || videoInputPrice != null ? (
                <div className="model-billing-rules__row">
                    <span className="model-billing-rules__condition">
                        {translate('components.share.billing.model.billing.rules.1178876f')}
                    </span>
                    <span className="model-billing-rules__price">
                        {[
                            imageInputPrice != null
                                ? translate('components.share.billing.model.billing.rules.cb7858a2', {
                                      p0: displayNumber(imageInputPrice, locale),
                                      p1: creditUnit,
                                      p2:
                                          Number(imageFreeCount) > 0
                                              ? translate('components.share.billing.model.billing.rules.a77d4d3f', {
                                                    p0: imageFreeCount
                                                })
                                              : ''
                                  })
                                : '',
                            videoInputPrice != null
                                ? translate('components.share.billing.model.billing.rules.452dd437', {
                                      p0: displayNumber(videoInputPrice, locale) ?? '',
                                      p1: creditUnit ?? ''
                                  })
                                : ''
                        ]
                            .filter(Boolean)
                            .join(' · ')}
                    </span>
                </div>
            ) : null}
        </div>
    )
}

export default ModelBillingRules
