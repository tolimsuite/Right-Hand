'use client'

import { useUnreadStudioNotifications } from '@/hooks/studio/use-notifications'
import { NotificationBadge } from "@/components/share/feedback/notification-badge"
import {
  ApartmentOutlined,
  CustomerServiceOutlined,
  DownOutlined,
  EditOutlined,
  FileTextOutlined,
  FolderOpenOutlined,
  HistoryOutlined,
  MenuFoldOutlined,
  MenuUnfoldOutlined,
  MessageOutlined,
  OpenAIOutlined,
  PictureOutlined,
  PlusOutlined,
  RightOutlined,
  ThunderboltOutlined,
  VideoCameraOutlined
} from '@ant-design/icons'
import Link from 'next/link'
import { usePathname } from 'next/navigation'
import {
  forwardRef,
  useCallback,
  useEffect,
  useImperativeHandle,
  useRef,
  useState,
  type CSSProperties,
  type MouseEvent as ReactMouseEvent
} from 'react'
import RightHandMark from '@/components/atoms/right-hand-mark'
import OpenSourcePanel, { type FloatingPanelHandle } from "@/components/share/panels/open-source-panel"
import DiscussionGroupPanel from "@/components/share/panels/discussion-group-panel"
import InvitePromoPanel from "@/components/share/panels/invite-promo-panel"
import starlightCoinUrl from "@/assets/img/home/starlightCoin.svg"
import inviteIconUrl from "@/assets/img/home/pic-Invitation.svg"
import groupAvtorUrl from "@/assets/img/home/Group-avtor.svg"
import { assetUrl } from "@/utils/asset-url"
import { toLayoutPx } from "@/utils/viewport-zoom"
import {
  clearInvitePromoDismiss,
  dismissInvitePromo,
  isInvitePromoDismissed
} from "@/utils/invite-promo-dismiss"
import { useUserStore } from "@/stores/canvas/user"
import { useAuthPublicConfig } from "@/hooks/use-auth-public-config"
import { useHomeHeroContentReady } from "@/hooks/use-home-hero-content-ready"
import { formatCreditAmount } from '@/utils/business/recharge'
import { useV10Theme } from "@/utils/v10-theme-preference"
import {
  readHomeSidebarHistory,
  type HomeSidebarCanvas,
  type HomeSidebarHistory
} from "@/utils/home-sidebar-history"
import "@/styles/themes/gallery-styles"
import './home-new-sidebar-styles'

const INVITE_PROMO_SHOW_DELAY_MS = 800
const SIDEBAR_COLLAPSED_KEY = 'right_hand:home_sidebar_collapsed:v1'
const HISTORY_PAGE_SIZE = 5
const compactCreditAmount = new Intl.NumberFormat('zh-CN', {
  notation: 'compact',
  maximumFractionDigits: 0
})
const DEFAULT_LOCAL_CANVAS: HomeSidebarCanvas = {
  id: 'local_free',
  title: 'Right-Hand 自由画布',
  updatedAt: '',
  nodeCount: 0
}

function readSidebarCollapsed(): boolean {
  if (typeof window === 'undefined') return false
  try {
    return window.localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === 'true'
  } catch {
    return false
  }
}

function writeSidebarCollapsed(collapsed: boolean): void {
  try {
    window.localStorage.setItem(SIDEBAR_COLLAPSED_KEY, String(collapsed))
  } catch {
  }
}

function readHistoryFromBrowser(): HomeSidebarHistory {
  if (typeof window === 'undefined') return { conversations: [], canvases: [] }
  try {
    return readHomeSidebarHistory(window.localStorage)
  } catch {
    return { conversations: [], canvases: [] }
  }
}

export interface HomeNewSidebarHandle {
  userMenuTriggerRef: HTMLElement | null
  openSourceTriggerRef: HTMLElement | null
  discussionGroupTriggerRef: HTMLElement | null
}

interface HomeNewSidebarProps {
  galleryActive?: boolean
  assetsActive?: boolean
  inviteActive?: boolean
  skeleton?: boolean
  useRouterLinks?: boolean
  onBrand?: () => void
  onGallery?: () => void
  onAssets?: () => void
  onTutorial?: () => void
  onOpenSource?: () => void
  onDiscussionGroup?: () => void
  onInvite?: () => void
  onRecharge?: () => void
  onLogin?: () => void
  onToggleUserMenu?: () => void
  onUserMenuTriggerChange?: (element: HTMLElement | null) => void
}

const HomeNewSidebar = forwardRef<HomeNewSidebarHandle, HomeNewSidebarProps>(
  function HomeNewSidebar(
    {
      galleryActive = false,
      assetsActive = false,
      inviteActive = false,
      skeleton = false,
      useRouterLinks = false,
      onBrand,
      onGallery,
      onAssets,
      onTutorial: _onTutorial,
      onOpenSource,
      onDiscussionGroup,
      onInvite,
      onRecharge,
      onToggleUserMenu,
      onUserMenuTriggerChange
    },
    ref
  ) {
    const theme = useV10Theme()
    const pathname = usePathname() ?? ''
    const user = useUserStore((s) => s.user)
    const {
      openSourceGiteeUrl,
      openSourceGitUrl,
      exchangeImageUrl,
      invitePromotionEnabled,
      inviteRebateRatioText,
      loadPublicConfig
    } = useAuthPublicConfig()

    const isLoggedIn = Boolean(user)
    const unreadCount = useUnreadStudioNotifications()
    const userId = String(user?.id ?? '').trim()
    const userName = String(user?.username || '').trim() || '本地创作者'
    const userSubtitle = String(user?.email || '').trim() || '本地工作区'
    const userAvatarUrl =
      (isLoggedIn ? user?.avatar?.trim() : '') || assetUrl(groupAvtorUrl)
    const balance = Number(user?.balance ?? 0)
    const displayPoints = formatCreditAmount(balance)
    const railPoints = Math.abs(balance) >= 1000 ? compactCreditAmount.format(balance) : displayPoints
    void _onTutorial

    const [collapsed, setCollapsed] = useState(readSidebarCollapsed)
    const [resourcesOpen, setResourcesOpen] = useState(true)
    const [history, setHistory] = useState<HomeSidebarHistory>(readHistoryFromBrowser)
    const [conversationLimit, setConversationLimit] = useState(HISTORY_PAGE_SIZE)
    const [canvasLimit, setCanvasLimit] = useState(HISTORY_PAGE_SIZE)
    const showOpenSourceNav = !skeleton && (!!openSourceGiteeUrl || !!openSourceGitUrl)
    const showDiscussionGroupNav = !skeleton && !!exchangeImageUrl

    useEffect(() => {
      if (skeleton) return
      const refresh = () => setHistory(readHistoryFromBrowser())
      refresh()
      window.addEventListener('storage', refresh)
      window.addEventListener('focus', refresh)
      return () => {
        window.removeEventListener('storage', refresh)
        window.removeEventListener('focus', refresh)
      }
    }, [pathname, skeleton])

    const userMenuTriggerRef = useRef<HTMLButtonElement | null>(null)
    const setUserMenuTriggerRef = useCallback(
      (element: HTMLButtonElement | null) => {
        userMenuTriggerRef.current = element
        onUserMenuTriggerChange?.(element)
      },
      [onUserMenuTriggerChange]
    )
    const openSourceTriggerRef = useRef<HTMLButtonElement | null>(null)
    const openSourcePanelRef = useRef<FloatingPanelHandle | null>(null)
    const [showOpenSourcePanel, setShowOpenSourcePanel] = useState(false)
    const [openSourcePanelStyle, setOpenSourcePanelStyle] = useState<Record<string, string>>({})

    const discussionGroupTriggerRef = useRef<HTMLButtonElement | null>(null)
    const discussionGroupPanelRef = useRef<FloatingPanelHandle | null>(null)
    const [showDiscussionGroupPanel, setShowDiscussionGroupPanel] = useState(false)
    const [discussionGroupPanelStyle, setDiscussionGroupPanelStyle] = useState<
      Record<string, string>
    >({})

    const { homeHeroContentReady } = useHomeHeroContentReady()

    const [invitePromo, setInvitePromo] = useState<{ userId: string; open: boolean } | null>(null)
    const invitePromoForUser = invitePromo?.userId === userId ? invitePromo : null
    const canShowInvitePromo = Boolean(
      !skeleton && galleryActive && homeHeroContentReady && isLoggedIn && userId &&
      invitePromotionEnabled
    )

    useEffect(() => {
      if (!canShowInvitePromo || invitePromoForUser || isInvitePromoDismissed(userId)) return
      const timer = window.setTimeout(() => {
        setInvitePromo((current) => current?.userId === userId
          ? current
          : { userId, open: !isInvitePromoDismissed(userId) })
      }, INVITE_PROMO_SHOW_DELAY_MS)
      return () => window.clearTimeout(timer)
    }, [canShowInvitePromo, invitePromoForUser, userId])

    useImperativeHandle(
      ref,
      () => ({
        get userMenuTriggerRef() {
          return userMenuTriggerRef.current
        },
        get openSourceTriggerRef() {
          return openSourceTriggerRef.current
        },
        get discussionGroupTriggerRef() {
          return discussionGroupTriggerRef.current
        }
      }),
      []
    )

    function onBrandClick(event: ReactMouseEvent) {
      if (useRouterLinks) return
      event.preventDefault()
      onBrand?.()
    }

    function toggleSidebar() {
      setCollapsed((current) => {
        const next = !current
        writeSidebarCollapsed(next)
        return next
      })
    }

    function isRouteActive(href: string) {
      return pathname === href || pathname.startsWith(`${href}/`)
    }

    function itemClassName(active: boolean) {
      return active ? 'app-home-sidebar__item is-active' : 'app-home-sidebar__item'
    }

    function updateOpenSourcePanelPosition() {
      const trigger = openSourceTriggerRef.current
      if (!trigger) return
      const rect = trigger.getBoundingClientRect()
      setOpenSourcePanelStyle({
        left: `${toLayoutPx(rect.right + 12)}px`,
        top: `${toLayoutPx(rect.top)}px`
      })
    }

    function updateDiscussionGroupPanelPosition() {
      const trigger = discussionGroupTriggerRef.current
      if (!trigger) return
      const rect = trigger.getBoundingClientRect()
      setDiscussionGroupPanelStyle({
        left: `${toLayoutPx(rect.right + 12)}px`,
        top: `${toLayoutPx(rect.top)}px`
      })
    }

    function closeOpenSourcePanel() {
      setShowOpenSourcePanel(false)
    }

    function closeDiscussionGroupPanel() {
      setShowDiscussionGroupPanel(false)
    }

    function onInvitePromoClose() {
      if (userId) dismissInvitePromo(userId)
      setInvitePromo({ userId, open: false })
    }

    function onInvitePromoInvite() {
      onInvitePromoClose()
      onInvite?.()
    }

    function toggleOpenSourcePanel() {
      const next = !showOpenSourcePanel
      setShowOpenSourcePanel(next)
      if (next) {
        closeDiscussionGroupPanel()
        requestAnimationFrame(() => updateOpenSourcePanelPosition())
      }
      onOpenSource?.()
    }

    function toggleDiscussionGroupPanel() {
      const next = !showDiscussionGroupPanel
      setShowDiscussionGroupPanel(next)
      if (next) {
        closeOpenSourcePanel()
        requestAnimationFrame(() => updateDiscussionGroupPanelPosition())
      }
      onDiscussionGroup?.()
    }

    function handleDocumentClick(event: MouseEvent) {
      const target = event.target as Node | null
      if (!target) return

      if (showOpenSourcePanel) {
        if (!openSourceTriggerRef.current?.contains(target)) {
          const floating = openSourcePanelRef.current?.floatingRoot
          if (!floating?.contains(target)) closeOpenSourcePanel()
        }
      }

      if (showDiscussionGroupPanel) {
        if (!discussionGroupTriggerRef.current?.contains(target)) {
          const floating = discussionGroupPanelRef.current?.floatingRoot
          if (!floating?.contains(target)) closeDiscussionGroupPanel()
        }
      }
    }

    function updateFloatingPanelsPosition() {
      if (showOpenSourcePanel) updateOpenSourcePanelPosition()
      if (showDiscussionGroupPanel) updateDiscussionGroupPanelPosition()
    }

    const latestRef = useRef({
      handleDocumentClick,
      updateFloatingPanelsPosition
    })
    useEffect(() => {
      latestRef.current = {
        handleDocumentClick,
        updateFloatingPanelsPosition
      }
    })

    useEffect(() => {
      if (skeleton) return
      void loadPublicConfig()
      const onDocumentClick = (event: MouseEvent) => latestRef.current.handleDocumentClick(event)
      const onReposition = () => latestRef.current.updateFloatingPanelsPosition()
      document.addEventListener('click', onDocumentClick)
      window.addEventListener('resize', onReposition)
      window.addEventListener('scroll', onReposition, true)

      return () => {
        document.removeEventListener('click', onDocumentClick)
        window.removeEventListener('resize', onReposition)
        window.removeEventListener('scroll', onReposition, true)
      }
    }, [])

    useEffect(() => {
      if (!showOpenSourceNav) closeOpenSourcePanel()
    }, [showOpenSourceNav])

    useEffect(() => {
      if (!showDiscussionGroupNav) closeDiscussionGroupPanel()
    }, [showDiscussionGroupNav])

    const wasLoggedInRef = useRef(isLoggedIn)
    useEffect(() => {
      const wasLoggedIn = wasLoggedInRef.current
      wasLoggedInRef.current = isLoggedIn
      if (wasLoggedIn && !isLoggedIn) {
        clearInvitePromoDismiss()
        setInvitePromo(null)
      }
    }, [isLoggedIn])

    const brandChildren = (
      <>
        <RightHandMark className="app-home-sidebar__mark" alt="Right-Hand" />
        {!collapsed ? <span className="app-home-sidebar__wordmark">Right-Hand</span> : null}
      </>
    )

    const asideStyle = {
      '--home-new-sidebar-w': collapsed ? '64px' : '224px'
    } as CSSProperties

    const canvases = history.canvases.length ? history.canvases : [DEFAULT_LOCAL_CANVAS]
    const visibleConversations = history.conversations.slice(0, conversationLimit)
    const visibleCanvases = canvases.slice(0, canvasLimit)
    const hasMoreConversations = history.conversations.length > conversationLimit
    const hasMoreCanvases = canvases.length > canvasLimit

    return (
      <aside
        className={
          skeleton
            ? 'home-new-sidebar app-home-sidebar create-sidebar--skeleton'
            : `home-new-sidebar app-home-sidebar${collapsed ? ' is-collapsed' : ''}`
        }
        data-home-theme={theme}
        style={asideStyle}
        aria-label={skeleton ? undefined : '主导航'}
        aria-hidden={skeleton ? true : undefined}
      >
        {skeleton ? (
          <>
            <div className="app-home-sidebar__skeleton-brand" />
            {Array.from({ length: 4 }, (_, i) => (
              <div key={i + 1} className="app-home-sidebar__skeleton-row" />
            ))}
            <div className="app-home-sidebar__spacer" />
            <div className="app-home-sidebar__skeleton-footer" />
          </>
        ) : (
          <>
            <div className="app-home-sidebar__brand-row">
              {useRouterLinks ? (
                <Link href="/" prefetch={false} className="app-home-sidebar__brand" aria-label="首页" onClick={onBrandClick}>
                  {brandChildren}
                </Link>
              ) : (
                <button type="button" className="app-home-sidebar__brand" aria-label="首页" onClick={onBrandClick}>
                  {brandChildren}
                </button>
              )}
              <button
                type="button"
                className="app-home-sidebar__collapse"
                aria-label={collapsed ? '展开侧栏' : '收起侧栏'}
                aria-expanded={!collapsed}
                title={collapsed ? '展开侧栏' : '收起侧栏'}
                onClick={toggleSidebar}
              >
                {collapsed ? <MenuUnfoldOutlined aria-hidden /> : <MenuFoldOutlined aria-hidden />}
              </button>
            </div>

            <div className="app-home-sidebar__scroll">
              <nav className="app-home-sidebar__nav" aria-label="主要导航">
                <button
                  type="button"
                  className={itemClassName(galleryActive)}
                  aria-current={galleryActive ? 'page' : undefined}
                  aria-label={collapsed ? '创作' : undefined}
                  title={collapsed ? '创作' : undefined}
                  onClick={() => onGallery?.()}
                >
                  <EditOutlined className="app-home-sidebar__icon" aria-hidden />
                  <span className="app-home-sidebar__label">{collapsed ? '创作' : '创作'}</span>
                </button>
                <button
                  type="button"
                  className={itemClassName(assetsActive)}
                  aria-current={assetsActive ? 'page' : undefined}
                  aria-label={collapsed ? '资产' : undefined}
                  title={collapsed ? '资产' : undefined}
                  onClick={() => onAssets?.()}
                >
                  <FolderOpenOutlined className="app-home-sidebar__icon" aria-hidden />
                  <span className="app-home-sidebar__label">{collapsed ? '资产' : '资产'}</span>
                </button>
                <Link
                  href="/studio"
                  prefetch={false}
                  className={itemClassName(isRouteActive('/studio'))}
                  aria-current={isRouteActive('/studio') ? 'page' : undefined}
                  aria-label={collapsed ? '无限画布' : undefined}
                  title={collapsed ? '无限画布' : undefined}
                >
                  <ApartmentOutlined className="app-home-sidebar__icon" aria-hidden />
                  <span className="app-home-sidebar__label">{collapsed ? '画布' : '无限画布'}</span>
                </Link>
              </nav>

              <div className="app-home-sidebar__group">
                {!collapsed && onRecharge ? (
                  <button
                    type="button"
                    className="app-home-sidebar__group-toggle"
                    aria-expanded={resourcesOpen}
                    onClick={() => setResourcesOpen((open) => !open)}
                  >
                    <span className="app-home-sidebar__heading">资源与工具</span>
                    <RightOutlined
                      className={`app-home-sidebar__group-chevron${resourcesOpen ? ' is-open' : ''}`}
                      aria-hidden
                    />
                  </button>
                ) : null}
                {collapsed || resourcesOpen ? (
                  <div className="app-home-sidebar__nav">
                    <Link
                      href="/toolbox/image"
                      prefetch={false}
                      className={itemClassName(isRouteActive('/toolbox/image'))}
                      aria-current={isRouteActive('/toolbox/image') ? 'page' : undefined}
                      aria-label={collapsed ? '图片生成' : undefined}
                      title={collapsed ? '图片生成' : undefined}
                    >
                      <PictureOutlined className="app-home-sidebar__icon" aria-hidden />
                      <span className="app-home-sidebar__label">{collapsed ? '图片' : '图片生成'}</span>
                    </Link>
                    <Link
                      href="/toolbox/video"
                      prefetch={false}
                      className={itemClassName(isRouteActive('/toolbox/video'))}
                      aria-current={isRouteActive('/toolbox/video') ? 'page' : undefined}
                      aria-label={collapsed ? '视频生成' : undefined}
                      title={collapsed ? '视频生成' : undefined}
                    >
                      <VideoCameraOutlined className="app-home-sidebar__icon" aria-hidden />
                      <span className="app-home-sidebar__label">{collapsed ? '视频' : '视频生成'}</span>
                    </Link>
                    <Link
                      href="/skills"
                      prefetch={false}
                      className={itemClassName(isRouteActive('/skills'))}
                      aria-current={isRouteActive('/skills') ? 'page' : undefined}
                      aria-label={collapsed ? '技能' : undefined}
                      title={collapsed ? '技能' : undefined}
                    >
                      <ThunderboltOutlined className="app-home-sidebar__icon" aria-hidden />
                      <span className="app-home-sidebar__label">{collapsed ? '技能' : '技能'}</span>
                    </Link>
                    <Link
                      href="/tasks"
                      prefetch={false}
                      className={itemClassName(isRouteActive('/tasks'))}
                      aria-current={isRouteActive('/tasks') ? 'page' : undefined}
                      aria-label={collapsed ? '创作历史' : undefined}
                      title={collapsed ? '创作历史' : undefined}
                    >
                      <HistoryOutlined className="app-home-sidebar__icon" aria-hidden />
                      <span className="app-home-sidebar__label">{collapsed ? '历史' : '创作历史'}</span>
                    </Link>
                  </div>
                ) : null}
              </div>

              {!collapsed ? (
                <div className="app-home-sidebar__history">
                  <section className="app-home-sidebar__history-section" aria-label="对话">
                    <header className="app-home-sidebar__history-head">
                      <h2 className="app-home-sidebar__history-heading">对话</h2>
                      <Link
                        href="/studio"
                        prefetch={false}
                        className="app-home-sidebar__history-action"
                        aria-label="新建对话"
                        title="新建对话"
                      >
                        <PlusOutlined aria-hidden />
                      </Link>
                    </header>
                    {history.conversations.length ? (
                      <ul className="app-home-sidebar__history-list">
                        {visibleConversations.map((item) => (
                          <li key={item.id}>
                            <Link
                              href="/studio"
                              prefetch={false}
                              className="app-home-sidebar__history-item"
                              title={item.title}
                              aria-label={`打开对话：${item.title}`}
                            >
                              <span className="app-home-sidebar__history-thumb" aria-hidden>
                                {item.moduleCode === 'SCREENWRITER'
                                  ? <FileTextOutlined />
                                  : <MessageOutlined />}
                              </span>
                              <span className="app-home-sidebar__history-title">{item.title}</span>
                            </Link>
                          </li>
                        ))}
                      </ul>
                    ) : (
                      <p className="app-home-sidebar__history-empty">开始创作后，对话会显示在这里</p>
                    )}
                    {hasMoreConversations ? (
                      <button
                        type="button"
                        className="app-home-sidebar__history-more"
                        onClick={() => setConversationLimit((count) => count + HISTORY_PAGE_SIZE)}
                      >
                        <DownOutlined aria-hidden />
                        <span>加载更多</span>
                      </button>
                    ) : null}
                  </section>

                  <section className="app-home-sidebar__history-section" aria-label="画布">
                    <header className="app-home-sidebar__history-head">
                      <h2 className="app-home-sidebar__history-heading">画布</h2>
                      <Link
                        href="/works?tab=canvas"
                        prefetch={false}
                        className="app-home-sidebar__history-all"
                      >
                        全部
                      </Link>
                    </header>
                    <ul className="app-home-sidebar__history-list">
                      {visibleCanvases.map((canvas) => (
                        <li key={canvas.id}>
                          <Link
                            href="/studio"
                            prefetch={false}
                            className="app-home-sidebar__history-item"
                            title={canvas.title}
                            aria-label={`打开画布：${canvas.title}`}
                          >
                            <span className="app-home-sidebar__history-thumb" aria-hidden>
                              <ApartmentOutlined />
                            </span>
                            <span className="app-home-sidebar__history-title">{canvas.title}</span>
                          </Link>
                        </li>
                      ))}
                    </ul>
                    {hasMoreCanvases ? (
                      <button
                        type="button"
                        className="app-home-sidebar__history-more"
                        onClick={() => setCanvasLimit((count) => count + HISTORY_PAGE_SIZE)}
                      >
                        <DownOutlined aria-hidden />
                        <span>加载更多</span>
                      </button>
                    ) : null}
                  </section>
                </div>
              ) : null}

              {showOpenSourceNav || showDiscussionGroupNav ? (
                <nav className="app-home-sidebar__nav" aria-label="帮助与资源">
                  {!collapsed ? <span className="app-home-sidebar__heading">帮助与资源</span> : null}
                  {showOpenSourceNav ? (
                    <button
                      ref={openSourceTriggerRef}
                      type="button"
                      className={itemClassName(showOpenSourcePanel)}
                      data-onboarding="nav-open-source"
                      aria-haspopup="dialog"
                      aria-expanded={showOpenSourcePanel}
                      aria-label={collapsed ? '开源' : undefined}
                      title={collapsed ? '开源' : undefined}
                      onClick={toggleOpenSourcePanel}
                    >
                      <OpenAIOutlined className="app-home-sidebar__icon" aria-hidden />
                      <span className="app-home-sidebar__label">开源</span>
                    </button>
                  ) : null}
                  {showDiscussionGroupNav ? (
                    <button
                      ref={discussionGroupTriggerRef}
                      type="button"
                      className={itemClassName(showDiscussionGroupPanel)}
                      data-onboarding="nav-discussion-group"
                      aria-haspopup="dialog"
                      aria-expanded={showDiscussionGroupPanel}
                      aria-label={collapsed ? '交流群' : undefined}
                      title={collapsed ? '交流群' : undefined}
                      onClick={toggleDiscussionGroupPanel}
                    >
                      <CustomerServiceOutlined className="app-home-sidebar__icon" aria-hidden />
                      <span className="app-home-sidebar__label">{collapsed ? '交流' : '交流群'}</span>
                    </button>
                  ) : null}
                </nav>
              ) : null}
            </div>

            <div className="app-home-sidebar__spacer" aria-hidden="true" />

            <div className="app-home-sidebar__footer">
              {invitePromotionEnabled ? (
                <button
                  type="button"
                  className={`app-home-sidebar__invite${inviteActive ? ' is-active' : ''}`}
                  aria-label="邀请有礼"
                  aria-current={inviteActive ? 'page' : undefined}
                  title={collapsed ? '邀请有礼' : undefined}
                  onClick={onInvitePromoInvite}
                >
                  <img src={assetUrl(inviteIconUrl)} alt="" width={collapsed ? 24 : 28} height={collapsed ? 18 : 22} />
                  {!collapsed ? <span>邀请有礼</span> : null}
                </button>
              ) : null}
              <div
                className={`app-home-sidebar__credits${collapsed ? ' is-collapsed' : ''}`}
                role="group"
                aria-label="积分与充值"
              >
                <span className="app-home-sidebar__balance">
                  <img src={assetUrl(starlightCoinUrl)} alt="" className="app-home-sidebar__coin" width={14} height={14} />
                  <span>{railPoints}</span>
                </span>
                {!collapsed ? (
                  <button
                    type="button"
                    className="app-home-sidebar__recharge"
                    aria-label={`积分充值，当前余额 ${displayPoints}`}
                    onClick={onRecharge}
                  >
                    积分充值
                  </button>
                ) : null}
              </div>
              <button
                ref={setUserMenuTriggerRef}
                type="button"
                className={`app-home-sidebar__profile${collapsed ? ' is-collapsed' : ''}`}
                aria-label="打开用户菜单"
                aria-description={isLoggedIn && unreadCount > 0 ? `${unreadCount} 条未读通知` : undefined}
                title={collapsed ? userName : undefined}
                onClick={() => onToggleUserMenu?.()}
              >
                <span className="app-home-sidebar__avatar-frame app-notification-anchor">
                  <img
                    src={userAvatarUrl}
                    alt=""
                    className="app-home-sidebar__avatar-img"
                    width={32}
                    height={32}
                  />
                  <NotificationBadge count={unreadCount} dot />
                </span>
                {!collapsed ? (
                  <span className="app-home-sidebar__profile-copy">
                    <strong>{userName}</strong>
                    <span>{userSubtitle}</span>
                  </span>
                ) : null}
                {!collapsed ? <DownOutlined className="app-home-sidebar__profile-caret" aria-hidden /> : null}
              </button>
            </div>

            <OpenSourcePanel
              ref={openSourcePanelRef}
              open={showOpenSourcePanel}
              floatingStyle={openSourcePanelStyle}
              giteeUrl={openSourceGiteeUrl}
              gitUrl={openSourceGitUrl}
            />
            <DiscussionGroupPanel
              ref={discussionGroupPanelRef}
              open={showDiscussionGroupPanel}
              floatingStyle={discussionGroupPanelStyle}
              qrImageUrl={exchangeImageUrl}
            />
            {canShowInvitePromo && invitePromoForUser?.open ? (
              <InvitePromoPanel
                rebateRatioText={inviteRebateRatioText}
                onClose={onInvitePromoClose}
                onInvite={onInvitePromoInvite}
              />
            ) : null}
          </>
        )}
      </aside>
    )
  }
)

export default HomeNewSidebar
