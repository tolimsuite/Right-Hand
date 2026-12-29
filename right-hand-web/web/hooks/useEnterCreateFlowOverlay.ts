'use client'

import { create } from 'zustand'
import type { HomeCreateProjectType } from '~/utils/homeCreateFlow'

/**
 * 跨壳层进入创作流程时的全屏遮罩开关。
 * 供「我的作品」等入口在 hydrate / 解析路由阶段提前拉起，
 * 由应用根壳（components/app/AppShellOverlay，原 app.vue）在页面真正就绪
 * （原 page:finish，对应 useRouteReadySignal）后关闭。
 *
 * 原 Nuxt useState('enter-create-flow-overlay') 全局单例 → zustand store。
 */
export type EnterCreateFlowOverlayOrigin = 'default' | 'home-create'

export interface EnterCreateFlowOverlayState {
  pending: boolean
  origin: EnterCreateFlowOverlayOrigin
  projectType: HomeCreateProjectType | null
}

const INITIAL_STATE: EnterCreateFlowOverlayState = {
  pending: false,
  origin: 'default',
  projectType: null
}

export interface BeginEnterCreateFlowOverlayOptions {
  origin?: EnterCreateFlowOverlayOrigin
  projectType?: HomeCreateProjectType | null
}

const useEnterCreateFlowOverlayStore = create<EnterCreateFlowOverlayState>(() => ({
  ...INITIAL_STATE
}))

export function beginEnterCreateFlowOverlay(options?: BeginEnterCreateFlowOverlayOptions) {
  useEnterCreateFlowOverlayStore.setState({
    pending: true,
    origin: options?.origin ?? 'default',
    projectType: options?.projectType ?? null
  })
}

export function endEnterCreateFlowOverlay() {
  useEnterCreateFlowOverlayStore.setState({ ...INITIAL_STATE })
}

export function useEnterCreateFlowOverlay() {
  const pending = useEnterCreateFlowOverlayStore((s) => s.pending)
  const origin = useEnterCreateFlowOverlayStore((s) => s.origin)
  const projectType = useEnterCreateFlowOverlayStore((s) => s.projectType)

  return {
    enterCreateFlowOverlayPending: pending,
    enterCreateFlowOverlayOrigin: origin,
    enterCreateFlowOverlayProjectType: projectType,
    beginEnterCreateFlowOverlay,
    endEnterCreateFlowOverlay
  }
}
