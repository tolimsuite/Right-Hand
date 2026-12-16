import {translate as translateGlobal} from '@/locales'
import type {UserTaskRow} from '@/types/business-api'
import {userTaskCancel, userTaskCancelBatch} from '@/utils/business-api'

export function parseUserTaskId(raw: unknown): number | null {
    const n = Number(raw)
    return Number.isFinite(n) && n > 0 ? n : null
}

export function normUserTaskCancelType(taskType: unknown): string {
    return String(taskType ?? '')
        .trim()
        .toLowerCase()
        .replace(/-/g, '_')
}

export function isIndependentUserTaskType(taskType: unknown): boolean {
    const n = normUserTaskCancelType(taskType)
    return n === 'form_image' || n === 'form_card_image' || n === 'form_generate'
}

export function isParentOrSingleCancelTaskType(taskType: unknown): boolean {
    const n = normUserTaskCancelType(taskType)
    if (!n) return false
    if (isIndependentUserTaskType(n)) return true
    return (
        n === 'asset_extract' ||
        n.endsWith('_batch') ||
        n === 'form_multi_view' ||
        n === 'form_edit_chat' ||
        n === 'image_upscale' ||
        n === 'storyboard_edit_image' ||
        n === 'storyboard_image_upscale' ||
        n === 'storyboard_multi_view_image' ||
        n === 'storyboard_multi_grid_image' ||
        n === 'storyboard_image_generate' ||
        n === 'storyboard_video_generate'
    )
}

function dedupeTaskIds(ids: number[]): number[] {
    const seen = new Set<number>()
    const out: number[] = []
    for (const id of ids) {
        if (!Number.isFinite(id) || id <= 0 || seen.has(id)) continue
        seen.add(id)
        out.push(id)
    }
    return out
}

export async function requestCancelUserTaskById(taskId: number | string): Promise<void> {
    const id =
        typeof taskId === 'string'
            ? /^[1-9]\d*$/.test(taskId)
                ? taskId
                : null
            : Number.isSafeInteger(taskId) && taskId > 0
              ? taskId
              : null
    if (!id) throw new Error(translateGlobal('components.supporting.utils.user.task.cancel.flow.1865e4e0'))
    await userTaskCancel({taskId: id})
}

export async function requestCancelUserTask(task: Pick<UserTaskRow, 'id' | 'taskType'>): Promise<void> {
    const taskId = parseUserTaskId(task.id)
    if (!taskId) throw new Error(translateGlobal('components.supporting.utils.user.task.cancel.flow.1865e4e0'))
    await userTaskCancel({taskId})
}

export async function requestCancelIndependentPendingTasksBatch(taskIds: number[]): Promise<number> {
    const ids = dedupeTaskIds(taskIds)
    if (!ids.length) return 0
    if (ids.length === 1) {
        await userTaskCancel({taskId: ids[0]!})
        return 1
    }
    const res = await userTaskCancelBatch({taskIds: ids})
    return res.cancelCount
}

export type UserTaskCancelCandidate = Pick<UserTaskRow, 'id'> & Partial<Pick<UserTaskRow, 'taskType' | 'status'>>

function isPendingTaskStatus(status: unknown): boolean {
    return (
        String(status ?? '')
            .trim()
            .toUpperCase() === 'PENDING'
    )
}

export async function requestStopUserTasks(tasks: UserTaskCancelCandidate[]): Promise<void> {
    const rows = tasks
        .map((t) => ({
            taskId: parseUserTaskId(t.id),
            taskType: normUserTaskCancelType(t.taskType),
            status: String(t.status ?? '')
                .trim()
                .toUpperCase()
        }))
        .filter((t): t is {taskId: number; taskType: string; status: string} => t.taskId != null)

    if (!rows.length) throw new Error(translateGlobal('components.supporting.utils.user.task.cancel.flow.1865e4e0'))

    const independentPending: number[] = []
    const independentNonPending: number[] = []
    const parentOrSingle: number[] = []

    for (const row of rows) {
        if (isIndependentUserTaskType(row.taskType)) {
            if (isPendingTaskStatus(row.status)) {
                independentPending.push(row.taskId)
            } else {
                independentNonPending.push(row.taskId)
            }
        } else {
            parentOrSingle.push(row.taskId)
        }
    }

    if (independentPending.length > 1) {
        await requestCancelIndependentPendingTasksBatch(independentPending)
    } else if (independentPending.length === 1) {
        await userTaskCancel({taskId: independentPending[0]!})
    }

    for (const taskId of dedupeTaskIds([...independentNonPending, ...parentOrSingle])) {
        await userTaskCancel({taskId})
    }
}

export async function requestStopUserTasksByIds(
    items: Array<{taskId: number; taskType?: string | null; status?: string | null}>
): Promise<void> {
    await requestStopUserTasks(
        items.map((item) => ({
            id: item.taskId,
            taskType: item.taskType ?? undefined,
            status: item.status ?? undefined
        }))
    )
}
