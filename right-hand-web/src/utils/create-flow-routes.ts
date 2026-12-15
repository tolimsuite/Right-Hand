import type {CreationStep} from '@/types/creation'

export const CREATE_FLOW_STEP_ORDER: CreationStep[] = [
    'global-setting',
    'story-script',
    'scene-character',
    'storyboard-script',
    'storyboard-video',
    'dubbing',
    'preview'
]

export function creationStepToRoutePath(step: CreationStep): string {
    return `/create/${step}`
}

export function routePathToCreationStep(path: string): CreationStep | null {
    const m = path.match(/^\/create\/([^/?#]+)/)
    if (!m) return null
    const seg = m[1]
    if (seg === 'index') return null
    const hit = CREATE_FLOW_STEP_ORDER.find((k) => k === seg)
    return hit ?? null
}

export function creationStepIndexFromPath(path: string): number {
    const key = routePathToCreationStep(path)
    if (!key) return 0
    const i = CREATE_FLOW_STEP_ORDER.indexOf(key)
    return i >= 0 ? i : 0
}

export const CREATE_SERIES_SCRIPT_UPLOAD_SEGMENT = 'series-script-upload'
export const CREATE_SERIES_SCRIPT_UPLOAD_PATH = `/create/${CREATE_SERIES_SCRIPT_UPLOAD_SEGMENT}` as const

export function isSeriesScriptUploadPath(path: string): boolean {
    const normalized = (path.split('?')[0] || '').replace(/\/+$/, '') || '/'
    return normalized === CREATE_SERIES_SCRIPT_UPLOAD_PATH
}

export const CREATE_SERIES_EPISODE_LIST_SEGMENT = 'series-episode-list'
export const CREATE_SERIES_EPISODE_LIST_PATH = `/create/${CREATE_SERIES_EPISODE_LIST_SEGMENT}` as const

export function isSeriesEpisodeListPath(path: string): boolean {
    const normalized = (path.split('?')[0] || '').replace(/\/+$/, '') || '/'
    return normalized === CREATE_SERIES_EPISODE_LIST_PATH
}

export function isSeriesFlowChromePath(path: string): boolean {
    return isSeriesScriptUploadPath(path) || isSeriesEpisodeListPath(path)
}

export const CREATE_FLOW_FROM_WORKS = 'works' as const
export const CREATE_FLOW_FROM_PANEL_WORKS = 'panel-works' as const

export const WORKS_PAGE_TAB_QUERY_KEY = 'tab' as const
export const WORKS_PAGE_TAB_SERIES = 'series' as const
export const WORKS_PAGE_TAB_FILM = 'film' as const
export const WORKS_PAGE_TAB_SUBMISSION = 'submission' as const
export const WORKS_PAGE_TAB_CANVAS = 'canvas' as const

export type CreateFlowBackTarget =
    | { type: 'path'; path: string }
    | { type: 'route'; path: string; query: Record<string, string | string[] | null | undefined> }

function isSeriesBackContext(
    route: { query: Record<string, unknown> },
    projectType?: string | null
): boolean {
    if (projectType === 'series') return true
    const qType = String(route.query.projectType ?? '').toLowerCase()
    return qType === 'series' || qType === 'tv'
}

export function resolveCreateFlowBackTarget(
    route: { path: string; query: Record<string, unknown> },
    options?: { projectType?: string | null }
): CreateFlowBackTarget {
    const from = String(route.query.from ?? '')
    if (from === CREATE_FLOW_FROM_WORKS || from === CREATE_FLOW_FROM_PANEL_WORKS) {
        if (isSeriesBackContext(route, options?.projectType)) {
            return {
                type: 'route',
                path: '/works',
                query: {[WORKS_PAGE_TAB_QUERY_KEY]: WORKS_PAGE_TAB_SERIES}
            }
        }
        return {type: 'path', path: '/works'}
    }
    return {type: 'path', path: '/'}
}

export function withCreateFlowFromQuery(
    query: Record<string, string>,
    embedded: boolean
): Record<string, string> {
    return {
        ...query,
        from: embedded ? CREATE_FLOW_FROM_PANEL_WORKS : CREATE_FLOW_FROM_WORKS
    }
}

export function isCreateFlowEmbeddedLibraryPanel(
    query: Record<string, unknown>
): boolean {
    const panel = String(query.panel ?? '').toLowerCase()
    return panel === 'works' || panel === 'assets'
}
