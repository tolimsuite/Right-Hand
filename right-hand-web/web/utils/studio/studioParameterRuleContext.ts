import type { CanvasParameterRuleContext } from './modelParameterSchema'

type MaterialSource = {
  kind?: string | null
  mediaUrl?: string | null
  composerRefs?: Array<{ id?: string; nodeId?: string; mediaKind?: string | null; previewUrl?: string | null }> | null
}

/**
 * Counts the real inputs the canvas will submit with this node. An image node that already displays a
 * generated/uploaded image submits that current image as a reference; composer refs add user inputs.
 * Display-only estimate for generic parameterRules (for example Kling v3 negative_prompt / auto).
 */
export function studioMaterialStatistics(data: MaterialSource): Record<string, number> {
  const images = new Set<string>()
  const videos = new Set<string>()
  const audios = new Set<string>()
  if (data.kind === 'image' && typeof data.mediaUrl === 'string' && data.mediaUrl.trim()) images.add(data.mediaUrl.trim())
  for (const ref of data.composerRefs ?? []) {
    if (!ref) continue
    const key = (typeof ref.previewUrl === 'string' && ref.previewUrl.trim()) || ref.nodeId || ref.id || ''
    if (!key) continue
    if (ref.mediaKind === 'image') images.add(key)
    else if (ref.mediaKind === 'video') videos.add(key)
    else if (ref.mediaKind === 'audio') audios.add(key)
  }
  return { imageCount: images.size, videoCount: videos.size, audioCount: audios.size, totalCount: images.size + videos.size + audios.size }
}

export function studioParameterRuleContext(data: MaterialSource): CanvasParameterRuleContext {
  return { materials: studioMaterialStatistics(data) }
}
