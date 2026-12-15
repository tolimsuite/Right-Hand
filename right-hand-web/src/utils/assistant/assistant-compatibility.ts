export const ASSISTANT_DEFAULT_SESSION_TITLE = '\u65b0\u5bf9\u8bdd'
export const ASSISTANT_APPROVAL_RANGE_PATTERN =
    /\u6279\u51c6\u8303\u56f4|\u5ba1\u6279\u8303\u56f4|\bapproved\s+(?:scope|range)\b|\bapproval\s+range\b|\bauthori[sz]ation\s+scope\b|\bscope\s+approval\b/i
export const ASSISTANT_MEDIA_APPROVAL_IMAGE = '\u56fe\u7247'
export const ASSISTANT_MEDIA_APPROVAL_VIDEO = '\u89c6\u9891'
export const ASSISTANT_ADOPTION_ACTION_PREFIX = '\u91c7\u7528'

export function assistantApprovalMediaKind(
    mediaTypes: readonly string[] | null | undefined
): 'image' | 'video' | null {
    const types = new Set((mediaTypes ?? []).map((item) => String(item ?? '').trim().toUpperCase()))
    if (types.has('IMAGE')) return 'image'
    if (types.has('VIDEO')) return 'video'
    return null
}

export function isAssistantAdoptionActionLabel(displayName: string | null | undefined): boolean {
    const value = String(displayName ?? '').trim()
    return value.startsWith(ASSISTANT_ADOPTION_ACTION_PREFIX) || /^adopt\b/i.test(value)
}
