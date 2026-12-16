import {localeMessageValues} from '@/locales/locale-values'

export const ASSISTANT_DEFAULT_SESSION_TITLE = localeMessageValues(
    'components.assistant.assistant.session.panel.defaultSessionTitle'
)[0]!
const approvalScopePattern = localeMessageValues('components.utils.assistant.compatibility.approval_scope_1')
    .concat(localeMessageValues('components.utils.assistant.compatibility.approval_scope_2'))
    .map((value) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'))
    .join('|')
export const ASSISTANT_APPROVAL_RANGE_PATTERN = new RegExp(
    `${approvalScopePattern}|\\bapproved\\s+(?:scope|range)\\b|\\bapproval\\s+range\\b|\\bauthori[sz]ation\\s+scope\\b|\\bscope\\s+approval\\b`,
    'i'
)
export const ASSISTANT_MEDIA_APPROVAL_IMAGE = localeMessageValues('components.shared.0d35c2f1')[0]!
export const ASSISTANT_MEDIA_APPROVAL_VIDEO = localeMessageValues('components.shared.8ef5f76d')[0]!
const ASSISTANT_ADOPTION_ACTION_PREFIXES = localeMessageValues(
    'components.utils.assistant.compatibility.adoption_prefix'
)
export const ASSISTANT_ADOPTION_ACTION_PREFIX = ASSISTANT_ADOPTION_ACTION_PREFIXES[0]!

export function assistantApprovalMediaKind(mediaTypes: readonly string[] | null | undefined): 'image' | 'video' | null {
    const types = new Set(
        (mediaTypes ?? []).map((item) =>
            String(item ?? '')
                .trim()
                .toUpperCase()
        )
    )
    if (types.has('IMAGE')) return 'image'
    if (types.has('VIDEO')) return 'video'
    return null
}

export function isAssistantAdoptionActionLabel(displayName: string | null | undefined): boolean {
    const value = String(displayName ?? '').trim()
    return ASSISTANT_ADOPTION_ACTION_PREFIXES.some((prefix) => value.startsWith(prefix)) || /^adopt\b/i.test(value)
}
