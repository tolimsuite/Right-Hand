import type {
    ApiEnvelope,
    CreditConsumeListResponse,
    CreditConsumeRecordRow,
    PublicBillingDetailData,
    PublicBillingDetailRequest,
    RechargeOrderCreateData,
    RechargeOrderCreateRequest,
    RechargeOrderListResponse,
    RechargeOrderQueryData,
    RechargeOrderRow,
    RechargePackageItem
} from '@/types/business-api'
import {request} from '@/utils/api'
import {extractPageRows, unwrap} from '@/utils/business/shared'

export function formatCreditAmount(value: number): string {
    if (!Number.isFinite(value)) return '—'
    if (Number.isInteger(value)) return String(value)
    return value.toFixed(2).replace(/\.?0+$/, '')
}

export async function rechargePackageList(): Promise<RechargePackageItem[]> {
    const res = await request.post<ApiEnvelope<RechargePackageItem[]>>('/recharge/package/list', {})
    return unwrap(res)
}

export async function rechargeOrderCreate(body: RechargeOrderCreateRequest): Promise<RechargeOrderCreateData> {
    const res = await request.post<ApiEnvelope<RechargeOrderCreateData>>('/recharge/order/create', body)
    return unwrap(res)
}

export async function rechargeOrderQuery(orderNo: string): Promise<RechargeOrderQueryData> {
    const res = await request.post<ApiEnvelope<RechargeOrderQueryData>>('/recharge/order/query', {
        orderNo
    })
    return unwrap(res)
}

export async function rechargeOrderList(params?: {
    payStatus?: string
    pageNum?: number
    pageSize?: number
}): Promise<{ total: number; rows: RechargeOrderRow[] }> {
    const res = (await request.post('/recharge/order/list', params ?? {})) as RechargeOrderListResponse
    const {rows, total} = extractPageRows<RechargeOrderRow>(res)
    const normalized = rows.map((row) => ({
        ...row,
        payStatus:
            typeof row.payStatus === 'string'
                ? row.payStatus.toLowerCase()
                : row.payStatus != null
                    ? String(row.payStatus)
                    : ''
    }))
    return {total, rows: normalized}
}

export async function rechargeOrderRepay(orderNo: string): Promise<RechargeOrderCreateData> {
    const res = await request.post<ApiEnvelope<RechargeOrderCreateData>>('/recharge/order/repay', {
        orderNo
    })
    return unwrap(res)
}

export async function rechargeOrderCancel(orderNo: string): Promise<void> {
    await request.post<ApiEnvelope>('/recharge/order/cancel', {orderNo})
}

export async function creditConsumeList(params?: {
    pageNum?: number
    pageSize?: number
}): Promise<{ total: number; rows: CreditConsumeRecordRow[] }> {
    const res = (await request.post('/api/user/credit/consume/list', params ?? {})) as CreditConsumeListResponse
    const {rows, total} = extractPageRows<CreditConsumeRecordRow>(res)
    return {total, rows}
}

export async function publicBillingDetail(
    body: PublicBillingDetailRequest = {}
): Promise<PublicBillingDetailData> {
    const res = await request.post<ApiEnvelope<PublicBillingDetailData>>('/api/public/billing/detail', body)
    const data = unwrap(res)
    return {
        creditUnit: data?.creditUnit ?? 'Credits',
        llm: Array.isArray(data?.llm) ? data.llm : [],
        image: Array.isArray(data?.image) ? data.image : [],
        video: Array.isArray(data?.video) ? data.video : [],
        voice: Array.isArray(data?.voice) ? data.voice : []
    }
}
