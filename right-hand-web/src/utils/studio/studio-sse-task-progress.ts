import type { StudioTask } from '@/types/studio'
import {
  withTaskSseDisplayTiming,
  formatTaskWaitReason,
  type TaskSseProgressInput
} from '@/utils/task-sse-progress-text'

export interface StudioSseTaskProgressInput extends TaskSseProgressInput {
  percent?: number
}

function stripTrailingProgressPercent(text: string): string {
  return text.replace(/(?:[·，,]\s*|\s+)\d{1,3}%\s*$/u, '').trim()
}

function resolveStudioDisplayProgress(input: StudioSseTaskProgressInput): number | undefined {
  const etaPercent = Number(input.eta?.displayProgress)
  if (Number.isFinite(etaPercent)) {
    return Math.max(0, Math.min(100, Math.round(etaPercent)))
  }
  const percent = Number(input.progress ?? input.percent)
  if (!Number.isFinite(percent)) return undefined
  return Math.max(0, Math.min(100, percent))
}

export function studioSseTaskProgressPatch(
  input: StudioSseTaskProgressInput
): Pick<StudioTask, 'stage'> & Partial<Pick<StudioTask, 'progress'>> {
  const waiting = formatTaskWaitReason(input.eta)
  if (waiting && !['SUCCEEDED', 'SUCCESS', 'COMPLETED', 'FAILED', 'PARTIAL_FAILED', 'CANCELLED', 'CANCELED'].includes(String(input.status || '').toUpperCase()))
    return { stage: waiting, progress: undefined }
  const display = withTaskSseDisplayTiming(input)
  const stage =
    stripTrailingProgressPercent(String(display.message || display.stepTitle || '').trim()) ||
    '任务执行中'
  const progress = resolveStudioDisplayProgress({ ...input, eta: display.eta ?? input.eta })
  if (progress == null) return { stage }
  return { stage, progress }
}
