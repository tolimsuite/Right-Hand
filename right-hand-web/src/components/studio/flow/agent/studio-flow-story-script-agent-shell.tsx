'use client'

import {useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {useMemo} from 'react'
import {useCreationStore} from "@/stores/canvas/creation"
import {useStudioFlowRuntime} from '@/components/studio/flow/studio-flow-runtime-provider'
import {selectFlowStepNode as selectStudioFlowStepNode} from "@/utils/studio/flow-node-selection"
import {createAssistantScriptAdoption} from "@/utils/assistant/assistant-script-adoption"
import {createAssistantScriptTarget} from "@/utils/assistant/assistant-script-target"
import {createAssistantMainSeries} from "@/utils/assistant/assistant-main-series"
import {AssistantEntryPanel} from '@/components/assistant/assistant-entry-panel'
import {resolveAssistantScriptContext} from '@/utils/assistant/assistant-context'
import StoryScriptAgentPanel from '@/components/steps/story-script-agent/story-script-agent-panel'
import {useStudioFlowApplyScript} from '@/hooks/studio/use-flow-apply-script'
import {
    type StudioStoryScriptAgentController,
    useStudioStoryScriptAgent
} from '@/components/studio/studio-story-script-agent-provider'
import {StudioFlowAutoPipelineBanner} from './studio-flow-auto-pipeline-banner'
import type {useStudioFlowAutoPipeline} from '@/hooks/studio/use-flow-auto-pipeline'
import {resolveFlowShortcutEmptyHint} from '@/utils/studio/canvas-empty-guide'
import "@/components/steps/story-script-agent/story-script-agent-styles"

type StudioFlowAutoPipelineController = ReturnType<typeof useStudioFlowAutoPipeline>

export function StudioFlowStoryScriptAgentShell({
                                                    onClose,
                                                    autoPipeline,
                                                    composerContextSlot
                                                }: {
    onClose: () => void
    autoPipeline?: StudioFlowAutoPipelineController
    composerContextSlot?: ReactNode
}) {
    const shared = useStudioStoryScriptAgent()
    if (!shared || shared.episodeId == null) return null

    return (
        <StudioFlowStoryScriptAgentShellContent
            projectId={shared.projectId}
            episodeId={shared.episodeId}
            agent={shared.agent}
            onClose={onClose}
            autoPipeline={autoPipeline}
            composerContextSlot={composerContextSlot}
        />
    )
}

function StudioFlowStoryScriptAgentShellContent({
                                                    projectId,
                                                    episodeId,
                                                    agent,
                                                    onClose,
                                                    autoPipeline,
                                                    composerContextSlot
                                                }: {
    projectId: number
    episodeId: number
    agent: StudioStoryScriptAgentController
    onClose: () => void
    autoPipeline?: StudioFlowAutoPipelineController
    composerContextSlot?: ReactNode
}) {
    const translate = useTranslation()
    const locateScriptTarget = useMemo(() => createAssistantScriptTarget(projectId, episodeId, () => selectStudioFlowStepNode('story-script')), [projectId, episodeId])
    const projectType = useCreationStore(state => state.currentProjectType)
    const seriesAdapter = useMemo(() => projectType === 'series' ? createAssistantMainSeries(projectId) : undefined, [projectId, projectType])
    const applyScript = useStudioFlowApplyScript(projectId, episodeId)
    const flowRuntime = useStudioFlowRuntime()
    const refreshFlow = flowRuntime?.refresh
    const adoptionAdapter = useMemo(() => createAssistantScriptAdoption(projectId, episodeId, async () => {
        await refreshFlow?.({taskIntent: 'read', bypassBurst: true})
        const current = useCreationStore.getState()
        if (current.currentProjectId === projectId && current.currentEpisodeId === episodeId) selectStudioFlowStepNode('story-script')
    }), [projectId, episodeId, refreshFlow])

    return (
        <div className="studio-flow-agent-embed">
            <AssistantEntryPanel open embedded onClose={onClose}
                                 scope={{
                                     moduleCode: 'UNIVERSAL',
                                     projectId: String(projectId),
                                     episodeId: String(episodeId)
                                 }}
                                 adoptionAdapter={adoptionAdapter} onLocateTarget={locateScriptTarget}
                                 seriesAdapter={seriesAdapter}
                                 contextLabel={translate('components.studio.flow.agent.studio.flow.story.script.agent.shell.3c8c052e')}
                                 resolveContext={() => resolveAssistantScriptContext(projectId, episodeId)}
                                 legacyPanel={<StoryScriptAgentPanel
                                     runtimeFeedbackEnabled
                                     key={`${projectId}:${episodeId}`}
                                     open
                                     onClose={onClose}
                                     skills={agent.skills}
                                     selectedSkillCode={agent.selectedSkillCode}
                                     onSkillChange={agent.selectSkill}
                                     selectedModelCode={agent.selectedModelCode}
                                     onModelChange={agent.selectModel}
                                     skillsLoading={agent.skillsLoading}
                                     skillsError={agent.skillsError}
                                     onSkillsRequest={() => {
                                         void agent.loadSkills()
                                     }}
                                     messages={agent.messages}
                                     conversationScopeKey={`flow-agent:${projectId}:${episodeId}:${agent.selectedSkillCode || 'no-skill'}`}
                                     sending={agent.sending}
                                     paused={agent.paused}
                                     statusText={agent.statusText}
                                     lastError={agent.lastError}
                                     canRetry={agent.canRetry}
                                     canStop={agent.canStop}
                                     stopping={agent.stopping}
                                     onRetry={agent.retry}
                                     onStop={() => void agent.stop()}
                                     onResumeReceiving={agent.resumeReceiving}
                                     onSend={agent.send}
                                     onSubmitInputRequest={agent.submitInputRequest}
                                     references={[]}
                                     onReferencesChange={() => {
                                     }}
                                     onApplyScript={applyScript}
                                     emptyHint={resolveFlowShortcutEmptyHint(
                                         agent.skills,
                                         agent.selectedSkillCode,
                                         translate('components.studio.flow.agent.studio.flow.story.script.agent.shell.3379061f')
                                     )}
                                     composerContextSlot={composerContextSlot}
                                     contextSlot={
                                         autoPipeline ? (
                                             <StudioFlowAutoPipelineBanner
                                                 state={autoPipeline.state}
                                                 onCancel={autoPipeline.cancel}
                                                 onDismiss={autoPipeline.dismiss}
                                                 onExpand={autoPipeline.expand}
                                                 onAbandon={autoPipeline.abandon}
                                                 onResume={autoPipeline.resume}
                                                 onStart={autoPipeline.confirmStart}
                                             />
                                         ) : null
                                     }
                                 />}/>
        </div>
    )
}
