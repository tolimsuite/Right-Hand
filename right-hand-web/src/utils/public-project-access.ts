import {translate as translateGlobal} from '@/locales'
import type {PublicProjectAccessReasonCode, PublicProjectDetailRow} from '@/types/business-api'

const VIEW_REASON_KEYS: Record<string, string> = {
    PROJECT_UNAVAILABLE: 'components.supporting.public_project_access.reason.project_unavailable',
    NO_APPROVED_SNAPSHOT: 'components.supporting.public_project_access.reason.no_approved_snapshot',
    PROJECT_CONTENT_SHARING_DISABLED:
        'components.supporting.public_project_access.reason.project_content_sharing_disabled',
    RIGHTS_RESTRICTED: 'components.supporting.public_project_access.reason.content_unavailable',
    PUBLISHED_SNAPSHOT_UNAVAILABLE: 'components.supporting.public_project_access.reason.snapshot_unavailable'
}

const COPY_REASON_KEYS: Record<string, string> = {
    PROJECT_UNAVAILABLE: 'components.supporting.public_project_access.reason.project_unavailable',
    NO_APPROVED_SNAPSHOT: 'components.supporting.public_project_access.reason.no_approved_snapshot',
    PROJECT_CONTENT_NOT_VIEWABLE: 'components.supporting.public_project_access.reason.project_content_not_viewable',
    PROJECT_COPY_DISABLED: 'components.supporting.public_project_access.reason.copy_disabled',
    PROJECT_TYPE_UNSUPPORTED: 'components.supporting.public_project_access.reason.project_type_unsupported',
    RIGHTS_RESTRICTED: 'components.supporting.public_project_access.reason.rights_restricted_for_copy',
    PUBLISHED_SNAPSHOT_UNAVAILABLE: 'components.supporting.public_project_access.reason.snapshot_unavailable'
}

export function publicProjectAccessReasonText(
    reasonCode: PublicProjectAccessReasonCode | null | undefined,
    operation: 'view' | 'copy'
): string {
    const code = String(reasonCode || '').trim()
    if (!code)
        return operation === 'view'
            ? translateGlobal('components.supporting.utils.public.project.access.42566e57')
            : translateGlobal('components.supporting.utils.public.project.access.8b7747f1')
    const key = (operation === 'view' ? VIEW_REASON_KEYS : COPY_REASON_KEYS)[code]
    return (
        (key ? translateGlobal(key) : '') ||
        (operation === 'view'
            ? translateGlobal('components.supporting.utils.public.project.access.42566e57')
            : translateGlobal('components.supporting.utils.public.project.access.8b7747f1'))
    )
}

export function resolvePublicProjectAccess(detail: PublicProjectDetailRow | null) {
    const canView =
        typeof detail?.canViewProjectContent === 'boolean'
            ? detail.canViewProjectContent
            : detail?.allowPreview === true
    const canCopy =
        typeof detail?.canCopyProject === 'boolean'
            ? detail.canCopyProject
            : canView && detail?.allowCopy === true && detail?.projectType === 'movie'
    return {
        canView,
        canCopy,
        viewReasonText: canView ? '' : publicProjectAccessReasonText(detail?.viewProjectContentReasonCode, 'view'),
        copyReasonText: canCopy ? '' : publicProjectAccessReasonText(detail?.copyProjectReasonCode, 'copy'),
        copyRequiresLogin: detail?.copyRequiresLogin !== false
    }
}
