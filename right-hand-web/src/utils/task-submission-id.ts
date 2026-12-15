interface SubmittedTaskPayload {
    taskId?: unknown
    taskIds?: readonly unknown[]
    tasks?: readonly { taskId?: unknown }[]
}

function parseTaskId(raw: unknown): number | null {
    const value = Number(raw)
    return Number.isFinite(value) && value > 0 ? value : null
}

export function extractSubmittedTaskId(submit: SubmittedTaskPayload): number | null {
    const direct = parseTaskId(submit.taskId)
    if (direct != null) return direct
    const onlyTask = submit.tasks?.length === 1 ? submit.tasks[0] : undefined
    const nested = parseTaskId(onlyTask?.taskId)
    if (nested != null) return nested
    if (submit.taskIds?.length === 1) return parseTaskId(submit.taskIds[0])
    return null
}
