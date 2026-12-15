'use client'

import { message } from 'antd'
import dynamic from 'next/dynamic'
import { usePathname, useRouter } from 'next/navigation'
import { useEffect, useRef, useState } from 'react'
import { openCreditConsume } from '~/components/common/recharge/credit-consume-host'
import UserMenuDropdown, { type FloatingPanelHandle } from '~/components/common/user-menu-dropdown'
import HomeNewSidebar, { type HomeNewSidebarHandle } from '~/components/layout/home-new-sidebar'
import { useOnboardingModalPause } from '~/hooks/use-onboarding-modal-pause'
import { useStudioNotifications } from '~/hooks/studio/use-studio-notifications'
import { useUserStore } from '~/stores/user'
import { retainFloatingPosition } from '~/utils/react-update-guards'
import { toLayoutPx } from '~/utils/viewport-zoom'

const RechargeModal = dynamic(() => import('~/components/common/recharge-modal'), { ssr: false })

export function AppSidebar({ flow = false, navigate }: {
  flow?: boolean
  navigate?: (href: string) => void
}) {
  const pathname = usePathname() ?? '/'
  const router = useRouter()
  const user = useUserStore((state) => state.user)
  const { setPaused } = useOnboardingModalPause()
  const notifications = useStudioNotifications()
  const sidebar = useRef<HomeNewSidebarHandle>(null)
  const dropdown = useRef<FloatingPanelHandle>(null)
  const [menu, setMenu] = useState<{ path: string; token: string; position: Record<string, string> } | null>(null)
  const [recharge, setRecharge] = useState(false)
  const [rechargeReady, setRechargeReady] = useState(false)
  const menuOpen = Boolean(menu && user && menu.token === String(user.id) && menu.path === pathname)
  const gallery = pathname === '/'

  useEffect(() => {
    if (recharge) setRechargeReady(true)
  }, [recharge])

  useEffect(() => {
    setPaused('recharge', recharge)
    return () => setPaused('recharge', false)
  }, [recharge, setPaused])
  useEffect(() => {
    setPaused('user-menu', menuOpen)
    return () => setPaused('user-menu', false)
  }, [menuOpen, setPaused])

  useEffect(() => {
    function openRecharge() {
      setRecharge(true)
    }
    window.addEventListener('open-recharge-modal', openRecharge)
    return () => window.removeEventListener('open-recharge-modal', openRecharge)
  }, [flow])

  function getMenuPosition() {
    const rect = sidebar.current?.userMenuTriggerRef?.getBoundingClientRect()
    return rect ? { left: toLayoutPx(rect.right + 10) + 'px', top: toLayoutPx(rect.bottom) + 'px' } : null
  }

  useEffect(() => {
    if (!menuOpen) return
    function closeOnOutside(event: PointerEvent) {
      if (!(event.target instanceof Node)) return
      if (sidebar.current?.userMenuTriggerRef?.contains(event.target) || dropdown.current?.floatingRoot?.contains(event.target)) return
      setMenu(null)
    }
    function closeOnEscape(event: KeyboardEvent) {
      if (event.key !== 'Escape') return
      setMenu(null)
      sidebar.current?.userMenuTriggerRef?.focus()
    }
    function reposition() {
      const position = getMenuPosition()
      if (position) setMenu((current) => {
        if (!current) return current
        const next = retainFloatingPosition(current.position, position)
        return next === current.position ? current : { ...current, position: next }
      })
    }
    document.addEventListener('pointerdown', closeOnOutside)
    document.addEventListener('keydown', closeOnEscape)
    window.addEventListener('resize', reposition)
    window.addEventListener('scroll', reposition, true)
    return () => {
      document.removeEventListener('pointerdown', closeOnOutside)
      document.removeEventListener('keydown', closeOnEscape)
      window.removeEventListener('resize', reposition)
      window.removeEventListener('scroll', reposition, true)
    }
  }, [menuOpen])

  function go(href: string) {
    setMenu(null)
    if (navigate) navigate(href)
    else router.push(href)
  }

  function openGallery() {
    if (gallery) document.querySelector('.home-new-main')?.scrollTo({ top: 0, behavior: 'smooth' })
    else go('/')
  }

  function toggleMenu() {
    const position = getMenuPosition()
    setMenu(!menuOpen && position && user ? { path: pathname, token: String(user.id), position } : null)
  }

  function openRecharge() {
    setMenu(null)
    setRecharge(true)
  }

  return (
    <>
      <HomeNewSidebar
        ref={sidebar}
        useRouterLinks
        galleryActive={gallery}
        worksActive={pathname.startsWith('/works')}
        assetsActive={pathname.startsWith('/assets')}
        inviteActive={pathname.startsWith('/invite')}
        onGallery={openGallery}
        onWorks={() => go('/works')}
        onAssets={() => go('/assets')}
        onInvite={() => go('/invite')}
        onRecharge={openRecharge}
        onToggleUserMenu={toggleMenu}
      />
      {rechargeReady ? <RechargeModal open={recharge} onOpenChange={setRecharge} onPaid={() => {
        message.success('充值已到账')
      }} /> : null}
      <UserMenuDropdown
        ref={dropdown}
        open={menuOpen}
        floatingStyle={menu?.position}
        onMySubmissions={() => go('/works?tab=submission')}
        onFaq={() => go('/faq')}
        onBilling={() => go('/billing')}
        onRecharge={openRecharge}
        onCreditConsume={() => { setMenu(null); openCreditConsume() }}
        onNotifications={() => { setMenu(null); notifications.client.open() }}
      />
    </>
  )
}
