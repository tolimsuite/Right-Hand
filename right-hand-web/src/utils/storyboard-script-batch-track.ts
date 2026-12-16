import {translate as translateGlobal} from '@/locales'
import {applyStoryboardScriptPanelsFromApi} from '@/hooks/use-create-flow-storyboard-sync'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {parseServerStoryboardId} from '@/hooks/use-storyboard-workbench-mutations'
import {isOngoingUserTaskStatus, normalizeTaskStatus} from '@/hooks/use-task-sse-follow'
import {
    createTaskStream,
    type TaskProgressEventData,
    type TaskStreamHandle,
    type TaskStreamResult
} from '@/hooks/use-task-stream'
import {useCreationStore} from '@/stores/canvas/creation'
import type {StoryboardPanel} from '@/types/creation'
import type {UserTaskDetailData, UserTaskRow} from '@/types/business-api'
import {userStoryboardList, userTaskDetailCached} from '@/utils/business-api'
import {includesLocalizedText} from '@/utils/localized-text-match'
import {getPersistedStoryboardScriptPanels, mapStoryboardListRowToPanel} from '@/utils/storyboard-panel-map'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    formatPartialFailedMessage,
    parseTaskPartialFailedData,
    type TaskPartialFailedData
} from '@/utils/task-partial-failed'
import {shouldPreferSseBusinessTerminalOverOngoingDetail} from '@/utils/task-sse-silent-disconnect'
import {scheduleUserBalanceRefresh} from '@/utils/user-balance-refresh'

export function storyboardScriptBizErr(e: unknown): string {
    const x = e as {msg?: string; message?: string}
    return x?.msg || x?.message || translateGlobal('components.supporting.utils.storyboard.script.batch.track.239244d4')
}

export function parseStoryboardScriptTaskId(raw: unknown): number | null {
    const n = Number(raw)
    return Number.isFinite(n) && n > 0 ? n : null
}

function normStoryboardScriptTaskType(ty: unknown): string {
    return String(ty ?? '')
        .trim()
        .toLowerCase()
        .replace(/-/g, '_')
}

export function isStoryboardScriptBatchTask(ty: unknown): boolean {
    return normStoryboardScriptTaskType(ty) === 'storyboard_script_batch'
}

export function isOngoingStoryboardScriptTaskStatus(status: unknown): boolean {
    return isOngoingUserTaskStatus(status)
}

export function isStoryboardScriptTaskBusyMessage(msg: string): boolean {
    const m = String(msg ?? '').trim()
    if (!m) return false
    return (
        includesLocalizedText(m, 'components.utils.storyboard.script.batch.track.task_in_progress') ||
        includesLocalizedText(m, 'components.utils.storyboard.script.batch.track.storyboard_task_running') ||
        includesLocalizedText(m, 'components.utils.storyboard.script.batch.track.project_has_running_task')
    )
}

export function hasPersistedStoryboards(panels: StoryboardPanel[]): boolean {
    return panels.some((p) => parseServerStoryboardId(p.id) != null)
}

export function safeParseResultData(raw: unknown): unknown {
    if (raw == null) return null
    if (typeof raw === 'object') return raw
    const s = String(raw).trim()
    if (!s) return null
    try {
        return JSON.parse(s)
    } catch {
        return null
    }
}

const getStore = () => useCreationStore.getState()

export function resolveScenePlotCountHint(): number {
    const scenes = getStore().formData.sceneCharacter?.scenes || []
    const count = scenes.filter((s: unknown) => String(s ?? '').trim().length > 0).length
    return Math.max(count, 1)
}

export async function refreshStoryboardScriptPanelsFromApi(shouldApply?: () => boolean): Promise<StoryboardPanel[]> {
    const scope = captureCreationLiveGenScope()
    const ctx = await resolveStoryScriptSaveContext(getStore(), getRouteLikeSnapshot())
    if (!ctx || !matchesCreationLiveGenScope(scope) || shouldApply?.() === false) return []
    const list = await userStoryboardList(
        {
            projectId: ctx.projectId,
            episodeId: ctx.episodeId
        },
        {refresh: true}
    )
    const sorted = [...list].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
    const panels = sorted.map((row, index) => mapStoryboardListRowToPanel(row, index))
    if (matchesCreationLiveGenScope(scope) && shouldApply?.() !== false) {
        applyStoryboardScriptPanelsFromApi(panels)
    }
    return panels
}

export function seedStoryboardScriptProgressFromDetailRecord(detail: UserTaskDetailData | null | undefined) {
    if (!detail) return
    const totalBatches = Number((detail as {totalBatches?: number}).totalBatches)
    const total = Number.isFinite(totalBatches) && totalBatches > 0 ? totalBatches : 0
    if (total > 0) {
        const cur = getStore().storyboardGenerationProgress
        if (!cur.total || cur.total < total) {
            getStore().setStoryboardProgress(Math.min(cur.completed, total), total)
        }
    }
}

export function applyStoryboardScriptSuccessOutcome() {
    getStore().clearStoryboardScriptGenerationOutcome()
    getStore().setStoryboardGenerating(false)
}

function resetStoryboardScriptListToEmpty() {
    applyStoryboardScriptPanelsFromApi([])
    getStore().setStoryboardProgress(0, 0)
}

function hasPersistedStoryboardScriptPanels(panels: StoryboardPanel[]): boolean {
    return getPersistedStoryboardScriptPanels(panels).length > 0
}

export function applyStoryboardScriptPartialFailedOutcome(
    taskId: number,
    msg: string,
    partialData: TaskPartialFailedData | null,
    panels: StoryboardPanel[]
) {
    if (!hasPersistedStoryboardScriptPanels(panels)) {
        resetStoryboardScriptListToEmpty()
    }
    getStore().setStoryboardPartialFailedOutcome(msg, taskId, partialData)
}

export function applyStoryboardScriptFailedOutcome(msg: string, panels: StoryboardPanel[]) {
    getStore().clearStoryboardScriptGenerationOutcome()
    if (!hasPersistedStoryboardScriptPanels(panels)) {
        resetStoryboardScriptListToEmpty()
    }
    getStore().setStoryboardError(msg)
    getStore().setStoryboardGenerating(false)
}

export function pickOngoingStoryboardScriptTask(
    tasks: UserTaskRow[],
    preferredTaskId?: number | null
): UserTaskRow | null {
    const ongoing = tasks
        .filter((t) => t && isStoryboardScriptBatchTask(t.taskType) && isOngoingStoryboardScriptTaskStatus(t.status))
        .sort((a, b) => Number(b.id || 0) - Number(a.id || 0))

    if (!ongoing.length) return null

    const pref = parseStoryboardScriptTaskId(preferredTaskId)
    if (pref != null) {
        const hit = ongoing.find((t) => Number(t.id) === pref)
        if (hit) return hit
    }
    return ongoing[0] ?? null
}

export type StoryboardScriptTrackOutcome = {
    ok: boolean
    partial?: boolean
    message?: string
    partialData?: TaskPartialFailedData | null
    ongoing?: boolean
}

export function resolveOutcomeFromTaskDetail(detail: UserTaskDetailData | null): StoryboardScriptTrackOutcome | null {
    if (!detail) return null
    const status = normalizeTaskStatus(detail.status)
    if (status === 'SUCCEEDED') {
        return {ok: true}
    }
    if (status === 'PARTIAL_FAILED') {
        const parsed = parseTaskPartialFailedData(detail.resultData ? safeParseResultData(detail.resultData) : null)
        return {
            ok: false,
            partial: true,
            message: formatPartialFailedMessage(
                parsed,
                detail.errorMessage ||
                    translateGlobal('components.supporting.utils.storyboard.script.batch.track.622836f1')
            ),
            partialData: parsed
        }
    }
    if (status === 'FAILED' || status === 'CANCELLED') {
        return {
            ok: false,
            message:
                detail.errorMessage ||
                translateGlobal('components.supporting.utils.storyboard.script.batch.track.459d76dd')
        }
    }
    return null
}

export function mapStreamResultToOutcome(res: TaskStreamResult): StoryboardScriptTrackOutcome {
    if (res.type === 'cancelled') {
        return {
            ok: false,
            message:
                res.message || translateGlobal('components.supporting.utils.storyboard.script.batch.track.44e60ec3')
        }
    }
    if (res.type === 'error') {
        return {
            ok: false,
            message:
                res.errorMessage ||
                translateGlobal('components.supporting.utils.storyboard.script.batch.track.459d76dd')
        }
    }
    if (res.type === 'partial_failed') {
        return {
            ok: false,
            partial: true,
            message: formatPartialFailedMessage(
                res.data,
                translateGlobal('components.supporting.utils.storyboard.script.batch.track.622836f1')
            ),
            partialData: res.data
        }
    }
    return {ok: true}
}

const STORYBOARD_STATUS_CHECK_MS = 12_000

export interface StoryboardScriptTrackCtx {
    isCurrent: () => boolean
    isStopRequested: () => boolean
    registerStop: (stop: () => void) => () => void
}

export async function trackStoryboardScriptTaskUntilDone(
    taskId: number,
    onSseProgress: (p: TaskProgressEventData) => void,
    ctx: StoryboardScriptTrackCtx,
    startDetail?: UserTaskDetailData | null
): Promise<StoryboardScriptTrackOutcome> {
    const stopped = (): StoryboardScriptTrackOutcome =>
        ctx.isStopRequested()
            ? {
                  ok: false,
                  message: translateGlobal('components.supporting.utils.storyboard.script.batch.track.1658ca94')
              }
            : {
                  ok: false,
                  ongoing: true,
                  message: translateGlobal('components.supporting.utils.storyboard.script.batch.track.bfdaaaa7')
              }

    if (!ctx.isCurrent() || ctx.isStopRequested()) return stopped()
    const terminalAtStart = resolveOutcomeFromTaskDetail(startDetail ?? null)
    if (terminalAtStart) {
        scheduleUserBalanceRefresh()
        return terminalAtStart
    }

    let stream: TaskStreamHandle | undefined
    let timer: ReturnType<typeof setTimeout> | undefined
    let settled = false
    let checking = false
    let lastProgress = ''
    let reconnected = false
    let terminalStreamOutcome: StoryboardScriptTrackOutcome | undefined
    let stopProgress = () => {}
    let unregister = () => {}

    try {
        return await new Promise<StoryboardScriptTrackOutcome>((resolve) => {
            const finish = (result: StoryboardScriptTrackOutcome) => {
                if (settled) return
                settled = true
                resolve(result)
            }

            const scheduleStatusCheck = (delay = STORYBOARD_STATUS_CHECK_MS) => {
                clearTimeout(timer)
                if (settled || checking) return
                timer = setTimeout(async () => {
                    if (!ctx.isCurrent() || ctx.isStopRequested()) {
                        finish(stopped())
                        return
                    }
                    checking = true
                    const detail = await userTaskDetailCached(taskId, {force: true}).catch(() => null)
                    checking = false
                    if (settled) return
                    if (!ctx.isCurrent() || ctx.isStopRequested()) {
                        finish(stopped())
                        return
                    }
                    const outcome = resolveOutcomeFromTaskDetail(detail) ?? terminalStreamOutcome
                    if (outcome) {
                        scheduleUserBalanceRefresh()
                        finish(outcome)
                    } else {
                        if (!reconnected && stream?.isClosed() && isOngoingUserTaskStatus(detail?.status)) {
                            reconnected = true
                            connect()
                        }
                        scheduleStatusCheck()
                    }
                }, delay)
            }

            const reconcileAfterDisconnect = () => {
                if (settled) return
                if (!ctx.isCurrent() || ctx.isStopRequested()) {
                    finish(stopped())
                    return
                }
                onSseProgress({
                    message: translateGlobal('components.supporting.utils.storyboard.script.batch.track.d69b6e75'),
                    stepTitle: translateGlobal('components.supporting.utils.storyboard.script.batch.track.e42cddc4')
                })
                scheduleStatusCheck(0)
            }

            const connect = () => {
                stopProgress()
                stream = createTaskStream(taskId)
                stopProgress = stream.subscribeProgress((progress) => {
                    if (settled) return
                    if (!ctx.isCurrent() || ctx.isStopRequested()) {
                        finish(stopped())
                        return
                    }
                    onSseProgress(progress)
                    const signature = JSON.stringify([
                        progress.status,
                        progress.stage,
                        progress.progress,
                        progress.stepId,
                        progress.stepIndex,
                        progress.stepTotal,
                        progress.processedCount,
                        progress.currentCount,
                        progress.updateMillis,
                        progress.updateTime
                    ])
                    if (signature !== lastProgress) {
                        lastProgress = signature
                        scheduleStatusCheck()
                    }
                })
                void stream.done.then((result) => {
                    if (settled) return
                    if (!ctx.isCurrent() || ctx.isStopRequested()) {
                        finish(stopped())
                    } else if (result.type === 'complete' || result.type === 'partial_failed') {
                        finish(mapStreamResultToOutcome(result))
                    } else if (shouldPreferSseBusinessTerminalOverOngoingDetail(result)) {
                        terminalStreamOutcome = mapStreamResultToOutcome(result)
                        scheduleStatusCheck(0)
                    } else {
                        reconcileAfterDisconnect()
                    }
                }, reconcileAfterDisconnect)
            }

            unregister = ctx.registerStop(() => finish(stopped()))
            connect()
            scheduleStatusCheck()
        })
    } finally {
        clearTimeout(timer)
        stopProgress()
        unregister()
        stream?.close()
    }
}
