import type { CSSProperties } from 'react'

export const RECHARGE_MODAL_Z_INDEX = 1000
export const RECHARGE_HISTORY_DRAWER_Z_INDEX = RECHARGE_MODAL_Z_INDEX + 100

export function rechargeHistoryDrawerOverlayProps(open: boolean): {
  destroyOnHidden: true
  zIndex: number
  styles: { mask: CSSProperties }
} {
  return {
    destroyOnHidden: true,
    zIndex: RECHARGE_HISTORY_DRAWER_Z_INDEX,
    styles: {
      mask: { pointerEvents: open ? 'auto' : 'none' }
    }
  }
}
