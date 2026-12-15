import {translate as translateGlobal} from '@/locales'
import {captureStreamFailure, diagnosticFetch} from '@/utils/error-diagnostics'
import {buildUserApiAuthHeaders, redirectToLogin, resolveClientApiUrl} from '@/utils/api'
import {claimTaskStreamConnectSlot} from '@/utils/task-stream-connect-guard'
import {
    advanceTaskEtaProgress,
    parseTaskSseProgressPayload,
    type TaskEtaProgress,
    type TaskSseProgressInput,
    withTaskSseDisplayTiming
} from '@/utils/task-sse-progress-text'
import {isBenignTaskSseDisconnectMessage} from '@/utils/task-sse-silent-disconnect'
import {scheduleUserBalanceRefresh} from '@/utils/user-balance-refresh'
import type {TaskPartialFailedData} from '@/utils/task-partial-failed'
import {parseTaskPartialFailedData} from '@/utils/task-partial-failed'
import {parseSseEventBlock} from '@/utils/sse-event-block'

const MAX_SSE_BUFFER_CHARS = 1024 * 1024

export type TaskProgressEventData = TaskSseProgressInput

export interface TaskErrorEventData {
    taskStatus?: string
    errorCode?: string
    errorType?: string
    errorSource?: string
    userMessage?: string
    rawMessage?: string
    needRecharge?: boolean
    rechargeOwner?: string
    retryable?: boolean
    billingStatus?: string
    refundStatus?: string
    errorMessage?: string
}

export type TaskStreamResult =
    | { type: 'complete'; data: unknown }
    | { type: 'partial_failed'; data: TaskPartialFailedData | null }
    | { type: 'error'; errorMessage: string; errorData?: TaskErrorEventData }
    | { type: 'cancelled'; message: string }

export interface TaskStreamHandle {
    done: Promise<TaskStreamResult>

    isConnected(): boolean

    isClosed(): boolean

    getLastProgress(): TaskProgressEventData | null

    subscribeProgress(cb: (p: TaskProgressEventData) => void): () => void

    close(): void
}

function safeParseJson(raw: string): unknown {
    try {
        return JSON.parse(raw)
    } catch {
        return raw
    }
}

export const parseTaskSseEventBlock = parseSseEventBlock

function resolveErrorFromPayload(dataRaw: string): {
    errorMessage: string
    errorData?: TaskErrorEventData
} {
    const rawData = String(dataRaw || '').trim()
    if (!rawData) return {errorMessage: 'Task SSE error'}
    const parsed = safeParseJson(rawData)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
        const o = parsed as Record<string, unknown>
        const errorData: TaskErrorEventData = {
            taskStatus: typeof o.taskStatus === 'string' ? o.taskStatus : undefined,
            errorCode: typeof o.errorCode === 'string' ? o.errorCode : undefined,
            errorType: typeof o.errorType === 'string' ? o.errorType : undefined,
            errorSource: typeof o.errorSource === 'string' ? o.errorSource : undefined,
            userMessage: typeof o.userMessage === 'string' ? o.userMessage : undefined,
            rawMessage: typeof o.rawMessage === 'string' ? o.rawMessage : undefined,
            needRecharge: typeof o.needRecharge === 'boolean' ? o.needRecharge : undefined,
            rechargeOwner: typeof o.rechargeOwner === 'string' ? o.rechargeOwner : undefined,
            retryable: typeof o.retryable === 'boolean' ? o.retryable : undefined,
            billingStatus: typeof o.billingStatus === 'string' ? o.billingStatus : undefined,
            refundStatus: typeof o.refundStatus === 'string' ? o.refundStatus : undefined,
            errorMessage: typeof o.errorMessage === 'string' ? o.errorMessage : undefined
        }
        const msg =
            errorData.userMessage ||
            errorData.errorMessage ||
            (typeof o.message === 'string' ? o.message : '') ||
            'Task SSE error'
        return {errorMessage: msg, errorData}
    }
    if (typeof parsed === 'string' && parsed) return {errorMessage: parsed}
    return {errorMessage: 'Task SSE error'}
}

function resolveCancelledMessage(dataRaw: string): string {
    const rawData = String(dataRaw || '').trim()
    if (!rawData) return translateGlobal('components.supporting.hooks.use.task.stream.44e60ec3')
    const parsed = safeParseJson(rawData)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
        const o = parsed as Record<string, unknown>
        if (typeof o.message === 'string' && o.message) return o.message
    }
    if (typeof parsed === 'string' && parsed) return parsed
    return translateGlobal('components.supporting.hooks.use.task.stream.44e60ec3')
}

export function createTaskStream(
    taskId: number,
    options?: { initialProgress?: TaskProgressEventData | null }
): TaskStreamHandle {
    let connected = false
    let closed = false
    let lastProgress: TaskProgressEventData | null = null
    const progressListeners = new Set<(p: TaskProgressEventData) => void>()
    let etaTicker: ReturnType<typeof setInterval> | null = null
    let etaAnchor: TaskEtaProgress | null = null

    let abortController: AbortController | null = null
    let streamResponse: Response | undefined
    let settled = false

    const setLastProgress = (p: TaskProgressEventData, fromEtaTicker = false) => {
        const nextProgress = !p.eta && lastProgress?.eta ? {...p, eta: lastProgress.eta} : p
        lastProgress = nextProgress
        const displayProgress = withTaskSseDisplayTiming(nextProgress)
        for (const cb of progressListeners) cb(displayProgress)
        if (!fromEtaTicker && p.eta) {
            etaAnchor = p.eta
        }
        const etaCompleted =
            nextProgress.eta?.phase === 'COMPLETED' || nextProgress.eta?.displayProgress === 100
        if (etaCompleted && etaTicker) {
            clearInterval(etaTicker)
            etaTicker = null
        } else if (!fromEtaTicker && p.eta && !etaTicker) {
            etaTicker = setInterval(() => {
                if (closed || !lastProgress?.eta || !etaAnchor) return
                const eta = advanceTaskEtaProgress(etaAnchor)
                if (!eta) return
                setLastProgress({...lastProgress, eta}, true)
            }, 15_000)
        }
    }

    if (typeof window !== 'undefined' && options?.initialProgress) {
        setLastProgress(options.initialProgress)
    }

    const close = () => {
        if (closed) return
        closed = true
        if (etaTicker) {
            clearInterval(etaTicker)
            etaTicker = null
        }
        try {
            abortController?.abort()
        } catch {
        } finally {
            abortController = null
        }
    }

    const done = new Promise<TaskStreamResult>((resolve, reject) => {
        if (typeof window === 'undefined') {
            reject(new Error('Task SSE only available on client'))
            return
        }

        const settleOnce = (fn: () => void) => {
            if (settled) return
            settled = true
            fn()
            close()
        }

        const applyProgressPayload = (raw: string, eventName: string) => {
            const parsed = parseTaskSseProgressPayload(raw, taskId)
            if (!parsed) return
            if (eventName === 'queued') {
                parsed.status = parsed.status || 'QUEUED'
            }
            setLastProgress(parsed)
        }

        const dispatchEvent = (eventName: string, dataRaw: string) => {
            const name = eventName || 'message'

            if (name === 'queued' || name === 'progress' || name === 'message') {
                if (dataRaw) applyProgressPayload(dataRaw, name)
                return
            }

            if (name === 'warning') {
                if (dataRaw) {
                    const parsed = parseTaskSseProgressPayload(dataRaw, taskId)
                    const msg = parsed?.message || ''
                    if (msg) {
                        setLastProgress({...(lastProgress || {}), message: msg, stepTitle: msg})
                    }
                }
                return
            }

            if (name === 'complete') {
                settleOnce(() => {
                    scheduleUserBalanceRefresh()
                    resolve({type: 'complete', data: safeParseJson(dataRaw)})
                })
                return
            }

            if (name === 'partial_failed') {
                captureStreamFailure(streamResponse, {event: name, data: dataRaw})
                settleOnce(() => {
                    scheduleUserBalanceRefresh()
                    resolve({
                        type: 'partial_failed',
                        data: parseTaskPartialFailedData(safeParseJson(dataRaw))
                    })
                })
                return
            }

            if (name === 'error') {
                const {errorMessage, errorData} = resolveErrorFromPayload(dataRaw)
                if (!isBenignTaskSseDisconnectMessage(errorMessage)) {
                    captureStreamFailure(streamResponse, {event: name, data: dataRaw})
                }
                settleOnce(() => {
                    if (!isBenignTaskSseDisconnectMessage(errorMessage)) {
                        scheduleUserBalanceRefresh()
                    }
                    resolve({type: 'error', errorMessage, errorData})
                })
                return
            }

            if (name === 'cancelled') {
                settleOnce(() => {
                    scheduleUserBalanceRefresh()
                    resolve({type: 'cancelled', message: resolveCancelledMessage(dataRaw)})
                })
                return
            }
        }

        void (async () => {
            const auth = buildUserApiAuthHeaders()
            if (!auth.Authorization) {
                redirectToLogin()
                settleOnce(() => reject(new Error('AUTH_REDIRECT')))
                return
            }

            if (!claimTaskStreamConnectSlot(taskId)) {
                settleOnce(() => reject(new Error('Task SSE connect rate limited')))
                return
            }

            const url = resolveClientApiUrl(`/api/user/task/stream/${taskId}`)
            abortController = new AbortController()

            let res: Response
            try {
                res = await diagnosticFetch(url, {
                    method: 'GET',
                    headers: {
                        Accept: 'text/event-stream',
                        ...auth
                    },
                    signal: abortController.signal,
                    cache: 'no-store'
                })
                streamResponse = res
            } catch (e: unknown) {
                if (closed) {
                    settleOnce(() => reject(new Error('Task SSE aborted')))
                    return
                }
                if (e instanceof DOMException && e.name === 'AbortError') return
                settleOnce(() => reject(e instanceof Error ? e : new Error('Task SSE fetch failed')))
                return
            }

            if (res.status === 401) {
                redirectToLogin()
                settleOnce(() => reject(new Error('Unauthorized')))
                return
            }

            if (!res.ok) {
                settleOnce(() => reject(new Error(`SSE HTTP ${res.status}`)))
                return
            }

            connected = true

            const reader = res.body?.getReader()
            if (!reader) {
                captureStreamFailure(res, null, new Error('SSE: no response body'))
                settleOnce(() => reject(new Error('SSE: no response body')))
                return
            }

            const decoder = new TextDecoder()
            let buffer = ''

            try {
                while (!settled) {
                    const {value, done: readDone} = await reader.read()
                    if (readDone) break
                    if (value) {
                        buffer += decoder.decode(value, {stream: true})
                        if (buffer.length > MAX_SSE_BUFFER_CHARS) {
                            throw new Error('SSE event exceeds safety limit')
                        }
                    }
                    buffer = buffer.replace(/\r\n/g, '\n').replace(/\r/g, '\n')

                    let sep: number
                    while ((sep = buffer.indexOf('\n\n')) >= 0) {
                        const rawBlock = buffer.slice(0, sep)
                        buffer = buffer.slice(sep + 2)
                        const parsed = parseTaskSseEventBlock(rawBlock)
                        if (parsed) dispatchEvent(parsed.event, parsed.data)
                        if (settled) return
                    }
                }

                if (!settled) {
                    const tail = buffer.trim()
                    if (tail) {
                        const parsed = parseTaskSseEventBlock(tail)
                        if (parsed) dispatchEvent(parsed.event, parsed.data)
                    }
                }

                if (!settled && closed) {
                    settleOnce(() => reject(new Error('Task SSE aborted')))
                } else if (!settled && !closed) {
                    captureStreamFailure(res, buffer, new Error('Task SSE ended unexpectedly'))
                    settleOnce(() => reject(new Error('Task SSE ended unexpectedly')))
                }
            } catch (e: unknown) {
                if (closed) {
                    settleOnce(() => reject(new Error('Task SSE aborted')))
                    return
                }
                if (e instanceof DOMException && e.name === 'AbortError') return
                captureStreamFailure(res, buffer, e)
                settleOnce(() => reject(e instanceof Error ? e : new Error('Task SSE read failed')))
            }
        })()
    })

    return {
        isConnected: () => connected,
        isClosed: () => closed,
        getLastProgress: () => (lastProgress ? withTaskSseDisplayTiming(lastProgress) : null),
        subscribeProgress(cb) {
            progressListeners.add(cb)
            if (lastProgress) cb(withTaskSseDisplayTiming(lastProgress))
            return () => {
                progressListeners.delete(cb)
            }
        },
        close,
        done
    }
}

export function taskStreamDoneForRace(stream: TaskStreamHandle): Promise<TaskStreamResult> {
    return stream.done.catch((err: unknown) => {
        const msg =
            err instanceof Error && String(err.message || '').trim()
                ? String(err.message).trim()
                : translateGlobal('components.supporting.hooks.use.task.stream.dfe19fcb')
        return {type: 'error' as const, errorMessage: msg}
    })
}
