import {translate as translateGlobal} from '@/locales'
import {localeMessageValues} from '@/locales/locale-values'
import {includesLocalizedText} from '@/utils/localized-text-match'


export const PROJECT_PUBLIC_LOCK_MSG = localeMessageValues('components.supporting.utils.project.audit.public_lock_message')[0]!

export type AuditMediaRow = {
    status?: number | null
    pendingVideoUrl?: string | null
}

export function hasPendingReauditVideo(row?: AuditMediaRow | null): boolean {
    return Boolean(String(row?.pendingVideoUrl || '').trim())
}

export type FullVideoExportRow = {
    finalVideoUrl?: string | null
    pendingVideoUrl?: string | null
    exportStatus?: number | null
}

export function hasExportedFullVideo(row?: FullVideoExportRow | null): boolean {
    if (Number(row?.exportStatus) === 2) return true
    return (
        Boolean(String(row?.finalVideoUrl || '').trim()) ||
        Boolean(String(row?.pendingVideoUrl || '').trim())
    )
}

export function isFullVideoExportStale(row?: FullVideoExportRow | null): boolean {
    if (Number(row?.exportStatus) === 2) return false
    if (Number(row?.exportStatus) !== 0) return false
    return (
        Boolean(String(row?.finalVideoUrl || '').trim()) ||
        Boolean(String(row?.pendingVideoUrl || '').trim())
    )
}

export function canPublishWithCurrentFullVideo(row?: FullVideoExportRow | null): boolean {
    if (Number(row?.exportStatus) === 0) return false
    return (
        Number(row?.exportStatus) === 2 ||
        Boolean(String(row?.pendingVideoUrl || '').trim())
    )
}

export const PUBLISH_NEED_EXPORT_TIP_KEY =
    'components.supporting.utils.project.audit.need_export_tip'
export const PUBLISH_STALE_EXPORT_TIP_KEY =
    'components.supporting.utils.project.audit.stale_export_tip'

export function resolvePublishToCasePlazaBlockReason(
    row?: FullVideoExportRow | null,
    translate: (key: string) => string = translateGlobal
): string | null {
    if (!hasExportedFullVideo(row)) return translate(PUBLISH_NEED_EXPORT_TIP_KEY)
    if (isFullVideoExportStale(row) || !canPublishWithCurrentFullVideo(row)) {
        return translate(PUBLISH_STALE_EXPORT_TIP_KEY)
    }
    return null
}

export function shouldConfirmReplacePublishedVideo(payload: {
    pendingVideoUrl?: string | null
    ackedPendingVideoUrl?: string | null
    finalVideoUrl?: string | null
    exportStatus?: number | null
    hasPublishedHistory?: boolean
    staleExportAcked?: boolean
}): boolean {
    if (
        payload.hasPublishedHistory &&
        isFullVideoExportStale({
            finalVideoUrl: payload.finalVideoUrl,
            pendingVideoUrl: payload.pendingVideoUrl,
            exportStatus: payload.exportStatus
        }) &&
        !payload.staleExportAcked
    ) {
        return true
    }
    if (Number(payload.exportStatus) !== 2) return false
    const pending = String(payload.pendingVideoUrl || '').trim()
    if (!pending) return false
    const acked = String(payload.ackedPendingVideoUrl || '').trim()
    return pending !== acked
}

export function canSubmitAudit(row?: AuditMediaRow | null): boolean {
    const status = row?.status
    if (status === 3) return false
    if (status === 4) return hasPendingReauditVideo(row)
    return true
}

export function needsSubmitAuditBeforePublish(row?: AuditMediaRow | null): boolean {
    return canSubmitAudit(row)
}

export function auditSubmitBlockedReason(row?: AuditMediaRow | null): string | null {
    const status = row?.status
    if (status === 3) return translateGlobal('components.supporting.utils.project.audit.94a7d0e6')
    if (status === 4 && !hasPendingReauditVideo(row)) return translateGlobal('components.supporting.utils.project.audit.c17cd830')
    return null
}

export function isProjectPublicLockError(err: unknown): boolean {
    const msg = String((err as { msg?: string })?.msg || (err as Error)?.message || '').trim()
    return includesLocalizedText(msg, 'components.supporting.utils.project.audit.public_lock_message')
}

export function projectPublicLockUserHint(): string {
    return translateGlobal('components.supporting.utils.project.audit.0a266179')
}

export function auditStatusBadgeLabel(status?: number | null): string | null {
    if (status === 3) return translateGlobal('components.supporting.utils.project.audit.0b999e7c')
    if (status === 5) return translateGlobal('components.supporting.utils.project.audit.cc5c756a')
    return null
}

export type AuditBadgeTone = 'reviewing' | 'failed'

export function auditStatusBadgeTone(status?: number | null): AuditBadgeTone | null {
    if (status === 3) return 'reviewing'
    if (status === 5) return 'failed'
    return null
}

export function isProjectPublished(isPublic: unknown): boolean {
    return isPublic === true || String(isPublic ?? '').trim() === '1'
}

export function resolveExportPlaybackUrl(payload: {
    finalVideoUrl?: string | null
    pendingVideoUrl?: string | null
    needReaudit?: boolean | null
}): string {
    const pending = String(payload.pendingVideoUrl || '').trim()
    const finalUrl = String(payload.finalVideoUrl || '').trim()
    if (payload.needReaudit && pending) return pending
    return finalUrl || pending
}
