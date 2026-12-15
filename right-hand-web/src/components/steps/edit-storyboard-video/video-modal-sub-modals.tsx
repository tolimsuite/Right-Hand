'use client'

import {useTranslation} from '@/locales'
import {ImportScriptModal} from '../import-script-modal'
import {SelectAssetImageModal} from '../select-asset-image-modal'
import {StoryboardScriptModal} from '../storyboard-script-modal'
import type {VideoModalCtx} from './types'

interface SubModalsProps {
    ctx: VideoModalCtx
    currentProjectId: number | null | undefined
    currentEpisodeId: number | null | undefined
    onSaveScript: (payload: { title: string; content: string }) => void
    onScriptTitleChange: (title: string) => void
}

export function VideoModalSubModals({
                                        ctx,
                                        currentProjectId,
                                        currentEpisodeId,
                                        onSaveScript,
                                        onScriptTitleChange
                                    }: SubModalsProps) {
    const translate = useTranslation()
    const projectId = Number(currentProjectId) || 0
    const episodeId = Number(currentEpisodeId) || 0

    return (
        <>
            <SelectAssetImageModal
                open={ctx.selectEdgeFrameModalOpen.value}
                type="reference"
                enableVoiceTab
                videoModel={ctx.activeVideoRawModel()}
                projectId={projectId}
                episodeId={episodeId}
                stepTabName={ctx.referenceStepTabName()}
                stepPanelImages={ctx.currentPanelStoryboardImages()}
                storyboardScriptGroups={ctx.storyboardScriptAssetGroups()}
                onOpenChange={(v) => ctx.selectEdgeFrameModalOpen.set(v)}
                onConfirm={ctx.onSelectEdgeFrameConfirm}
            />
            <SelectAssetImageModal
                open={ctx.selectReferenceModalOpen.value}
                type="reference"
                enableVoiceTab
                videoModel={ctx.activeVideoRawModel()}
                projectId={projectId}
                episodeId={episodeId}
                stepTabName={ctx.referenceStepTabName()}
                stepPanelImages={ctx.currentPanelStoryboardImages()}
                storyboardScriptGroups={ctx.storyboardScriptAssetGroups()}
                onOpenChange={(v) => ctx.selectReferenceModalOpen.set(v)}
                onConfirm={ctx.onSelectReferenceConfirm}
            />
            <SelectAssetImageModal
                open={ctx.selectAssetModalOpen.value}
                type={ctx.selectAssetModalType.value}
                stepTabName={ctx.referenceStepTabName()}
                stepPanelImages={ctx.currentPanelStoryboardImages()}
                storyboardScriptGroups={ctx.storyboardScriptAssetGroups()}
                onOpenChange={(v) => ctx.selectAssetModalOpen.set(v)}
                onConfirm={ctx.onSelectAssetConfirm}
            />
            <SelectAssetImageModal
                open={ctx.selectMultiParamReferenceModalOpen.value}
                type="multiParamReference"
                enableVoiceTab
                enableReferenceVideo
                videoModel={ctx.activeVideoRawModel()}
                projectId={projectId}
                episodeId={episodeId}
                storyboardId={Number(ctx.currentStoryboardId()) || 0}
                existingReferenceVideoCount={ctx.referenceVideos.value.length}
                stepTabName={ctx.referenceStepTabName()}
                stepPanelImages={ctx.currentPanelStoryboardImages()}
                storyboardScriptGroups={ctx.storyboardScriptAssetGroups()}
                onOpenChange={(v) => ctx.selectMultiParamReferenceModalOpen.set(v)}
                onConfirm={ctx.onSelectMultiParamReferenceConfirm}
            />
            <ImportScriptModal
                open={ctx.showVideoLibraryModal.value}
                title={translate('components.steps.edit.storyboard.video.video.modal.sub.modals.9abd1c5e')}
                acceptAssetType="video"
                onOpenChange={(v) => ctx.showVideoLibraryModal.set(v)}
                onImport={ctx.handleVideoLibraryImport}
            />
            <ImportScriptModal
                open={ctx.showMaterialFromLibraryModal.value}
                title={translate('components.steps.edit.storyboard.video.video.modal.sub.modals.e2ab9353')}
                multiple
                acceptAssetType="image"
                initialTab="material"
                initialMaterialCategory={ctx.materialLibraryCategoryKey.value}
                onOpenChange={(v) => ctx.showMaterialFromLibraryModal.set(v)}
                onImportMultiple={ctx.handleMaterialLibraryOtherImport}
            />

            <StoryboardScriptModal
                key={`sb-vid-${ctx.currentSceneIndex.value}-${ctx.scriptEditorKey.value}`}
                open={ctx.showStoryboardScriptModal.value}
                panelTitle={ctx.scriptRowLabel()}
                initialContent={
                    (ctx.props().scenes[ctx.currentSceneIndex.value] as { scriptContent?: string } | undefined)
                        ?.scriptContent ?? ''
                }
                onOpenChange={(v) => ctx.showStoryboardScriptModal.set(v)}
                onSave={onSaveScript}
                onTitleChange={onScriptTitleChange}
            />
        </>
    )
}
