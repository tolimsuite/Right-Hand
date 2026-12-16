import {translate as translateGlobal} from '@/locales'
import {isAssistantDefaultSessionTitle} from '@/utils/assistant/assistant-session-title'
import type {ApiEnvelope} from '@/types/business-api'
import type {AssistantCapabilities, AssistantContextRef, AssistantMode, AssistantModule} from '@/types/assistant-api'
import type {AssistantProposal} from '@/types/assistant'
import type {AssistantTransport} from '@/utils/business/assistant'
import {createAssistantReply} from './local-assistant'

export const LOCAL_CANVAS_ASSISTANT_ACTOR_ID = 'local-anonymous'
export const LOCAL_CANVAS_WORKSPACE_ID = 'local-canvas'
export const LOCAL_CANVAS_BUDGET_KEY = 'right_hand:local_assistant_budget:v1'

const STORAGE_KEY = 'right_hand:local_assistant:v1'
const ROOT = '/api/user/assistant'
const REPLY_DELAY_MS = 420
const MAX_PROCESSED_COMMANDS = 64

type StoredMessageReference = {
    ordinal: number
    kind: string
    label?: string
    status: 'AVAILABLE' | 'UNAVAILABLE'
    workspaceId?: string
    objectId?: string
}

type StoredMessage = {
    messageId: string
    seq: number
    role: 'user' | 'assistant'
    content: string
    createdAt: string
    status: 'COMPLETE'
    references?: StoredMessageReference[]
}

type StoredSession = {
    sessionId: string
    moduleCode: AssistantModule
    mode?: AssistantMode
    title: string
    revision: number
    lastEventSeq: number
    createdAt: string
    updatedAt: string
    messages: StoredMessage[]
    processedCommandIds: string[]
}

type StoredProposal = {
    messageId: string
    sessionId: string
    title: string
    summary: string
    command: AssistantProposal['command']
    status: AssistantProposal['status']
}

type LocalAssistantDatabase = {
    sessions: StoredSession[]
    proposals: StoredProposal[]
}

let databaseCache: LocalAssistantDatabase | null = null

const localCapabilities: AssistantCapabilities = {
    transport: 'CANVAS',
    modules: ['UNIVERSAL', 'SCREENWRITER'],
    screenwriterModes: ['CRAFT', 'ADAPT'],
    contextKinds: ['FREE_CANVAS'],
    freeCanvasAvailable: true,
    planningAvailable: true,
    executionAvailable: true,
    sessionDeletionAvailable: true,
    modelSelectionOnDemand: false,
    eventStream: false,
    features: ['LOCAL'],
    moduleCapabilities: [
        {
            moduleCode: 'UNIVERSAL',
            operationMode: 'FULL',
            engineAvailable: true,
            eventStream: false,
            planningAvailable: true,
            executionAvailable: true
        },
        {
            moduleCode: 'SCREENWRITER',
            operationMode: 'FULL',
            engineAvailable: true,
            eventStream: false,
            planningAvailable: true,
            executionAvailable: true
        }
    ]
}

function emptyDatabase(): LocalAssistantDatabase {
    return {sessions: [], proposals: []}
}

function now(): string {
    return new Date().toISOString()
}

function randomId(prefix: string): string {
    const value =
        typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
            ? crypto.randomUUID()
            : `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`
    return `${prefix}-${value}`
}

function readDatabase(): LocalAssistantDatabase {
    if (databaseCache) return databaseCache
    if (typeof window === 'undefined') {
        databaseCache = emptyDatabase()
        return databaseCache
    }
    try {
        const raw = localStorage.getItem(STORAGE_KEY)
        if (!raw) {
            databaseCache = emptyDatabase()
            return databaseCache
        }
        const parsed = JSON.parse(raw) as Partial<LocalAssistantDatabase>
        databaseCache = {
            sessions: Array.isArray(parsed.sessions)
                ? parsed.sessions.filter(
                      (item): item is StoredSession =>
                          !!item &&
                          typeof item === 'object' &&
                          typeof item.sessionId === 'string' &&
                          Array.isArray(item.messages)
                  )
                : [],
            proposals: Array.isArray(parsed.proposals)
                ? parsed.proposals.filter(
                      (item): item is StoredProposal =>
                          !!item && typeof item === 'object' && typeof item.messageId === 'string'
                  )
                : []
        }
    } catch {
        databaseCache = emptyDatabase()
    }
    return databaseCache
}

function writeDatabase(database: LocalAssistantDatabase): void {
    databaseCache = database
    if (typeof window === 'undefined') return
    try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(database))
    } catch {}
}

function envelope<T>(data: T): ApiEnvelope<T> {
    return {code: 0, msg: 'ok', data}
}

function failure(code: number, msg: string): ApiEnvelope<never> {
    return {code, msg}
}

function sessionSummary(session: StoredSession) {
    return {
        sessionId: session.sessionId,
        moduleCode: session.moduleCode,
        ...(session.mode ? {mode: session.mode} : {}),
        title: session.title,
        stateRevision: session.revision,
        updatedAt: session.updatedAt
    }
}

function messageWire(message: StoredMessage) {
    return {
        messageId: message.messageId,
        seq: message.seq,
        role: message.role,
        content: message.content,
        status: message.status,
        createdAt: message.createdAt,
        ...(message.references?.length ? {references: message.references} : {})
    }
}

function sessionDetail(session: StoredSession) {
    return {
        ...sessionSummary(session),
        lastEventSeq: session.lastEventSeq,
        messages: session.messages.map(messageWire),
        activeRun: null,
        inputRequest: null,
        inputHistory: [],
        conversationArtifacts: [],
        activities: [],
        plan: null,
        steps: [],
        stepsHasMore: false,
        approval: null,
        tasks: [],
        artifacts: [],
        artifactsHasMore: false,
        features: ['LOCAL']
    }
}

function scopedSessions(database: LocalAssistantDatabase, moduleCode: AssistantModule, mode?: AssistantMode) {
    return database.sessions
        .filter(
            (session) =>
                session.moduleCode === moduleCode &&
                (moduleCode === 'SCREENWRITER' ? session.mode === mode : session.mode === undefined)
        )
        .sort((left, right) => right.updatedAt.localeCompare(left.updatedAt))
}

function requestedModule(value: unknown): AssistantModule {
    return value === 'SCREENWRITER' ? 'SCREENWRITER' : 'UNIVERSAL'
}

function requestedMode(moduleCode: AssistantModule, value: unknown): AssistantMode | undefined {
    if (moduleCode !== 'SCREENWRITER') return undefined
    return value === 'ADAPT' ? 'ADAPT' : 'CRAFT'
}

function messageText(value: unknown): string {
    if (!Array.isArray(value)) return ''
    return value
        .filter(
            (part): part is {type: string; text?: unknown} =>
                !!part &&
                typeof part === 'object' &&
                (
                    part as {
                        type?: unknown
                    }
                ).type === 'TEXT'
        )
        .map((part) => (typeof part.text === 'string' ? part.text : ''))
        .join('\n')
        .trim()
}

function storedReferences(value: unknown): StoredMessageReference[] {
    if (!Array.isArray(value)) return []
    return value.flatMap((item, index) => {
        if (!item || typeof item !== 'object') return []
        const ref = item as Record<string, unknown>
        if (ref.kind !== 'FREE_CANVAS' || typeof ref.objectId !== 'string') return []
        return [
            {
                ordinal: index,
                kind: 'FREE_CANVAS',
                label:
                    typeof ref.reason === 'string' && ref.reason.trim()
                        ? ref.reason
                        : translateGlobal('components.supporting.utils.assistant.local.canvas.assistant.4d14d58f'),
                status: 'AVAILABLE' as const,
                workspaceId: typeof ref.workspaceId === 'string' ? ref.workspaceId : LOCAL_CANVAS_WORKSPACE_ID,
                objectId: ref.objectId
            }
        ]
    })
}

function trimProcessedCommands(session: StoredSession): void {
    if (session.processedCommandIds.length > MAX_PROCESSED_COMMANDS) {
        session.processedCommandIds = session.processedCommandIds.slice(-MAX_PROCESSED_COMMANDS)
    }
}

function wait(milliseconds: number): Promise<void> {
    return new Promise((resolve) => window.setTimeout(resolve, milliseconds))
}

async function sendMessage(body: Record<string, unknown>): Promise<ApiEnvelope<unknown>> {
    const database = readDatabase()
    const sessionId = typeof body.sessionId === 'string' ? body.sessionId : ''
    const session = database.sessions.find((item) => item.sessionId === sessionId)
    if (!session)
        return failure(404, translateGlobal('components.supporting.utils.assistant.local.canvas.assistant.b87ba19d'))

    const commandId =
        typeof body.clientRequestId === 'string'
            ? body.clientRequestId
            : typeof body.responseKey === 'string'
              ? body.responseKey
              : ''
    if (commandId && session.processedCommandIds.includes(commandId)) {
        return envelope({sessionId, stateRevision: session.revision})
    }

    const content = messageText(body.parts)
    if (!content)
        return failure(400, translateGlobal('components.supporting.utils.assistant.local.canvas.assistant.df44ce41'))

    const createdAt = now()
    const userMessage: StoredMessage = {
        messageId: randomId('local-user'),
        seq: session.lastEventSeq + 1,
        role: 'user',
        content,
        createdAt,
        status: 'COMPLETE',
        references: storedReferences(body.contextRefs)
    }
    session.messages.push(userMessage)
    session.lastEventSeq = userMessage.seq
    session.revision += 1
    session.updatedAt = createdAt
    if (isAssistantDefaultSessionTitle(session.title)) session.title = content.slice(0, 24)
    if (commandId) {
        session.processedCommandIds.push(commandId)
        trimProcessedCommands(session)
    }
    writeDatabase(database)

    await wait(REPLY_DELAY_MS)

    const reply = createAssistantReply(content)
    const replyAt = now()
    const assistantMessage: StoredMessage = {
        messageId: randomId('local-assistant'),
        seq: session.lastEventSeq + 1,
        role: 'assistant',
        content: reply.content,
        createdAt: replyAt,
        status: 'COMPLETE'
    }
    session.messages.push(assistantMessage)
    session.lastEventSeq = assistantMessage.seq
    session.revision += 1
    session.updatedAt = replyAt
    if (reply.proposal) {
        database.proposals = database.proposals.filter((item) => item.messageId !== assistantMessage.messageId)
        database.proposals.push({
            messageId: assistantMessage.messageId,
            sessionId: session.sessionId,
            title: reply.proposal.title,
            summary: reply.proposal.summary,
            command: reply.proposal.command,
            status: reply.proposal.status
        })
    }
    writeDatabase(database)

    return envelope({sessionId, stateRevision: session.revision})
}

async function route(path: string, body: unknown): Promise<ApiEnvelope<unknown>> {
    const request = body && typeof body === 'object' ? (body as Record<string, unknown>) : {}
    const database = readDatabase()

    if (path === `${ROOT}/capabilities`) return envelope(localCapabilities)

    if (path === `${ROOT}/session/page`) {
        const moduleCode = requestedModule(request.moduleCode)
        const mode = requestedMode(moduleCode, request.mode)
        return envelope({
            items: scopedSessions(database, moduleCode, mode).map(sessionSummary),
            nextCursor: null
        })
    }

    if (path === `${ROOT}/session/open`) {
        const moduleCode = requestedModule(request.moduleCode)
        const mode = requestedMode(moduleCode, request.mode)
        const createdAt = now()
        const session: StoredSession = {
            sessionId: randomId('local-session'),
            moduleCode,
            ...(mode ? {mode} : {}),
            title:
                typeof request.title === 'string' && request.title.trim()
                    ? request.title.trim()
                    : translateGlobal('components.supporting.utils.assistant.local.canvas.assistant.15410133'),
            revision: 0,
            lastEventSeq: 0,
            createdAt,
            updatedAt: createdAt,
            messages: [],
            processedCommandIds: []
        }
        database.sessions.push(session)
        writeDatabase(database)
        return envelope(sessionSummary(session))
    }

    if (path === `${ROOT}/session/detail`) {
        const sessionId = typeof request.sessionId === 'string' ? request.sessionId : ''
        const session = database.sessions.find((item) => item.sessionId === sessionId)
        if (!session)
            return failure(
                404,
                translateGlobal('components.supporting.utils.assistant.local.canvas.assistant.b87ba19d')
            )
        return envelope(sessionDetail(session))
    }

    if (path === `${ROOT}/session/events/page`) {
        const sessionId = typeof request.sessionId === 'string' ? request.sessionId : ''
        const session = database.sessions.find((item) => item.sessionId === sessionId)
        const afterSeq = Number(request.afterSeq)
        return envelope({
            items: [],
            scannedThroughSeq: session?.lastEventSeq ?? (Number.isSafeInteger(afterSeq) ? afterSeq : 0),
            hasMore: false,
            snapshotRequired: false
        })
    }

    if (path === `${ROOT}/session/delete`) {
        const sessionId = typeof request.sessionId === 'string' ? request.sessionId : ''
        const index = database.sessions.findIndex((item) => item.sessionId === sessionId)
        if (index < 0)
            return failure(
                404,
                translateGlobal('components.supporting.utils.assistant.local.canvas.assistant.b87ba19d')
            )
        database.sessions.splice(index, 1)
        database.proposals = database.proposals.filter((item) => item.sessionId !== sessionId)
        writeDatabase(database)
        return envelope({sessionId, deleted: true, archived: true, archiveKey: 'local'})
    }

    if (path === `${ROOT}/message/send`) return sendMessage(request)

    if (path === `${ROOT}/input/view/save`) {
        return envelope({
            requestId: typeof request.requestId === 'string' ? request.requestId : '',
            cursorQuestionId: typeof request.cursorQuestionId === 'string' ? request.cursorQuestionId : ''
        })
    }

    if (path === `${ROOT}/input/draft/save`) {
        return envelope({
            requestId: typeof request.requestId === 'string' ? request.requestId : '',
            questionId: typeof request.questionId === 'string' ? request.questionId : '',
            draftRevision: 1,
            answerState: 'UNANSWERED',
            unansweredCount: 0,
            runRevision: 0
        })
    }

    if (path === `${ROOT}/input/submit` || path === `${ROOT}/input/suspend`) {
        const sessionId = typeof request.sessionId === 'string' ? request.sessionId : ''
        const session = database.sessions.find((item) => item.sessionId === sessionId)
        return envelope({sessionId, stateRevision: session?.revision ?? 0})
    }

    if (path === `${ROOT}/budget/detail`)
        return failure(404, translateGlobal('components.supporting.utils.assistant.local.canvas.assistant.11df1bd3'))

    return envelope({})
}

export const localCanvasAssistantTransport: AssistantTransport = {
    kind: 'CANVAS',
    identityKey: () => 'canvas:local:anonymous',
    storageNamespace: () => 'local-canvas',
    post: <T>(path: string, body: unknown): Promise<ApiEnvelope<T>> => route(path, body) as Promise<ApiEnvelope<T>>
}

export function readLocalAssistantProposal(messageId: string): AssistantProposal | null {
    const proposal = readDatabase().proposals.find((item) => item.messageId === messageId)
    if (!proposal) return null
    return {
        title: proposal.title,
        summary: proposal.summary,
        command: proposal.command,
        status: proposal.status
    }
}

export function settleLocalAssistantProposal(
    messageId: string,
    status: 'accepted' | 'rejected'
): AssistantProposal | null {
    const database = readDatabase()
    const proposal = database.proposals.find((item) => item.messageId === messageId)
    if (!proposal) return null
    proposal.status = status
    writeDatabase(database)
    return readLocalAssistantProposal(messageId)
}

export function localCanvasContextRef(nodeId: string, label: string): AssistantContextRef {
    return {
        kind: 'FREE_CANVAS',
        workspaceId: LOCAL_CANVAS_WORKSPACE_ID,
        objectId: nodeId,
        objectVersion: 1,
        label
    }
}
