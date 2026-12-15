import type {
    ApiEnvelope,
    EnumDictGroup,
    EnumDictListRequest,
    HomeBannerListRequest,
    HomeBannerVO,
    OfficialPromptCategoryItem,
    OfficialPromptItem,
    OfficialPromptItemDetailRequest,
    OfficialPromptItemListRequest,
    OnboardingProgressData,
    OnboardingProgressDismissBody,
    OnboardingProgressReportBody,
    OnboardingProgressReportResult,
    OnboardingProgressSyncBody,
    PaginatedListResult,
    UserFaqDetail,
    UserFaqDetailRequest,
    UserFaqListItem,
    UserFaqListRequest,
    UserNoticeDetail,
    UserNoticeListItem
} from '@/types/business-api'
import {request} from '@/utils/api'
import {
    API_DEFAULT_PAGE_SIZE,
    extractPaginatedResponse,
    type ListBurstSlot,
    runListDedupe,
    stableRequestKey,
    unwrap
} from '@/utils/business/shared'
import {formatOnboardingClientDateTime} from '@/utils/onboarding-date-time'

const userHomeBannerListInflight = new Map<string, Promise<PaginatedListResult<HomeBannerVO>>>()
const userHomeBannerListBurst: ListBurstSlot<PaginatedListResult<HomeBannerVO>> = {current: null}

export async function userPromptOfficialCategoryList(): Promise<OfficialPromptCategoryItem[]> {
    const res = await request.post<ApiEnvelope<OfficialPromptCategoryItem[]>>('/api/user/prompt/official/category/list', {})
    const data = unwrap(res)
    return Array.isArray(data) ? data : []
}

export async function userPromptOfficialItemListPage(
    body: OfficialPromptItemListRequest
): Promise<PaginatedListResult<OfficialPromptItem>> {
    const pageNum = body.pageNum ?? 1
    const pageSize = body.pageSize ?? API_DEFAULT_PAGE_SIZE
    const res = await request.post('/api/user/prompt/official/item/list', {...body, pageNum, pageSize})
    return extractPaginatedResponse<OfficialPromptItem>(res, pageNum, pageSize)
}

const OFFICIAL_PROMPT_ITEM_ALL_PAGE_SIZE = 2000

const officialPromptItemListCache = new Map<string, OfficialPromptItem[]>()
const officialPromptItemListInflight = new Map<string, Promise<OfficialPromptItem[]>>()

function officialPromptItemListCacheKey(
    body: Omit<OfficialPromptItemListRequest, 'pageNum' | 'pageSize'>
): string {
    const codes = body.categoryCodes?.length
        ? [...body.categoryCodes].sort().join(',')
        : (body.categoryCode ?? '')
    return `${codes}|${body.keyword ?? ''}`
}

export async function fetchAllOfficialPromptItems(
    body: Omit<OfficialPromptItemListRequest, 'pageNum' | 'pageSize'>
): Promise<OfficialPromptItem[]> {
    const {rows} = await userPromptOfficialItemListPage({
        ...body,
        pageNum: 1,
        pageSize: OFFICIAL_PROMPT_ITEM_ALL_PAGE_SIZE
    })
    return rows
}

export async function userPromptOfficialItemList(
    body: OfficialPromptItemListRequest
): Promise<OfficialPromptItem[]> {
    if (body.pageNum != null || body.pageSize != null) {
        const {rows} = await userPromptOfficialItemListPage(body)
        return rows
    }

    const cacheKey = officialPromptItemListCacheKey(body)
    const cached = officialPromptItemListCache.get(cacheKey)
    if (cached) return cached

    let inflight = officialPromptItemListInflight.get(cacheKey)
    if (!inflight) {
        inflight = fetchAllOfficialPromptItems(body).then((rows) => {
            officialPromptItemListCache.set(cacheKey, rows)
            return rows
        }).finally(() => {
            officialPromptItemListInflight.delete(cacheKey)
        })
        officialPromptItemListInflight.set(cacheKey, inflight)
    }
    return inflight
}

export async function userPromptOfficialItemDetail(
    body: OfficialPromptItemDetailRequest
): Promise<OfficialPromptItem> {
    const res = await request.post<ApiEnvelope<OfficialPromptItem>>('/api/user/prompt/official/item/detail', body)
    return unwrap(res)
}

const userDictEnumListInflight = new Map<string, Promise<EnumDictGroup[]>>()
const userDictEnumListBurst: ListBurstSlot<EnumDictGroup[]> = {current: null}

export async function userDictEnumList(body: EnumDictListRequest): Promise<EnumDictGroup[]> {
    const enumTypes = body.enumTypes ?? []
    const key = stableRequestKey({enumTypes: [...enumTypes].map(String).sort()})
    return runListDedupe(key, userDictEnumListInflight, userDictEnumListBurst, async () => {
        const res = await request.post<ApiEnvelope<EnumDictGroup[]>>('/api/user/dict/enum/list', body)
        const data = unwrap(res)
        return Array.isArray(data) ? data : []
    })
}

export async function userOnboardingProgressGet(): Promise<OnboardingProgressData> {
    const res = await request.post<ApiEnvelope<OnboardingProgressData>>(
        '/api/user/onboarding/progress/get',
        {}
    )
    return (
        res.data ?? {
            schemaVersion: 1,
            globalDismissed: false,
            updatedAt: formatOnboardingClientDateTime(),
            tours: []
        }
    )
}

export async function userOnboardingProgressReport(
    body: OnboardingProgressReportBody
): Promise<OnboardingProgressReportResult> {
    const res = await request.post<ApiEnvelope<OnboardingProgressReportResult>>(
        '/api/user/onboarding/progress/report',
        body
    )
    return res.data ?? {success: true, applied: true}
}

export async function userOnboardingProgressSync(
    body: OnboardingProgressSyncBody
): Promise<OnboardingProgressData> {
    const res = await request.post<ApiEnvelope<OnboardingProgressData>>(
        '/api/user/onboarding/progress/sync',
        body
    )
    return (
        res.data ?? {
            schemaVersion: 1,
            globalDismissed: false,
            updatedAt: formatOnboardingClientDateTime(),
            tours: []
        }
    )
}

export async function userOnboardingProgressDismiss(
    body: OnboardingProgressDismissBody
): Promise<OnboardingProgressData> {
    const res = await request.post<ApiEnvelope<OnboardingProgressData>>(
        '/api/user/onboarding/progress/dismiss',
        body
    )
    return (
        res.data ?? {
            schemaVersion: 1,
            globalDismissed: body.dismissed,
            updatedAt: formatOnboardingClientDateTime(),
            tours: []
        }
    )
}

export async function userHomeBannerList(
    body: HomeBannerListRequest = {}
): Promise<PaginatedListResult<HomeBannerVO>> {
    const pageNum = body.pageNum ?? 1
    const pageSize = body.pageSize ?? 10
    const reqBody = {...body, pageNum, pageSize}
    const key = stableRequestKey(reqBody)
    return runListDedupe(key, userHomeBannerListInflight, userHomeBannerListBurst, async () => {
        const res = await request.post('/api/user/home/banner/list', reqBody)
        return extractPaginatedResponse<HomeBannerVO>(res, pageNum, pageSize)
    })
}

export async function userNoticeList(pageNum: number, signal?: AbortSignal) {
    const pageSize = 10
    const res = await request.post<ApiEnvelope<UserNoticeListItem[]>>(
        '/api/user/notice/list', {pageNum, pageSize}, {signal}
    )
    return extractPaginatedResponse<UserNoticeListItem>(res, pageNum, pageSize)
}

export async function userNoticeDetail(id: UserNoticeListItem['id'], signal?: AbortSignal) {
    const res = await request.post<ApiEnvelope<UserNoticeDetail>>('/api/user/notice/detail', {id}, {signal})
    return unwrap(res)
}

export async function userFaqList(
    body: UserFaqListRequest = {}
): Promise<PaginatedListResult<UserFaqListItem>> {
    const pageNum = body.pageNum ?? 1
    const pageSize = body.pageSize ?? API_DEFAULT_PAGE_SIZE
    const res = await request.post('/api/user/faq/list', {...body, pageNum, pageSize})
    return extractPaginatedResponse<UserFaqListItem>(res, pageNum, pageSize)
}

export async function userFaqDetail(body: UserFaqDetailRequest): Promise<UserFaqDetail> {
    const res = await request.post<ApiEnvelope<UserFaqDetail>>('/api/user/faq/detail', body)
    return unwrap(res)
}
