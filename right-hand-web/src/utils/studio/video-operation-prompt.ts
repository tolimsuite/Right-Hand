import type { VideoClipRange } from '@/types'
import { formatVideoClipRange } from './video-clip'

export function videoOperationPromptLead(
  purpose: 'reshoot' | 'continuation',
  sourceTitle: string,
  range?: VideoClipRange
): string {
  const source = `@${sourceTitle}`
  if (purpose === 'continuation') return `从 ${source} 的结尾续写新片段；`
  return range
    ? `把 ${source} 的 ${formatVideoClipRange(range)} 片段进行重拍；`
    : `把 ${source} 的所选片段进行重拍；`
}

export function replaceVideoOperationPromptLead(
  prompt: string,
  previous: string | undefined,
  next: string
): string {
  if (previous && prompt.startsWith(previous)) return next + prompt.slice(previous.length)
  if (previous) return prompt
  return prompt.trim() ? `${next} ${prompt}` : next
}

export function videoOperationUserPrompt(prompt: string, lead?: string): string {
  return lead && prompt.startsWith(lead) ? prompt.slice(lead.length).trim() : prompt.trim()
}
