import {act} from 'react'
import {createRoot, type Root} from 'react-dom/client'
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest'
import {i18n} from '@/locales'
import type {UserSkillDefinition} from '@/types/user-skill'
import {useStoryScriptAgent} from './use-story-script-agent'

;(globalThis as {IS_REACT_ACT_ENVIRONMENT?: boolean}).IS_REACT_ACT_ENVIRONMENT = true

const api = vi.hoisted(() => ({
    catalog: vi.fn(),
    invoke: vi.fn(),
    respond: vi.fn(),
    cancel: vi.fn(),
    detail: vi.fn(),
    history: vi.fn()
}))

vi.mock('@/utils/business-api', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/utils/business-api')>()
    return {
        ...actual,
        userSkillRuntimeCatalog: api.catalog,
        userSkillRuntimeInvoke: api.invoke,
        userSkillRuntimeRespondInput: api.respond,
        userSkillRuntimeRunCancel: api.cancel,
        userSkillRuntimeRunDetail: api.detail,
        userSkillRuntimeRunHistory: api.history
    }
})

const skill: UserSkillDefinition = {
    id: 1,
    skillCode: 'screenplay',
    capability: 'SCRIPT_WRITING',
    outputKind: 'SCREENPLAY',
    defaultModelCode: 'model-1',
    models: [{modelCode: 'model-1', defaultModel: true}]
}

let agent: ReturnType<typeof useStoryScriptAgent> | undefined
let root: Root | undefined

function AgentProbe() {
    agent = useStoryScriptAgent({
        projectId: 7,
        episodeId: 0,
        projectTitle: 'Test project',
        projectStyle: ''
    })
    return null
}

async function flushAsyncWork() {
    await act(async () => {
        await Promise.resolve()
        await Promise.resolve()
    })
}

beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.clearAllMocks()
    api.catalog.mockResolvedValue([skill])
    api.history.mockResolvedValue({data: [], hasMore: false})
    api.invoke.mockResolvedValue({
        runId: 101,
        skillCode: 'screenplay',
        skillVersionId: 1,
        generation: 1,
        status: 'SUCCEEDED',
        stage: 'FINALIZED',
        operation: 'AUTO',
        qualityMode: 'AUTO',
        responseMode: 'SCREENPLAY',
        assistantMessage: 'Done',
        tasks: []
    })
})

afterEach(async () => {
    if (root) await act(async () => root?.unmount())
    root = undefined
    agent = undefined
    await i18n.setLocale('zh-CN')
})

describe('useStoryScriptAgent localization', () => {
    it('sends the active UI locale with the runtime invoke request', async () => {
        const container = document.createElement('div')
        root = createRoot(container)
        await act(async () => {
            root!.render(<AgentProbe />)
        })
        await flushAsyncWork()
        expect(agent?.selectedSkillCode).toBe('screenplay')

        await act(async () => {
            await i18n.setLocale('en-US')
        })
        await act(async () => {
            expect(agent?.send('Write a scene')).toBe(true)
        })
        await flushAsyncWork()

        expect(api.invoke).toHaveBeenCalledTimes(1)
        expect(api.invoke.mock.calls[0]?.[0]).toMatchObject({language: 'en-US'})
    })
})
