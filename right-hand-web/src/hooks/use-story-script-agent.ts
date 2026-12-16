'use client'

import {useLocale, useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from 'react'
import type {
    UserSkillDefinition,
    UserSkillInputAnswer,
    UserSkillInputRequest,
    UserSkillInputResponseRequest,
    UserSkillRuntimeOutputDelta,
    UserSkillRuntimeResponseMode,
    UserSkillRuntimeRunHandle
} from '@/types/user-skill'
import {
    userSkillRuntimeCatalog,
    userSkillRuntimeInvoke,
    userSkillRuntimeRespondInput,
    userSkillRuntimeRunCancel,
    userSkillRuntimeRunDetail,
    userSkillRuntimeRunHistory
} from '@/utils/business-api'
import {
    createUserSkillClientMessageId,
    patchStoryScriptAgentState,
    readStoryScriptAgentState,
    type StoryScriptAgentProjectState,
    type StoryScriptAgentRuntimeCheckpoint,
    writeStoryScriptAgentState
} from '@/utils/story-script-agent-state'
import {parseUserSkillRuntimeOutputDelta, streamUserSkillRuntimeEvents} from '@/utils/user-skill-runtime-event-stream'
import {
    recoverUserSkillRuntimeMilestones,
    runtimeMilestonePresentation
} from '@/utils/story-script-agent-runtime-events'
import {
    completedStatusText,
    isRuntimeTerminalStatus,
    isScreenplayRuntimeSkill,
    mergeRuntimeSkills,
    mergeRuntimeThinkingStep,
    resolveSkillRuntimeModelCode,
    runtimeExecutionKey,
    runtimeResponseMode,
    runtimeStageText,
    runtimeThinkingStep
} from '@/utils/story-script-agent-runtime'
import type {AgentThinkingStep} from '@/utils/agent-thinking-steps'
import type {EditorTextSelection} from '@/utils/quill/editor-text-selection'
import {
    buildStoryScriptAgentPrompt,
    normalizeStoryScriptAgentReferences,
    parseStoryScriptAgentPrompt
} from '@/utils/story-script-agent-reference'
import {normalizeUserSkillInputRequest} from '@/utils/story-script-agent-clarification'
import {resolveFlowShortcutSkillCode} from '@/utils/studio/canvas-empty-guide'
import {bindRuntimeMessages, historyRunMessages, mergeHydratedMessages} from '@/utils/story-script-agent-messages'

const RUN_POLL_INTERVAL_MS = 2400
const MAX_CHAT_PROMPT_CHARS = 100_000
const MAX_RUNTIME_REFERENCES = 20
const MAX_RUNTIME_REFERENCE_CHARS = 20_000
const MAX_RUNTIME_REFERENCE_TOTAL_CHARS = 20_000
const HISTORY_PAGE_SIZE = 30

export type StoryScriptAgentMessageStatus = 'complete' | 'streaming' | 'error' | 'stopped'

export interface StoryScriptAgentViewMessage {
    id: string
    role: 'user' | 'assistant'
    content: string
    reasoning?: string
    thinkingSteps?: AgentThinkingStep[]
    thinkingStartedAt?: string | null
    thinkingCompletedAt?: string | null
    runId?: number | null
    clientMessageId?: string | null
    status: StoryScriptAgentMessageStatus
    references?: EditorTextSelection[]
    responseMode?: UserSkillRuntimeResponseMode
    inputRequest?: UserSkillInputRequest
    pendingInputResponse?: UserSkillInputResponseRequest | null
    partialOutputTrusted?: boolean
}

interface UseStoryScriptAgentOptions {
    projectId: number | null
    episodeId: number | null
    projectTitle: string
    projectStyle: string
    enabled?: boolean
    catalogScope?: 'screenplay' | 'all'
}

function waitForNextPoll(signal: AbortSignal): Promise<void> {
    return new Promise((resolve, reject) => {
        if (signal.aborted) {
            reject(new DOMException('Aborted', 'AbortError'))
            return
        }
        const onAbort = () => {
            window.clearTimeout(timer)
            reject(new DOMException('Aborted', 'AbortError'))
        }
        const timer = window.setTimeout(() => {
            signal.removeEventListener('abort', onAbort)
            resolve()
        }, RUN_POLL_INTERVAL_MS)
        signal.addEventListener('abort', onAbort, {once: true})
    })
}

function isAbortError(error: unknown) {
    return error instanceof DOMException && error.name === 'AbortError'
}

function isDefinitiveRuntimeBusinessRejection(error: unknown): boolean {
    if (!error || typeof error !== 'object' || error instanceof Error) return false
    const code = Number((error as {code?: unknown}).code)
    return Number.isFinite(code) && code !== 0 && code !== 200
}

function runtimeErrorMessage(error: unknown, fallback: string): string {
    if (error instanceof Error && error.message) return error.message
    if (error && typeof error === 'object') {
        const payload = error as {msg?: unknown; message?: unknown}
        const message = String(payload.msg ?? payload.message ?? '').trim()
        if (message) return message
    }
    return fallback
}

function sameInputRequestBundle(
    left: Pick<UserSkillInputRequest, 'requestId' | 'contextVersion' | 'schemaDigest'>,
    right: Pick<UserSkillInputRequest, 'requestId' | 'contextVersion' | 'schemaDigest'>
): boolean {
    return (
        left.requestId === right.requestId &&
        left.contextVersion === right.contextVersion &&
        left.schemaDigest === right.schemaDigest
    )
}

function checkpointMessages(checkpoint: StoryScriptAgentRuntimeCheckpoint): StoryScriptAgentViewMessage[] {
    return [
        {
            id: `user-${checkpoint.idempotencyKey}`,
            role: 'user',
            content: checkpoint.prompt,
            runId: checkpoint.runId,
            clientMessageId: checkpoint.idempotencyKey,
            status: 'complete',
            references: checkpoint.references
        },
        {
            id: `assistant-${checkpoint.idempotencyKey}`,
            role: 'assistant',
            content: '',
            runId: checkpoint.runId,
            status: 'streaming',
            thinkingStartedAt: new Date().toISOString(),
            responseMode: checkpoint.responseMode,
            references: checkpoint.references,
            partialOutputTrusted: checkpoint.partialOutputTrusted === true
        }
    ]
}

export function useStoryScriptAgent({
    projectId,
    episodeId,
    projectStyle,
    enabled = true,
    catalogScope = 'screenplay'
}: UseStoryScriptAgentOptions) {
    const translate = useTranslation()
    const locale = useLocale()
    const [open, setOpen] = useState(false)
    const [skills, setSkills] = useState<UserSkillDefinition[]>([])
    const [selectedSkillCode, setSelectedSkillCode] = useState('')
    const [selectedModelCode, setSelectedModelCode] = useState('')
    const [messages, setMessages] = useState<StoryScriptAgentViewMessage[]>([])
    const [skillsLoading, setSkillsLoading] = useState(false)
    const [skillsError, setSkillsError] = useState('')
    const [messagesLoading, setMessagesLoading] = useState(false)
    const [olderMessagesLoading, setOlderMessagesLoading] = useState(false)
    const [hasOlderMessages, setHasOlderMessages] = useState(false)
    const [sending, setSending] = useState(false)
    const [statusText, setStatusText] = useState(
        translate('components.supporting.hooks.use.story.script.agent.ae9e595d')
    )
    const [lastError, setLastError] = useState('')
    const [canRetry, setCanRetry] = useState(false)
    const [canStop, setCanStop] = useState(false)
    const [paused, setPaused] = useState(false)
    const [resumePending, setResumePending] = useState(false)
    const [stopping, setStopping] = useState(false)

    const stateRef = useRef<StoryScriptAgentProjectState | null>(null)
    const activeAbortRef = useRef<AbortController | null>(null)
    const sendingRef = useRef(false)
    const stoppingRef = useRef(false)
    const stopOperationRef = useRef<symbol | null>(null)
    const scopeProjectRef = useRef<number | null>(projectId)
    const scopeEpisodeRef = useRef<number | null>(episodeId)
    const projectStyleRef = useRef(projectStyle)
    const runtimeDetailInflightRef = useRef(new Map<number, Promise<UserSkillRuntimeRunHandle>>())
    const runtimeFinalizeInflightRef = useRef(new Map<string, Promise<void>>())
    const runtimeTerminalAppliedRef = useRef(new Set<string>())
    const runtimeOutputStartedRef = useRef(new Set<string>())
    const runtimeDeltaBufferRef = useRef(new Map<string, {content: string; reset: boolean}>())
    const runtimeDeltaStepRef = useRef(new Map<string, string>())
    const runtimeReasoningBufferRef = useRef(new Map<string, {content: string; reset: boolean}>())
    const runtimeReasoningStepRef = useRef(new Map<string, string>())
    const runtimeReasoningFrameRef = useRef<number | null>(null)
    const runtimeDeltaFrameRef = useRef<number | null>(null)
    const historyGenerationRef = useRef(0)
    const historyBeforeRunIdRef = useRef<number | null>(null)
    const skillCatalogRef = useRef<UserSkillDefinition[]>([])
    const skillCatalogLoadedRef = useRef(false)
    const skillCatalogInflightRef = useRef<Promise<void> | null>(null)
    const skillCatalogGenerationRef = useRef(0)

    const loadSkills = useCallback(
        (force = false): Promise<void> => {
            if (!enabled || (!force && skillCatalogLoadedRef.current)) return Promise.resolve()
            const running = skillCatalogInflightRef.current
            if (running) return running
            const generation = skillCatalogGenerationRef.current
            setSkillsLoading(true)
            setSkillsError('')
            const holder: {promise?: Promise<void>} = {}
            const pending = userSkillRuntimeCatalog(force)
                .then((items) => {
                    if (skillCatalogGenerationRef.current !== generation) return
                    const availableSkills = catalogScope === 'all' ? items : items.filter(isScreenplayRuntimeSkill)
                    skillCatalogRef.current = availableSkills
                    skillCatalogLoadedRef.current = true
                    const merged = mergeRuntimeSkills(availableSkills, stateRef.current)
                    const stored = stateRef.current
                    const selectedSkill = merged.find((item) => item.skillCode === stored?.skill.skillCode) ?? merged[0]
                    setSkills(merged)
                    setSelectedSkillCode(String(selectedSkill?.skillCode || ''))
                    setSelectedModelCode(
                        String(stored?.activeRun?.invokeRequest.modelCode || '').trim() ||
                            resolveSkillRuntimeModelCode(selectedSkill, stored?.modelCode)
                    )
                })
                .catch((error: unknown) => {
                    if (skillCatalogGenerationRef.current !== generation) return
                    setSkillsError(
                        runtimeErrorMessage(
                            error,
                            translate('components.supporting.hooks.use.story.script.agent.30003181')
                        )
                    )
                })
                .finally(() => {
                    if (skillCatalogInflightRef.current === holder.promise) {
                        skillCatalogInflightRef.current = null
                    }
                    if (skillCatalogGenerationRef.current === generation) setSkillsLoading(false)
                })
            holder.promise = pending
            skillCatalogInflightRef.current = pending
            return pending
        },
        [catalogScope, enabled, translate]
    )

    useEffect(() => {
        if (!enabled) {
            skillCatalogGenerationRef.current += 1
            skillCatalogRef.current = []
            skillCatalogLoadedRef.current = false
            skillCatalogInflightRef.current = null
            setSkills([])
            setSelectedSkillCode('')
            setSelectedModelCode('')
            setSkillsError('')
            setSkillsLoading(false)
            return
        }
        void loadSkills()
        return () => {
            skillCatalogGenerationRef.current += 1
            skillCatalogInflightRef.current = null
        }
    }, [enabled, loadSkills])

    useEffect(() => {
        projectStyleRef.current = projectStyle
    }, [projectStyle])

    const isCurrentProject = useCallback(
        (expectedProjectId: number) =>
            scopeProjectRef.current === expectedProjectId && scopeEpisodeRef.current === episodeId,
        [episodeId]
    )

    const persistPatch = useCallback(
        (
            expectedProjectId: number,
            patch: Partial<Omit<StoryScriptAgentProjectState, 'version' | 'projectId' | 'episodeId'>>
        ) => {
            if (!isCurrentProject(expectedProjectId) || episodeId == null) return null
            const updated = patchStoryScriptAgentState(expectedProjectId, episodeId, patch)
            if (updated) {
                stateRef.current = updated
                setCanRetry(Boolean(updated.activeRun || updated.pendingPrompt))
                setCanStop(Boolean(updated.activeRun))
                setPaused(Boolean(updated.paused && updated.activeRun))
            }
            return updated
        },
        [episodeId, isCurrentProject]
    )

    const rememberLatestHistoryRun = useCallback(
        (expectedProjectId: number, skillCode: string, lastRunId: number) => {
            if (!isCurrentProject(expectedProjectId) || episodeId == null) return
            const current = stateRef.current
            if (current?.skill.skillCode === skillCode) {
                persistPatch(expectedProjectId, {lastRunId})
                return
            }
            const skill = skillCatalogRef.current.find((item) => item.skillCode === skillCode)
            if (!skill) return
            const next: StoryScriptAgentProjectState = {
                version: 3,
                projectId: expectedProjectId,
                episodeId,
                skill,
                modelCode: resolveSkillRuntimeModelCode(skill),
                autoOpen: false,
                lastRunId,
                activeRun: null,
                pendingInputResponse: null,
                paused: false,
                updatedAt: Date.now()
            }
            if (writeStoryScriptAgentState(next)) stateRef.current = next
        },
        [episodeId, isCurrentProject, persistPatch]
    )

    const updateAssistant = useCallback((idempotencyKey: string, patch: Partial<StoryScriptAgentViewMessage>) => {
        setMessages((current) => {
            const id = `assistant-${idempotencyKey}`
            const index = current.findIndex((item) => item.id === id)
            if (index < 0) {
                return [
                    ...current,
                    {
                        id,
                        role: 'assistant',
                        content: '',
                        status: 'streaming',
                        ...patch
                    }
                ]
            }
            const next = [...current]
            next[index] = {...next[index], ...patch}
            return next
        })
    }, [])

    const markPartialOutputUntrusted = useCallback(
        (expectedProjectId: number, checkpoint: StoryScriptAgentRuntimeCheckpoint) => {
            const nextCheckpoint =
                checkpoint.partialOutputTrusted === false ? checkpoint : {...checkpoint, partialOutputTrusted: false}
            persistPatch(expectedProjectId, {activeRun: nextCheckpoint})
            updateAssistant(nextCheckpoint.idempotencyKey, {partialOutputTrusted: false})
            return nextCheckpoint
        },
        [persistPatch, updateAssistant]
    )

    const advanceAssistantThinking = useCallback(
        (
            idempotencyKey: string,
            stage?: string | null,
            message?: string | null,
            startedAt?: string | null,
            identity?: string | number | null
        ) => {
            setMessages((current) => {
                const id = `assistant-${idempotencyKey}`
                const index = current.findIndex((item) => item.id === id)
                if (index < 0) return current
                const item = current[index]
                let nextStep = runtimeThinkingStep(stage, message, startedAt, identity)
                const existing = item.thinkingSteps?.find(
                    (step) => step.id === nextStep.id || step.label === nextStep.label
                )
                if (!item.thinkingCompletedAt && existing?.status === 'active' && existing.label === nextStep.label) {
                    return current
                }
                if (existing) nextStep = {...nextStep, id: existing.id}
                const next = [...current]
                next[index] = {
                    ...item,
                    thinkingStartedAt: item.thinkingStartedAt || startedAt || new Date().toISOString(),
                    thinkingCompletedAt: null,
                    thinkingSteps: mergeRuntimeThinkingStep(item.thinkingSteps, nextStep)
                }
                return next
            })
        },
        []
    )

    const completeAssistantThinking = useCallback((idempotencyKey: string) => {
        setMessages((current) => {
            const id = `assistant-${idempotencyKey}`
            const index = current.findIndex((item) => item.id === id)
            if (index < 0 || current[index].thinkingCompletedAt) return current
            const next = [...current]
            next[index] = {
                ...current[index],
                thinkingSteps: current[index].thinkingSteps?.map((step) => ({
                    ...step,
                    status: 'done' as const
                })),
                thinkingCompletedAt: new Date().toISOString()
            }
            return next
        })
    }, [])

    const flushAssistantDeltas = useCallback(() => {
        if (runtimeDeltaFrameRef.current != null && typeof window !== 'undefined') {
            window.cancelAnimationFrame(runtimeDeltaFrameRef.current)
        }
        runtimeDeltaFrameRef.current = null
        const buffered = runtimeDeltaBufferRef.current
        if (!buffered.size) return
        runtimeDeltaBufferRef.current = new Map()
        setMessages((current) => {
            let changed = false
            const next = current.map((item) => {
                const delta = buffered.get(item.id)
                if (!delta?.content) return item
                changed = true
                return {
                    ...item,
                    content: delta.reset ? delta.content : `${item.content}${delta.content}`
                }
            })
            return changed ? next : current
        })
    }, [])

    const queueAssistantDelta = useCallback(
        (idempotencyKey: string, delta: UserSkillRuntimeOutputDelta) => {
            if (!delta.content || typeof window === 'undefined') return
            const id = `assistant-${idempotencyKey}`
            const current = runtimeDeltaBufferRef.current.get(id)
            const stepExecutionId = String(delta.stepExecutionId || '').trim()
            const stepChanged = Boolean(stepExecutionId && runtimeDeltaStepRef.current.get(id) !== stepExecutionId)
            if (stepExecutionId) runtimeDeltaStepRef.current.set(id, stepExecutionId)
            const reset = stepChanged || delta.reset === true
            runtimeDeltaBufferRef.current.set(
                id,
                reset
                    ? {content: delta.content, reset: true}
                    : {content: `${current?.content || ''}${delta.content}`, reset: current?.reset === true}
            )
            if (runtimeDeltaFrameRef.current != null) return
            runtimeDeltaFrameRef.current = window.requestAnimationFrame(flushAssistantDeltas)
        },
        [flushAssistantDeltas]
    )

    const flushAssistantReasoningDeltas = useCallback(() => {
        if (runtimeReasoningFrameRef.current != null && typeof window !== 'undefined') {
            window.cancelAnimationFrame(runtimeReasoningFrameRef.current)
        }
        runtimeReasoningFrameRef.current = null
        const buffered = runtimeReasoningBufferRef.current
        if (!buffered.size) return
        runtimeReasoningBufferRef.current = new Map()
        setMessages((current) => {
            let changed = false
            const next = current.map((item) => {
                const delta = buffered.get(item.id)
                if (!delta?.content) return item
                changed = true
                return {
                    ...item,
                    thinkingStartedAt: item.thinkingStartedAt || new Date().toISOString(),
                    reasoning: delta.reset ? delta.content : `${item.reasoning || ''}${delta.content}`
                }
            })
            return changed ? next : current
        })
    }, [])

    const queueAssistantReasoningDelta = useCallback(
        (idempotencyKey: string, delta: UserSkillRuntimeOutputDelta) => {
            if (!delta.content || typeof window === 'undefined') return
            const id = `assistant-${idempotencyKey}`
            const current = runtimeReasoningBufferRef.current.get(id)
            const stepExecutionId = String(delta.stepExecutionId || '').trim()
            const stepChanged = Boolean(stepExecutionId && runtimeReasoningStepRef.current.get(id) !== stepExecutionId)
            if (stepExecutionId) runtimeReasoningStepRef.current.set(id, stepExecutionId)
            const reset = stepChanged || delta.reset === true
            runtimeReasoningBufferRef.current.set(
                id,
                reset
                    ? {content: delta.content, reset: true}
                    : {content: `${current?.content || ''}${delta.content}`, reset: current?.reset === true}
            )
            if (runtimeReasoningFrameRef.current != null) return
            runtimeReasoningFrameRef.current = window.requestAnimationFrame(flushAssistantReasoningDeltas)
        },
        [flushAssistantReasoningDeltas]
    )

    const bindRunId = useCallback((idempotencyKey: string, runId: number) => {
        setMessages((current) => bindRuntimeMessages(current, idempotencyKey, runId))
    }, [])

    const readRuntimeRunDetailOnce = useCallback((runId: number) => {
        const existing = runtimeDetailInflightRef.current.get(runId)
        if (existing) return existing
        const pending = userSkillRuntimeRunDetail(runId).finally(() => runtimeDetailInflightRef.current.delete(runId))
        runtimeDetailInflightRef.current.set(runId, pending)
        return pending
    }, [])

    const finalizeRuntimeRunOnce = useCallback(
        (
            expectedProjectId: number,
            checkpoint: StoryScriptAgentRuntimeCheckpoint,
            handle: UserSkillRuntimeRunHandle
        ): Promise<void> => {
            const key = `${handle.runId}:${handle.generation}:${handle.status}`
            const existing = runtimeFinalizeInflightRef.current.get(key)
            if (existing) return existing
            const pending = Promise.resolve()
                .then(() => {
                    if (!isCurrentProject(expectedProjectId) || runtimeTerminalAppliedRef.current.has(key)) return
                    runtimeTerminalAppliedRef.current.add(key)
                    flushAssistantDeltas()
                    if (runtimeReasoningFrameRef.current != null && typeof window !== 'undefined') {
                        window.cancelAnimationFrame(runtimeReasoningFrameRef.current)
                        runtimeReasoningFrameRef.current = null
                    }
                    flushAssistantReasoningDeltas()
                    runtimeOutputStartedRef.current.delete(runtimeExecutionKey(handle.runId, handle.generation))
                    runtimeDeltaStepRef.current.delete(`assistant-${checkpoint.idempotencyKey}`)
                    runtimeReasoningStepRef.current.delete(`assistant-${checkpoint.idempotencyKey}`)
                    persistPatch(expectedProjectId, {
                        activeRun: null,
                        lastRunId: handle.runId,
                        pendingInputResponse: null,
                        pendingPrompt: undefined,
                        paused: false
                    })
                    const responseMode = runtimeResponseMode(handle, checkpoint.responseMode)
                    const reviewText = String(handle.reviewReport || '')
                    const terminalContent =
                        handle.status === 'SUCCEEDED'
                            ? String(handle.assistantMessage || handle.outputText || reviewText || '')
                            : String(
                                  handle.errorMessage ||
                                      translate('components.supporting.hooks.use.story.script.agent.15922bbb')
                              )
                    completeAssistantThinking(checkpoint.idempotencyKey)
                    setMessages((current) =>
                        current.map((item) =>
                            item.id === `assistant-${checkpoint.idempotencyKey}`
                                ? {
                                      ...item,
                                      runId: handle.runId,
                                      content: handle.status === 'CANCELED' ? item.content : terminalContent,
                                      responseMode,
                                      inputRequest: undefined,
                                      partialOutputTrusted:
                                          handle.status === 'SUCCEEDED'
                                              ? true
                                              : handle.status === 'CANCELED' &&
                                                checkpoint.partialOutputTrusted === true,
                                      status:
                                          handle.status === 'SUCCEEDED'
                                              ? ('complete' as const)
                                              : handle.status === 'CANCELED'
                                                ? ('stopped' as const)
                                                : ('error' as const)
                                  }
                                : item
                        )
                    )
                    setCanRetry(false)
                    setCanStop(false)
                    setPaused(false)
                    if (handle.status === 'FAILED') setLastError(terminalContent)
                    setStatusText(
                        handle.status === 'SUCCEEDED'
                            ? completedStatusText(responseMode)
                            : handle.status === 'CANCELED'
                              ? translate('components.supporting.hooks.use.story.script.agent.ea21b51f')
                              : translate('components.supporting.hooks.use.story.script.agent.f133f05a')
                    )
                })
                .finally(() => {
                    runtimeFinalizeInflightRef.current.delete(key)
                })
            runtimeFinalizeInflightRef.current.set(key, pending)
            return pending
        },
        [
            completeAssistantThinking,
            flushAssistantDeltas,
            flushAssistantReasoningDeltas,
            isCurrentProject,
            persistPatch,
            translate
        ]
    )

    const consumeRuntimeHandle = useCallback(
        async (
            expectedProjectId: number,
            checkpoint: StoryScriptAgentRuntimeCheckpoint,
            handle: UserSkillRuntimeRunHandle
        ): Promise<boolean> => {
            if (!isCurrentProject(expectedProjectId)) return true
            const runId = Number(handle.runId)
            const inputRequest = normalizeUserSkillInputRequest(handle.requiredInput, runId)
            const responseMode = runtimeResponseMode(handle, checkpoint.responseMode)
            const nextCheckpoint: StoryScriptAgentRuntimeCheckpoint = {
                ...checkpoint,
                runId,
                generation: handle.generation,
                responseMode,
                waitingInput: handle.status === 'NEEDS_INPUT'
            }
            bindRunId(checkpoint.idempotencyKey, runId)

            if (isRuntimeTerminalStatus(handle.status)) {
                await finalizeRuntimeRunOnce(expectedProjectId, nextCheckpoint, handle)
                return true
            }
            if (handle.status === 'NEEDS_INPUT') {
                if (!inputRequest)
                    throw new Error(translate('components.supporting.hooks.use.story.script.agent.6b651f46'))
                const savedResponse = stateRef.current?.pendingInputResponse
                const matchingSavedResponse =
                    savedResponse &&
                    savedResponse.runId === runId &&
                    savedResponse.requestId === inputRequest.requestId &&
                    savedResponse.contextVersion === inputRequest.contextVersion &&
                    savedResponse.schemaDigest === inputRequest.schemaDigest
                        ? savedResponse
                        : null
                runtimeOutputStartedRef.current.delete(runtimeExecutionKey(runId, handle.generation))
                persistPatch(expectedProjectId, {activeRun: nextCheckpoint, paused: false})
                flushAssistantDeltas()
                completeAssistantThinking(checkpoint.idempotencyKey)
                updateAssistant(checkpoint.idempotencyKey, {
                    runId,
                    content: '',
                    responseMode,
                    inputRequest,
                    pendingInputResponse: matchingSavedResponse,
                    partialOutputTrusted: nextCheckpoint.partialOutputTrusted === true,
                    status: 'complete'
                })
                setCanStop(true)
                setStatusText(translate('components.supporting.hooks.use.story.script.agent.0cb915bd'))
                return true
            }
            persistPatch(expectedProjectId, {activeRun: nextCheckpoint, paused: false})
            if (!runtimeOutputStartedRef.current.has(runtimeExecutionKey(runId, handle.generation))) {
                advanceAssistantThinking(
                    checkpoint.idempotencyKey,
                    handle.stage,
                    null,
                    null,
                    `snapshot-${handle.generation ?? 0}`
                )
            }
            updateAssistant(checkpoint.idempotencyKey, {
                runId,
                responseMode,
                inputRequest: undefined,
                partialOutputTrusted: nextCheckpoint.partialOutputTrusted === true,
                status: 'streaming'
            })
            setCanStop(true)
            setStatusText(runtimeStageText(handle.stage))
            return false
        },
        [
            advanceAssistantThinking,
            bindRunId,
            completeAssistantThinking,
            finalizeRuntimeRunOnce,
            flushAssistantDeltas,
            isCurrentProject,
            persistPatch,
            updateAssistant,
            translate
        ]
    )

    const watchRuntimeRun = useCallback(
        async (
            expectedProjectId: number,
            checkpoint: StoryScriptAgentRuntimeCheckpoint & {runId: number},
            signal: AbortSignal,
            recoverPersistedEvents = false
        ) => {
            checkpoint = {...checkpoint}
            let afterSeq = Math.max(0, Number(checkpoint.afterSeq) || 0)

            const noteSeq = (seq: number) => {
                if (!Number.isFinite(seq) || seq <= afterSeq) return false
                afterSeq = seq
                checkpoint.afterSeq = afterSeq
                return true
            }

            const resolveOutputMode = (
                artifactType: string | null | undefined
            ): UserSkillRuntimeResponseMode | null => {
                const artifact = String(artifactType || '').trim()
                if (artifact === 'SCREENPLAY_TEXT' || artifact === 'SCREENPLAY') return 'SCREENPLAY'
                if (artifact === 'REVIEW_REPORT') return 'DIAGNOSTIC'
                if (artifact === 'CREATIVE_REASONING') return null
                if (checkpoint.responseMode === 'SCREENPLAY') return 'SCREENPLAY'
                if (checkpoint.responseMode === 'DIAGNOSTIC') return 'DIAGNOSTIC'
                return null
            }

            const applyOutputDelta = (delta: UserSkillRuntimeOutputDelta, seq: number) => {
                if (!isCurrentProject(expectedProjectId) || !noteSeq(seq)) return
                const nextMode = resolveOutputMode(delta.artifactType)
                if (!nextMode || (nextMode === 'DIAGNOSTIC' && checkpoint.responseMode === 'SCREENPLAY')) return
                const assistantId = `assistant-${checkpoint.idempotencyKey}`
                const stepExecutionId = String(delta.stepExecutionId || '').trim()
                const firstSeenForStep = Boolean(
                    stepExecutionId && runtimeDeltaStepRef.current.get(assistantId) !== stepExecutionId
                )
                if (firstSeenForStep || checkpoint.responseMode !== nextMode) {
                    checkpoint = {
                        ...checkpoint,
                        responseMode: nextMode,
                        partialOutputTrusted: firstSeenForStep ? delta.reset === true : checkpoint.partialOutputTrusted,
                        runId: checkpoint.runId
                    }
                    persistPatch(expectedProjectId, {activeRun: checkpoint})
                    updateAssistant(checkpoint.idempotencyKey, {
                        responseMode: nextMode,
                        partialOutputTrusted: checkpoint.partialOutputTrusted
                    })
                }
                runtimeOutputStartedRef.current.add(runtimeExecutionKey(checkpoint.runId, checkpoint.generation))
                completeAssistantThinking(checkpoint.idempotencyKey)
                queueAssistantDelta(checkpoint.idempotencyKey, delta)
            }

            const applyReasoningDelta = (delta: UserSkillRuntimeOutputDelta, seq: number) => {
                if (!isCurrentProject(expectedProjectId) || !noteSeq(seq)) return
                if (String(delta.artifactType || '').trim() !== 'CREATIVE_REASONING') return
                setStatusText(translate('components.supporting.hooks.use.story.script.agent.021eb8ae'))
                queueAssistantReasoningDelta(checkpoint.idempotencyKey, delta)
            }

            while (!signal.aborted && isCurrentProject(expectedProjectId)) {
                const applyMilestone = (event: Parameters<typeof runtimeMilestonePresentation>[0]) => {
                    if (!isCurrentProject(expectedProjectId) || event.seq <= afterSeq) return false
                    afterSeq = event.seq
                    checkpoint.afterSeq = afterSeq
                    if (event.eventType === 'reasoning_delta') {
                        const delta = parseUserSkillRuntimeOutputDelta({
                            payloadJson: event.payloadJson
                        })
                        if (delta) {
                            if (String(delta.artifactType || '').trim() === 'CREATIVE_REASONING') {
                                setStatusText(translate('components.supporting.hooks.use.story.script.agent.021eb8ae'))
                                queueAssistantReasoningDelta(checkpoint.idempotencyKey, delta)
                            }
                        }
                        return false
                    }
                    if (event.eventType === 'output_delta') {
                        const delta = parseUserSkillRuntimeOutputDelta({
                            payloadJson: event.payloadJson
                        })
                        if (delta) {
                            const nextMode = resolveOutputMode(delta.artifactType)
                            if (nextMode && !(nextMode === 'DIAGNOSTIC' && checkpoint.responseMode === 'SCREENPLAY')) {
                                const assistantId = `assistant-${checkpoint.idempotencyKey}`
                                const stepExecutionId = String(delta.stepExecutionId || '').trim()
                                const firstSeenForStep = Boolean(
                                    stepExecutionId && runtimeDeltaStepRef.current.get(assistantId) !== stepExecutionId
                                )
                                if (firstSeenForStep || checkpoint.responseMode !== nextMode) {
                                    checkpoint = {
                                        ...checkpoint,
                                        responseMode: nextMode,
                                        partialOutputTrusted: firstSeenForStep
                                            ? delta.reset === true
                                            : checkpoint.partialOutputTrusted,
                                        runId: checkpoint.runId
                                    }
                                    persistPatch(expectedProjectId, {activeRun: checkpoint})
                                    updateAssistant(checkpoint.idempotencyKey, {
                                        responseMode: nextMode,
                                        partialOutputTrusted: checkpoint.partialOutputTrusted
                                    })
                                }
                                runtimeOutputStartedRef.current.add(
                                    runtimeExecutionKey(checkpoint.runId, checkpoint.generation)
                                )
                                completeAssistantThinking(checkpoint.idempotencyKey)
                                queueAssistantDelta(checkpoint.idempotencyKey, delta)
                            }
                        }
                        return false
                    }
                    if (event.eventType === 'stage' || event.eventType === 'progress') {
                        const {stage, message} = runtimeMilestonePresentation(event)
                        setStatusText(runtimeStageText(stage, message))
                        if (
                            !runtimeOutputStartedRef.current.has(
                                runtimeExecutionKey(checkpoint.runId, checkpoint.generation)
                            )
                        ) {
                            advanceAssistantThinking(
                                checkpoint.idempotencyKey,
                                stage,
                                message,
                                event.createTime,
                                event.stepId ?? event.mediaTaskId ?? event.seq
                            )
                        }
                    }
                    return event.eventType === 'input_required' || event.eventType === 'terminal'
                }

                if (recoverPersistedEvents) {
                    const recovered = await recoverUserSkillRuntimeMilestones({
                        runId: checkpoint.runId,
                        afterSeq,
                        onMilestone: applyMilestone
                    })
                    afterSeq = recovered.afterSeq
                    checkpoint = {
                        ...checkpoint,
                        afterSeq,
                        generation: recovered.run.generation,
                        runId: checkpoint.runId
                    }
                    persistPatch(expectedProjectId, {activeRun: {...checkpoint}})
                    if (await consumeRuntimeHandle(expectedProjectId, checkpoint, recovered.run)) return
                    recoverPersistedEvents = false
                }

                let terminalMilestone = false
                let terminalSnapshot: UserSkillRuntimeRunHandle | null = null
                const connection = new AbortController()
                const abortConnection = () => connection.abort()
                signal.addEventListener('abort', abortConnection, {once: true})
                try {
                    await streamUserSkillRuntimeEvents({
                        runId: checkpoint.runId,
                        afterSeq,
                        signal: connection.signal,
                        onMilestone: (event) => {
                            if (applyMilestone(event)) {
                                terminalMilestone = true
                                connection.abort()
                            }
                        },
                        onReasoningDelta: applyReasoningDelta,
                        onOutputDelta: applyOutputDelta,
                        onSnapshot: (snapshot) => {
                            if (isRuntimeTerminalStatus(snapshot.status)) {
                                terminalSnapshot = snapshot
                                terminalMilestone = true
                                connection.abort()
                            }
                        },
                        onReconnectRequired: () => {
                            recoverPersistedEvents = true
                            connection.abort()
                        }
                    })
                } catch (error) {
                    if (!terminalMilestone && !isAbortError(error)) {
                        setStatusText(translate('components.supporting.hooks.use.story.script.agent.1d80fa3a'))
                    }
                } finally {
                    signal.removeEventListener('abort', abortConnection)
                }
                if (!terminalMilestone) {
                    checkpoint = {
                        ...markPartialOutputUntrusted(expectedProjectId, checkpoint),
                        runId: checkpoint.runId
                    }
                }
                checkpoint.afterSeq = afterSeq
                persistPatch(expectedProjectId, {activeRun: {...checkpoint}})
                if (signal.aborted) throw new DOMException('Aborted', 'AbortError')
                const handle = terminalSnapshot ?? (await readRuntimeRunDetailOnce(checkpoint.runId))
                if (signal.aborted) throw new DOMException('Aborted', 'AbortError')
                checkpoint.generation = handle.generation
                if (await consumeRuntimeHandle(expectedProjectId, checkpoint, handle)) return
                await waitForNextPoll(signal)
            }
        },
        [
            advanceAssistantThinking,
            completeAssistantThinking,
            consumeRuntimeHandle,
            isCurrentProject,
            markPartialOutputUntrusted,
            persistPatch,
            queueAssistantDelta,
            queueAssistantReasoningDelta,
            readRuntimeRunDetailOnce,
            updateAssistant,
            translate
        ]
    )

    const executeRuntimeRun = useCallback(
        async (input: {
            expectedProjectId: number
            prompt: string
            skill: UserSkillDefinition
            checkpoint?: StoryScriptAgentRuntimeCheckpoint | null
            references?: EditorTextSelection[]
            modelCode?: string
        }) => {
            const {expectedProjectId, skill} = input
            const rawPrompt = input.prompt.trim()
            if (!rawPrompt || sendingRef.current || !isCurrentProject(expectedProjectId)) return
            if (rawPrompt.length > MAX_CHAT_PROMPT_CHARS) {
                setLastError(translate('components.supporting.hooks.use.story.script.agent.57ac2783'))
                return
            }

            const abortController = new AbortController()
            activeAbortRef.current?.abort()
            activeAbortRef.current = abortController
            sendingRef.current = true
            setSending(true)
            setPaused(false)
            setCanRetry(true)
            setLastError('')
            setStatusText(
                input.checkpoint?.runId
                    ? translate('components.supporting.hooks.use.story.script.agent.62d231a3')
                    : translate('components.supporting.hooks.use.story.script.agent.d752aab9')
            )

            let checkpoint = input.checkpoint ?? null
            try {
                if (!checkpoint) {
                    const parsedPrompt = parseStoryScriptAgentPrompt(rawPrompt)
                    const references = normalizeStoryScriptAgentReferences(input.references ?? parsedPrompt.references)
                    const instruction = parsedPrompt.instruction.trim() || rawPrompt
                    const idempotencyKey = createUserSkillClientMessageId()
                    const parentRunId = Number(stateRef.current?.lastRunId)
                    const style = String(projectStyleRef.current || '')
                        .trim()
                        .slice(0, 2000)
                    const modelCode = resolveSkillRuntimeModelCode(skill, input.modelCode)
                    checkpoint = {
                        idempotencyKey,
                        invokeRequest: {
                            skillCode: skill.skillCode,
                            modelCode: modelCode || undefined,
                            idempotencyKey,
                            projectId: expectedProjectId,
                            episodeId: episodeId ?? 0,
                            parentRunId: Number.isFinite(parentRunId) && parentRunId > 0 ? parentRunId : undefined,
                            operation: 'AUTO',
                            qualityMode: 'AUTO',
                            prompt: instruction,
                            style: style || undefined,
                            language: locale,
                            references: references.map((reference) => ({
                                referenceType: 'TEXT' as const,
                                text: reference.text
                            }))
                        },
                        prompt: instruction,
                        references,
                        responseMode: isScreenplayRuntimeSkill(skill) ? 'SCREENPLAY' : 'CHAT',
                        runId: null,
                        generation: null,
                        afterSeq: 0,
                        waitingInput: false,
                        partialOutputTrusted: false
                    }
                    const current = stateRef.current
                    const next: StoryScriptAgentProjectState = current
                        ? {
                              ...current,
                              skill,
                              modelCode: modelCode || undefined,
                              pendingPrompt: undefined,
                              activeRun: checkpoint,
                              paused: false,
                              updatedAt: Date.now()
                          }
                        : {
                              version: 3,
                              projectId: expectedProjectId,
                              episodeId: episodeId ?? 0,
                              skill,
                              modelCode: modelCode || undefined,
                              autoOpen: false,
                              activeRun: checkpoint,
                              paused: false,
                              updatedAt: Date.now()
                          }
                    writeStoryScriptAgentState(next)
                    stateRef.current = next
                    setCanStop(true)
                    setMessages((currentMessages) => [
                        ...currentMessages,
                        ...checkpointMessages(checkpoint as StoryScriptAgentRuntimeCheckpoint)
                    ])
                } else {
                    setMessages((current) => (current.length ? current : checkpointMessages(checkpoint!)))
                    persistPatch(expectedProjectId, {activeRun: checkpoint, paused: false})
                }

                if (checkpoint.runId) {
                    await watchRuntimeRun(
                        expectedProjectId,
                        {...checkpoint, runId: checkpoint.runId},
                        abortController.signal,
                        true
                    )
                    return
                }

                const handle = await userSkillRuntimeInvoke(checkpoint.invokeRequest)
                if (abortController.signal.aborted) throw new DOMException('Aborted', 'AbortError')
                checkpoint = {
                    ...checkpoint,
                    runId: Number(handle.runId),
                    generation: handle.generation
                }
                persistPatch(expectedProjectId, {activeRun: checkpoint, pendingPrompt: undefined, paused: false})
                if (await consumeRuntimeHandle(expectedProjectId, checkpoint, handle)) return
                await watchRuntimeRun(
                    expectedProjectId,
                    {...checkpoint, runId: Number(handle.runId)},
                    abortController.signal
                )
            } catch (error: unknown) {
                if (isAbortError(error) || !isCurrentProject(expectedProjectId)) return
                const errorMessage = runtimeErrorMessage(
                    error,
                    translate('components.supporting.hooks.use.story.script.agent.0f6c1bff')
                )
                const rejectedBeforeRun = Boolean(
                    checkpoint && !checkpoint.runId && isDefinitiveRuntimeBusinessRejection(error)
                )
                flushAssistantDeltas()
                if (checkpoint) {
                    completeAssistantThinking(checkpoint.idempotencyKey)
                    if (!checkpoint.runId) {
                        checkpoint = {...checkpoint, partialOutputTrusted: false}
                    }
                    persistPatch(expectedProjectId, {
                        activeRun: rejectedBeforeRun ? null : {...checkpoint},
                        pendingPrompt: undefined,
                        paused: false
                    })
                    updateAssistant(checkpoint.idempotencyKey, {
                        status: 'error',
                        partialOutputTrusted: checkpoint.partialOutputTrusted === true
                    })
                    setCanStop(!rejectedBeforeRun)
                }
                setCanRetry(!rejectedBeforeRun && Boolean(checkpoint || stateRef.current?.pendingPrompt))
                setLastError(errorMessage)
                setStatusText(
                    rejectedBeforeRun
                        ? translate('components.supporting.hooks.use.story.script.agent.84c88b11')
                        : translate('components.supporting.hooks.use.story.script.agent.d182e458')
                )
                if (rejectedBeforeRun) {
                    void loadSkills(true)
                }
            } finally {
                if (isCurrentProject(expectedProjectId) && activeAbortRef.current === abortController) {
                    sendingRef.current = false
                    setSending(false)
                    activeAbortRef.current = null
                }
            }
        },
        [
            completeAssistantThinking,
            consumeRuntimeHandle,
            episodeId,
            isCurrentProject,
            flushAssistantDeltas,
            loadSkills,
            locale,
            persistPatch,
            updateAssistant,
            watchRuntimeRun,
            translate
        ]
    )

    useEffect(() => {
        scopeProjectRef.current = projectId
        scopeEpisodeRef.current = episodeId
        activeAbortRef.current?.abort()
        activeAbortRef.current = null
        if (runtimeDeltaFrameRef.current != null) {
            window.cancelAnimationFrame(runtimeDeltaFrameRef.current)
            runtimeDeltaFrameRef.current = null
        }
        if (runtimeReasoningFrameRef.current != null) {
            window.cancelAnimationFrame(runtimeReasoningFrameRef.current)
            runtimeReasoningFrameRef.current = null
        }
        runtimeDeltaBufferRef.current.clear()
        runtimeDeltaStepRef.current.clear()
        runtimeReasoningBufferRef.current.clear()
        runtimeReasoningStepRef.current.clear()
        runtimeOutputStartedRef.current.clear()
        historyGenerationRef.current += 1
        historyBeforeRunIdRef.current = null
        sendingRef.current = false
        stoppingRef.current = false
        stopOperationRef.current = null
        setMessages([])
        setMessagesLoading(Boolean(enabled && projectId && projectId > 0 && episodeId != null && episodeId >= 0))
        setOlderMessagesLoading(false)
        setHasOlderMessages(false)
        setLastError('')
        setSending(false)
        setPaused(false)
        setResumePending(false)
        setStopping(false)
        setCanStop(false)
        setStatusText(translate('components.supporting.hooks.use.story.script.agent.ae9e595d'))

        if (!enabled || !projectId || projectId <= 0 || episodeId == null || episodeId < 0) {
            stateRef.current = null
            setCanRetry(false)
            setOpen(false)
            setSkills(skillCatalogRef.current)
            const firstSkill = skillCatalogRef.current[0]
            setSelectedSkillCode(String(firstSkill?.skillCode || ''))
            setSelectedModelCode(resolveSkillRuntimeModelCode(firstSkill))
            return undefined
        }

        const expectedProjectId = projectId
        const expectedEpisodeId = episodeId
        let stored = readStoryScriptAgentState(expectedProjectId, expectedEpisodeId)
        if (stored?.activeRun) {
            stored = {
                ...stored,
                activeRun: {...stored.activeRun, partialOutputTrusted: false},
                updatedAt: Date.now()
            }
            writeStoryScriptAgentState(stored)
        }
        let disposed = false
        let consumeAutoOpenFrame = 0
        stateRef.current = stored
        setCanRetry(Boolean(stored?.activeRun || stored?.pendingPrompt))
        setCanStop(Boolean(stored?.activeRun))
        setPaused(Boolean(stored?.paused && stored.activeRun))
        setOpen(Boolean(stored?.autoOpen || stored?.activeRun || stored?.pendingPrompt))
        const availableSkills = mergeRuntimeSkills(skillCatalogRef.current, stored)
        setSkills(availableSkills)
        const selectedSkill =
            availableSkills.find((item) => item.skillCode === stored?.skill.skillCode) ?? availableSkills[0]
        setSelectedSkillCode(String(selectedSkill?.skillCode || ''))
        setSelectedModelCode(
            String(stored?.activeRun?.invokeRequest.modelCode || '').trim() ||
                resolveSkillRuntimeModelCode(selectedSkill, stored?.modelCode)
        )
        if (stored?.activeRun) setMessages(checkpointMessages(stored.activeRun))
        if (stored?.paused && stored.activeRun)
            setStatusText(translate('components.supporting.hooks.use.story.script.agent.e2dfa588'))
        if (stored?.autoOpen) {
            consumeAutoOpenFrame = window.requestAnimationFrame(() => {
                if (!disposed && isCurrentProject(expectedProjectId)) {
                    persistPatch(expectedProjectId, {autoOpen: false})
                }
            })
        }

        const resumablePrompt = stored?.activeRun?.prompt || stored?.pendingPrompt
        if (resumablePrompt && stored?.skill && !stored.paused) {
            void executeRuntimeRun({
                expectedProjectId,
                prompt: resumablePrompt,
                skill: stored.skill,
                checkpoint: stored.activeRun
            })
        }

        return () => {
            disposed = true
            if (consumeAutoOpenFrame) window.cancelAnimationFrame(consumeAutoOpenFrame)
            activeAbortRef.current?.abort()
        }
    }, [enabled, episodeId, executeRuntimeRun, isCurrentProject, persistPatch, projectId])

    useEffect(() => {
        if (!enabled || !projectId || projectId <= 0 || episodeId == null || episodeId < 0 || !selectedSkillCode) {
            setMessagesLoading(false)
            return undefined
        }
        const expectedProjectId = projectId
        const expectedEpisodeId = episodeId
        const expectedSkillCode = selectedSkillCode
        const generation = historyGenerationRef.current + 1
        historyGenerationRef.current = generation
        setMessagesLoading(true)
        setHasOlderMessages(false)
        historyBeforeRunIdRef.current = null
        void userSkillRuntimeRunHistory({
            projectId: expectedProjectId,
            episodeId: expectedEpisodeId,
            skillCode: expectedSkillCode,
            pageSize: HISTORY_PAGE_SIZE
        })
            .then((page) => {
                if (historyGenerationRef.current !== generation || !isCurrentProject(expectedProjectId)) return
                const historyMessages = page.data.flatMap(historyRunMessages)
                setMessages((current) => mergeHydratedMessages(historyMessages, current))
                const runIds = page.data.map((run) => Number(run.runId)).filter((runId) => runId > 0)
                historyBeforeRunIdRef.current = runIds.length ? Math.min(...runIds) : null
                setHasOlderMessages(page.hasMore)
                const latestRunId = runIds.at(-1)
                if (latestRunId) rememberLatestHistoryRun(expectedProjectId, expectedSkillCode, latestRunId)
            })
            .catch((error: unknown) => {
                if (historyGenerationRef.current !== generation || !isCurrentProject(expectedProjectId)) return
                setLastError(
                    runtimeErrorMessage(error, translate('components.supporting.hooks.use.story.script.agent.731c4c15'))
                )
            })
            .finally(() => {
                if (historyGenerationRef.current === generation && isCurrentProject(expectedProjectId)) {
                    setMessagesLoading(false)
                }
            })
        return () => {
            if (historyGenerationRef.current === generation) historyGenerationRef.current += 1
        }
    }, [enabled, episodeId, isCurrentProject, projectId, rememberLatestHistoryRun, selectedSkillCode])

    const loadOlderMessages = useCallback(async () => {
        const expectedProjectId = projectId
        const expectedEpisodeId = episodeId
        const expectedSkillCode = selectedSkillCode
        const beforeRunId = historyBeforeRunIdRef.current
        if (
            !expectedProjectId ||
            expectedEpisodeId == null ||
            !expectedSkillCode ||
            !beforeRunId ||
            olderMessagesLoading ||
            !hasOlderMessages
        )
            return
        const generation = historyGenerationRef.current
        setOlderMessagesLoading(true)
        try {
            const page = await userSkillRuntimeRunHistory({
                projectId: expectedProjectId,
                episodeId: expectedEpisodeId,
                skillCode: expectedSkillCode,
                beforeRunId,
                pageSize: HISTORY_PAGE_SIZE
            })
            if (historyGenerationRef.current !== generation || !isCurrentProject(expectedProjectId)) return
            const historyMessages = page.data.flatMap(historyRunMessages)
            setMessages((current) => mergeHydratedMessages(historyMessages, current))
            const runIds = page.data.map((run) => Number(run.runId)).filter((runId) => runId > 0)
            if (runIds.length) historyBeforeRunIdRef.current = Math.min(...runIds)
            setHasOlderMessages(page.hasMore)
        } catch (error: unknown) {
            if (historyGenerationRef.current === generation && isCurrentProject(expectedProjectId)) {
                setLastError(
                    runtimeErrorMessage(error, translate('components.supporting.hooks.use.story.script.agent.387ee3c3'))
                )
            }
        } finally {
            if (historyGenerationRef.current === generation && isCurrentProject(expectedProjectId)) {
                setOlderMessagesLoading(false)
            }
        }
    }, [episodeId, hasOlderMessages, isCurrentProject, olderMessagesLoading, projectId, selectedSkillCode, translate])

    const selectSkill = useCallback(
        (skillCode: string) => {
            if (sendingRef.current || !projectId || skillCode === selectedSkillCode) return
            if (stateRef.current?.activeRun) {
                setLastError(translate('components.supporting.hooks.use.story.script.agent.cd4e4a14'))
                return
            }
            const skill =
                skillCatalogRef.current.find((item) => item.skillCode === skillCode) ??
                skills.find((item) => item.skillCode === skillCode)
            if (!skill) return
            const modelCode = resolveSkillRuntimeModelCode(skill)
            setSelectedSkillCode(skillCode)
            setSelectedModelCode(modelCode)
            setMessages([])
            const next: StoryScriptAgentProjectState = {
                version: 3,
                projectId,
                episodeId: episodeId ?? 0,
                skill,
                modelCode: modelCode || undefined,
                autoOpen: false,
                activeRun: null,
                pendingInputResponse: null,
                paused: false,
                updatedAt: Date.now()
            }
            writeStoryScriptAgentState(next)
            stateRef.current = next
            setCanRetry(false)
            setCanStop(false)
            setStatusText(translate('components.supporting.hooks.use.story.script.agent.b71c2e4b'))
        },
        [episodeId, projectId, selectedSkillCode, skills, translate]
    )

    const selectModel = useCallback(
        (modelCode: string) => {
            if (sendingRef.current || !projectId || modelCode === selectedModelCode) return
            if (stateRef.current?.activeRun) {
                setLastError(translate('components.supporting.hooks.use.story.script.agent.cd4e4a14'))
                return
            }
            const skill = skills.find((item) => item.skillCode === selectedSkillCode)
            const resolvedModelCode = resolveSkillRuntimeModelCode(skill, modelCode)
            if (!skill || !resolvedModelCode || resolvedModelCode !== modelCode) return
            setSelectedModelCode(resolvedModelCode)
            const current = stateRef.current
            const next: StoryScriptAgentProjectState = current
                ? {...current, skill, modelCode: resolvedModelCode, updatedAt: Date.now()}
                : {
                      version: 3,
                      projectId,
                      episodeId: episodeId ?? 0,
                      skill,
                      modelCode: resolvedModelCode,
                      autoOpen: false,
                      activeRun: null,
                      pendingInputResponse: null,
                      paused: false,
                      updatedAt: Date.now()
                  }
            writeStoryScriptAgentState(next)
            stateRef.current = next
            setLastError('')
            setStatusText(
                translate('components.supporting.hooks.use.story.script.agent.b5c54b65', {
                    p0: (skill.models?.find((model) => model.modelCode === modelCode)?.modelName || modelCode) ?? ''
                })
            )
        },
        [episodeId, projectId, selectedModelCode, selectedSkillCode, skills, translate]
    )

    const selectMatchingSkill = useCallback(
        async (hint: string) => {
            await loadSkills()
            const skillCode = resolveFlowShortcutSkillCode(skillCatalogRef.current, hint)
            if (!skillCode) return
            selectSkill(skillCode)
        },
        [loadSkills, selectSkill]
    )

    const send = useCallback(
        (prompt: string, references?: EditorTextSelection[]) => {
            if (!projectId || episodeId == null || sendingRef.current) return false
            if (stateRef.current?.activeRun) {
                setLastError(translate('components.supporting.hooks.use.story.script.agent.6ef9504a'))
                return false
            }
            const skill = skills.find((item) => item.skillCode === selectedSkillCode)
            if (!skill) {
                setLastError(translate('components.supporting.hooks.use.story.script.agent.8d8a5657'))
                return false
            }
            const modelCode = resolveSkillRuntimeModelCode(skill, selectedModelCode)
            if (!modelCode) {
                setLastError(translate('components.supporting.hooks.use.story.script.agent.b8e57e70'))
                return false
            }
            const normalizedReferences = normalizeStoryScriptAgentReferences(references)
            if (normalizedReferences.length > MAX_RUNTIME_REFERENCES) {
                setLastError(
                    translate('components.supporting.hooks.use.story.script.agent.3b4c9056', {
                        p0: MAX_RUNTIME_REFERENCES ?? ''
                    })
                )
                return false
            }
            if (normalizedReferences.some((reference) => reference.text.length > MAX_RUNTIME_REFERENCE_CHARS)) {
                setLastError(
                    translate('components.supporting.hooks.use.story.script.agent.a5f9db77', {
                        p0: MAX_RUNTIME_REFERENCE_CHARS.toLocaleString(locale) ?? ''
                    })
                )
                return false
            }
            const referenceChars = normalizedReferences.reduce((total, reference) => total + reference.text.length, 0)
            if (referenceChars > MAX_RUNTIME_REFERENCE_TOTAL_CHARS) {
                setLastError(
                    translate('components.supporting.hooks.use.story.script.agent.d840bd2f', {
                        p0: MAX_RUNTIME_REFERENCE_TOTAL_CHARS.toLocaleString(locale) ?? ''
                    })
                )
                return false
            }
            const requestPrompt = buildStoryScriptAgentPrompt(prompt, normalizedReferences)
            if (requestPrompt.length > MAX_CHAT_PROMPT_CHARS) {
                setLastError(translate('components.supporting.hooks.use.story.script.agent.bdb18abc'))
                return false
            }
            const current = stateRef.current
            const pendingState: StoryScriptAgentProjectState = current
                ? {
                      ...current,
                      skill,
                      modelCode,
                      pendingPrompt: requestPrompt,
                      activeRun: null,
                      pendingInputResponse: null,
                      paused: false,
                      updatedAt: Date.now()
                  }
                : {
                      version: 3,
                      projectId,
                      episodeId,
                      skill,
                      modelCode,
                      autoOpen: false,
                      pendingPrompt: requestPrompt,
                      activeRun: null,
                      pendingInputResponse: null,
                      paused: false,
                      updatedAt: Date.now()
                  }
            writeStoryScriptAgentState(pendingState)
            stateRef.current = pendingState
            setCanRetry(true)
            void executeRuntimeRun({
                expectedProjectId: projectId,
                prompt: requestPrompt,
                skill,
                modelCode,
                references: normalizedReferences
            })
            return true
        },
        [episodeId, executeRuntimeRun, locale, projectId, selectedModelCode, selectedSkillCode, skills, translate]
    )

    const submitInputRequest = useCallback(
        async (inputRequest: UserSkillInputRequest, answers: UserSkillInputAnswer[]): Promise<boolean> => {
            const expectedProjectId = projectId
            const checkpoint = stateRef.current?.activeRun
            const runId = Number(checkpoint?.runId)
            if (
                !expectedProjectId ||
                sendingRef.current ||
                stoppingRef.current ||
                !checkpoint ||
                !checkpoint.waitingInput ||
                runId !== Number(inputRequest.runId)
            )
                return false

            const existing = stateRef.current?.pendingInputResponse
            const existingMatchesBundle = Boolean(
                existing &&
                existing.runId === runId &&
                existing.requestId === inputRequest.requestId &&
                existing.contextVersion === inputRequest.contextVersion &&
                existing.schemaDigest === inputRequest.schemaDigest
            )
            const answersMatch = existingMatchesBundle && JSON.stringify(existing?.answers) === JSON.stringify(answers)
            if (existingMatchesBundle && !answersMatch) {
                setLastError(translate('components.supporting.hooks.use.story.script.agent.1b28ad91'))
                setStatusText(translate('components.supporting.hooks.use.story.script.agent.987f5ebc'))
                return false
            }
            const response: UserSkillInputResponseRequest =
                answersMatch && existing
                    ? existing
                    : {
                          runId,
                          requestId: inputRequest.requestId,
                          responseKey: createUserSkillClientMessageId(),
                          contextVersion: inputRequest.contextVersion,
                          schemaDigest: inputRequest.schemaDigest,
                          answers
                      }
            persistPatch(expectedProjectId, {pendingInputResponse: response})
            updateAssistant(checkpoint.idempotencyKey, {pendingInputResponse: response})
            runtimeOutputStartedRef.current.delete(runtimeExecutionKey(runId, checkpoint.generation))
            const abortController = new AbortController()
            activeAbortRef.current?.abort()
            activeAbortRef.current = abortController
            sendingRef.current = true
            setSending(true)
            setLastError('')
            setStatusText(translate('components.supporting.hooks.use.story.script.agent.68333991'))
            try {
                let handle: UserSkillRuntimeRunHandle
                try {
                    handle = await userSkillRuntimeRespondInput(response)
                } catch (error) {
                    const snapshot = await readRuntimeRunDetailOnce(runId)
                    if (abortController.signal.aborted) throw new DOMException('Aborted', 'AbortError')
                    if (snapshot.status === 'NEEDS_INPUT') {
                        const nextInput = normalizeUserSkillInputRequest(snapshot.requiredInput, runId)
                        if (nextInput && !sameInputRequestBundle(inputRequest, nextInput)) {
                            persistPatch(expectedProjectId, {pendingInputResponse: null})
                            updateAssistant(checkpoint.idempotencyKey, {pendingInputResponse: null})
                            await consumeRuntimeHandle(expectedProjectId, checkpoint, snapshot)
                            return true
                        }
                        if (isDefinitiveRuntimeBusinessRejection(error)) {
                            persistPatch(expectedProjectId, {pendingInputResponse: null})
                            updateAssistant(checkpoint.idempotencyKey, {pendingInputResponse: null})
                        }
                        throw error
                    }
                    handle = snapshot
                }
                if (abortController.signal.aborted) throw new DOMException('Aborted', 'AbortError')
                persistPatch(expectedProjectId, {pendingInputResponse: null})
                updateAssistant(checkpoint.idempotencyKey, {pendingInputResponse: null})
                if (await consumeRuntimeHandle(expectedProjectId, checkpoint, handle)) return true
                await watchRuntimeRun(
                    expectedProjectId,
                    {
                        ...checkpoint,
                        runId,
                        generation: handle.generation,
                        waitingInput: false
                    },
                    abortController.signal
                )
                return true
            } catch (error: unknown) {
                if (isAbortError(error) || !isCurrentProject(expectedProjectId)) return false
                markPartialOutputUntrusted(expectedProjectId, checkpoint)
                setLastError(
                    runtimeErrorMessage(error, translate('components.supporting.hooks.use.story.script.agent.983ad6a5'))
                )
                setStatusText(translate('components.supporting.hooks.use.story.script.agent.29ef14fc'))
                return false
            } finally {
                if (isCurrentProject(expectedProjectId) && activeAbortRef.current === abortController) {
                    sendingRef.current = false
                    setSending(false)
                    activeAbortRef.current = null
                }
            }
        },
        [
            consumeRuntimeHandle,
            isCurrentProject,
            markPartialOutputUntrusted,
            persistPatch,
            projectId,
            readRuntimeRunDetailOnce,
            updateAssistant,
            watchRuntimeRun,
            translate
        ]
    )

    const retry = useCallback(() => {
        if (!projectId || sendingRef.current) return
        const state = stateRef.current
        const checkpoint = state?.activeRun
        const skill = state?.skill
        const prompt = checkpoint?.prompt || state?.pendingPrompt
        if (!prompt || !skill) return
        const retryCheckpoint = checkpoint ? markPartialOutputUntrusted(projectId, checkpoint) : checkpoint
        void executeRuntimeRun({
            expectedProjectId: projectId,
            prompt,
            skill,
            modelCode: state?.modelCode,
            checkpoint: retryCheckpoint
        })
    }, [executeRuntimeRun, markPartialOutputUntrusted, projectId])

    const pauseReceiving = useCallback(() => {
        if (!projectId || !sendingRef.current) return
        const checkpoint = stateRef.current?.activeRun
        if (!checkpoint) return
        const nextCheckpoint = {...checkpoint, partialOutputTrusted: false}
        persistPatch(projectId, {activeRun: nextCheckpoint, paused: true})
        updateAssistant(nextCheckpoint.idempotencyKey, {partialOutputTrusted: false})
        setResumePending(false)
        setPaused(true)
        setStatusText(translate('components.supporting.hooks.use.story.script.agent.caf86948'))
        activeAbortRef.current?.abort()
    }, [persistPatch, projectId, updateAssistant, translate])

    const resumeReceiving = useCallback(() => {
        if (!projectId) return
        const checkpoint = stateRef.current?.activeRun
        const skill = stateRef.current?.skill
        if (!checkpoint || !skill) return
        const nextCheckpoint = {...checkpoint, partialOutputTrusted: false}
        persistPatch(projectId, {activeRun: nextCheckpoint, paused: false})
        updateAssistant(nextCheckpoint.idempotencyKey, {partialOutputTrusted: false})
        setPaused(false)
        if (sendingRef.current) {
            setResumePending(true)
            setStatusText(translate('components.supporting.hooks.use.story.script.agent.4f5dd238'))
            return
        }
        setResumePending(false)
        void executeRuntimeRun({
            expectedProjectId: projectId,
            prompt: nextCheckpoint.prompt,
            skill,
            checkpoint: nextCheckpoint
        })
    }, [executeRuntimeRun, persistPatch, projectId, updateAssistant, translate])

    useEffect(() => {
        if (!resumePending || sending || stopping || sendingRef.current || !projectId) return
        const state = stateRef.current
        const checkpoint = state?.activeRun
        const skill = state?.skill
        setResumePending(false)
        if (!checkpoint || !skill || state?.paused) return
        void executeRuntimeRun({
            expectedProjectId: projectId,
            prompt: checkpoint.prompt,
            skill,
            checkpoint
        })
    }, [executeRuntimeRun, projectId, resumePending, sending, stopping])

    const stop = useCallback(async () => {
        const expectedProjectId = projectId
        const activeCheckpoint = stateRef.current?.activeRun
        if (!expectedProjectId || !activeCheckpoint || stoppingRef.current) return
        let checkpoint: StoryScriptAgentRuntimeCheckpoint = activeCheckpoint
        let runId = Number(checkpoint.runId)
        const operation = Symbol(`cancel-${checkpoint.idempotencyKey}`)
        const controllerAtStart = activeAbortRef.current
        stopOperationRef.current = operation
        stoppingRef.current = true
        setResumePending(false)
        setStopping(true)
        setStatusText(translate('components.supporting.hooks.use.story.script.agent.f21ba7ac'))
        try {
            if (!Number.isFinite(runId) || runId <= 0) {
                let handle: UserSkillRuntimeRunHandle
                try {
                    handle = await userSkillRuntimeInvoke(checkpoint.invokeRequest)
                } catch (firstError) {
                    if (!isDefinitiveRuntimeBusinessRejection(firstError)) throw firstError
                    try {
                        handle = await userSkillRuntimeInvoke(checkpoint.invokeRequest)
                    } catch (confirmationError) {
                        if (!isDefinitiveRuntimeBusinessRejection(confirmationError)) throw confirmationError
                        controllerAtStart?.abort()
                        flushAssistantDeltas()
                        completeAssistantThinking(checkpoint.idempotencyKey)
                        persistPatch(expectedProjectId, {
                            activeRun: null,
                            pendingInputResponse: null,
                            pendingPrompt: undefined,
                            paused: false
                        })
                        updateAssistant(checkpoint.idempotencyKey, {
                            content: '',
                            inputRequest: undefined,
                            partialOutputTrusted: false,
                            status: 'stopped'
                        })
                        setCanRetry(false)
                        setCanStop(false)
                        setPaused(false)
                        setLastError('')
                        setStatusText(translate('components.supporting.hooks.use.story.script.agent.3822746e'))
                        return
                    }
                }
                runId = Number(handle.runId)
                if (!Number.isFinite(runId) || runId <= 0)
                    throw new Error(translate('components.supporting.hooks.use.story.script.agent.d041d89f'))
                checkpoint = {
                    ...checkpoint,
                    runId,
                    generation: handle.generation,
                    waitingInput: handle.status === 'NEEDS_INPUT'
                }
                persistPatch(expectedProjectId, {activeRun: checkpoint, pendingPrompt: undefined, paused: false})
                bindRunId(checkpoint.idempotencyKey, runId)
                if (isRuntimeTerminalStatus(handle.status)) {
                    await consumeRuntimeHandle(expectedProjectId, checkpoint, handle)
                    return
                }
            }
            await userSkillRuntimeRunCancel(runId)
            controllerAtStart?.abort()
            const staleDetail = runtimeDetailInflightRef.current.get(runId)
            if (staleDetail) {
                try {
                    await staleDetail
                } catch {}
            }
            while (isCurrentProject(expectedProjectId) && stopOperationRef.current === operation) {
                runtimeDetailInflightRef.current.delete(runId)
                const handle = await readRuntimeRunDetailOnce(runId)
                if (!isCurrentProject(expectedProjectId) || stopOperationRef.current !== operation) return
                if (isRuntimeTerminalStatus(handle.status)) {
                    await consumeRuntimeHandle(expectedProjectId, checkpoint, handle)
                    break
                }
                await waitForNextPoll(new AbortController().signal)
            }
            if (!isCurrentProject(expectedProjectId) || stopOperationRef.current !== operation) return
            setLastError('')
        } catch (error) {
            if (!isCurrentProject(expectedProjectId) || stopOperationRef.current !== operation) return
            setCanStop(true)
            setLastError(
                runtimeErrorMessage(error, translate('components.supporting.hooks.use.story.script.agent.076293d0'))
            )
            setStatusText(translate('components.supporting.hooks.use.story.script.agent.076293d0'))
        } finally {
            if (stopOperationRef.current === operation) {
                stopOperationRef.current = null
                stoppingRef.current = false
                setStopping(false)
            }
        }
    }, [
        bindRunId,
        completeAssistantThinking,
        consumeRuntimeHandle,
        flushAssistantDeltas,
        isCurrentProject,
        persistPatch,
        projectId,
        readRuntimeRunDetailOnce,
        updateAssistant,
        translate
    ])

    return {
        open,
        setOpen,
        skills,
        selectedSkillCode,
        selectSkill,
        selectedModelCode,
        selectModel,
        selectMatchingSkill,
        skillsLoading,
        skillsError,
        loadSkills,
        messages,
        messagesLoading,
        hasOlderMessages,
        olderMessagesLoading,
        loadOlderMessages,
        sending,
        paused,
        stopping,
        statusText,
        lastError,
        send,
        submitInputRequest,
        pauseReceiving,
        resumeReceiving,
        retry,
        stop,
        canStop: !stopping && canStop,
        canRetry: canRetry && !sending && !paused
    }
}
