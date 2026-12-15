import {translate as translateGlobal} from '@/locales'
import type {DiscoveryReviewStatus} from '@/types/business-api'

export const DISCOVERY_REVIEW_STATUS_META: Record<
    DiscoveryReviewStatus,
    { text: string; color: string }
> = {
    PENDING: {
        get text() {
            return translateGlobal('components.supporting.discovery.review_status.pending')
        },
        color: 'processing'
    },
    APPROVED: {
        get text() {
            return translateGlobal('components.supporting.discovery.review_status.approved')
        },
        color: 'success'
    },
    REJECTED: {
        get text() {
            return translateGlobal('components.supporting.discovery.review_status.rejected')
        },
        color: 'error'
    },
    REVOKED: {
        get text() {
            return translateGlobal('components.supporting.discovery.review_status.revoked')
        },
        color: 'default'
    }
}

export function canResubmitDiscovery(status: DiscoveryReviewStatus): boolean {
    return status === 'PENDING' || status === 'REJECTED' || status === 'REVOKED'
}
