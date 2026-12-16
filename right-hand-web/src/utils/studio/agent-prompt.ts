import {translate as translateGlobal} from '@/locales'
import {canGenerateNode as canGenerateStudioNode, useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {
    advanceAgentThinkingStep as advanceStudioAgentThinkingStep,
    type AgentThinkingStep,
    buildAgentThinkingSteps as buildStudioAgentThinkingSteps
} from '@/utils/agent-thinking-steps'
import {
    answerConversation as answerStudioConversation,
    beginConversation as beginStudioConversation
} from './conversation'
import {type SmartEditJobOptions, startSmartEditJob} from './smart-edit-job'

const STUDIO_REASONING_STEP_DELAY_MS = 140

export interface StudioAgentPromptOptions {
    smartEdit?: SmartEditJobOptions
    wait?: (milliseconds: number) => Promise<void>
}

function wait(milliseconds: number): Promise<void> {
    return new Promise((resolve) => globalThis.setTimeout(resolve, milliseconds))
}

function reasoningLinesFromSteps(steps: AgentThinkingStep[]): string {
    return steps
        .filter((step) => step.status === 'done' || step.status === 'active')
        .map((step) => step.label)
        .join('\n')
}

function replyWithoutGeneration(referenceCount: number, activeTitle?: string): string {
    if (referenceCount > 1) {
        return translateGlobal('components.utils.studio.agent.prompt.dd64841b', {p0: referenceCount ?? ''})
    }
    if (activeTitle) {
        return translateGlobal('components.utils.studio.agent.prompt.21abc48d', {p0: activeTitle ?? ''})
    }
    return translateGlobal('components.utils.studio.agent.prompt.5fbc1125')
}

function handleConversationPlanning(content: string): boolean {
    const store = useStudioUiStore.getState()
    const hasCanvasContext = store.chatContextNodeIds.length > 0 || Boolean(store.activeNodeId)
    if (hasCanvasContext) return false
    const current = store.conversation
    if (current.phase === 'idle' || current.phase === 'completed' || current.phase === 'failed') {
        store.addMessage({role: 'user', content})
        store.setConversation(beginStudioConversation(content))
        store.addMessage({
            role: 'assistant',
            content: translateGlobal('components.utils.studio.agent.prompt.c6ee24e3'),
            quickReplies: [
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.0ca06fc9'),
                    value: translateGlobal('components.utils.studio.agent.prompt.0ca06fc9')
                },
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.1eabd369'),
                    value: translateGlobal('components.utils.studio.agent.prompt.1eabd369')
                },
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.f63b3ec3'),
                    value: translateGlobal('components.utils.studio.agent.prompt.f63b3ec3')
                }
            ],
            quickReplyField: 'durationSeconds'
        })
        return true
    }
    if (current.phase !== 'clarifying') return false

    store.addMessage({role: 'user', content})
    const next = answerStudioConversation(current, content)
    store.setConversation(next)
    if (next === current) {
        store.addMessage({
            role: 'assistant',
            content: translateGlobal('components.utils.studio.agent.prompt.544453a6'),
            quickReplies: [
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.0ca06fc9'),
                    value: translateGlobal('components.utils.studio.agent.prompt.0ca06fc9')
                },
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.1eabd369'),
                    value: translateGlobal('components.utils.studio.agent.prompt.1eabd369')
                },
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.f63b3ec3'),
                    value: translateGlobal('components.utils.studio.agent.prompt.f63b3ec3')
                }
            ],
            quickReplyField: 'durationSeconds'
        })
        return true
    }
    if (next.pendingField === 'style') {
        store.addMessage({
            role: 'assistant',
            content: translateGlobal('components.utils.studio.agent.prompt.b21fc75f'),
            quickReplies: [
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.c9342feb'),
                    value: translateGlobal('components.utils.studio.agent.prompt.c9342feb')
                },
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.fe7c4cfc'),
                    value: translateGlobal('components.utils.studio.agent.prompt.fe7c4cfc')
                },
                {
                    label: translateGlobal('components.utils.studio.agent.prompt.147f4bb4'),
                    value: translateGlobal('components.utils.studio.agent.prompt.147f4bb4')
                }
            ],
            quickReplyField: 'style'
        })
        return true
    }
    const totalCredits = next.planSteps.reduce((sum, step) => sum + (step.credits ?? 0), 0)
    store.addMessage({
        role: 'assistant',
        content: translateGlobal('components.utils.studio.agent.prompt.96e5b7b7', {
            p0: next.parameters.durationSeconds ?? 0,
            p1: next.parameters.style ?? '',
            p2: totalCredits ?? ''
        }),
        actions: [
            {
                id: 'confirm_plan',
                label: translateGlobal('components.utils.studio.agent.prompt.bc64dc12'),
                primary: true
            },
            {id: 'revise_plan', label: translateGlobal('components.utils.studio.agent.prompt.6be1df88')}
        ]
    })
    return true
}

export async function submitStudioAgentPrompt(
    content: string,
    generateNode?: (nodeId: string) => void | Promise<boolean>,
    options: StudioAgentPromptOptions = {}
): Promise<string[]> {
    const trimmed = content.trim()
    if (!trimmed) return []

    const store = useStudioUiStore.getState()
    const active = store.nodes.find((node) => node.id === store.activeNodeId)
    const onlyReference =
        store.chatContextNodeIds.length === 1
            ? store.nodes.find((node) => node.id === store.chatContextNodeIds[0])
            : undefined
    const editNode =
        active?.data.kind === 'smart_edit'
            ? active
            : onlyReference?.data.kind === 'smart_edit'
              ? onlyReference
              : undefined
    if (editNode) {
        store.addMessage({role: 'user', content: trimmed, nodeIds: [editNode.id]})
        const result = await startSmartEditJob(editNode.id, trimmed, {generateNode, ...options.smartEdit})
        if (!result.ok && result.message)
            store.addMessage({
                role: 'assistant',
                content: result.message,
                nodeIds: [editNode.id]
            })
        return result.ok ? [editNode.id] : []
    }
    if (store.messages.some((item) => item.status === 'thinking' || item.status === 'generating')) {
        return []
    }
    if (handleConversationPlanning(trimmed)) return []
    const scopeKey = store.scopeKey
    const contextIds = store.chatContextNodeIds.length
        ? store.chatContextNodeIds
        : store.activeNodeId
          ? [store.activeNodeId]
          : []
    const references = store.nodes
        .filter((node) => contextIds.includes(node.id))
        .map((node) => ({id: node.id, title: node.data.title, kind: node.data.kind}))
    const generatedIds = references
        .map((reference) => reference.id)
        .filter((nodeId) => canGenerateStudioNode(store.nodes.find((node) => node.id === nodeId)))

    store.addMessage({
        role: 'user',
        content: trimmed,
        nodeIds: references.map((item) => item.id),
        nodeReferences: references
    })

    const thinkingStartedAt = new Date().toISOString()
    const plannedSteps = buildStudioAgentThinkingSteps(trimmed, references.length, generatedIds.length)
    const assistantMessageId = store.addMessage({
        role: 'assistant',
        content: '',
        reasoning: '',
        thinkingSteps: advanceStudioAgentThinkingStep(plannedSteps, 0),
        thinkingStartedAt,
        status: 'thinking',
        actionable: false,
        nodeIds: references.map((item) => item.id),
        nodeReferences: references
    })
    const delay = options.wait ?? wait

    for (let index = 0; index < plannedSteps.length; index += 1) {
        await delay(STUDIO_REASONING_STEP_DELAY_MS)
        const currentStore = useStudioUiStore.getState()
        if (currentStore.scopeKey !== scopeKey) return []
        const nextSteps = advanceStudioAgentThinkingStep(plannedSteps, index + 1)
        currentStore.updateMessage(assistantMessageId, {
            thinkingSteps: nextSteps,
            reasoning: reasoningLinesFromSteps(nextSteps.filter((step) => step.status === 'done'))
        })
    }

    const currentStore = useStudioUiStore.getState()
    if (currentStore.scopeKey !== scopeKey) return []
    const thinkingCompletedAt = new Date().toISOString()
    const completedSteps = plannedSteps.map((step) => ({...step, status: 'done' as const}))

    if (!generatedIds.length) {
        currentStore.updateMessage(assistantMessageId, {
            status: 'complete',
            thinkingSteps: completedSteps,
            thinkingCompletedAt,
            reasoning: reasoningLinesFromSteps(completedSteps),
            content: replyWithoutGeneration(
                references.length,
                references.length === 1 ? references[0]?.title : undefined
            ),
            actionable: true
        })
        return []
    }

    currentStore.updateMessage(assistantMessageId, {
        status: 'generating',
        thinkingSteps: completedSteps,
        thinkingCompletedAt,
        reasoning: reasoningLinesFromSteps(completedSteps),
        content: translateGlobal('components.utils.studio.agent.prompt.260253fe', {p0: generatedIds.length ?? ''})
    })
    const results = await Promise.all(
        generatedIds.map(async (nodeId) => {
            const latestStore = useStudioUiStore.getState()
            if (latestStore.scopeKey !== scopeKey) return false
            latestStore.updateNodeData(nodeId, {prompt: trimmed})
            try {
                return Boolean(await generateNode?.(nodeId))
            } catch {
                return false
            }
        })
    )

    const completedStore = useStudioUiStore.getState()
    if (completedStore.scopeKey !== scopeKey) return []
    const successCount = results.filter(Boolean).length
    const failedCount = generatedIds.length - successCount
    completedStore.updateMessage(assistantMessageId, {
        status: failedCount === generatedIds.length ? 'failed' : 'complete',
        content: failedCount
            ? translateGlobal('components.utils.studio.agent.prompt.cf6dfea5', {
                  p0: successCount ?? '',
                  p1: failedCount ?? ''
              })
            : translateGlobal('components.utils.studio.agent.prompt.21f2d513', {p0: successCount ?? ''}),
        actionable: true
    })
    return generatedIds
}
