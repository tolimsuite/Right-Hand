'use client'


import { Suspense,useEffect } from 'react'
import GlobalSettingPagePanel from './global-setting-page-panel'
import { useCreateFlowShell } from '~/composables/use-create-flow-shell'
import { useGlobalSettingProjectHydrate } from '~/composables/use-global-setting-project-hydrate'
import { useRouteLike } from '~/hooks/use-route-like'
import { routePathToCreationStep } from '~/utils/create-flow-routes'
function GlobalSettingStepClient() {
  const route = useRouteLike()
  const {
    titleDraft,
    projectTypeDraft,
    draft,
    projectTypeLocked,
    contentConfigLocked,
    contentConfigLockReason,
    syncFromStore,
    updateField,
    patchStyle,
    setTitleDraft,
    setProjectTypeDraft
  } = useCreateFlowShell().globalSetting

  const { hydrateFromProjectApi } = useGlobalSettingProjectHydrate()

  const routeQueryProjectId = route.query.projectId
  const routeQueryId = route.query.id
  const routeQueryWorkId = route.query.workId
  useEffect(() => {
    void (async () => {
      if (routePathToCreationStep(route.path) !== 'global-setting') return
      const hydrated = await hydrateFromProjectApi(route)
      if (hydrated) {
        syncFromStore()
      }
    })()
  }, [route.path, routeQueryProjectId, routeQueryId, routeQueryWorkId])

  return (
    <GlobalSettingPagePanel
      title={titleDraft}
      projectType={projectTypeDraft}
      draft={draft}
      projectTypeLocked={projectTypeLocked}
      contentConfigLocked={contentConfigLocked}
      contentConfigLockReason={contentConfigLockReason}
      onTitleChange={setTitleDraft}
      onProjectTypeChange={setProjectTypeDraft}
      onFieldChange={updateField}
      onPatchStyle={patchStyle}
    />
  )
}

export default function GlobalSettingStepPage() {
  return (
    <Suspense fallback={null}>
      <GlobalSettingStepClient />
    </Suspense>
  )
}
