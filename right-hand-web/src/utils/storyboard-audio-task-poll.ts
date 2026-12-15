import type {
StoryboardAudioTaskVO,
StoryboardGenerateAudioRequest,
StoryboardLipSyncAcceptVO,
StoryboardLipSyncRequest
} from '~/types/business-api'
import {
userStoryboardAudioTask,
userStoryboardGenerateAudio,
userStoryboardLipSync
} from '~/utils/business-api'
export const STORYBOARD_AUDIO_POLL_INTERVAL_MS = 30_000

export const STORYBOARD_AUDIO_POLL_TIMEOUT_MS = 10 * 60 * 1000

function sleep(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(new DOMException('Aborted', 'AbortError'))
      return
    }
    const timer = setTimeout(() => {
      signal?.removeEventListener('abort', onAbort)
      resolve()
    }, ms)
    const onAbort = () => {
      clearTimeout(timer)
      signal?.removeEventListener('abort', onAbort)
      reject(new DOMException('Aborted', 'AbortError'))
    }
    signal?.addEventListener('abort', onAbort, { once: true })
  })
}

function normalizeStatus(raw: unknown): string {
  return String(raw ?? '')
    .trim()
    .toUpperCase()
}

export type StoryboardAudioPollMode = 'tts' | 'lipSync'

function isTerminalVo(vo: StoryboardAudioTaskVO, mode: StoryboardAudioPollMode): boolean {
  if (mode === 'lipSync') {
    const st = normalizeStatus(vo.lipSyncStatus)
    return st === 'SUCCEEDED' || st === 'FAILED'
  }
  const st = normalizeStatus(vo.status)
  return st === 'SUCCEEDED' || st === 'FAILED'
}

export async function pollStoryboardAudioTaskUntil(
  taskId: number,
  options: {
    mode: StoryboardAudioPollMode
    onProgress?: (vo: StoryboardAudioTaskVO) => void
    intervalMs?: number
    timeoutMs?: number
    signal?: AbortSignal
  }
): Promise<StoryboardAudioTaskVO> {
  const id = Number(taskId)
  if (!Number.isFinite(id) || id <= 0) {
    throw new Error('任务ID无效')
  }

  const intervalMs = options.intervalMs ?? STORYBOARD_AUDIO_POLL_INTERVAL_MS
  const timeoutMs = options.timeoutMs ?? STORYBOARD_AUDIO_POLL_TIMEOUT_MS
  const deadline = Date.now() + timeoutMs
  let last: StoryboardAudioTaskVO | null = null

  while (Date.now() <= deadline) {
    if (options.signal?.aborted) {
      throw new DOMException('Aborted', 'AbortError')
    }
    last = await userStoryboardAudioTask(id)
    options.onProgress?.(last)
    if (isTerminalVo(last, options.mode)) return last

    const wait = Math.min(intervalMs, Math.max(0, deadline - Date.now()))
    if (wait <= 0) break
    await sleep(wait, options.signal)
  }

  if (last && isTerminalVo(last, options.mode)) return last
  throw new Error(options.mode === 'lipSync' ? '对口型超时，请稍后在生成记录中查看' : '配音超时，请稍后在生成记录中查看')
}

export async function resolveStoryboardGenerateAudio(
  body: StoryboardGenerateAudioRequest,
  options?: {
    onProgress?: (vo: StoryboardAudioTaskVO) => void
    signal?: AbortSignal
  }
): Promise<StoryboardAudioTaskVO> {
  const first = await userStoryboardGenerateAudio(body)
  options?.onProgress?.(first)

  const st = normalizeStatus(first.status)
  if (st === 'SUCCEEDED') return first
  if (st === 'FAILED') {
    throw new Error(String(first.errorMessage || '配音生成失败').trim() || '配音生成失败')
  }
  if (st !== 'PROCESSING') return first

  return pollStoryboardAudioTaskUntil(first.id, {
    mode: 'tts',
    onProgress: options?.onProgress,
    signal: options?.signal
  })
}

export async function resolveStoryboardLipSync(
  body: StoryboardLipSyncRequest,
  options?: {
    signal?: AbortSignal
  }
): Promise<StoryboardLipSyncAcceptVO> {
  const sid = Number(body.storyboardId)
  if (!Number.isFinite(sid) || sid <= 0) {
    throw new Error('分镜ID无效')
  }

  if (options?.signal?.aborted) throw new DOMException('Aborted', 'AbortError')
  return userStoryboardLipSync(body)
}
