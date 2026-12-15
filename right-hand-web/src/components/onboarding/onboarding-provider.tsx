'use client'

import { usePathname } from 'next/navigation'
import { useEffect, useRef } from 'react'
import { createPortal } from 'react-dom'
import SpotlightTour from '~/components/onboarding/spotlight-tour'
import { useHomeShellCreateModal } from '~/composables/use-home-shell-create-modal'
import { prepareOnboardingIdentity, useOnboardingEngine } from '~/composables/use-onboarding-engine'
import {
isOnboardingPausedByModal,
useOnboardingModalPause
} from '~/composables/use-onboarding-modal-pause'
import { useOnboardingStore } from '~/stores/onboarding'
import { useUserStore } from '~/stores/user'
import './onboarding-provider.css'

export default function OnboardingProvider() {
  const engine = useOnboardingEngine()
  const modalPause = useOnboardingModalPause()
  const homeCreateModal = useHomeShellCreateModal()
  const token = useUserStore((s) => s.token)
  const pathname = usePathname()

  const upgradeCardRef = useRef<HTMLDivElement | null>(null)

  const activeTour = engine.activeSession?.tour ?? null
  const upgradeTour = engine.versionUpgradePrompt

  const spotlightTour = activeTour?.type === 'spotlight' ? activeTour : null

  useEffect(() => {
    const onVisibilityChange = () => {
      if (document.visibilityState === 'visible' && useUserStore.getState().token) {
        void engine.syncPendingToServer()
      }
    }
    document.addEventListener('visibilitychange', onVisibilityChange)

    if (process.env.NODE_ENV === 'development') {
      ;(window as Window & { __resetOnboarding?: () => void }).__resetOnboarding = () => {
        useOnboardingStore.getState().devClearAll()
        engine.evaluateRoute(window.location.pathname)
      }
    }

    return () => {
      document.removeEventListener('visibilitychange', onVisibilityChange)
    }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    void prepareOnboardingIdentity(token, controller.signal)
    return () => controller.abort()
  }, [token])

  useEffect(() => {
    engine.cancelActiveTourIfRouteMismatch(pathname)
    if (engine.readyToken !== token) return
    if (pathname === '/') {
      engine.evaluateRoute()
      return
    }
    const timer = window.setTimeout(() => engine.evaluateRoute(), 600)
    return () => window.clearTimeout(timer)
  }, [pathname, engine.readyToken, token])

  const isPausedByModal = modalPause.isPausedByModal
  useEffect(() => {
    if (isPausedByModal) engine.pauseEngine()
    else engine.resumeEngine()
  }, [isPausedByModal])

  const showCreateFirstStepModal = homeCreateModal.showCreateFirstStepModal
  const isFirstCreateModalRef = useRef(true)
  useEffect(() => {
    if (isFirstCreateModalRef.current) {
      isFirstCreateModalRef.current = false
      return
    }
    modalPause.setPaused('create-first-step', showCreateFirstStepModal)
    engine.evaluateCreateFirstStepModal(showCreateFirstStepModal)
  }, [showCreateFirstStepModal])

  const isFirstUpgradeRef = useRef(true)
  useEffect(() => {
    if (isFirstUpgradeRef.current) {
      isFirstUpgradeRef.current = false
      return
    }
    if (upgradeTour) {
      engine.pauseEngine()
      requestAnimationFrame(() => upgradeCardRef.current?.focus())
    } else if (!isOnboardingPausedByModal()) {
      engine.resumeEngine()
    }
  }, [upgradeTour])

  function onSpotlightComplete() {
    engine.finishActive('completed')
  }

  function onSpotlightSkip() {
    engine.finishActive('skipped')
  }

  function onSpotlightAbort() {
    engine.cancelActiveWithoutSaving()
  }

  function onAcceptUpgrade() {
    engine.confirmVersionUpgrade(true)
  }

  function onDeclineUpgrade() {
    engine.confirmVersionUpgrade(false)
  }

  return (
    <>
      {spotlightTour ? (
        <SpotlightTour
          key={spotlightTour.id}
          tour={spotlightTour}
          onComplete={onSpotlightComplete}
          onSkip={onSpotlightSkip}
          onAbort={onSpotlightAbort}
        />
      ) : null}
      {upgradeTour && typeof document !== 'undefined'
        ? createPortal(
            <div
              className="onboarding-upgrade"
              role="dialog"
              aria-modal="true"
              aria-labelledby="onboarding-upgrade-title"
              onKeyDown={(e) => {
                if (e.key === 'Escape') {
                  e.preventDefault()
                  onDeclineUpgrade()
                }
              }}
            >
              <div className="onboarding-upgrade__backdrop" aria-hidden="true" />
              <div ref={upgradeCardRef} className="onboarding-upgrade__card" tabIndex={-1}>
                <h2 id="onboarding-upgrade-title" className="onboarding-upgrade__title">
                  功能更新
                </h2>
                <p className="onboarding-upgrade__desc">我们更新了部分引导内容，要看新引导吗？</p>
                <div className="onboarding-upgrade__actions">
                  <button
                    type="button"
                    className="onboarding-upgrade__secondary"
                    onClick={onDeclineUpgrade}
                  >
                    暂不需要
                  </button>
                  <button
                    type="button"
                    className="onboarding-upgrade__primary"
                    onClick={onAcceptUpgrade}
                  >
                    查看新引导
                  </button>
                </div>
              </div>
            </div>,
            document.body
          )
        : null}
    </>
  )
}
