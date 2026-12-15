'use client'

import { HtmlShellClass } from '@/components/app/html-shell-class'
import { PageLoadingOverlay } from '~/components/common/page-loading-overlay'
import { useRouteNavigation } from '~/hooks/use-route-navigation'
import dynamic from 'next/dynamic'
import { usePathname } from 'next/navigation'
import { useEffect, useState, type ReactNode } from 'react'
import { AppSidebar } from './app-sidebar'
import { useHomeShellCreateModal } from '~/composables/use-home-shell-create-modal'
import { HomeThemeProvider } from '~/components/home/theme/home-theme-provider'
import { useV10Theme } from '~/utils/v10-theme-preference'
import '~/components/home/theme/home-theme.css'
import './home-new-shell.css'

const CreateFirstStepModal = dynamic(() => import('~/components/steps/create-first-step-modal'), { ssr: false })

export function HomeNewShell({ children }: { children: ReactNode }) {
  const pathname = usePathname() ?? ''
  const { navigate, isPending: navigationPending } = useRouteNavigation()
  const homeCreateModal = useHomeShellCreateModal()
  const createOpen = homeCreateModal.showCreateFirstStepModal
  const [createReady, setCreateReady] = useState(false)
  useEffect(() => {
    if (createOpen) setCreateReady(true)
  }, [createOpen])
  const homeTheme = useV10Theme()
  const isGalleryRoute = pathname === '/' || pathname === ''

  return (
    <div
      className={`home-layout-root${isGalleryRoute ? ' home-ui-v4-shell' : ''}`}
      data-home-theme={isGalleryRoute ? homeTheme : undefined}
    >
      {navigationPending && <PageLoadingOverlay label="页面切换中…" />}
      <HtmlShellClass classes="home-page-shell app-shell-create layout-home-new" />
      <div className="home-new-page">
        <AppSidebar navigate={navigate} />

        <div className="home-new-main-wrap">
          <main className="home-new-main">
            <div className="home-route-transition-host">
              undefined
              <HomeThemeProvider theme={homeTheme}>
                <div key={pathname} className="home-main-route">{children}</div>
              </HomeThemeProvider>
            </div>
          </main>
        </div>
      </div>

      {createReady ? <CreateFirstStepModal
        open={createOpen}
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
        onConfirm={() => homeCreateModal.handleCreateConfirm()}
      /> : null}
    </div>
  )
}

export default HomeNewShell
