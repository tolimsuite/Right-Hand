import {translate as translateGlobal} from '@/locales'
import type {AssistantSeriesEditorAdapter} from '../../types/assistant-series'
import {useCreationStore} from '@/stores/canvas/creation'
import {mainAssistantTransport} from '@/utils/business/assistant'
import {createAssistantScriptAdoption} from '@/utils/assistant/assistant-script-adoption'
import {storyScriptOriginalTextForApi} from '@/utils/html-plain'
import {flushStoryScriptAutoSave, getStoryScriptServerBaseline} from '@/utils/story-script-persistence'
import {userEpisodePage} from '@/utils/business/project'
import {coordinateAssistantRequest} from '@/utils/assistant/assistant-request-coordinator'

export function createAssistantMainSeries(projectId: number): AssistantSeriesEditorAdapter {
    if (!Number.isSafeInteger(projectId) || projectId < 1)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.main.series.27fa0b54'))
    return {
        projectId: String(projectId),
        episodes: async (page) => {
            if (!Number.isSafeInteger(page) || page < 1)
                throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.main.series.902ffb87'))
            const identity = mainAssistantTransport.identityKey(),
                body = {projectId, pageNum: page, pageSize: 50}
            return coordinateAssistantRequest({
                key: 'MAIN:' + identity + ':series-episodes:' + projectId + ':' + page,
                body,
                cacheMs: 0,
                execute: async () => {
                    const result = await userEpisodePage(body)
                    if (identity !== mainAssistantTransport.identityKey())
                        throw new Error(
                            translateGlobal('components.supporting.utils.assistant.assistant.main.series.93360f0c')
                        )
                    const items = result.rows.map((row) => {
                        if (
                            !Number.isSafeInteger(row.id) ||
                            row.id < 1 ||
                            row.projectId !== projectId ||
                            !Number.isSafeInteger(row.episodeNo) ||
                            Number(row.episodeNo) < 1
                        )
                            throw new Error(
                                translateGlobal('components.supporting.utils.assistant.assistant.main.series.c047bd5b')
                            )
                        return {
                            episodeId: String(row.id),
                            episodeNo: row.episodeNo!,
                            title: String(row.comicTitle || '')
                        }
                    })
                    if (result.hasMore && !items.length)
                        throw new Error(
                            translateGlobal('components.supporting.utils.assistant.assistant.main.series.08cbe8f5')
                        )
                    return {items, nextPage: result.hasMore ? page + 1 : null}
                }
            })
        },
        prepare: async (request) => {
            const initial = useCreationStore.getState(),
                identity = mainAssistantTransport.identityKey()
            if (initial.currentProjectId !== projectId || initial.currentProjectType !== 'series')
                throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.main.series.bde0fd1d'))
            const episodeId = initial.currentEpisodeId,
                content = initial.formData.storyScript.content
            const assertUnchanged = () => {
                const current = useCreationStore.getState()
                if (
                    identity !== mainAssistantTransport.identityKey() ||
                    current.currentProjectId !== projectId ||
                    current.currentProjectType !== 'series' ||
                    current.currentEpisodeId !== episodeId ||
                    current.formData.storyScript.content !== content
                )
                    throw new Error(
                        translateGlobal('components.supporting.utils.assistant.assistant.main.series.ce81a474')
                    )
            }
            const targetRevisions: Record<string, string> = {}
            if (
                request.mode === 'UPDATE_EXISTING' &&
                episodeId &&
                request.items.some((item) => item.episodeId === String(episodeId))
            ) {
                const context = {projectId, episodeId}
                const saved = await flushStoryScriptAutoSave(context)
                assertUnchanged()
                if (saved === 'error' || saved === 'conflict')
                    throw new Error(
                        translateGlobal('components.supporting.utils.assistant.assistant.main.series.f62e0983')
                    )
                const baseline = getStoryScriptServerBaseline(context)
                if (
                    storyScriptOriginalTextForApi(content) !== baseline.originalText ||
                    !Number.isSafeInteger(baseline.scriptId) ||
                    !Number.isSafeInteger(baseline.comicVersion)
                )
                    throw new Error(
                        translateGlobal('components.supporting.utils.assistant.assistant.main.series.be619672')
                    )
                targetRevisions[String(episodeId)] =
                    'script:' + baseline.scriptId + ':v' + baseline.comicVersion + ':' + baseline.contentHash
            }
            return {assertUnchanged, targetRevisions}
        },
        applied: async (receipt) => {
            const current = useCreationStore.getState()
            if (
                receipt.projectId !== String(projectId) ||
                current.currentProjectId !== projectId ||
                current.currentProjectType !== 'series'
            )
                return translateGlobal('components.supporting.utils.assistant.assistant.main.series.5a642590')
            const target = receipt.items.find((item) => item.episodeId === String(current.currentEpisodeId))
            if (!target || !current.currentEpisodeId)
                return translateGlobal('components.supporting.utils.assistant.assistant.main.series.175c7726')
            return createAssistantScriptAdoption(projectId, current.currentEpisodeId).applied(
                {
                    adoptionId: target.adoptionId,
                    artifactId: target.artifactId,
                    targetKind: 'SCRIPT',
                    targetObjectId: target.targetObjectId,
                    targetRevision: target.targetRevision,
                    status: 'SUCCEEDED',
                    receipt: {...target}
                },
                {expectedTargetRevision: target.previousTargetRevision}
            )
        }
    }
}
