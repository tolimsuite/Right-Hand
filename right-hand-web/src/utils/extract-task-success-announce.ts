export function shouldAnnounceExtractSuccess(input: {
    extractOk: boolean
    stopRequested: boolean
    sessionAtStart: number
    sessionNow: number
    flowCtxAtStart: string
    flowCtxNow: string
}): boolean {
    if (!input.extractOk) return false
    if (input.stopRequested) return false
    if (input.sessionAtStart !== input.sessionNow) return false
    if (input.flowCtxAtStart !== input.flowCtxNow) return false
    return true
}
