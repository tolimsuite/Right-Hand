'use client'

import WorksLibraryPanel from './works-library-panel'
import { useHomeShellCreateModal } from '~/composables/use-home-shell-create-modal'
import { useUserStore } from '~/stores/user'

export default function WorksPage() {
  const token = useUserStore((s) => s.token)

  const isLoggedIn = !!token
  const homeCreateModal = useHomeShellCreateModal()

  function onOpenCreate(tab: 'film' | 'series') {
    if (!isLoggedIn) {
      return
    }
    homeCreateModal.openCreateModal({ worksTab: tab, postCreateDestination: 'choose' })
  }

  return <WorksLibraryPanel onOpenCreate={onOpenCreate} />
}
