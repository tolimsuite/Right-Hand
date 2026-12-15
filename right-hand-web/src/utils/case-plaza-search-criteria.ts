import type {PublicDiscoveryPageRequest, PublicProjectVideoListRequest} from '@/types/business-api'

export const CASE_PLAZA_SEARCH_DEBOUNCE_MS = 300

export type CasePlazaSourceFilter = 'discovery' | 'movie'

export const CASE_PLAZA_DEFAULT_TAB: CasePlazaSourceFilter = 'discovery'

export interface CasePlazaSearchCriteria {
    activeTab: CasePlazaSourceFilter
    searchQuery: string
}

export type CasePlazaPageRequest =
    | { source: 'discovery'; body: PublicDiscoveryPageRequest }
    | { source: 'movie'; body: PublicProjectVideoListRequest }

export function scheduleCasePlazaCriteriaCommit(
    current: CasePlazaSearchCriteria,
    next: CasePlazaSearchCriteria,
    commit: (criteria: CasePlazaSearchCriteria) => void
): () => void {
    if (current.activeTab === next.activeTab && current.searchQuery === next.searchQuery) {
        return () => {
        }
    }
    const delay = current.activeTab === next.activeTab ? CASE_PLAZA_SEARCH_DEBOUNCE_MS : 0
    const timer = setTimeout(() => commit(next), delay)
    return () => clearTimeout(timer)
}

export function buildCasePlazaPageRequest(
    criteria: CasePlazaSearchCriteria,
    pageNum: number,
    pageSize: number
): CasePlazaPageRequest {
    const name = criteria.searchQuery.trim() || undefined
    if (criteria.activeTab === 'discovery') {
        return {
            source: 'discovery',
            body: {name, pageNum, pageSize}
        }
    }
    return {
        source: 'movie',
        body: {
            projectName: name,
            projectType: criteria.activeTab,
            pageNum,
            pageSize
        }
    }
}
