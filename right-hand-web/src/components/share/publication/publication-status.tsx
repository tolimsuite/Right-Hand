'use client'

import {useTranslation} from '@/locales'
import {CheckCircleOutlined, ClockCircleOutlined, CloseCircleOutlined, MinusCircleOutlined} from '@ant-design/icons'
import './publication-feedback-styles'

export interface PublicationReviewSummary {
    reviewStatus?: string
    reviewReason?: string
    visibility?: string
    isPublic: boolean
}

export function publicationTone(status?: string, offline = false) {
    return offline
        ? 'warning'
        : status === 'REJECTED'
          ? 'danger'
          : status === 'APPROVED'
            ? 'success'
            : status === 'PENDING'
              ? 'info'
              : 'neutral'
}

export function PublicationBadge({
    label,
    status,
    offline = false
}: {
    label: string
    status?: string
    offline?: boolean
}) {
    useTranslation()
    const tone = publicationTone(status, offline)
    const Icon =
        tone === 'success'
            ? CheckCircleOutlined
            : tone === 'danger'
              ? CloseCircleOutlined
              : tone === 'info'
                ? ClockCircleOutlined
                : MinusCircleOutlined
    return (
        <span className={`publication-badge is-${tone}`}>
            <Icon aria-hidden />
            <span>{label}</span>
        </span>
    )
}

export function PublicationSummary({state, label}: {state: PublicationReviewSummary; label: string}) {
    const translate = useTranslation()
    return (
        <div
            className={`publication-summary is-${publicationTone(state.reviewStatus, state.visibility === 'ADMIN_OFFLINE')}`}
            role="status"
        >
            <PublicationBadge
                label={label}
                status={state.reviewStatus}
                offline={state.visibility === 'ADMIN_OFFLINE'}
            />
            {state.reviewStatus === 'REJECTED' && state.reviewReason ? <p>{state.reviewReason}</p> : null}
            {state.isPublic && state.reviewStatus === 'REJECTED' ? (
                <small>{translate('components.share.publication.publication.status.7d094d1a')}</small>
            ) : null}
        </div>
    )
}
