export function calcLipSyncBillableSeconds(
    videoSeconds: number | null | undefined,
    audioSeconds: number | null | undefined
): number {
    const v = Number(videoSeconds)
    const a = Number(audioSeconds)
    const maxSec = Math.max(
        Number.isFinite(v) && v > 0 ? v : 0,
        Number.isFinite(a) && a > 0 ? a : 0
    )
    if (maxSec <= 0) return 0
    return Math.ceil(maxSec / 5) * 5
}
