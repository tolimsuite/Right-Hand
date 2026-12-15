'use client'

import { useStudioNotifications, useUnreadStudioNotifications } from '@/hooks/studio/use-studio-notifications'
import { NotificationBadge } from '@/components/common/notification-badge'

import { useEffect, useRef, useState } from 'react'
import type { CSSProperties, ReactNode } from 'react'
import Link from 'next/link'
import { usePathname, useRouter } from 'next/navigation'
import { message } from 'antd'
import { HtmlShellClass } from '@/components/app/html-shell-class'
import { RechargeModal } from '@/components/common/recharge-modal'
import { openCreditConsume } from '@/components/common/recharge/credit-consume-host'
import UserMenuDropdown, {
  type UserMenuDropdownHandle
} from '@/components/layout/legacy/user-menu-dropdown'
import CreateFirstStepModal from '~/components/steps/create-first-step-modal'
import { useAuthPublicConfig } from '~/composables/use-auth-public-config'
import { useHomeShellCreateModal } from '~/composables/use-home-shell-create-modal'
import { useOnboardingModalPause } from '~/composables/use-onboarding-modal-pause'
import { useUserStore } from '~/stores/user'
import { assetUrl } from '~/utils/asset-url'
import homeNorIconMod from '~/assets/img/icon/home-nor.svg'
import homeSelIconMod from '~/assets/img/icon/home-sel.svg'
import myWorkNorIconMod from '~/assets/img/icon/myWork-nor.svg'
import myWorkSelIconMod from '~/assets/img/icon/myWork-sel.svg'
import myAssetNorIconMod from '~/assets/img/icon/myAsset-nor.svg'
import myAssetSelIconMod from '~/assets/img/icon/myAsset-sel.svg'
import logoMod from '~/assets/brand/right-hand-mark.svg'
import starlightCoinMod from '~/assets/img/home/starlightCoin.svg'
import navActiveBgMod from '~/assets/img/home/Rectangle.svg'
import groupAvtorMod from '~/assets/img/home/Group-avtor.svg'
import './home-legacy-shell.css'
import { formatCreditAmount } from '~/components/common/recharge/recharge-format'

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

export function HomeLegacyShell({ children }: { children: ReactNode }) {
  const pathname = usePathname()
  const router = useRouter()
  const token = useUserStore((s) => s.token)
  const user = useUserStore((s) => s.user)
  const { loadPublicConfig } = useAuthPublicConfig()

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

  const displayPoints = !isLoggedIn
    ? '—'
    : formatCreditAmount(Number(user?.balance ?? 0))

  const [showRechargeModal, setShowRechargeModal] = useState(false)
  const [showUserMenuCard, setShowUserMenuCard] = useState(false)
  const { setPaused } = useOnboardingModalPause()
  useEffect(() => {
    setPaused('recharge', showRechargeModal)
  }, [showRechargeModal, setPaused])
  useEffect(() => {
    setPaused('user-menu', showUserMenuCard)
  }, [showUserMenuCard, setPaused])
  const userMenuRef = useRef<HTMLDivElement | null>(null)
  const userMenuTriggerRef = useRef<HTMLButtonElement | null>(null)
  const userMenuDropdownRef = useRef<UserMenuDropdownHandle | null>(null)
  const [userMenuCardStyle, setUserMenuCardStyle] = useState<Record<string, string>>({})

  const userLabel = (() => {
    const u = user
    if (!u) return ''
    const raw = u.id?.length ? String(u.id) : ''
    const id = raw ? `ID${raw}` : ''
    return id || u.username || '用户'
  })()

  const userNameLabel = user?.username || '用户'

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

  function onRecharge() {
    if (!isLoggedIn) {
      return
    }
    setShowRechargeModal(true)
  }

  function handleRechargePaid() {
    void useUserStore.getState().fetchProfile()
    message.success('充值已到账')
  }

  function handleOpenRechargeByEvent() {
    onRecharge()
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

  function openRechargeFromMenu() {
    closeUserMenu()
    onRecharge()
  }

  function openCreditConsumeFromMenu() {
    closeUserMenu()
    openCreditConsume()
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
  const handleOpenRechargeByEventRef = useRef(handleOpenRechargeByEvent)
  useEffect(() => {
    handleDocumentClickRef.current = handleDocumentClick
    updateUserMenuPositionRef.current = updateUserMenuPosition
    handleOpenRechargeByEventRef.current = handleOpenRechargeByEvent
  })

  useEffect(() => {
    void loadPublicConfig()
    const onDocumentClick = (event: MouseEvent) => handleDocumentClickRef.current(event)
    const onReposition = () => updateUserMenuPositionRef.current()
    const onOpenRecharge = () => handleOpenRechargeByEventRef.current()
    document.addEventListener('click', onDocumentClick)
    window.addEventListener('resize', onReposition)
    window.addEventListener('scroll', onReposition, true)
    window.addEventListener('open-recharge-modal', onOpenRecharge as EventListener)
    return () => {
      document.removeEventListener('click', onDocumentClick)
      window.removeEventListener('resize', onReposition)
      window.removeEventListener('scroll', onReposition, true)
      window.removeEventListener('open-recharge-modal', onOpenRecharge as EventListener)
    }
  }, [loadPublicConfig])

  return (
    <div
      className="home-layout-root"
      style={{ '--home-nav-active-bg': navActiveBgUrl } as CSSProperties}
    >
      undefined
      <HtmlShellClass classes="home-page-shell app-shell-create" />
      <div className="home-page">
        <aside className="sidebar" aria-label="主导航">
          <Link href="/" className="brand">
            <img src={logoUrl} width={43} height={43} alt="Right-Hand" className="logo-img" />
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
              <span>案例广场</span>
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
              <span>我的作品</span>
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
              <span>资产库</span>
            </button>
          </nav>

          <div className="spacer" />

          <div className="wallet" role="group" aria-label="积分与充值">
            <img src={starlightCoinUrl} alt="" />
            <span className="points-num">{displayPoints}</span>
            <button type="button" className="recharge" onClick={onRecharge}>
              充值
            </button>
          </div>

          {isLoggedIn ? (
            <div className="user">
              <div ref={userMenuRef} className="user-menu">
                <button
                  ref={userMenuTriggerRef}
                  type="button"
                  className="user-trigger"
                  aria-label="打开用户菜单"
                  aria-description={unreadCount > 0 ? `${unreadCount} 条未读通知` : undefined}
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
            undefined
            <div className="home-route-transition-host">
              undefined
              <div key={pathname} className="home-main-route">
                {children}
              </div>
            </div>
          </main>
        </div>
      </div>
      undefined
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
      <RechargeModal
        open={showRechargeModal}
        onOpenChange={setShowRechargeModal}
        onPaid={handleRechargePaid}
      />
      <UserMenuDropdown
        ref={userMenuDropdownRef}
        open={showUserMenuCard}
        floatingStyle={userMenuCardStyle}
        onFaq={openFaq}
        onBilling={openBilling}
        onRecharge={openRechargeFromMenu}
        onCreditConsume={openCreditConsumeFromMenu}
        onNotifications={() => { closeUserMenu(); notifications.client.open() }}
        onInvite={openInvite}
      />
    </div>
  )
}

export default HomeLegacyShell
