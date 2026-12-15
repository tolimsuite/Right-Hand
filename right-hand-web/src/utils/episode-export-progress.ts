export const EPISODE_EXPORT_COMPLETE_HOLD_MS = 1000

export function clampEpisodeExportProgressPercent(
    progress: unknown,
    exportStatus?: unknown
): number | undefined {
    if (Number(exportStatus) === 2) return 100
    const raw = Number(progress)
    if (!Number.isFinite(raw)) return undefined
    return Math.max(0, Math.min(100, raw))
}

export function resolveEpisodeExportProgressDisplay(input: {
    progress?: unknown
    exportStatus?: unknown
    previousPercent?: number
}): number {
    const status = Number(input.exportStatus)
    if (status === 2) return 100
    const prev = Number(input.previousPercent)
    const fallback = Number.isFinite(prev) && prev >= 0 ? (prev >= 100 ? 0 : prev) : 0
    const clamped = clampEpisodeExportProgressPercent(input.progress, input.exportStatus)
    const value = clamped != null ? clamped : fallback
    return Math.max(fallback, value)
}
