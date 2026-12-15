'use client'

import {useTranslation} from '@/locales'
import type {ComponentProps} from 'react'
import {ComposerSendButton} from "@/components/share/composer-send/composer-send-button"
import {resolveComposerSendVisualState} from "@/utils/composer-send-button"
import {CanvasTooltip as StudioCanvasTooltip} from "@/components/canvas/chrome/canvas-tooltip"
import {useUserStore} from "@/stores/canvas/user"
import {creditPresentation as studioCreditPresentation} from "@/utils/studio/credit-estimate"
import type {CanvasQuoteStatus} from "@/hooks/studio/use-canvas-quote"

export function StudioCreditMark() {
    useTranslation()
    return (
        <svg className="studio-credit-amount__mark" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
            <path d="m12 3 2 6 6 2-6 2-2 6-2-6-6-2 6-2z"/>
        </svg>
    )
}

export function StudioCreditAmount({
                                       credits,
                                       isFree = false,
                                       authoritative = false,
                                       loading = false,
                                       loadingLabel,
                                       pendingQuote = false,
                                       error = '',
                                       quoteStatus
                                   }: {
    credits: number
    isFree?: boolean
    authoritative?: boolean
    loading?: boolean
    loadingLabel?: string
    pendingQuote?: boolean
    error?: string
    quoteStatus?: CanvasQuoteStatus
}) {
    const translate = useTranslation()
    const resolvedLoadingLabel = loadingLabel ?? translate('components.studio.composer.studio.credit.send.button.b3c7bee3')
    const presentation = studioCreditPresentation(credits, {isFree, authoritative})
    const label = quoteStatus ? quoteStatus === 'READY' ? presentation.visible : '—'
        : loading ? resolvedLoadingLabel : error || pendingQuote ? '—' : presentation.visible
    const amountDescription = loading ? translate('components.studio.composer.studio.credit.send.button.9ccf35de') : error
        || (quoteStatus && quoteStatus !== 'READY' ? translate('components.studio.composer.studio.credit.send.button.e13b1105') : label)
    return (
        <span className="credit-amount" aria-label={amountDescription} aria-busy={loading || undefined}>
      <StudioCreditMark/>
      <b>{label}</b>
    </span>
    )
}

type Props = Omit<ComponentProps<typeof ComposerSendButton>, 'leadingContent'> & {
    credits: number
    isFree?: boolean
    showCredits?: boolean
    authoritative?: boolean
    estimateLoading?: boolean
    estimateLoadingLabel?: string
    estimateError?: string
    disabledReason?: string
    pendingQuote?: boolean
    quoteStatus?: CanvasQuoteStatus
}

export function StudioCreditSendButton({
                                           credits,
                                           isFree = false,
                                           showCredits = true,
                                           authoritative = false,
                                           estimateLoading = false,
                                           estimateLoadingLabel,
                                           estimateError = '',
                                           disabledReason = '',
                                           pendingQuote = false,
                                           quoteStatus,
                                           disabled,
                                           className = '',
                                           emptyTooltip,
                                           ...props
                                       }: Props) {
    const translate = useTranslation()
    const resolvedEmptyTooltip = emptyTooltip ?? translate('components.studio.composer.studio.credit.send.button.33a8c177')
    const balance = useUserStore((state) => state.user?.balance)
    const presentation = studioCreditPresentation(credits, {isFree, authoritative})
    const insufficient = !pendingQuote && !isFree
        && authoritative
        && showCredits
        && typeof balance === 'number'
        && balance < credits
    const visualState = resolveComposerSendVisualState({
        mode: props.mode ?? 'agent',
        hasContent: props.hasContent,
        loading: props.loading,
        generating: props.generating,
        showResume: props.showResume
    })
    const sendOwnsTooltip = visualState === 'pause' || visualState === 'resume'
    const quoteUnavailable = Boolean(showCredits && quoteStatus && quoteStatus !== 'READY')
    const quoteUnavailableReason = estimateError.trim()
        || (quoteStatus === 'ERROR' ? translate('components.studio.composer.studio.credit.send.button.b253bf09') : '')
    const sendDisabled = Boolean(disabled || insufficient || quoteUnavailable)
    const quoteTooltip = quoteUnavailable ? quoteUnavailableReason : showCredits
        ? insufficient
            ? translate('components.studio.composer.studio.credit.send.button.ef1dc309', {
                p0: (balance) ?? '',
                p1: (credits) ?? ''
            })
            : estimateLoading
                ? translate('components.studio.composer.studio.credit.send.button.9ccf35de')
                : estimateError
                    ? translate('components.studio.composer.studio.credit.send.button.5f1e11af', {p0: (estimateError) ?? ''})
                    : pendingQuote ? translate('components.studio.composer.studio.credit.send.button.1cb268bd') : presentation.ariaLabel
        : ''
    const loadingTooltip = props.mode === 'generation' && visualState === 'loading' ? translate('components.studio.composer.studio.credit.send.button.4b97f3c8') : ''
    const tooltip = sendOwnsTooltip ? '' : loadingTooltip || disabledReason || (visualState === 'empty' ? resolvedEmptyTooltip : quoteTooltip)
    const tooltipNeedsFocus = visualState === 'empty' || (sendDisabled && visualState === 'active')
    const sendButton = (
        <ComposerSendButton
            {...props}
            disabled={sendDisabled}
            emptyTooltip=""
            className={`${className}${insufficient ? ' is-insufficient' : ''}`}
            leadingContent={showCredits ? (
                <StudioCreditAmount credits={credits} isFree={isFree} authoritative={authoritative}
                                    loading={estimateLoading}
                                    loadingLabel={estimateLoadingLabel}
                                    pendingQuote={pendingQuote} error={estimateError} quoteStatus={quoteStatus}/>
            ) : undefined}
        />
    )
    return (
        <span className={`studio-credit-send${insufficient ? ' is-insufficient' : ''}`}>
      {tooltip ? (
          <StudioCanvasTooltip title={tooltip} placement="top" trigger={['hover', 'focus']}>
              <span tabIndex={tooltipNeedsFocus ? 0 : undefined}>{sendButton}</span>
          </StudioCanvasTooltip>
      ) : sendButton}
    </span>
    )
}
