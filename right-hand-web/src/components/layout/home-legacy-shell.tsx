'use client'

import {useTranslation} from '@/locales'
import {useStudioNotifications, useUnreadStudioNotifications} from '@/hooks/studio/use-notifications'
import {NotificationBadge} from '@/components/share/feedback/notification-badge'

import type {CSSProperties, ReactNode} from 'react'
import {useEffect, useRef, useState} from 'react'
import Link from 'next/link'
import {usePathname, useRouter} from 'next/navigation'
import {HtmlShellClass} from '@/components/app/html-shell-class'
import UserMenuDropdown, {type UserMenuDropdownHandle} from '@/components/layout/legacy/user-menu-dropdown'
import CreateFirstStepModal from '@/components/steps/create-first-step-modal'
import {useAuthPublicConfig} from '@/hooks/use-auth-public-config'
import {useHomeShellCreateModal} from '@/hooks/use-home-shell-create-modal'
import {useUserStore} from '@/stores/canvas/user'
import {assetUrl} from '@/utils/asset-url'
import homeNorIconMod from '@/assets/img/icon/home-nor.svg'
import homeSelIconMod from '@/assets/img/icon/home-sel.svg'
import myWorkNorIconMod from '@/assets/img/icon/myWork-nor.svg'
import myWorkSelIconMod from '@/assets/img/icon/myWork-sel.svg'
import myAssetNorIconMod from '@/assets/img/icon/myAsset-nor.svg'
import myAssetSelIconMod from '@/assets/img/icon/myAsset-sel.svg'
import logoMod from '@/assets/brand/right-hand-mark.svg'
import starlightCoinMod from '@/assets/img/home/starlightCoin.svg'
import navActiveBgMod from '@/assets/img/home/Rectangle.svg'
import groupAvtorMod from '@/assets/img/home/Group-avtor.svg'
import './home-legacy-shell-styles'
import {formatCreditAmount} from '@/utils/business/recharge'

const homeNorIcon = assetUrl(homeNorIconMod)
const homeSelIcon = assetUrl(homeSelIconMod)
const myWorkNorIcon = assetUrl(myWorkNorIconMod)
const myWorkSelIcon = assetUrl(myWorkSelIconMod)
const myAssetNorIcon = assetUrl(myAssetNorIconMod)
const myAssetSelIcon = assetUrl(myAssetSelIconMod)
const logoUrl = assetUrl(logoMod)
const starlightCoinUrl = assetUrl(starlightCoinMod)
const groupAvtorUrl = assetUrl(groupAvtorMod)

const navActiveBgUrl = `url("${assetUrl(navActiveBgMod)}")`

type NavKey = 'gallery' | 'works' | 'assets'

export function HomeLegacyShell({children}: {children: ReactNode}) {
    const translate = useTranslation()
    const pathname = usePathname()
    const router = useRouter()
    const token = useUserStore((s) => s.token)
    const user = useUserStore((s) => s.user)
    const {loadPublicConfig} = useAuthPublicConfig()

    const homeCreateModal = useHomeShellCreateModal()

    function onHomeCreateFirstConfirm() {
        return homeCreateModal.handleCreateConfirm()
    }

    const isLoggedIn = !!token
    const notifications = useStudioNotifications()
    const unreadCount = useUnreadStudioNotifications()

    const isGalleryRoute = pathname === '/' || pathname === ''
    const isWorksRoute = pathname.startsWith('/works')
    const isAssetsRoute = pathname.startsWith('/assets')

    const [hoveredNavKey, setHoveredNavKey] = useState<NavKey | null>(null)

    const displayPoints = !isLoggedIn ? '—' : formatCreditAmount(Number(user?.balance ?? 0))

    const [showUserMenuCard, setShowUserMenuCard] = useState(false)
    const userMenuRef = useRef<HTMLDivElement | null>(null)
    const userMenuTriggerRef = useRef<HTMLButtonElement | null>(null)
    const userMenuDropdownRef = useRef<UserMenuDropdownHandle | null>(null)
    const [userMenuCardStyle, setUserMenuCardStyle] = useState<Record<string, string>>({})

    const userLabel = (() => {
        const u = user
        if (!u) return ''
        const raw = u.id?.length ? String(u.id) : ''
        const id = raw ? `ID${raw}` : ''
        return id || u.username || translate('components.layout.home.legacy.shell.71e58efe')
    })()

    const userNameLabel = user?.username || translate('components.layout.home.legacy.shell.71e58efe')

    const userSubLabel = (() => {
        const u = user
        if (!u) return ''
        return u.email || userLabel
    })()

    function goWorks() {
        if (!isLoggedIn) {
            return
        }
        router.push('/works')
    }

    function goAssets() {
        if (!isLoggedIn) {
            return
        }
        router.push('/assets')
    }

    function toggleUserMenu() {
        const next = !showUserMenuCard
        setShowUserMenuCard(next)
        if (next) {
            requestAnimationFrame(() => updateUserMenuPositionRef.current())
        }
    }

    function closeUserMenu() {
        setShowUserMenuCard(false)
    }

    function openFaq() {
        closeUserMenu()
        router.push('/faq')
    }

    function openBilling() {
        closeUserMenu()
        router.push('/billing')
    }

    function openInvite() {
        closeUserMenu()
        if (!isLoggedIn) {
            return
        }
        router.push('/invite')
    }

    function handleDocumentClick(event: MouseEvent) {
        const target = event.target as Node | null
        if (!target) return
        if (userMenuRef.current?.contains(target)) return
        const floating = userMenuDropdownRef.current?.floatingRoot
        if (floating?.contains(target)) return
        closeUserMenu()
    }

    function updateUserMenuPosition() {
        const trigger = userMenuTriggerRef.current
        if (!trigger) return
        const rect = trigger.getBoundingClientRect()
        setUserMenuCardStyle({
            left: `${rect.right + 10}px`,
            top: `${rect.bottom}px`
        })
    }

    const handleDocumentClickRef = useRef(handleDocumentClick)
    const updateUserMenuPositionRef = useRef(updateUserMenuPosition)
    useEffect(() => {
        handleDocumentClickRef.current = handleDocumentClick
        updateUserMenuPositionRef.current = updateUserMenuPosition
    })

    useEffect(() => {
        void loadPublicConfig()
        const onDocumentClick = (event: MouseEvent) => handleDocumentClickRef.current(event)
        const onReposition = () => updateUserMenuPositionRef.current()
        document.addEventListener('click', onDocumentClick)
        window.addEventListener('resize', onReposition)
        window.addEventListener('scroll', onReposition, true)
        return () => {
            document.removeEventListener('click', onDocumentClick)
            window.removeEventListener('resize', onReposition)
            window.removeEventListener('scroll', onReposition, true)
        }
    }, [loadPublicConfig])

    return (
        <div className="home-layout-root" style={{'--home-nav-active-bg': navActiveBgUrl} as CSSProperties}>
            <HtmlShellClass classes="home-page-shell app-shell-create" />
            <div className="home-page">
                <aside className="sidebar" aria-label={translate('components.layout.home.legacy.shell.0648e24d')}>
                    <Link href="/" className="brand">
                        <img src={logoUrl} width={43} height={43} alt={translate('app.title')} className="logo-img" />
                    </Link>

                    <nav className="nav">
                        <Link
                            href="/"
                            className={`nav-item${isGalleryRoute ? ' is-active' : ''}`}
                            onMouseEnter={() => setHoveredNavKey('gallery')}
                            onMouseLeave={() => setHoveredNavKey(null)}
                        >
                            <img
                                src={isGalleryRoute || hoveredNavKey === 'gallery' ? homeSelIcon : homeNorIcon}
                                alt=""
                                className="nav-ico"
                                width={18}
                                height={18}
                            />
                            <span>{translate('components.layout.home.legacy.shell.1e1643cd')}</span>
                        </Link>
                        <button
                            type="button"
                            className={`nav-item${isWorksRoute ? ' is-active' : ''}`}
                            onMouseEnter={() => setHoveredNavKey('works')}
                            onMouseLeave={() => setHoveredNavKey(null)}
                            onClick={goWorks}
                        >
                            <img
                                src={isWorksRoute || hoveredNavKey === 'works' ? myWorkSelIcon : myWorkNorIcon}
                                alt=""
                                className="nav-ico"
                                width={18}
                                height={18}
                            />
                            <span>{translate('components.layout.home.legacy.shell.8b38c7fb')}</span>
                        </button>
                        <button
                            type="button"
                            className={`nav-item${isAssetsRoute ? ' is-active' : ''}`}
                            onMouseEnter={() => setHoveredNavKey('assets')}
                            onMouseLeave={() => setHoveredNavKey(null)}
                            onClick={goAssets}
                        >
                            <img
                                src={isAssetsRoute || hoveredNavKey === 'assets' ? myAssetSelIcon : myAssetNorIcon}
                                alt=""
                                className="nav-ico"
                                width={18}
                                height={18}
                            />
                            <span>{translate('components.layout.home.legacy.shell.2cd6400a')}</span>
                        </button>
                    </nav>

                    <div className="spacer" />

                    <div
                        className="wallet"
                        role="group"
                        aria-label={translate('components.layout.home.legacy.shell.26750350')}
                    >
                        <img src={starlightCoinUrl} alt="" />
                        <span className="points-num">{displayPoints}</span>
                    </div>

                    {isLoggedIn ? (
                        <div className="user">
                            <div ref={userMenuRef} className="user-menu">
                                <button
                                    ref={userMenuTriggerRef}
                                    type="button"
                                    className="user-trigger"
                                    aria-label={translate('components.layout.home.legacy.shell.48db3227')}
                                    aria-description={
                                        unreadCount > 0
                                            ? translate('components.layout.home.legacy.shell.7683bc83', {
                                                  p0: unreadCount ?? ''
                                              })
                                            : undefined
                                    }
                                    onClick={toggleUserMenu}
                                >
                                    <div className="avatar app-notification-anchor">
                                        <img src={groupAvtorUrl} alt="" />
                                        <NotificationBadge count={unreadCount} dot />
                                    </div>
                                    <div className="user-meta">
                                        <span className="user-name" title={userNameLabel}>
                                            {userNameLabel}
                                        </span>
                                        <span className="user-id" title={userSubLabel}>
                                            {userSubLabel}
                                        </span>
                                    </div>
                                </button>
                            </div>
                        </div>
                    ) : null}
                </aside>

                <div className="main-wrap home_box">
                    <main className="main">
                        <div className="home-route-transition-host">
                            <div key={pathname} className="home-main-route">
                                {children}
                            </div>
                        </div>
                    </main>
                </div>
            </div>
            <CreateFirstStepModal
                open={homeCreateModal.showCreateFirstStepModal}
                confirmLoading={homeCreateModal.createConfirmLoading}
                title={homeCreateModal.creationTitleDraft}
                projectType={homeCreateModal.creationProjectTypeDraft}
                syncProjectTypeFromParent={homeCreateModal.syncProjectTypeFromParent}
                hideProjectType={homeCreateModal.hideProjectType}
                aspectRatio={homeCreateModal.creationGlobalSettingDraft.aspectRatio}
                scriptType={homeCreateModal.creationGlobalSettingDraft.scriptType}
                modelStrategy={homeCreateModal.creationGlobalSettingDraft.modelStrategy}
                creationMode={homeCreateModal.creationGlobalSettingDraft.creationMode}
                modelValue={homeCreateModal.creationGlobalSettingDraft}
                onOpenChange={homeCreateModal.setShowCreateFirstStepModal}
                onTitleChange={homeCreateModal.setCreationTitleDraft}
                onProjectTypeChange={homeCreateModal.setCreationProjectTypeDraft}
                onAspectRatioChange={(v) => homeCreateModal.updateGlobalSettingDraftField('aspectRatio', v)}
                onScriptTypeChange={(v) => homeCreateModal.updateGlobalSettingDraftField('scriptType', v)}
                onModelStrategyChange={(v) => homeCreateModal.updateGlobalSettingDraftField('modelStrategy', v)}
                onCreationModeChange={(v) => homeCreateModal.updateGlobalSettingDraftField('creationMode', v)}
                onModelValueChange={homeCreateModal.patchGlobalSettingDraftStyle}
                onConfirm={onHomeCreateFirstConfirm}
            />
            <UserMenuDropdown
                ref={userMenuDropdownRef}
                open={showUserMenuCard}
                floatingStyle={userMenuCardStyle}
                onFaq={openFaq}
                onBilling={openBilling}
                onNotifications={() => {
                    closeUserMenu()
                    notifications.client.open()
                }}
                onInvite={openInvite}
            />
        </div>
    )
}

export default HomeLegacyShell
