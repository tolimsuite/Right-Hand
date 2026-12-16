import {translate as translateGlobal} from '@/locales'
import {userStoryboardList} from '@/utils/business-api'

export const SERIES_PROJECT_CONFIG_STORYBOARD_LOCKED_HINT_KEY =
    'components.supporting.utils.series.project.config.guard.storyboard_locked_hint'

export type SeriesStoryboardGuardResult =
    | {blocked: true; reason: 'has-storyboard'}
    | {blocked: true; reason: 'check-failed'; message: string}
    | {blocked: false}

export type SeriesProjectConfigAccessMode = 'editable' | 'content-locked' | 'blocked'

export function resolveSeriesProjectConfigAccess(result: SeriesStoryboardGuardResult): {
    mode: SeriesProjectConfigAccessMode
    message?: string
} {
    if (!result.blocked) return {mode: 'editable'}
    if (result.reason === 'has-storyboard') return {mode: 'content-locked'}
    return {mode: 'blocked', message: result.message}
}

export async function checkSeriesProjectConfigStoryboardGuard(
    projectId: number,
    episodeIds: number[]
): Promise<SeriesStoryboardGuardResult> {
    const ids = episodeIds.filter((id) => Number.isFinite(id) && id > 0)
    if (!projectId) {
        return {
            blocked: true,
            reason: 'check-failed',
            message: translateGlobal('components.supporting.utils.series.project.config.guard.404f67c8')
        }
    }
    if (ids.length === 0) return {blocked: false}

    const results = await Promise.all(
        ids.map(async (episodeId) => {
            try {
                const rows = await userStoryboardList({projectId, episodeId})
                return {ok: true as const, hasScript: Array.isArray(rows) && rows.length > 0}
            } catch (e: unknown) {
                const err = e as {msg?: string; message?: string}
                return {
                    ok: false as const,
                    message:
                        err?.msg ||
                        err?.message ||
                        translateGlobal('components.supporting.utils.series.project.config.guard.82ecfb02')
                }
            }
        })
    )

    for (const r of results) {
        if (!r.ok) {
            return {blocked: true, reason: 'check-failed', message: r.message}
        }
        if (r.hasScript) {
            return {blocked: true, reason: 'has-storyboard'}
        }
    }
    return {blocked: false}
}

export async function seriesProjectHasStoryboardScript(projectId: number, episodeIds: number[]): Promise<boolean> {
    const r = await checkSeriesProjectConfigStoryboardGuard(projectId, episodeIds)
    return r.blocked && r.reason === 'has-storyboard'
}
