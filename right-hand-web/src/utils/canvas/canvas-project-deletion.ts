import {translate as translateGlobal} from '@/locales'
import type {CanvasId, CanvasTaskProjection} from '@/types/canvas-api'
import {canvasProjectDelete, canvasWorkspaceActiveTasks} from '@/utils/business/canvas'
import {userTaskCancel} from '@/utils/business/task'

function taskLabel(task: CanvasTaskProjection): string {
    if (task.sourceType === 'RUNTIME_RUN')
        return translateGlobal('components.supporting.utils.canvas.canvas.project.deletion.35a20af5')
    const status = String(task.status || '').toUpperCase()
    if (status === 'QUEUED')
        return translateGlobal('components.supporting.utils.canvas.canvas.project.deletion.f2462bd7')
    if (status === 'PENDING')
        return translateGlobal('components.supporting.utils.canvas.canvas.project.deletion.e8349087')
    return translateGlobal('components.supporting.utils.canvas.canvas.project.deletion.70bd6a1c')
}

export async function deleteCanvasProjectAfterCancellingQueuedTasks(
    projectId: CanvasId,
    workspaceId: CanvasId
): Promise<{cancelledTaskCount: number}> {
    const active = await canvasWorkspaceActiveTasks(workspaceId)
    const blocked = active.items.find(
        (task) =>
            task.sourceType === 'RUNTIME_RUN' ||
            String(task.status || '').toUpperCase() !== 'QUEUED' ||
            task.taskId == null ||
            task.canCancel !== true
    )
    if (blocked) {
        throw new Error(
            translateGlobal('components.supporting.utils.canvas.canvas.project.deletion.36fae247', {
                p0: taskLabel(blocked) ?? ''
            })
        )
    }

    for (const task of active.items) {
        await userTaskCancel({taskId: String(task.taskId), taskSource: 'MEDIA'})
    }
    if (active.items.length > 0) {
        const refreshed = await canvasWorkspaceActiveTasks(workspaceId)
        if (refreshed.items.length > 0) {
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.project.deletion.b1068a11'))
        }
    }

    await canvasProjectDelete(projectId)
    return {cancelledTaskCount: active.items.length}
}
