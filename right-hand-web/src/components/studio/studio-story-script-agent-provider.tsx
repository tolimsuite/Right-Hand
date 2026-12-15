'use client'

import {useTranslation} from '@/locales'
import {createContext, type ReactNode, useContext, useMemo} from 'react'
import {useStoryScriptAgent} from "@/hooks/use-story-script-agent"
import {useCreationStore} from "@/stores/canvas/creation"
import {useStudioFlowRuntime} from './flow/studio-flow-runtime-provider'

export type StudioStoryScriptAgentController = ReturnType<typeof useStoryScriptAgent>

export interface StudioStoryScriptAgentContextValue {
    projectId: number
    episodeId: number | null
    agent: StudioStoryScriptAgentController
}

const StudioStoryScriptAgentContext = createContext<StudioStoryScriptAgentContextValue | null>(null)

export function StudioStoryScriptAgentProvider({children}: { children: ReactNode }) {
    const translate = useTranslation()
    const runtime = useStudioFlowRuntime()
    const globalSetting = useCreationStore((state) => state.formData.globalSetting)
    const workTitle = useCreationStore((state) => state.workTitle)
    const projectId = runtime?.projectId ?? null
    const episodeId = runtime?.episodeId ?? null
    const projectStyle = useMemo(() => {
        const selectedName = String(globalSetting.selectedStyle?.name || '').trim()
        return [selectedName || globalSetting.style, globalSetting.selectedStyle?.promptText]
            .map((value) => String(value || '').trim())
            .filter(Boolean)
            .join('\n')
            .slice(0, 2000)
    }, [globalSetting.selectedStyle?.name, globalSetting.selectedStyle?.promptText, globalSetting.style])
    const agent = useStoryScriptAgent({
        projectId,
        episodeId,
        projectTitle: workTitle || globalSetting.title || translate('components.studio.studio.story.script.agent.provider.9a5f9082'),
        projectStyle,
        enabled: Boolean(runtime && !runtime.readOnly),
        catalogScope: 'all'
    })
    const value = useMemo<StudioStoryScriptAgentContextValue | null>(
        () => runtime ? {projectId: runtime.projectId, episodeId: runtime.episodeId, agent} : null,
        [agent, runtime]
    )

    return (
        <StudioStoryScriptAgentContext.Provider value={value}>
            {children}
        </StudioStoryScriptAgentContext.Provider>
    )
}

export function useStudioStoryScriptAgent(): StudioStoryScriptAgentContextValue | null {
    return useContext(StudioStoryScriptAgentContext)
}
