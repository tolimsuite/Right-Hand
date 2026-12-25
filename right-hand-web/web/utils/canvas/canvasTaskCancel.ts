import type { StudioTask } from '@/types/studio'

type CanvasTaskCancelState = Pick<StudioTask, 'canvasTaskId' | 'status' | 'canCancel' | 'dispatchMode'>

export function canvasTaskCanCancel(task: CanvasTaskCancelState): boolean {
  return Boolean(task.canvasTaskId && task.canCancel
    && (task.status === 'queued' || task.status === 'running'))
}

export function canvasTaskHeartAsyncCancelNotice(
  task: Pick<StudioTask, 'status' | 'dispatchMode'>
): string | null {
  if (task.dispatchMode !== 'HEART_ASYNC') return null
  if (task.status !== 'queued' && task.status !== 'running') return null
  return '取消后停止采纳结果，上游可能继续执行'
}
