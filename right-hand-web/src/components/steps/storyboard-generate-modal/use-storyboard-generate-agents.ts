'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useRef, useState} from 'react'
import {useCreationStore} from '@/stores/canvas/creation'
import type {AiModelType} from '@/types/business-api'
import type {AgentOption} from '@/types/model-agent-options'
import {AI_MODEL_FUNC_CODE} from '@/utils/ai-model-func-codes'
import {agentList} from '@/utils/business-api'
import {buildAgentListScopeParams} from '@/utils/create-flow-project-context'
import {
    agentOptionsFromGroup,
    pickFirstAgentOption,
    STORYBOARD_SCRIPT_AGENT_BIZ_CATEGORY,
    STORYBOARD_SCRIPT_MODEL_FUNC_CODE,
    STORYBOARD_VIDEO_PROMPT_AGENT_BIZ_CATEGORY
} from '@/utils/extract-agent-biz'

export interface StoryboardAgent {
    id: string
    name: string
    desc: string
    thumbnail?: string
}

export function useStoryboardGenerateAgents(options: {source: 'script' | 'video'; agent: StoryboardAgent}) {
    const translate = useTranslation()
    const {source, agent} = options

    const agentRef = useRef(agent)
    agentRef.current = agent

    const [agentPickerOpen, setAgentPickerOpen] = useState(false)
    const [agentPickerContext, setAgentPickerContext] = useState<'script' | 'video'>('script')
    const agentPickerContextRef = useRef<'script' | 'video'>('script')
    const [scriptAgentOptions, setScriptAgentOptionsState] = useState<AgentOption[]>([])
    const scriptAgentOptionsRef = useRef<AgentOption[]>([])
    const [scriptAgentsLoading, setScriptAgentsLoading] = useState(false)
    const [videoAgentOptions, setVideoAgentOptionsState] = useState<AgentOption[]>([])
    const videoAgentOptionsRef = useRef<AgentOption[]>([])
    const [videoAgentsLoading, setVideoAgentsLoading] = useState(false)

    const setScriptAgentOptions = (list: AgentOption[]) => {
        scriptAgentOptionsRef.current = list
        setScriptAgentOptionsState(list)
    }
    const setVideoAgentOptions = (list: AgentOption[]) => {
        videoAgentOptionsRef.current = list
        setVideoAgentOptionsState(list)
    }

    const storyboardVideoPromptModelCode = useCreationStore(
        (s) => s.storyboardVideoGenerateSettings.videoPromptModelCode
    )
    const storyboardScriptModelCode = useCreationStore((s) => s.storyboardGenerateSettings.modelCode)

    const activeAgentPickerList = agentPickerContext === 'video' ? videoAgentOptions : scriptAgentOptions

    const agentPickerDefaultQuery =
        agentPickerContext === 'video'
            ? translate('components.steps.storyboard.generate.modal.use.storyboard.generate.agents.9f5fba2d')
            : translate('components.steps.storyboard.generate.modal.use.storyboard.generate.agents.47cee22c')

    const agentPickerFuncCode =
        agentPickerContext === 'script'
            ? STORYBOARD_SCRIPT_MODEL_FUNC_CODE
            : agentPickerContext === 'video'
              ? AI_MODEL_FUNC_CODE.STORYBOARD_VIDEO_PROMPT
              : ''

    const agentPickerModelType: AiModelType | undefined = agentPickerContext === 'video' ? 'text' : 'text'

    const agentPickerInitialModelCode =
        agentPickerContext === 'video'
            ? String(storyboardVideoPromptModelCode || '').trim()
            : String(storyboardScriptModelCode || '').trim()

    function applyScriptAgentSelection(autoPickDefault: boolean) {
        const list = scriptAgentOptionsRef.current
        if (!list.length) return

        const currentId = String(agentRef.current?.id || '').trim()
        const matched = currentId ? list.find((a) => a.id === currentId) : null
        if (matched) {
            useCreationStore.getState().updateStoryboardAgent({
                id: matched.id,
                name: matched.name,
                desc: matched.desc || '',
                thumbnail: matched.thumbnail
            })
            return
        }
        if (autoPickDefault) {
            const first = pickFirstAgentOption(list)
            if (first) {
                useCreationStore.getState().updateStoryboardAgent({
                    id: first.id,
                    name: first.name,
                    desc: first.desc || '',
                    thumbnail: first.thumbnail
                })
            }
        }
    }

    function agentListScopeParams() {
        return buildAgentListScopeParams(useCreationStore.getState())
    }

    async function loadScriptAgents(autoPickDefault = false) {
        setScriptAgentsLoading(true)
        try {
            const groups = await agentList({
                bizCategoryCodes: [STORYBOARD_SCRIPT_AGENT_BIZ_CATEGORY],
                ...agentListScopeParams()
            })
            setScriptAgentOptions(agentOptionsFromGroup(groups, STORYBOARD_SCRIPT_AGENT_BIZ_CATEGORY))
            applyScriptAgentSelection(autoPickDefault)
            if (autoPickDefault && !scriptAgentOptionsRef.current.length) {
                message.warning(
                    translate('components.steps.storyboard.generate.modal.use.storyboard.generate.agents.8cb39f05')
                )
            }
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.storyboard.generate.modal.use.storyboard.generate.agents.7cb705ba')
            )
            setScriptAgentOptions([])
        } finally {
            setScriptAgentsLoading(false)
        }
    }

    function applyVideoAgentSelection(autoPickDefault: boolean) {
        const list = videoAgentOptionsRef.current
        if (!list.length) return

        const currentId = String(useCreationStore.getState().storyboardVideoAgent?.id || '').trim()
        const matched = currentId ? list.find((a) => a.id === currentId) : null
        if (matched) {
            useCreationStore.getState().updateStoryboardVideoAgent({
                id: matched.id,
                name: matched.name,
                desc: matched.desc || '',
                thumbnail: matched.thumbnail
            })
            return
        }
        if (autoPickDefault) {
            const first = pickFirstAgentOption(list)
            if (first) {
                useCreationStore.getState().updateStoryboardVideoAgent({
                    id: first.id,
                    name: first.name,
                    desc: first.desc || '',
                    thumbnail: first.thumbnail
                })
            }
        }
    }

    async function loadVideoAgents(autoPickDefault = false) {
        setVideoAgentsLoading(true)
        try {
            const groups = await agentList({
                bizCategoryCodes: [STORYBOARD_VIDEO_PROMPT_AGENT_BIZ_CATEGORY],
                ...agentListScopeParams()
            })
            setVideoAgentOptions(agentOptionsFromGroup(groups, STORYBOARD_VIDEO_PROMPT_AGENT_BIZ_CATEGORY))
            applyVideoAgentSelection(autoPickDefault)
            if (autoPickDefault && !videoAgentOptionsRef.current.length) {
                message.warning(
                    translate('components.steps.storyboard.generate.modal.use.storyboard.generate.agents.9bd07180')
                )
            }
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.storyboard.generate.modal.use.storyboard.generate.agents.3aaf2aa8')
            )
            setVideoAgentOptions([])
        } finally {
            setVideoAgentsLoading(false)
        }
    }

    async function openAgentPicker(context?: 'script' | 'video') {
        const next = context ?? (source === 'video' ? 'video' : 'script')
        agentPickerContextRef.current = next
        setAgentPickerContext(next)

        if (next === 'script') {
            if (!scriptAgentOptionsRef.current.length) {
                await loadScriptAgents(false)
            }
            if (!scriptAgentOptionsRef.current.length) {
                message.warning(
                    translate('components.steps.storyboard.generate.modal.use.storyboard.generate.agents.8cb39f05')
                )
                return
            }
        } else if (!videoAgentOptionsRef.current.length) {
            await loadVideoAgents(false)
            if (!videoAgentOptionsRef.current.length) {
                message.warning(
                    translate('components.steps.storyboard.generate.modal.use.storyboard.generate.agents.9bd07180')
                )
                return
            }
        }

        setAgentPickerOpen(true)
    }

    function onUnifiedAgentPicked(payload: {agent?: AgentOption; modelCode?: string}) {
        const picked = payload.agent
        const modelCode = String(payload.modelCode || '').trim()
        const store = useCreationStore.getState()
        if (agentPickerContextRef.current === 'video') {
            if (picked) {
                store.updateStoryboardVideoAgent({
                    id: picked.id,
                    name: picked.name,
                    desc: picked.desc || '',
                    thumbnail: picked.thumbnail
                })
            }
            if (modelCode) {
                store.setStoryboardVideoGenerateSettings({videoPromptModelCode: modelCode})
            } else if (picked) {
                store.setStoryboardVideoGenerateSettings({videoPromptModelCode: ''})
            }
        } else {
            if (picked) {
                store.updateStoryboardAgent({
                    id: picked.id,
                    name: picked.name,
                    desc: picked.desc || '',
                    thumbnail: picked.thumbnail
                })
            }
            if (picked || modelCode) {
                store.setStoryboardGenerateSettings({
                    ...(picked ? {agentId: picked.id} : {}),
                    ...(modelCode ? {modelCode} : picked ? {modelCode: ''} : {})
                })
            }
        }
    }

    return {
        agentPickerOpen,
        setAgentPickerOpen,
        scriptAgentsLoading,
        videoAgentsLoading,
        activeAgentPickerList,
        agentPickerDefaultQuery,
        agentPickerFuncCode,
        agentPickerModelType,
        agentPickerInitialModelCode,
        loadScriptAgents,
        loadVideoAgents,
        openAgentPicker,
        onUnifiedAgentPicked
    }
}
