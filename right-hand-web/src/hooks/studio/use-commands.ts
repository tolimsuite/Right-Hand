'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {useCallback} from 'react'
import {message} from 'antd'
import {STUDIO_NODE_META, STUDIO_SKILLS, STUDIO_TEMPLATES} from '@/utils/studio/catalog'
import {
    addUnitChain as addStudioUnitChain,
    canGenerateNode as canGenerateStudioNode,
    createTask as createStudioTask,
    useUiStore as useStudioUiStore
} from '@/stores/canvas/ui'
import type {
    AutonomyMode as StudioAutonomyMode,
    NodeData as StudioNodeData,
    Skill as StudioSkill,
    Task as StudioTask
} from '@/types'
import {mockApi as mockStudioApi} from '@/utils/studio/mock-api'
import {submitStudioAgentPrompt} from '@/utils/studio/agent-prompt'
import {createId as studioId} from '@/utils/studio/graph'
import {useSmartEditGeneration} from './use-smart-edit-generation'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {createDefaultDirectorScene} from '@/utils/studio/director-scene'
import {layoutStudioPipelineTemplate, studioPipelineAppendOffset} from '@/utils/studio/pipeline-layout'
import {selectFlowStepNode as selectStudioFlowStepNode} from '@/utils/studio/flow-node-selection'
import {isStudioLocalDemoEnabled, STUDIO_LOCAL_DEMO_UNAVAILABLE_MESSAGE_KEY} from '@/utils/studio/runtime-capabilities'
import {isStudioPipelineConfirmationReply} from '@/utils/studio/pipeline-confirmation'

const taskControllers = new Map<string, AbortController>()

export function cancelAllStudioMockTasks(): void {
    taskControllers.forEach((controller) => controller.abort())
    taskControllers.clear()
}

function errorMessage(error: unknown): string {
    return error instanceof Error
        ? error.message
        : translateGlobal('components.supporting.hooks.studio.use.commands.88c05774')
}

function isAbortError(error: unknown): boolean {
    return error instanceof DOMException && error.name === 'AbortError'
}

export function useStudioCommands() {
    const translate = useTranslation()
    const smartEditGenerate = useSmartEditGeneration()
    const canvasRuntime = useCanvasProjectRuntime()
    const generateNode = useCallback(
        async (nodeId: string, runId?: string): Promise<boolean> => {
            const store = useStudioUiStore.getState()
            const scopeKey = store.scopeKey
            const node = store.nodes.find((item) => item.id === nodeId)
            if (node?.data.flowBinding) {
                selectStudioFlowStepNode(node.data.flowBinding.step)
                message.info(translate('components.supporting.hooks.studio.use.commands.87700afa'))
                return false
            }
            if (!isStudioLocalDemoEnabled()) {
                message.info(translate(STUDIO_LOCAL_DEMO_UNAVAILABLE_MESSAGE_KEY))
                return false
            }
            if (!canGenerateStudioNode(node)) {
                message.info(translate('components.supporting.hooks.studio.use.commands.8b1a7a39'))
                return false
            }
            if (!node?.data.prompt.trim()) {
                message.warning(translate('components.supporting.hooks.studio.use.commands.f928386f'))
                return false
            }
            if (node.data.status === 'generating' || node.data.status === 'queued') {
                message.info(translate('components.supporting.hooks.studio.use.commands.4d62ab0d'))
                return false
            }

            const task = createStudioTask(
                translate('components.supporting.hooks.studio.use.commands.fcd95f09', {p0: node.data.title ?? ''}),
                {
                    nodeId,
                    runId,
                    stage: translate('components.supporting.hooks.studio.use.commands.98626550'),
                    progress: 18,
                    status: 'running'
                }
            )
            const controller = new AbortController()
            taskControllers.set(task.id, controller)
            store.upsertTask(task)
            store.updateNodeData(nodeId, {status: 'generating', errorMessage: undefined})

            try {
                const latestNode = useStudioUiStore.getState().nodes.find((item) => item.id === nodeId)
                if (!latestNode) throw new Error(translate('components.supporting.hooks.studio.use.commands.992795bf'))
                const result = await mockStudioApi.generateNode(latestNode, controller.signal)
                const currentStore = useStudioUiStore.getState()
                if (currentStore.scopeKey !== scopeKey) return false
                if (!currentStore.nodes.some((item) => item.id === nodeId)) {
                    currentStore.patchTask(task.id, {
                        status: 'cancelled',
                        stage: translate('components.supporting.hooks.studio.use.commands.536ed71e'),
                        progress: 0
                    })
                    return false
                }
                const patch: Partial<StudioNodeData> = {
                    status: 'success',
                    mediaUrl: result.mediaUrl,
                    resultSummary: result.summary,
                    errorMessage: undefined
                }
                if (latestNode.data.kind === 'director') {
                    const sceneId = latestNode.data.directorSceneId ?? studioId('director-scene')
                    const currentScene = currentStore.directorScenes[sceneId] ?? createDefaultDirectorScene(sceneId)
                    currentStore.setDirectorScene({
                        ...currentScene,
                        name: latestNode.data.title,
                        previewImageUrl: result.mediaUrl,
                        sourceNodeIds: [
                            ...new Set([
                                ...(currentScene.sourceNodeIds ?? []),
                                ...(latestNode.data.composerRefs?.flatMap((ref) => (ref.nodeId ? [ref.nodeId] : [])) ??
                                    [])
                            ])
                        ],
                        updatedAt: new Date().toISOString()
                    })
                    patch.directorSceneId = sceneId
                }
                currentStore.updateNodeData(nodeId, patch)
                currentStore.patchTask(task.id, {
                    status: 'succeeded',
                    stage: translate('components.supporting.hooks.studio.use.commands.5e7b376a'),
                    progress: 100,
                    errorMessage: undefined
                })
                message.success(
                    translate('components.supporting.hooks.studio.use.commands.c4db258e', {p0: node.data.title ?? ''})
                )
                return true
            } catch (error: unknown) {
                const currentStore = useStudioUiStore.getState()
                if (currentStore.scopeKey !== scopeKey) return false
                if (isAbortError(error)) {
                    currentStore.updateNodeData(nodeId, {status: 'empty', errorMessage: undefined})
                    currentStore.patchTask(task.id, {
                        status: 'cancelled',
                        stage: translate('components.supporting.hooks.studio.use.commands.212e800b'),
                        progress: 0
                    })
                    return false
                }
                const detail = errorMessage(error)
                const latest = currentStore.nodes.find((item) => item.id === nodeId)
                const hasMedia = Boolean(latest?.data.mediaUrl?.trim())
                currentStore.updateNodeData(nodeId, {
                    status: hasMedia ? 'success' : 'empty',
                    errorMessage: undefined
                })
                currentStore.patchTask(task.id, {
                    status: 'failed',
                    stage: translate('components.supporting.hooks.studio.use.commands.f133f05a'),
                    errorMessage: detail
                })
                message.error(
                    translate('components.shared.2be21bf4', {
                        p0: node.data.title,
                        p1: detail
                    })
                )
                return false
            } finally {
                taskControllers.delete(task.id)
            }
        },
        [translate]
    )

    const continuePipeline = useCallback(
        async (task: StudioTask) => {
            const store = useStudioUiStore.getState()
            if (store.canvasMode === 'flow') {
                message.info(translate('components.supporting.hooks.studio.use.commands.2ec9fed9'))
                return
            }
            const scopeKey = store.scopeKey
            store.patchTask(task.id, {
                status: 'running',
                stage: translate('components.supporting.hooks.studio.use.commands.cd6b7c3b'),
                progress: 48
            })
            const targets = store.nodes.filter((node) => canGenerateStudioNode(node) && node.data.status !== 'success')
            const batch = task.autonomyMode === 'ask' ? targets.slice(0, 1) : targets
            const completedNodeIds = [...(task.completedNodeIds ?? [])]
            const pipelineNodeCount = completedNodeIds.length + targets.length
            let lastAttemptSucceeded = false
            for (const node of batch) {
                const latestTask = useStudioUiStore.getState().tasks.find((item) => item.id === task.id)
                if (latestTask?.status === 'cancelled') return
                const succeeded = await generateNode(node.id, task.id)
                lastAttemptSucceeded = succeeded
                if (useStudioUiStore.getState().scopeKey !== scopeKey) return
                if (succeeded) completedNodeIds.push(node.id)
                useStudioUiStore.getState().patchTask(task.id, {
                    completedNodeIds,
                    progress: 48 + Math.round((completedNodeIds.length / Math.max(pipelineNodeCount, 1)) * 50)
                })
            }
            const currentStore = useStudioUiStore.getState()
            if (currentStore.scopeKey !== scopeKey) return
            const remaining = currentStore.nodes.filter(
                (node) => canGenerateStudioNode(node) && node.data.status !== 'success'
            )
            if (task.autonomyMode === 'ask' && remaining.length) {
                currentStore.patchTask(task.id, {
                    status: 'waiting',
                    stage: translate('components.supporting.hooks.studio.use.commands.c917b50c', {
                        p0: remaining[0].data.title ?? ''
                    }),
                    completedNodeIds
                })
                currentStore.addMessage({
                    role: 'assistant',
                    content: lastAttemptSucceeded
                        ? translate('components.supporting.hooks.studio.use.commands.eb2accf0', {
                              p0: batch[0].data.title ?? '',
                              p1: remaining[0].data.title ?? ''
                          })
                        : translate('components.supporting.hooks.studio.use.commands.9cffef42', {
                              p0:
                                  batch[0]?.data.title ??
                                  translate('components.supporting.hooks.studio.use.commands.41c2c9c0') ??
                                  ''
                          }),
                    actionable: true
                })
                return
            }
            const hasFailure = currentStore.tasks.some((item) => item.runId === task.id && item.status === 'failed')
            currentStore.patchTask(task.id, {
                status: hasFailure ? 'failed' : 'succeeded',
                stage: hasFailure
                    ? translate('components.supporting.hooks.studio.use.commands.d094f2d6')
                    : translate('components.supporting.hooks.studio.use.commands.351445ed'),
                progress: 100,
                errorMessage: hasFailure
                    ? translate('components.supporting.hooks.studio.use.commands.781b8a20')
                    : undefined
            })
            currentStore.addMessage({
                role: 'assistant',
                content: hasFailure
                    ? translate('components.supporting.hooks.studio.use.commands.c9960290')
                    : translate('components.supporting.hooks.studio.use.commands.7ccf0ecf'),
                actionable: true
            })
        },
        [generateNode, translate]
    )

    const runPipeline = useCallback(
        async (prompt: string, mode: StudioAutonomyMode) => {
            const trimmed = prompt.trim()
            if (!trimmed) {
                message.warning(translate('components.supporting.hooks.studio.use.commands.a6fe752a'))
                return false
            }
            if (useStudioUiStore.getState().canvasMode === 'flow') {
                selectStudioFlowStepNode('story-script')
                message.info(translate('components.supporting.hooks.studio.use.commands.912015ec'))
                return false
            }
            if (!isStudioLocalDemoEnabled()) {
                message.info(translate(STUDIO_LOCAL_DEMO_UNAVAILABLE_MESSAGE_KEY))
                return false
            }
            const task = createStudioTask(translate('components.supporting.hooks.studio.use.commands.657d6916'), {
                id: studioId('run'),
                stage: translate('components.supporting.hooks.studio.use.commands.38fa7ea0'),
                progress: 8,
                status: 'running',
                autonomyMode: mode,
                completedNodeIds: []
            })
            const controller = new AbortController()
            taskControllers.set(task.id, controller)
            const store = useStudioUiStore.getState()
            const scopeKey = store.scopeKey
            store.upsertTask(task)
            store.addMessage({role: 'user', content: trimmed})
            try {
                const result = await mockStudioApi.planPipeline(trimmed, controller.signal)
                const currentStore = useStudioUiStore.getState()
                if (currentStore.scopeKey !== scopeKey) return
                const pipelineTemplate = layoutStudioPipelineTemplate(STUDIO_TEMPLATES[0], currentStore.canvasMode)
                currentStore.applyTemplate(
                    pipelineTemplate,
                    studioPipelineAppendOffset(currentStore.nodes, pipelineTemplate)
                )
                currentStore.addMessage({role: 'assistant', content: result.summary, actionable: true})
                const needsConfirmation = mode !== 'auto'
                if (needsConfirmation) {
                    currentStore.patchTask(task.id, {
                        status: 'waiting',
                        stage:
                            mode === 'structure'
                                ? translate('components.supporting.hooks.studio.use.commands.b60c8fa0')
                                : mode === 'ask'
                                  ? translate('components.supporting.hooks.studio.use.commands.72232bcf')
                                  : translate('components.supporting.hooks.studio.use.commands.5c79e49c'),
                        progress: 38
                    })
                    message.info(translate('components.supporting.hooks.studio.use.commands.dccb5dad'))
                    return true
                }
                await continuePipeline(task)
                return true
            } catch (error: unknown) {
                const currentStore = useStudioUiStore.getState()
                if (currentStore.scopeKey !== scopeKey) return
                if (isAbortError(error)) {
                    currentStore.patchTask(task.id, {
                        status: 'cancelled',
                        stage: translate('components.supporting.hooks.studio.use.commands.212e800b'),
                        progress: 0
                    })
                    return
                }
                const detail = errorMessage(error)
                currentStore.patchTask(task.id, {
                    status: 'failed',
                    stage: translate('components.supporting.hooks.studio.use.commands.9e836e63'),
                    errorMessage: detail
                })
                message.error(detail)
                return false
            } finally {
                taskControllers.delete(task.id)
            }
        },
        [continuePipeline, translate]
    )

    const confirmPipeline = useCallback(
        async (taskId: string) => {
            const store = useStudioUiStore.getState()
            if (store.canvasMode === 'flow') return
            const task = store.tasks.find((item) => item.id === taskId)
            if (!task || task.status !== 'waiting') return
            if (!isStudioLocalDemoEnabled()) {
                message.info(translate(STUDIO_LOCAL_DEMO_UNAVAILABLE_MESSAGE_KEY))
                return
            }
            if (task.autonomyMode === 'ask') {
                store.setConversation({
                    ...store.conversation,
                    phase: 'executing',
                    updatedAt: new Date().toISOString()
                })
            }
            await continuePipeline(task)
            if (task.autonomyMode !== 'ask') return
            const latestStore = useStudioUiStore.getState()
            const latestTask = latestStore.tasks.find((item) => item.id === taskId)
            latestStore.setConversation({
                ...latestStore.conversation,
                phase:
                    latestTask?.status === 'succeeded'
                        ? 'completed'
                        : latestTask?.status === 'failed'
                          ? 'failed'
                          : 'paused',
                updatedAt: new Date().toISOString()
            })
        },
        [continuePipeline, translate]
    )

    const cancelTask = useCallback(
        (taskId: string) => {
            const store = useStudioUiStore.getState()
            if (store.canvasMode === 'flow') {
                message.info(translate('components.supporting.hooks.studio.use.commands.3c3ba3b0'))
                return
            }
            const task = store.tasks.find((item) => item.id === taskId)
            if (!task || ['succeeded', 'failed', 'cancelled'].includes(task.status)) return
            taskControllers.get(taskId)?.abort()
            for (const child of store.tasks.filter((item) => item.runId === taskId)) {
                taskControllers.get(child.id)?.abort()
                store.patchTask(child.id, {
                    status: 'cancelled',
                    stage: translate('components.supporting.hooks.studio.use.commands.27cff254')
                })
                if (child.nodeId) store.updateNodeData(child.nodeId, {status: 'empty', errorMessage: undefined})
            }
            store.patchTask(taskId, {
                status: 'cancelled',
                stage: translate('components.supporting.hooks.studio.use.commands.212e800b'),
                progress: 0
            })
            if (task.autonomyMode === 'ask') {
                const latest = useStudioUiStore.getState()
                latest.setConversation({
                    ...latest.conversation,
                    phase: 'paused',
                    updatedAt: new Date().toISOString()
                })
            }
        },
        [translate]
    )

    const runSkill = useCallback(
        (skill: StudioSkill) => {
            const store = useStudioUiStore.getState()
            if (store.canvasMode === 'flow') {
                message.info(translate('components.supporting.hooks.studio.use.commands.361239dc'))
                return
            }
            if (skill.action === 'diagnose' || skill.action === 'quality_check') {
                const diagnostics = store.runDiagnostics()
                message.info(
                    diagnostics.length
                        ? translate('components.supporting.hooks.studio.use.commands.18c07024', {
                              p0: diagnostics.length
                          })
                        : translate('components.supporting.hooks.studio.use.commands.6acbd296')
                )
                return
            }
            if (skill.action === 'gen_assets') {
                store.applyTemplate(STUDIO_TEMPLATES[1], {x: store.nodes.length ? 90 : 0, y: 120})
            } else if (skill.action === 'gen_unit_chain') {
                addStudioUnitChain(
                    translate('components.supporting.hooks.studio.use.commands.71f26509', {
                        p0:
                            store.nodes.filter(
                                (node) => node.data.kind === 'image' && node.data.imagePurpose === 'storyboard'
                            ).length + 1
                    })
                )
            } else {
                const template = STUDIO_TEMPLATES[0]
                store.applyTemplate({
                    ...template,
                    nodes: template.nodes.filter(
                        (node) => node.kind === 'storyboard_script' || node.imagePurpose === 'storyboard'
                    ),
                    edges: []
                })
            }
            store.addMessage({
                role: 'assistant',
                content: translate('components.supporting.hooks.studio.use.commands.18254795', {p0: skill.name ?? ''})
            })
            message.success(
                translate('components.supporting.hooks.studio.use.commands.e56f387a', {p0: skill.name ?? ''})
            )
        },
        [translate]
    )

    const sendChat = useCallback(
        async (content: string) => {
            const trimmed = content.trim()
            const store = useStudioUiStore.getState()
            if (store.canvasMode === 'flow') {
                message.info(translate('components.supporting.hooks.studio.use.commands.d2bff315'))
                return []
            }
            const editTarget =
                store.nodes.find((node) => node.id === store.activeNodeId && node.data.kind === 'smart_edit') ??
                (store.chatContextNodeIds.length === 1
                    ? store.nodes.find(
                          (node) => node.id === store.chatContextNodeIds[0] && node.data.kind === 'smart_edit'
                      )
                    : undefined)
            if (editTarget?.data.kind === 'smart_edit')
                return submitStudioAgentPrompt(trimmed, undefined, {
                    smartEdit: {
                        generateNode: smartEditGenerate,
                        canEdit:
                            !canvasRuntime ||
                            (canvasRuntime.canEdit &&
                                canvasRuntime.canMutate &&
                                !canvasRuntime.nodeEditLockOwner(editTarget.id))
                    }
                })
            if (!isStudioLocalDemoEnabled()) {
                message.info(translate(STUDIO_LOCAL_DEMO_UNAVAILABLE_MESSAGE_KEY))
                return []
            }
            const waitingPipeline = store.tasks.find((task) => task.autonomyMode === 'ask' && task.status === 'waiting')
            const hasCanvasContext = store.chatContextNodeIds.length > 0 || Boolean(store.activeNodeId)
            if (trimmed && waitingPipeline && !hasCanvasContext && store.conversation.phase === 'paused') {
                store.addMessage({role: 'user', content: trimmed})
                if (isStudioPipelineConfirmationReply(trimmed)) {
                    await confirmPipeline(waitingPipeline.id)
                    return []
                }
                const nextNode = store.nodes.find(
                    (node) => canGenerateStudioNode(node) && node.data.status !== 'success'
                )
                if (!nextNode) {
                    store.addMessage({
                        role: 'assistant',
                        content: translate('components.supporting.hooks.studio.use.commands.5f19b18d')
                    })
                    return []
                }
                const adjustment = translate('components.supporting.hooks.studio.use.commands.f705a66d', {
                    p0: trimmed ?? ''
                })
                store.updateNodeData(nextNode.id, {
                    prompt: nextNode.data.prompt.trim() ? `${nextNode.data.prompt.trim()}\n${adjustment}` : adjustment
                })
                store.addMessage({
                    role: 'assistant',
                    content: translate('components.supporting.hooks.studio.use.commands.3ed9a715', {
                        p0: nextNode.data.title ?? ''
                    }),
                    actionable: true
                })
                return []
            }
            return submitStudioAgentPrompt(trimmed, generateNode, {
                smartEdit: {
                    generateNode: smartEditGenerate,
                    canEdit: !canvasRuntime || (canvasRuntime.canEdit && canvasRuntime.canMutate)
                }
            })
        },
        [confirmPipeline, generateNode, smartEditGenerate, canvasRuntime, translate]
    )

    const applyChatToActiveNode = useCallback(
        (content: string) => {
            const store = useStudioUiStore.getState()
            const node = store.nodes.find((item) => item.id === store.activeNodeId)
            if (!node) {
                message.warning(translate('components.supporting.hooks.studio.use.commands.0be7d1bc'))
                return
            }
            if (node.data.flowBinding) {
                selectStudioFlowStepNode(node.data.flowBinding.step)
                message.info(translate('components.supporting.hooks.studio.use.commands.5967b630'))
                return
            }
            if (!STUDIO_NODE_META[node.data.kind].generatable) {
                message.info(translate('components.supporting.hooks.studio.use.commands.10e9b849'))
                return
            }
            store.updateNodeData(node.id, {prompt: content})
            message.success(
                translate('components.supporting.hooks.studio.use.commands.5308f4ec', {p0: node.data.title ?? ''})
            )
        },
        [translate]
    )

    const sendChatToCanvas = useCallback(
        (content: string) => {
            const store = useStudioUiStore.getState()
            store.addNode(
                'note',
                {x: 120 + store.nodes.length * 12, y: 420},
                {
                    title: translate('components.supporting.hooks.studio.use.commands.90c9e7e6'),
                    subtitle: content,
                    zoneId: 'input'
                }
            )
            message.success(translate('components.supporting.hooks.studio.use.commands.3b618817'))
        },
        [translate]
    )

    return {
        generateNode,
        runPipeline,
        confirmPipeline,
        cancelTask,
        runSkill,
        sendChat,
        applyChatToActiveNode,
        sendChatToCanvas,
        skills: STUDIO_SKILLS
    }
}
