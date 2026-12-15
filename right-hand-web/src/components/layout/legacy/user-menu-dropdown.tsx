'use client'

import {useTranslation} from '@/locales'
import type {CSSProperties} from 'react'
import {forwardRef, useEffect, useImperativeHandle, useRef} from 'react'
import {createPortal} from 'react-dom'
import {
    BellOutlined,
    DollarCircleOutlined,
    GiftOutlined,
    HistoryOutlined,
    QuestionCircleOutlined,
    WalletOutlined
} from '@ant-design/icons'
import {useAuthPublicConfig} from "@/hooks/use-auth-public-config"
import {useUserStore} from "@/stores/canvas/user"
import {assetUrl} from "@/utils/asset-url"
import {useUnreadStudioNotifications} from "@/hooks/studio/use-notifications"
import {NotificationBadge} from "@/components/share/feedback/notification-badge"
import groupAvtorMod from "@/assets/img/home/Group-avtor.svg"
import './user-menu-dropdown-styles'
import {ThemePreference} from '@/components/layout/theme-preference'

const groupAvtorUrl = assetUrl(groupAvtorMod)

export interface UserMenuDropdownProps {
    open: boolean
    floatingStyle?: Record<string, string>
    onFaq: () => void
    onBilling: () => void
    onRecharge?: () => void
    onCreditConsume?: () => void
    onNotifications: () => void
    onInvite: () => void
}

export interface UserMenuDropdownHandle {
    floatingRoot: HTMLElement | null
}

export const UserMenuDropdown = forwardRef<UserMenuDropdownHandle, UserMenuDropdownProps>(
    function UserMenuDropdown(
        {open, floatingStyle = {}, onFaq, onBilling, onRecharge, onCreditConsume, onNotifications, onInvite},
        ref
    ) {
        const translate = useTranslation()
        const user = useUserStore((s) => s.user)
        const unreadCount = useUnreadStudioNotifications()
        const {invitePromotionEnabled, loadPublicConfig} = useAuthPublicConfig()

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
            return translate('components.layout.legacy.user.menu.dropdown.71e58efe')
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
                aria-label={translate('components.layout.legacy.user.menu.dropdown.1357d709')}
            >
                <div className="user-menu-dropdown__header">
                    <div className="user-menu-dropdown__avatar" aria-hidden="true">
                        <img src={userAvatarUrl} alt="" width={44} height={44}/>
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
                    <ThemePreference/>
                    {onRecharge ? (
                        <button
                            type="button"
                            className="user-menu-dropdown__item"
                            role="menuitem"
                            onClick={onRecharge}
                        >
                            <WalletOutlined aria-hidden/>
                            <span>{translate('components.layout.legacy.user.menu.dropdown.a966e5ef')}</span>
                        </button>
                    ) : null}
                    {invitePromotionEnabled ? (
                        <button
                            type="button"
                            className="user-menu-dropdown__item"
                            role="menuitem"
                            onClick={onInvite}
                        >
                            <GiftOutlined aria-hidden/>
                            <span>{translate('components.layout.legacy.user.menu.dropdown.4c8a9032')}</span>
                        </button>
                    ) : null}
                    <button type="button" className="user-menu-dropdown__item" role="menuitem" onClick={onFaq}>
                        <QuestionCircleOutlined aria-hidden/>
                        <span>{translate('components.layout.legacy.user.menu.dropdown.0767b0a0')}</span>
                    </button>
                    <button
                        type="button"
                        className="user-menu-dropdown__item"
                        role="menuitem"
                        onClick={onBilling}
                    >
                        <DollarCircleOutlined aria-hidden/>
                        <span>{translate('components.layout.legacy.user.menu.dropdown.28b0728e')}</span>
                    </button>
                    {onCreditConsume ? (
                        <button
                            type="button"
                            className="user-menu-dropdown__item"
                            role="menuitem"
                            onClick={onCreditConsume}
                        >
                            <HistoryOutlined aria-hidden/>
                            <span>{translate('components.layout.legacy.user.menu.dropdown.c4fe1ae6')}</span>
                        </button>
                    ) : null}
                    <button type="button" className="user-menu-dropdown__item" role="menuitem"
                            onClick={onNotifications}>
                        <BellOutlined/>
                        <span>{translate('components.layout.legacy.user.menu.dropdown.adf241f4')}</span>
                        <NotificationBadge count={unreadCount}/>
                    </button>
                </div>
            </div>,
            document.body
        )
    }
)

export default UserMenuDropdown
