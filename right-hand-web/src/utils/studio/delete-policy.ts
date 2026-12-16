import {translate as translateGlobal} from '@/locales'
import type {CanvasNode, Task} from '@/types'

export function deleteReason(nodes: CanvasNode[], tasks: Task[]): string | null {
    const ids = new Set(nodes.map((node) => node.id))
    const activeTask = tasks.some(
        (task) =>
            ['queued', 'running', 'waiting'].includes(task.status) &&
            [task.nodeId, ...(task.targetNodeIds ?? [])].some((id) => id && ids.has(id))
    )
    if (
        activeTask ||
        nodes.some(
            ({data}) =>
                ['queued', 'generating'].includes(data.status) ||
                ['QUEUED', 'PENDING', 'PROCESSING'].includes(data.storyboardPromptTaskStatus ?? '')
        )
    ) {
        return translateGlobal('components.utils.studio.delete.policy.60112ef6')
    }
    if (
        nodes.some(
            ({data}) =>
                (data.storyboardRows?.length ?? 0) > 0 ||
                data.gridStoryboard?.cells.some(
                    (cell) => cell.mediaUrl || cell.status === 'generating' || cell.status === 'uploading'
                ) ||
                data.layerSeparation?.dirty
        )
    ) {
        return translateGlobal('components.utils.studio.delete.policy.8519c583')
    }
    if (nodes.some(({data}) => data.mediaUrl?.startsWith('blob:'))) {
        return translateGlobal('components.utils.studio.delete.policy.80d696f4')
    }
    return null
}
