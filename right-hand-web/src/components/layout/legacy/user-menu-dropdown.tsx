'use client'

import { forwardRef, useEffect, useImperativeHandle, useRef } from 'react'
import type { CSSProperties } from 'react'
import { createPortal } from 'react-dom'
import {
  QuestionCircleOutlined,
  DollarCircleOutlined,
  WalletOutlined,
  HistoryOutlined,
  BellOutlined,
  GiftOutlined
} from '@ant-design/icons'
import { useOnboardingEngine } from '~/composables/use-onboarding-engine'
import { useOnboardingStore } from '~/stores/onboarding'
import { useAuthPublicConfig } from '~/composables/use-auth-public-config'
import { useUserStore } from '~/stores/user'
import { assetUrl } from '~/utils/asset-url'
import { useUnreadStudioNotifications } from '~/hooks/studio/use-studio-notifications'
import { NotificationBadge } from '~/components/common/notification-badge'
import groupAvtorMod from '~/assets/img/home/Group-avtor.svg'
import './user-menu-dropdown.css'
import { ThemePreference } from '~/components/common/theme-preference'

const groupAvtorUrl = assetUrl(groupAvtorMod)

export interface UserMenuDropdownProps {
  open: boolean
  floatingStyle?: Record<string, string>
  onFaq: () => void
  onBilling: () => void
  onRecharge: () => void
  onCreditConsume: () => void
  onNotifications: () => void
  onInvite: () => void
}

export interface UserMenuDropdownHandle {
  floatingRoot: HTMLElement | null
}

export const UserMenuDropdown = forwardRef<UserMenuDropdownHandle, UserMenuDropdownProps>(
  function UserMenuDropdown(
    { open, floatingStyle = {}, onFaq, onBilling, onRecharge, onCreditConsume, onNotifications, onInvite },
    ref
  ) {
    const user = useUserStore((s) => s.user)
    const unreadCount = useUnreadStudioNotifications()
    const globalDismissed = useOnboardingStore((s) => s.globalDismissed)
    const onboardingEngine = useOnboardingEngine()
    const { invitePromotionEnabled, loadPublicConfig } = useAuthPublicConfig()

    useEffect(() => {
      if (open) {
        void loadPublicConfig()
      }
    }, [open, loadPublicConfig])

    const userAvatarUrl = user?.avatar?.trim() || groupAvtorUrl

    const menuCardUserName = (() => {
      const u = user
      const name = u?.nickName?.trim()
      if (name) return name
      if (u?.email?.trim()) return u.email.trim()
      if (u?.id) return `ID${u.id}`
      return '用户'
    })()

    const menuCardUserSub = (() => {
      const u = user
      if (!u?.id) return ''
      if (u.username?.trim()) return `ID:${u.id}`
      return ''
    })()

    const menuCardUserTitle = (() => {
      const u = user
      if (!u) return ''
      const parts = [u.username, u.id ? `ID${u.id}` : '', u.email].filter(Boolean) as string[]
      return parts.join(' · ')
    })()

    const floatingRootRef = useRef<HTMLDivElement | null>(null)

    useImperativeHandle(ref, () => ({
      get floatingRoot() {
        return floatingRootRef.current
      }
    }))

    if (!open || typeof document === 'undefined') return null

    return createPortal(
      <div
        ref={floatingRootRef}
        className="user-menu-dropdown"
        style={floatingStyle as CSSProperties}
        role="menu"
        aria-label="用户菜单"
      >
        <div className="user-menu-dropdown__header">
          <div className="user-menu-dropdown__avatar" aria-hidden="true">
            <img src={userAvatarUrl} alt="" width={44} height={44} />
          </div>
          <div className="user-menu-dropdown__meta">
            <span className="user-menu-dropdown__name" title={menuCardUserTitle}>
              {menuCardUserName}
            </span>
            {menuCardUserSub ? (
              <span className="user-menu-dropdown__sub">{menuCardUserSub}</span>
            ) : null}
          </div>
        </div>
        <div className="user-menu-dropdown__list">
          <ThemePreference />
          <button
            type="button"
            className="user-menu-dropdown__item"
            role="menuitem"
            onClick={onRecharge}
          >
            <WalletOutlined aria-hidden />
            <span>积分充值</span>
          </button>
          {invitePromotionEnabled ? (
            <button
              type="button"
              className="user-menu-dropdown__item"
              role="menuitem"
              onClick={onInvite}
            >
              <GiftOutlined aria-hidden />
              <span>邀请有礼</span>
            </button>
          ) : null}
          <button type="button" className="user-menu-dropdown__item" role="menuitem" onClick={onFaq}>
            <QuestionCircleOutlined aria-hidden />
            <span>常见问题</span>
          </button>
          <button
            type="button"
            className="user-menu-dropdown__item"
            role="menuitem"
            onClick={onBilling}
          >
            <DollarCircleOutlined aria-hidden />
            <span>计费说明</span>
          </button>
          <button
            type="button"
            className="user-menu-dropdown__item"
            role="menuitem"
            onClick={onCreditConsume}
          >
            <HistoryOutlined aria-hidden />
            <span>消耗明细</span>
          </button>
          <button type="button" className="user-menu-dropdown__item" role="menuitem" onClick={onNotifications}>
            <BellOutlined />
            <span>消息通知</span>
            <NotificationBadge count={unreadCount} />
          </button>
        </div>
      </div>,
      document.body
    )
  }
)

export default UserMenuDropdown
