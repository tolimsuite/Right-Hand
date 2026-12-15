'use client'


import type { MutableRefObject } from 'react'
import { findStoryboardImageGenTaskInScopes } from '~/composables/use-creation-store-hydration'
import { getRouteLikeSnapshot } from '~/composables/use-route-like'
import { parseServerStoryboardId } from '~/composables/use-storyboard-workbench-mutations'
import { suspendTaskSseFollow } from '~/composables/use-task-sse-follow'
import { useCreationStore } from '~/stores/creation'
import { modalGenSessionScopeFromStore } from '~/utils/modal-gen-session-scope'
import { shouldAutoReopenStoryboardImageModal } from '~/utils/storyboard-image-modal-auto-reopen'
import {
isModalImageGenUserDismissed,
markModalImageGenUserDismissed,
readModalImageGenSession
} from '~/utils/storyboard-image-modal-gen-session'
import { releaseStoryboardImageModalLiveOwned } from '~/utils/storyboard-image-modal-owned-follow'
import type { StoryboardPanel } from './storyboard-script-shared'

export interface StoryboardScriptImageModalBridgeDeps {
  panelsRef: MutableRefObject<StoryboardPanel[]>
  isImageModalOpenRef: MutableRefObject<boolean>
  currentPanelIndexRef: MutableRefObject<number>
  modalAutoReopenAttemptedRef: MutableRefObject<boolean>
  setCurrentPanelIndex: (v: number) => void
  setIsImageModalOpen: (v: boolean) => void
  refreshPanelsFromStoryboardListApi: () => Promise<void>
  restoreStoryboardImageBatchIfNeeded: () => Promise<void>
}

export function createStoryboardScriptImageModalBridge(
  deps: StoryboardScriptImageModalBridgeDeps
) {
  const {
    panelsRef,
    isImageModalOpenRef,
    currentPanelIndexRef,
    modalAutoReopenAttemptedRef,
    setCurrentPanelIndex,
    setIsImageModalOpen,
    refreshPanelsFromStoryboardListApi,
    restoreStoryboardImageBatchIfNeeded
  } = deps
  const getStore = () => useCreationStore.getState()

  function tryReopenStoryboardImageModalAfterRefresh(fromScopeChange = false) {
    if (typeof window === 'undefined') return

    const sessionScope = modalGenSessionScopeFromStore(getStore())
    const session = readModalImageGenSession(sessionScope)
    const storyboardId = session?.storyboardId
    const sceneIdx = session?.sceneIdx ?? -1
    if (
      !shouldAutoReopenStoryboardImageModal({
        isModalOpen: isImageModalOpenRef.current,
        fromScopeChange,
        autoReopenAttempted: modalAutoReopenAttemptedRef.current,
        hasSession: !!session,
        isUserDismissed:
          storyboardId != null
            ? isModalImageGenUserDismissed(storyboardId, sessionScope)
            : false,
        sceneIdx,
        panelsLength: panelsRef.current.length
      })
    ) {
      return
    }

    modalAutoReopenAttemptedRef.current = true
    setCurrentPanelIndex(sceneIdx)
    setIsImageModalOpen(true)
  }

  function handleImageModalClosed() {
    const sessionScope = modalGenSessionScopeFromStore(getStore())
    const session = readModalImageGenSession(sessionScope)
    const sid =
      session?.storyboardId ??
      parseServerStoryboardId(panelsRef.current[currentPanelIndexRef.current]?.id ?? '')
    if (session) {
      markModalImageGenUserDismissed(session.storyboardId, sessionScope)
    }
    if (sid != null) {
      releaseStoryboardImageModalLiveOwned(sid)
      const snap = findStoryboardImageGenTaskInScopes(getStore(), sid, getRouteLikeSnapshot())
      const tid = Number(snap?.taskId)
      if (Number.isFinite(tid) && tid > 0) suspendTaskSseFollow(tid)
    }
    void refreshPanelsFromStoryboardListApi()
    setTimeout(() => {
      void restoreStoryboardImageBatchIfNeeded()
    }, 0)
  }

  return { tryReopenStoryboardImageModalAfterRefresh, handleImageModalClosed }
}
