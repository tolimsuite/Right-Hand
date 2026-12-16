import {translate as translateGlobal} from '@/locales'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

export type TaskEtaProgress = {
    phase?: string
    displayProgress?: number
    progressSource?: string
    remainingSecondsP50?: number
    remainingSecondsP90?: number
    estimatedStartAt?: number
    estimatedFinishAtP50?: number
    estimatedFinishAtP90?: number
    confidence?: string
    sampleCount?: number
    calculatedAt?: number
    totalCount?: number
    completedCount?: number
    runningCount?: number
    queuedCount?: number
    delayed?: boolean
    predictionVersion?: string
    waitReasonCode?: string
}

export type TaskSseProgressInput = {
    taskId?: number
    status?: string
    stage?: string
    progress?: number
    message?: string
    stepId?: string
    stepTitle?: string
    stepIndex?: number
    stepTotal?: number
    updateTime?: string
    updateMillis?: number
    totalCount?: number
    processedCount?: number
    currentCount?: number
    submittedCount?: number
    successCount?: number
    failCount?: number
    progressText?: string
    position?: number
    ahead?: number
    queueTotal?: number
    blockedBy?: string | null
    storyboardId?: number
    audioRecordId?: number
    audioUrl?: string
    durationMs?: number
    eta?: TaskEtaProgress
}

export type CountProgressSnapshot = {
    completed: number
    total: number
    successCount: number
    failCount: number
    message: string
    stepTitle: string
    progressText: string
    eta?: TaskEtaProgress
}

export const EMPTY_COUNT_PROGRESS: CountProgressSnapshot = {
    completed: 0,
    total: 0,
    successCount: 0,
    failCount: 0,
    message: '',
    stepTitle: '',
    progressText: ''
}

function finiteInt(v: unknown): number | null {
    const n = Number(v)
    if (!Number.isFinite(n)) return null
    return Math.trunc(n)
}

function normalizePercent(p: unknown): number | undefined {
    const n = Number(p)
    if (!Number.isFinite(n)) return undefined
    return Math.min(100, Math.max(0, n))
}

export function normalizeTaskEta(raw: unknown): TaskEtaProgress | undefined {
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return undefined
    const o = raw as Record<string, unknown>
    const percent = normalizePercent(o.displayProgress)
    const number = (key: string, min = 0): number | undefined => {
        const value = finiteInt(o[key])
        return value != null && value >= min ? value : undefined
    }
    return {
        phase: typeof o.phase === 'string' ? o.phase : undefined,
        displayProgress: percent,
        progressSource: typeof o.progressSource === 'string' ? o.progressSource : undefined,
        remainingSecondsP50: number('remainingSecondsP50'),
        remainingSecondsP90: number('remainingSecondsP90'),
        estimatedStartAt: number('estimatedStartAt'),
        estimatedFinishAtP50: number('estimatedFinishAtP50'),
        estimatedFinishAtP90: number('estimatedFinishAtP90'),
        confidence: typeof o.confidence === 'string' ? o.confidence : undefined,
        sampleCount: number('sampleCount'),
        calculatedAt: number('calculatedAt'),
        totalCount: number('totalCount'),
        completedCount: number('completedCount'),
        runningCount: number('runningCount'),
        queuedCount: number('queuedCount'),
        delayed: typeof o.delayed === 'boolean' ? o.delayed : undefined,
        predictionVersion: typeof o.predictionVersion === 'string' ? o.predictionVersion : undefined,
        waitReasonCode: typeof o.waitReasonCode === 'string' ? o.waitReasonCode : undefined
    }
}

export function normalizeCountProgress(raw: unknown): CountProgressSnapshot {
    if (!raw || typeof raw !== 'object') {
        return {...EMPTY_COUNT_PROGRESS}
    }
    const o = raw as Record<string, unknown>
    return {
        completed: Number.isFinite(Number(o.completed)) ? Number(o.completed) : 0,
        total: Number.isFinite(Number(o.total)) ? Number(o.total) : 0,
        successCount: Number.isFinite(Number(o.successCount)) ? Number(o.successCount) : 0,
        failCount: Number.isFinite(Number(o.failCount)) ? Number(o.failCount) : 0,
        message: String(o.message ?? '').trim(),
        stepTitle: String(o.stepTitle ?? '').trim(),
        progressText: String(o.progressText ?? '').trim(),
        eta: normalizeTaskEta(o.eta)
    }
}

export function parseTaskSseProgressPayload(raw: unknown, expectedTaskId?: number): TaskSseProgressInput | null {
    if (raw == null) return null

    let obj: Record<string, unknown>
    if (typeof raw === 'string') {
        const text = raw.trim()
        if (!text) return null
        try {
            const parsed = JSON.parse(text)
            if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
                return {message: text, stepTitle: text}
            }
            obj = parsed as Record<string, unknown>
        } catch {
            return {message: text, stepTitle: text}
        }
    } else if (typeof raw === 'object' && !Array.isArray(raw)) {
        obj = raw as Record<string, unknown>
    } else {
        return null
    }

    if (expectedTaskId != null && obj.taskId != null) {
        if (String(obj.taskId) !== String(expectedTaskId)) return null
    }

    const stepIndex = finiteInt(obj.stepIndex)
    const stepTotal = finiteInt(obj.stepTotal)
    const processedCount = finiteInt(obj.processedCount ?? obj.currentCount)
    const totalCount = finiteInt(obj.totalCount)
    const submittedCount = finiteInt(obj.submittedCount)
    const successCount = finiteInt(obj.successCount)
    const failCount = finiteInt(obj.failCount)
    const position = finiteInt(obj.position)
    const ahead = finiteInt(obj.ahead)
    const queueTotal = finiteInt(obj.queueTotal)
    const taskId = finiteInt(obj.taskId)
    const updateMillis = finiteInt(obj.updateMillis)
    const storyboardId = finiteInt(obj.storyboardId)
    const audioRecordId = finiteInt(obj.audioRecordId)
    const durationMs = finiteInt(obj.durationMs)

    const msg = typeof obj.message === 'string' ? obj.message : undefined
    const title = typeof obj.stepTitle === 'string' ? obj.stepTitle : undefined
    const audioUrl = typeof obj.audioUrl === 'string' ? obj.audioUrl.trim() : ''

    const progressFromServer = normalizePercent(obj.progress)
    const progressFromStep =
        stepIndex != null && stepTotal != null && stepTotal > 0
            ? normalizePercent((stepIndex / stepTotal) * 100)
            : undefined
    const progressFromProcessed =
        processedCount != null && totalCount != null && totalCount > 0
            ? normalizePercent((processedCount / totalCount) * 100)
            : undefined

    return {
        taskId: taskId != null && taskId > 0 ? taskId : undefined,
        status: typeof obj.status === 'string' ? obj.status : undefined,
        stage: typeof obj.stage === 'string' ? obj.stage : undefined,
        progress: progressFromServer ?? progressFromProcessed ?? progressFromStep,
        message: msg,
        stepId: typeof obj.stepId === 'string' ? obj.stepId : undefined,
        stepTitle: title || msg,
        stepIndex: stepIndex != null && stepIndex >= 0 ? stepIndex : undefined,
        stepTotal: stepTotal != null && stepTotal > 0 ? stepTotal : undefined,
        updateTime: typeof obj.updateTime === 'string' ? obj.updateTime : undefined,
        updateMillis: updateMillis != null && updateMillis >= 0 ? updateMillis : undefined,
        totalCount: totalCount != null && totalCount >= 0 ? totalCount : undefined,
        processedCount: processedCount != null && processedCount >= 0 ? processedCount : undefined,
        currentCount: processedCount != null && processedCount >= 0 ? processedCount : undefined,
        submittedCount: submittedCount != null && submittedCount >= 0 ? submittedCount : undefined,
        successCount: successCount != null && successCount >= 0 ? successCount : undefined,
        failCount: failCount != null && failCount >= 0 ? failCount : undefined,
        progressText: typeof obj.progressText === 'string' ? obj.progressText : undefined,
        position: position != null && position > 0 ? position : undefined,
        ahead: ahead != null && ahead >= 0 ? ahead : undefined,
        queueTotal: queueTotal != null && queueTotal >= 0 ? queueTotal : undefined,
        blockedBy: obj.blockedBy === null ? null : typeof obj.blockedBy === 'string' ? obj.blockedBy : undefined,
        storyboardId: storyboardId != null && storyboardId > 0 ? storyboardId : undefined,
        audioRecordId: audioRecordId != null && audioRecordId > 0 ? audioRecordId : undefined,
        audioUrl: audioUrl || undefined,
        durationMs: durationMs != null && durationMs >= 0 ? durationMs : undefined,
        eta: normalizeTaskEta(obj.eta)
    }
}

export function pickSseTextFields(
    p: TaskSseProgressInput
): Partial<Pick<CountProgressSnapshot, 'message' | 'stepTitle' | 'progressText'>> {
    const msg = String(p.message || '').trim()
    const step = String(p.stepTitle || '').trim()
    const progressText = String(p.progressText || '').trim()
    const out: Partial<Pick<CountProgressSnapshot, 'message' | 'stepTitle' | 'progressText'>> = {}
    if (msg) out.message = msg
    if (step) out.stepTitle = step
    if (progressText) out.progressText = progressText
    return out
}

export function resolveCountProgressFromSse(
    p: TaskSseProgressInput,
    cur: Pick<CountProgressSnapshot, 'completed' | 'total'>
): Pick<CountProgressSnapshot, 'completed' | 'total'> | null {
    const processed = p.processedCount ?? p.currentCount
    const totalFromCount = typeof p.totalCount === 'number' && p.totalCount > 0 ? p.totalCount : null
    const processedFromCount = typeof processed === 'number' && processed >= 0 ? processed : null

    if (totalFromCount != null && processedFromCount != null) {
        return {completed: processedFromCount, total: totalFromCount}
    }

    const totalFromSteps = typeof p.stepTotal === 'number' && p.stepTotal > 0 ? p.stepTotal : null
    const completedFromSteps = typeof p.stepIndex === 'number' && p.stepIndex >= 0 ? p.stepIndex : null

    if (totalFromSteps != null && completedFromSteps != null) {
        return {completed: completedFromSteps, total: totalFromSteps}
    }

    const percent = typeof p.progress === 'number' ? p.progress : null
    const total = Math.max(cur.total || 1, 1)
    if (percent != null) {
        const completed = Math.min(total, Math.max(0, Math.round((percent / 100) * total)))
        return {completed, total}
    }

    return null
}

function resolveSuccessFailFromSse(
    p: TaskSseProgressInput,
    cur: Pick<CountProgressSnapshot, 'successCount' | 'failCount'>
): Pick<CountProgressSnapshot, 'successCount' | 'failCount'> {
    return {
        successCount: typeof p.successCount === 'number' && p.successCount >= 0 ? p.successCount : cur.successCount,
        failCount: typeof p.failCount === 'number' && p.failCount >= 0 ? p.failCount : cur.failCount
    }
}

export function mergeCountProgressFromSse(cur: CountProgressSnapshot, p: TaskSseProgressInput): CountProgressSnapshot {
    const counts = resolveCountProgressFromSse(p, cur)
    const textFields = pickSseTextFields(p)
    const successFail = resolveSuccessFailFromSse(p, cur)
    return {
        completed: counts?.completed ?? cur.completed,
        total: counts?.total ?? cur.total,
        successCount: successFail.successCount,
        failCount: successFail.failCount,
        message: textFields.message ?? cur.message,
        stepTitle: textFields.stepTitle ?? cur.stepTitle,
        progressText: textFields.progressText ?? cur.progressText,
        eta: p.eta ?? cur.eta
    }
}

function resolveRemainingSeconds(eta: TaskEtaProgress, percentile: 'P50' | 'P90', now: number): number | undefined {
    const finish = percentile === 'P50' ? eta.estimatedFinishAtP50 : eta.estimatedFinishAtP90
    if (typeof finish === 'number' && Number.isFinite(finish)) {
        return Math.max(0, Math.ceil((finish - now) / 1000))
    }
    const original = percentile === 'P50' ? eta.remainingSecondsP50 : eta.remainingSecondsP90
    if (typeof original !== 'number' || !Number.isFinite(original)) return undefined
    const elapsed = typeof eta.calculatedAt === 'number' ? Math.max(0, (now - eta.calculatedAt) / 1000) : 0
    return Math.max(0, Math.ceil(original - elapsed))
}

function formatEtaMinutes(seconds: number): string {
    if (seconds < 60) return translateGlobal('components.supporting.utils.task.sse.progress.text.3e4a5fec')
    if (seconds < 3600)
        return translateGlobal('components.supporting.utils.task.sse.progress.text.ab8edfb7', {
            p0: Math.max(1, Math.ceil(seconds / 60)) ?? ''
        })
    const hours = seconds / 3600
    return translateGlobal('components.supporting.utils.task.sse.progress.text.62fb92f9', {
        p0: (hours < 10 ? hours.toFixed(1) : Math.ceil(hours)) ?? ''
    })
}

function formatDurationUpdateTime(updateTime: string | undefined): string {
    const value = String(updateTime || '').trim()
    if (!value) return ''
    if (/^\d{4}[-/]\d{1,2}[-/]\d{1,2}(?:[ T]|$)/u.test(value)) return ''
    if (/^\d{10,13}$/u.test(value)) return ''
    if (!matchesLocalizedPattern(value, 'components.utils.match.task_sse_progress.duration_or_clock', 'iu')) return ''
    return matchesLocalizedPattern(value, 'components.utils.match.task_sse_progress.eta_prefix', 'iu')
        ? value
        : translateGlobal('components.supporting.utils.task.sse.progress.text.4ece4ea9', {p0: value ?? ''})
}

export function formatTaskWaitReason(eta: {waitReasonCode?: string | null} | null | undefined): string {
    switch (eta?.waitReasonCode) {
        case 'SUBMISSION_RESULT_UNKNOWN':
            return translateGlobal('components.supporting.utils.task.sse.progress.text.55c01dad')
        case 'UPSTREAM_RECONCILIATION':
            return translateGlobal('components.supporting.utils.task.sse.progress.text.796b90a4')
        case 'CHILD_RECONCILIATION_PENDING':
            return translateGlobal('components.supporting.utils.task.sse.progress.text.2c33b160')
        default:
            return ''
    }
}

function formatTaskEtaParts(eta: TaskEtaProgress | undefined, now: number): {text: string; hasTiming: boolean} {
    if (!eta) return {text: '', hasTiming: false}
    if (eta.phase === 'COMPLETED') {
        return {text: translateGlobal('components.supporting.utils.task.sse.progress.text.14c3268a'), hasTiming: false}
    }
    const waitReason = formatTaskWaitReason(eta)
    if (waitReason) return {text: waitReason, hasTiming: true}
    if (eta.displayProgress === 100) {
        return {text: translateGlobal('components.supporting.utils.task.sse.progress.text.14c3268a'), hasTiming: false}
    }
    const p50 = resolveRemainingSeconds(eta, 'P50', now)
    const p90 = resolveRemainingSeconds(eta, 'P90', now)
    const delayed =
        eta.delayed === true || (typeof eta.estimatedFinishAtP90 === 'number' && eta.estimatedFinishAtP90 <= now)
    const percent =
        typeof eta.displayProgress === 'number' ? `${Math.min(95, Math.max(0, Math.round(eta.displayProgress)))}%` : ''
    let remaining = ''
    let hasTiming = false
    if (p50 === 0 && p90 === 0) {
        hasTiming = true
        remaining = delayed
            ? translateGlobal('components.supporting.utils.task.sse.progress.text.1600780a')
            : translateGlobal('components.supporting.utils.task.sse.progress.text.1facf4d0')
    } else if (p50 != null && p90 != null) {
        hasTiming = true
        const p50Text = formatEtaMinutes(p50)
        const p90Text = formatEtaMinutes(Math.max(p50, p90))
        remaining =
            p50Text === p90Text
                ? translateGlobal('components.supporting.utils.task.sse.progress.text.66d50c95', {p0: p50Text ?? ''})
                : translateGlobal('components.supporting.utils.task.sse.progress.text.2ce3db1f', {
                      p0: p50Text ?? '',
                      p1: p90Text ?? ''
                  })
    } else if (p50 != null) {
        hasTiming = true
        remaining = translateGlobal('components.supporting.utils.task.sse.progress.text.66d50c95', {
            p0: formatEtaMinutes(p50) ?? ''
        })
    }
    const delayedLabel = translateGlobal('components.supporting.utils.task.sse.progress.text.1600780a')
    if (delayed && remaining !== delayedLabel) {
        hasTiming = true
        remaining = remaining
            ? translateGlobal('components.supporting.utils.task.sse.progress.text.e2728327', {p0: remaining ?? ''})
            : translateGlobal('components.supporting.utils.task.sse.progress.text.1600780a')
    }
    return {text: [remaining, percent].filter(Boolean).join(' · '), hasTiming}
}

export function formatTaskEtaText(eta: TaskEtaProgress | undefined, now = Date.now()): string {
    return formatTaskEtaParts(eta, now).text
}

export function formatTaskSseTimingText(
    p: Pick<TaskSseProgressInput, 'eta' | 'updateTime' | 'progress' | 'status'>,
    now = Date.now()
): string {
    const terminalStatus = String(p.status || '').toUpperCase()
    if (
        ['SUCCEEDED', 'FAILED', 'CANCELLED', 'PARTIAL_FAILED'].includes(terminalStatus) ||
        p.eta?.phase === 'COMPLETED' ||
        p.eta?.displayProgress === 100 ||
        p.progress === 100
    ) {
        return ''
    }

    const eta = formatTaskEtaParts(p.eta, now)
    const etaText = eta.text
    const updateTimeText = formatDurationUpdateTime(p.updateTime)
    if (!updateTimeText) return etaText
    if (!etaText) return updateTimeText
    if (eta.hasTiming) return etaText
    return `${updateTimeText} · ${etaText}`
}

function timingMarkerFragments(): string[] {
    return [
        translateGlobal('components.supporting.utils.task.sse.progress.text.1600780a'),
        translateGlobal('components.supporting.utils.task.sse.progress.text.1facf4d0'),
        translateGlobal('components.supporting.utils.task.sse.progress.text.4ece4ea9', {p0: ''}),
        translateGlobal('components.supporting.utils.task.sse.progress.text.66d50c95', {p0: ''}),
        translateGlobal('components.supporting.utils.task.sse.progress.text.2ce3db1f', {p0: '', p1: ''})
    ]
        .map((text) =>
            text
                .split('{')[0]!
                .replace(/[\s.]+$/, '')
                .trim()
        )
        .filter(Boolean)
}

function appendTimingText(text: string, timingText: string): string {
    if (!timingText || text.includes(timingText) || timingMarkerFragments().some((marker) => text.includes(marker))) {
        return text
    }
    return text ? `${text}${translateGlobal('components.shared.9b091a81')}${timingText}` : timingText
}

export function withTaskSseDisplayTiming(p: TaskSseProgressInput, now = Date.now()): TaskSseProgressInput {
    const timingText = formatTaskSseTimingText(p, now)
    if (!timingText) return p
    const message = appendTimingText(String(p.message || p.stepTitle || '').trim(), timingText)
    return message === p.message ? p : {...p, message}
}

export function advanceTaskEtaProgress(
    eta: TaskEtaProgress | undefined,
    now = Date.now()
): TaskEtaProgress | undefined {
    if (!eta || eta.phase === 'COMPLETED') return eta
    if (formatTaskWaitReason(eta))
        return {
            ...eta,
            displayProgress: undefined,
            remainingSecondsP50: undefined,
            remainingSecondsP90: undefined,
            estimatedStartAt: undefined,
            estimatedFinishAtP50: undefined,
            estimatedFinishAtP90: undefined
        }
    if (eta.displayProgress === 100) return eta
    const startAt = eta.calculatedAt
    const finishAt = eta.estimatedFinishAtP90
    if (
        typeof startAt !== 'number' ||
        typeof finishAt !== 'number' ||
        !Number.isFinite(startAt) ||
        !Number.isFinite(finishAt) ||
        finishAt <= startAt
    ) {
        return {...eta}
    }
    const ratio = Math.min(1, Math.max(0, (now - startAt) / (finishAt - startAt)))
    const base = Math.min(95, Math.max(0, eta.displayProgress ?? 0))
    const displayProgress = Math.min(95, Math.max(base, Math.round(base + (95 - base) * ratio)))
    return {
        ...eta,
        displayProgress,
        delayed: eta.delayed || now >= finishAt
    }
}

function appendSseTimingText(
    text: string,
    p: Pick<TaskSseProgressInput, 'eta' | 'updateTime' | 'progress' | 'status'>
): string {
    return appendTimingText(text, formatTaskSseTimingText(p))
}

export function resolveStepIndexTotalFromSse(p: TaskSseProgressInput): {
    stepIndex: number | null
    stepTotal: number | null
} {
    const counts = resolveCountProgressFromSse(p, {completed: 0, total: 0})
    if (counts && counts.total > 0) {
        return {stepIndex: counts.completed, stepTotal: counts.total}
    }
    return {
        stepIndex: typeof p.stepIndex === 'number' ? p.stepIndex : null,
        stepTotal: typeof p.stepTotal === 'number' ? p.stepTotal : null
    }
}

export function formatTaskSseLiveText(
    p: Partial<CountProgressSnapshot & TaskSseProgressInput>,
    fallback: string
): string {
    const msg = String(p.message || '').trim()
    const step = String(p.stepTitle || '').trim()
    const live = msg || step
    return appendSseTimingText(live || fallback, p)
}

export function formatTaskSseJoinedLiveText(
    p: Partial<CountProgressSnapshot & TaskSseProgressInput>,
    fallback: string
): string {
    const msg = String(p.message || '').trim()
    const step = String(p.stepTitle || '').trim()
    if (step && msg && step !== msg) {
        if (msg.includes(step)) return appendSseTimingText(msg, p)
        if (step.includes(msg)) return appendSseTimingText(step, p)
        return appendSseTimingText(`${step} · ${msg}`, p)
    }
    return appendSseTimingText(step || msg || fallback, p)
}

export function formatTaskSseLiveTextWithCounts(
    p: Partial<CountProgressSnapshot & TaskSseProgressInput>,
    fallbackPrefix: string
): string {
    const message = String(p.message || '').trim()
    const step = String(p.stepTitle || '').trim()
    const live = message || step
    if (live) return appendSseTimingText(live, p)
    const progressText = String(p.progressText || '').trim()
    if (progressText) return appendSseTimingText(`${fallbackPrefix} ${progressText}…`, p)
    if (p.total != null && p.total > 0) {
        const failHint =
            typeof p.failCount === 'number' && p.failCount > 0
                ? translateGlobal('components.supporting.utils.task.sse.progress.text.bed0df88', {
                      p0: p.failCount ?? ''
                  })
                : ''
        return appendSseTimingText(`${fallbackPrefix} ${p.completed ?? 0}/${p.total}${failHint}…`, p)
    }
    return appendSseTimingText(`${fallbackPrefix}…`, p)
}
