import {translate as translateGlobal} from '@/locales'
import type {AssistantTargetRef} from '@/types/assistant-effects'
import {useCreationStore} from '@/stores/canvas/creation'
import {getStoryScriptServerBaseline} from '@/utils/story-script-persistence'
import {mainAssistantTransport} from '@/utils/business/assistant'

interface OpenScript {
    actorKey: string
    projectId: string
    episodeId: string
    scriptId: string
    comicVersion: string
    contentHash: string
}

export interface MainScriptLocatePorts {
    opened: () => OpenScript | null
    focusCurrentEditor: () => boolean
}

export function createMainScriptEffectLocator(
    ports: MainScriptLocatePorts,
    scope: {
        actorKey: string
        projectId: string
        episodeId: string
    }
) {
    return (target: AssistantTargetRef, isCurrent: () => boolean): void => {
        const opened = ports.opened()
        if (
            !isCurrent() ||
            !opened ||
            target.kind !== 'SCRIPT' ||
            opened.actorKey !== scope.actorKey ||
            opened.projectId !== scope.projectId ||
            opened.episodeId !== scope.episodeId ||
            target.projectId !== scope.projectId ||
            target.episodeId !== scope.episodeId ||
            target.scriptId !== opened.scriptId
        )
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.script.target.d6219624'))
        if (target.version !== opened.comicVersion || target.contentHash !== opened.contentHash)
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.script.target.101a9c44'))
        if (!ports.focusCurrentEditor())
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.script.target.e2d427da'))
    }
}

export function createAssistantScriptTarget(projectId: number, episodeId: number, focusCurrentEditor: () => boolean) {
    return (target: AssistantTargetRef, isCurrent: () => boolean): void => {
        if (!Number.isSafeInteger(projectId) || projectId < 1 || !Number.isSafeInteger(episodeId) || episodeId < 0)
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.script.target.68505dde'))
        const actorKey = mainAssistantTransport.identityKey()
        createMainScriptEffectLocator(
            {
                focusCurrentEditor,
                opened: () => {
                    const state = useCreationStore.getState(),
                        baseline = getStoryScriptServerBaseline({projectId, episodeId})
                    if (
                        !Number.isSafeInteger(baseline.scriptId) ||
                        baseline.scriptId < 1 ||
                        !Number.isSafeInteger(baseline.comicVersion) ||
                        baseline.comicVersion < 1
                    )
                        return null
                    return {
                        actorKey: mainAssistantTransport.identityKey(),
                        projectId: String(state.currentProjectId),
                        episodeId: String(state.currentProjectType === 'movie' ? 0 : state.currentEpisodeId),
                        scriptId: String(baseline.scriptId),
                        comicVersion: String(baseline.comicVersion),
                        contentHash: baseline.contentHash
                    }
                }
            },
            {actorKey, projectId: String(projectId), episodeId: String(episodeId)}
        )(target, isCurrent)
    }
}
