'use client'

import {useTranslation} from '@/locales'
import {type ReactNode, useCallback, useEffect, useState} from 'react'
import {Button, Drawer} from 'antd'
import {useCreationStore} from "@/stores/canvas/creation"
import type {CreationStep} from "@/types/creation"
import type {
    CreateFlowGlobalSettingContext,
    CreateFlowShellContext,
    PreviewExportBridge
} from '@/utils/create-flow-injection'
import {createFlowShellContext} from '@/utils/create-flow-injection'
import {CREATE_FLOW_STEP_ORDER} from '@/utils/create-flow-routes'
import {EmbeddedRouteLikeProvider} from '@/hooks/use-route-like'
import {useCreateFlowStoryboardSync} from '@/hooks/use-create-flow-storyboard-sync'
import {useCreateFlowExtractAgents} from '@/hooks/use-create-flow-extract-agents'
import {useCreateFlowGlobalSettingModal} from '@/hooks/use-create-flow-global-setting-modal'
import {useScriptChangeExtractGate} from '@/hooks/use-script-change-extract-gate'
import {
    hasImmediateProjectConfigAssetLock,
    hasProjectSceneCharacterPropAssets
} from '@/utils/project-config-asset-guard'
import {requestCreateFlowStepModal} from "@/utils/create-flow-step-modal-intent"
import {studioFlowEmbeddedRoutePath} from '@/utils/studio/flow-editor-route'
import {ExtractAgentModal} from '@/components/steps/extract-agent-modal'
import {ProjectGenConfigModal} from '@/components/steps/project-gen-config-modal'
import {useStudioFlowRuntime} from './studio-flow-runtime-provider'
import './studio-flow-editor-styles'

const STEP_TITLE_KEYS: Record<CreationStep, string> = {
    'global-setting': 'components.studio.flow.studio.flow.editor.drawer.2a17fedd',
    'story-script': 'components.studio.flow.studio.flow.editor.drawer.5fac275a',
    'scene-character': 'components.studio.flow.studio.flow.editor.drawer.a6159fec',
    'storyboard-script': 'components.studio.flow.studio.flow.editor.drawer.77f62518',
    'storyboard-video': 'components.studio.flow.studio.flow.editor.drawer.e8651a35',
    dubbing: 'components.studio.flow.studio.flow.editor.drawer.c3eb66eb',
    preview: 'components.studio.flow.studio.flow.editor.drawer.6cf91e95'
}

export type StudioFlowStepRenderer = (step: CreationStep) => ReactNode

export function StudioFlowEditorDrawer({
                                           renderStep
                                       }: {
    renderStep?: StudioFlowStepRenderer
}) {
    useTranslation()
    const runtime = useStudioFlowRuntime()
    const activeStep = runtime?.activeEditorStep ?? null
    if (!runtime) return null
    const routePath = studioFlowEmbeddedRoutePath(runtime.editorOpen, activeStep)
    return (
        <EmbeddedRouteLikeProvider path={routePath}>
            <StudioFlowEditorDrawerHost renderStep={renderStep}/>
        </EmbeddedRouteLikeProvider>
    )
}

function StudioFlowEditorDrawerHost({renderStep}: { renderStep?: StudioFlowStepRenderer }) {
    const translate = useTranslation()
    const runtime = useStudioFlowRuntime()
    const activeStep = runtime?.activeEditorStep ?? null
    const currentProjectId = useCreationStore((state) => state.currentProjectId)
    const currentEpisodeId = useCreationStore((state) => state.currentEpisodeId)
    const currentProjectType = useCreationStore((state) => state.currentProjectType)
    const showExtractAgentModal = useCreationStore((state) => state.showExtractAgentModal)
    const extractAgents = useCreationStore((state) => state.extractAgents)
    const extractModelCodes = useCreationStore((state) => state.extractModelCodes)
    const extractModalActionMode = useCreationStore((state) => state.extractModalActionMode)
    const [showProjectGenConfig, setShowProjectGenConfig] = useState(false)
    const [dubbingGenerating, setDubbingGenerating] = useState(false)
    const [previewBridge, setPreviewBridge] = useState<PreviewExportBridge | null>(null)
    const storyboardSync = useCreateFlowStoryboardSync()
    const extract = useCreateFlowExtractAgents()
    const scriptChangeGate = useScriptChangeExtractGate()
    const globalSetting = useCreateFlowGlobalSettingModal()
    const syncGlobalSettingDraftFromStore = globalSetting.syncGlobalSettingDraftFromStore
    const [assetConfigLocked, setAssetConfigLocked] = useState(false)

    useEffect(() => {
        if (activeStep === 'global-setting') syncGlobalSettingDraftFromStore()
    }, [activeStep, syncGlobalSettingDraftFromStore])

    useEffect(() => {
        const pid = currentProjectId
        if (!pid) {
            setAssetConfigLocked(false)
            return
        }
        const creation = useCreationStore.getState()
        setAssetConfigLocked(hasImmediateProjectConfigAssetLock({
            styleLocked: creation.formData.globalSetting.styleLocked === true,
            sceneCharacter: creation.formData.sceneCharacter
        }))
        let cancelled = false
        void hasProjectSceneCharacterPropAssets(pid, currentEpisodeId ?? 0, {
            styleLocked: creation.formData.globalSetting.styleLocked === true,
            sceneCharacter: creation.formData.sceneCharacter
        }).then((hasAssets) => {
            if (!cancelled) setAssetConfigLocked(hasAssets)
        })
        return () => {
            cancelled = true
        }
    }, [activeStep, currentEpisodeId, currentProjectId])

    const goToStep = useCallback((stepIndex: number) => {
        const step = CREATE_FLOW_STEP_ORDER[stepIndex]
        if (step) runtime?.openEditor(step)
    }, [runtime])

    const globalSettingContext: CreateFlowGlobalSettingContext = {
        confirmLoading: globalSetting.globalSettingConfirmLoading,
        titleDraft: globalSetting.creationTitleDraft,
        projectTypeDraft: globalSetting.globalSettingProjectTypeDraft,
        draft: globalSetting.creationGlobalSettingDraft,
        projectTypeLocked: currentProjectType === 'movie' || currentProjectType === 'series',
        showModal: activeStep === 'global-setting',
        syncFromStore: globalSetting.syncGlobalSettingDraftFromStore,
        openModal: () => runtime?.openEditor('global-setting'),
        setTitleDraft: globalSetting.setCreationTitleDraft,
        setProjectTypeDraft: globalSetting.setGlobalSettingProjectTypeDraft,
        updateField: globalSetting.updateGlobalSettingDraftField,
        patchStyle: globalSetting.patchGlobalSettingDraftStyle,
        save: async () => {
            const saved = await globalSetting.handleGlobalSettingConfirm({
                navigateAfterSave: false,
                contentConfigLocked: assetConfigLocked
            })
            if (saved) await runtime?.refresh()
            return saved
        },
        contentConfigLocked: assetConfigLocked,
        contentConfigLockReason: assetConfigLocked ? 'assets' : undefined
    }

    const contextValue: CreateFlowShellContext = {
        goToStep,
        stopExtractAssets: extract.stopExtractAssets,
        openExtractModalFromScp: extract.handleOpenExtractModalFromScp,
        openContinueExtractModal: () => {
            extract.setExtractModalScope('all')
            scriptChangeGate.openContinueExtractModal()
        },
        dismissScriptChangeLightBanner: scriptChangeGate.dismissLightBanner,
        jumpToStoryboardScriptFromVideo: (panelIndex) => {
            requestCreateFlowStepModal('storyboard-image', panelIndex)
            runtime?.openEditor('storyboard-script')
        },
        clearStoryboardScriptJumpTooltip: storyboardSync.clearStoryboardScriptJumpTooltip,
        storyboardScriptTooltipTargetIndex: storyboardSync.storyboardScriptTooltipTargetIndex,
        storyboardScriptTooltipKey: storyboardSync.storyboardScriptTooltipKey,
        syncVideoAndDubbingFromScriptPanels: storyboardSync.syncVideoAndDubbingFromScriptPanels,
        setDubbingGenerating,
        storyboardListLoading: false,
        storyboardListSyncReady: true,
        globalSetting: globalSettingContext,
        openProjectGenConfig: () => setShowProjectGenConfig(true),
        registerPreviewExportBridge: (bridge) => {
            setPreviewBridge(bridge)
        },
        notifyPreviewExportSuccess: () => {
            void runtime?.refresh()
        },
        registerStoryScriptFlush: runtime?.registerStoryScriptFlush,
        embeddedEpisodeId: runtime?.episodeId
    }

    if (!runtime) return null
    const footer = activeStep === 'global-setting' ? (
        <Button
            type="primary"
            loading={globalSetting.globalSettingConfirmLoading}
            onClick={() => void globalSettingContext.save()}
        >
            {translate('components.studio.flow.studio.flow.editor.drawer.f8fabe89')}</Button>
    ) : activeStep === 'preview' && previewBridge ? (
        <Button
            type="primary"
            loading={previewBridge.exporting}
            onClick={() => void previewBridge.exportFullVideo()}
        >
            {translate('components.studio.flow.studio.flow.editor.drawer.7b72bde2')}</Button>
    ) : null

    return (
        <>
            <Drawer
                open={runtime.editorOpen}
                title={activeStep ? translate(STEP_TITLE_KEYS[activeStep]) : ''}
                placement="right"
                width="min(1480px, calc(100vw - 72px))"
                className="studio-flow-editor-drawer"
                rootClassName="studio-flow-editor-drawer-root"
                footer={footer ? <div className="studio-flow-editor__footer">{footer}</div> : null}
                onClose={() => {
                    void runtime.closeEditor()
                }}
            >
                {activeStep ? (
                    <createFlowShellContext.Provider value={contextValue}>
                        <div
                            className={`studio-flow-editor__content preview-content create-step-route step-${activeStep}`}
                            data-dubbing-generating={dubbingGenerating ? 'true' : 'false'}
                        >
                            <StepContent
                                key={`${activeStep}:${runtime.editorMountRevision}`}
                                step={activeStep}
                                renderStep={renderStep}
                            />
                        </div>
                    </createFlowShellContext.Provider>
                ) : null}
            </Drawer>
            <ExtractAgentModal
                open={showExtractAgentModal}
                agents={extractAgents}
                modelCodes={extractModelCodes}
                scope={extract.extractModalScope}
                actionMode={extractModalActionMode}
                onOpenChange={(open) => useCreationStore.setState({showExtractAgentModal: open})}
                onAgentsChange={extract.updateExtractAgents}
                onModelCodesChange={extract.updateExtractModelCodes}
                onStart={extract.startExtractAssets}
            />
            <ProjectGenConfigModal
                open={showProjectGenConfig}
                projectId={currentProjectId}
                episodeId={currentEpisodeId}
                onOpenChange={setShowProjectGenConfig}
                onSaved={() => void runtime.refresh()}
            />
        </>
    )
}

function StepContent({
                         step,
                         renderStep
                     }: {
    step: CreationStep
    renderStep?: StudioFlowStepRenderer
}) {
    useTranslation()
    return <>{renderStep?.(step) ?? null}</>
}
