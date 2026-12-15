'use client'

import { useCallback,useRef,useState } from 'react'
import type { AuthPublicConfigData } from '~/types/business-api'
import { rechargeOrderList } from '~/utils/business-api'

export type PayChannel = 'alipay' | 'wxpay'

export interface PayFlags {
  alipayEnabled: boolean
  wxpayEnabled: boolean
  anyPaymentEnabled: boolean
  defaultPayType: PayChannel | null
}

export function payFlagsFromConfig(config: AuthPublicConfigData | null): PayFlags {
  const alipay = config?.payment?.alipayEnabled === true
  const wxpay = config?.payment?.wxpayEnabled === true
  return {
    alipayEnabled: alipay,
    wxpayEnabled: wxpay,
    anyPaymentEnabled: alipay || wxpay,
    defaultPayType: alipay ? 'alipay' : wxpay ? 'wxpay' : null
  }
}

export function useStateRef<T>(initial: T): [T, { current: T }, (v: T) => void] {
  const [value, setValue] = useState<T>(initial)
  const ref = useRef<T>(initial)
  const set = useCallback((v: T) => {
    ref.current = v
    setValue(v)
  }, [])
  return [value, ref, set]
}

export const nextFrame = () => new Promise<void>((resolve) => requestAnimationFrame(() => resolve()))

export function isPendingOrderConflictError(e: any): boolean {
  const msg = String(e?.msg ?? e?.message ?? '')
  return /待支付|存在.*订单|继续支付|重新创建|未支付完成/.test(msg)
}

export function extractPendingOrderNoFromReject(e: any): string | null {
  const d = e?.data
  if (d && typeof d === 'object') {
    const n =
      (d as { pendingOrderNo?: string; orderNo?: string }).pendingOrderNo ??
      (d as { orderNo?: string }).orderNo
    if (n) return String(n)
  }
  const n2 = e?.pendingOrderNo ?? e?.orderNo
  if (n2) return String(n2)
  return null
}

export async function resolvePendingOrderNoForModal(e: any): Promise<string | null> {
  const direct = extractPendingOrderNoFromReject(e)
  if (direct) return direct
  try {
    const { rows } = await rechargeOrderList({ payStatus: 'pending', pageNum: 1, pageSize: 20 })
    const p = rows.find((r) => r.payStatus === 'pending')
    return p?.orderNo ?? null
  } catch {
    return null
  }
}
