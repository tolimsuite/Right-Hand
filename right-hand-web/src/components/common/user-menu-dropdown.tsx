'use client'

import {
BellOutlined,
DollarCircleOutlined,
HistoryOutlined,
QuestionCircleOutlined,
WalletOutlined
} from '@ant-design/icons'
import {
forwardRef,
useEffect,
useImperativeHandle,
useRef,
useState,
type CSSProperties
} from 'react'
import { createPortal } from 'react-dom'
import groupAvtorUrl from '~/assets/img/home/Group-avtor.svg'
import submitIconRaw from '~/assets/img/home/icon-sumbit.svg'
import type { FloatingPanelHandle } from '~/components/common/open-source-panel'
import { getPortalRoot } from '~/utils/portal-root'
import { useAuthPublicConfig } from '~/composables/use-auth-public-config'
import { useOnboardingEngine } from '~/composables/use-onboarding-engine'
import { useOnboardingStore } from '~/stores/onboarding'
import { useUserStore } from '~/stores/user'
import { assetUrl } from '~/utils/asset-url'
import { useUnreadStudioNotifications } from '~/hooks/studio/use-studio-notifications'
import { NotificationBadge } from './notification-badge'
import './user-menu-dropdown.css'
import { ThemePreference } from './theme-preference'

export type { FloatingPanelHandle }

interface UserMenuDropdownProps {
  open: boolean
  floatingStyle?: Record<string, string>
  onMySubmissions?: () => void
  onFaq?: () => void
  onBilling?: () => void
  onRecharge?: () => void
  onCreditConsume?: () => void
  onNotifications?: () => void
}

const POP_DURATION_MS = 200

function nextFrame(cb: () => void) {
  requestAnimationFrame(() => {
    requestAnimationFrame(cb)
  })
}

const UserMenuDropdown = forwardRef<FloatingPanelHandle, UserMenuDropdownProps>(
  function UserMenuDropdown(
    {
      open,
      floatingStyle = {},
      onMySubmissions,
      onFaq,
      onBilling,
      onRecharge,
      onCreditConsume,
      onNotifications
    },
    ref
  ) {
    const user = useUserStore((s) => s.user)
    const unreadCount = useUnreadStudioNotifications()
    const globalDismissed = useOnboardingStore((s) => s.globalDismissed)
    const onboardingEngine = useOnboardingEngine()
    const { loadPublicConfig } = useAuthPublicConfig()

    const floatingRootRef = useRef<HTMLDivElement | null>(null)
    const [rendered, setRendered] = useState(false)
    const [transitionClass, setTransitionClass] = useState('')
    const renderedRef = useRef(false)
    const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

    useImperativeHandle(
      ref,
      () => ({
        get floatingRoot() {
          return floatingRootRef.current
        }
      }),
      []
    )

    useEffect(() => {
      if (open) {
        void loadPublicConfig()
      }
    }, [open, loadPublicConfig])

    useEffect(() => {
      if (timerRef.current) {
        clearTimeout(timerRef.current)
        timerRef.current = null
      }

      if (open) {
        renderedRef.current = true
        setRendered(true)
        setTransitionClass('user-menu-dropdown-pop-enter-from user-menu-dropdown-pop-enter-active')
        nextFrame(() => {
          setTransitionClass('user-menu-dropdown-pop-enter-active')
          timerRef.current = setTimeout(() => {
            timerRef.current = null
            setTransitionClass('')
          }, POP_DURATION_MS)
        })
        return
      }

      if (!renderedRef.current) return
      setTransitionClass('user-menu-dropdown-pop-leave-active user-menu-dropdown-pop-leave-to')
      timerRef.current = setTimeout(() => {
        timerRef.current = null
        renderedRef.current = false
        setRendered(false)
        setTransitionClass('')
      }, POP_DURATION_MS)
    }, [open])

    useEffect(() => {
      return () => {
        if (timerRef.current) clearTimeout(timerRef.current)
      }
    }, [])

    const avatar = user?.avatar?.trim()
    const userAvatarUrl = avatar || assetUrl(groupAvtorUrl)
    const submitIconUrl = assetUrl(submitIconRaw)

    const menuCardUserName = (() => {
      const name = user?.nickName?.trim()
      if (name) return name
      if (user?.email?.trim()) return user.email.trim()
      if (user?.id) return `ID${user.id}`
      return '用户'
    })()

    const menuCardUserSub = (() => {
      if (!user?.id) return ''
      if (user.username?.trim()) return `ID:${user.id}`
      return ''
    })()

    const menuCardUserTitle = (() => {
      if (!user) return ''
      const parts = [user.username, user.id ? `ID${user.id}` : '', user.email].filter(
        Boolean
      ) as string[]
      return parts.join(' · ')
    })()

    if (!rendered || typeof document === 'undefined') return null
    const portalRoot = getPortalRoot()
    if (!portalRoot) return null

    return createPortal(
      <div
        ref={floatingRootRef}
        className={transitionClass ? `user-menu-dropdown app-account-menu ${transitionClass}` : 'user-menu-dropdown app-account-menu'}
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
            onClick={() => onMySubmissions?.()}
          >
            <img src={submitIconUrl} alt="" width={16} height={16} className="user-menu-dropdown__item-icon" />
            <span>我的投稿</span>
          </button>
          <button
            type="button"
            className="user-menu-dropdown__item"
            role="menuitem"
            onClick={() => onRecharge?.()}
          >
            <WalletOutlined />
            <span>积分充值</span>
          </button>
          <button
            type="button"
            className="user-menu-dropdown__item"
            role="menuitem"
            onClick={() => onFaq?.()}
          >
            <QuestionCircleOutlined />
            <span>常见问题</span>
          </button>
          <button
            type="button"
            className="user-menu-dropdown__item"
            role="menuitem"
            onClick={() => onBilling?.()}
          >
            <DollarCircleOutlined />
            <span>计费说明</span>
          </button>
          <button
            type="button"
            className="user-menu-dropdown__item"
            role="menuitem"
            onClick={onCreditConsume}
          >
            <HistoryOutlined />
            <span>消耗明细</span>
          </button>
          {onNotifications && <button type="button" className="user-menu-dropdown__item" role="menuitem" onClick={onNotifications}>
            <BellOutlined />
            <span>消息通知</span>
            <NotificationBadge count={unreadCount} />
          </button>}
        </div>
      </div>,
      portalRoot
    )
  }
)

export default UserMenuDropdown
