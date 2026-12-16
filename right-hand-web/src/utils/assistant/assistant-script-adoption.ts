import {translate as translateGlobal} from '@/locales'
import type {AssistantAdoptionAdapter, AssistantAdoptionTarget} from '@/types/assistant-artifact'
import {useCreationStore} from '@/stores/canvas/creation'
import {mainAssistantTransport} from '@/utils/business/assistant'
import {userScriptDetailByProject} from '@/utils/business-api'
import {resolveStoryScriptEditorHtmlAfterApiLoad, storyScriptOriginalTextForApi} from '@/utils/html-plain'
import {
    flushStoryScriptAutoSave,
    getStoryScriptAutoSaveCoordinator,
    getStoryScriptServerBaseline,
    setStoryScriptServerBaseline
} from '@/utils/story-script-persistence'

export function createAssistantScriptAdoption(
    projectId: number,
    episodeId: number,
    afterRefresh?: () => Promise<void>
): AssistantAdoptionAdapter {
    const context = {projectId, episodeId}
    const sameScope = () => {
        const state = useCreationStore.getState()
        return (
            state.currentProjectId === projectId &&
            (state.currentProjectType === 'movie' ? 0 : state.currentEpisodeId) === episodeId
        )
    }
    const supports = (target: AssistantAdoptionTarget) =>
        target.targetKind === 'SCRIPT' &&
        target.targetObjectId === 'project:' + projectId + ':episode:' + episodeId &&
        String(target.requiredContext.projectId) === String(projectId) &&
        String(target.requiredContext.episodeId) === String(episodeId)
    return {
        supports,
        prepare: async (target) => {
            if (!supports(target) || !sameScope())
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.e9b21e6e')
                )
            const content = useCreationStore.getState().formData.storyScript.content
            const assertUnchanged = () => {
                if (!sameScope() || useCreationStore.getState().formData.storyScript.content !== content)
                    throw new Error(
                        translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.464143c7')
                    )
            }
            const result = await flushStoryScriptAutoSave(context)
            assertUnchanged()
            if (result === 'error' || result === 'conflict')
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.23dd0f48')
                )
            const baseline = getStoryScriptServerBaseline(context)
            if (storyScriptOriginalTextForApi(content) !== baseline.originalText)
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.8966fa9f')
                )
            return {
                context: {},
                targetRevision:
                    'script:' + baseline.scriptId + ':v' + baseline.comicVersion + ':' + baseline.contentHash,
                assertUnchanged
            }
        },
        applied: async (result, command) => {
            if (
                result.status !== 'SUCCEEDED' ||
                result.targetKind !== 'SCRIPT' ||
                result.targetObjectId !== 'project:' + projectId + ':episode:' + episodeId
            )
                return
            if (!sameScope())
                return translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.6ae36e11')
            const content = useCreationStore.getState().formData.storyScript.content
            const baseline = getStoryScriptServerBaseline(context)
            const baselineRevision =
                'script:' + baseline.scriptId + ':v' + baseline.comicVersion + ':' + baseline.contentHash
            if (
                storyScriptOriginalTextForApi(content) !== baseline.originalText ||
                (baselineRevision !== command.expectedTargetRevision && baselineRevision !== result.targetRevision)
            ) {
                return translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.51d1467d')
            }
            const identity = mainAssistantTransport.identityKey()
            const row = await userScriptDetailByProject(context, {force: true})
            if (identity !== mainAssistantTransport.identityKey()) return
            if (!sameScope() || useCreationStore.getState().formData.storyScript.content !== content)
                return translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.036963e9')
            const revision = row ? 'script:' + row.id + ':v' + row.comicVersion + ':' + row.contentHash : ''
            if (!row || revision !== result.targetRevision)
                return translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.af42535e')
            getStoryScriptAutoSaveCoordinator(context).updateContent(String(row.originalText ?? ''), false)
            setStoryScriptServerBaseline(context, row)
            useCreationStore.getState().updateFormData({
                storyScript: {
                    content: resolveStoryScriptEditorHtmlAfterApiLoad(String(row.originalText ?? ''), content)
                }
            })
            await afterRefresh?.()
            return translateGlobal('components.supporting.utils.assistant.assistant.script.adoption.40e7e02c')
        }
    }
}
