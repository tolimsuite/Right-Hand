import { parseGenerationAspectRatio } from '@/utils/studio/studioImageNode'
import { studioDecodedMediaAspectRatio } from '@/utils/studio/studioMediaAspectRatioCache'

type RatioRef = {
  mediaKind?: string | null
  inputRole?: string | null
  previewUrl?: string | null
  mediaAspectRatio?: number | null
}
type RatioSource = {
  generationOptions?: object | null
  mediaAspectRatio?: number | null
  mediaUrl?: string | null
  composerRefs?: RatioRef[] | null
}
export type StudioPreviewRatioOptions = {
  /** Actual decoded size of the currently displayed media, when available. */
  intrinsicAspectRatio?: number | null
  /** Actual ratio of an input material when it cannot be derived from composerRefs. */
  inputAspectRatio?: number | null
}
const AUTO = new Set(['auto', 'adaptive', ''])
const value = (source: unknown, key: string): unknown => source && typeof source === 'object' && !Array.isArray(source) ? (source as Record<string, unknown>)[key] : undefined
const positive = (raw: unknown): number | null => typeof raw === 'number' && Number.isFinite(raw) && raw > 0 ? raw : null
const declaredRatio = (raw: unknown): { declared: boolean; ratio: number | null } => {
  if (raw === undefined || raw === null) return { declared: false, ratio: null }
  if (typeof raw === 'number') return { declared: Number.isFinite(raw), ratio: positive(raw) }
  if (typeof raw !== 'string') return { declared: true, ratio: null }
  const text = raw.trim()
  if (!text) return { declared: false, ratio: null }
  if (AUTO.has(text.toLowerCase())) return { declared: true, ratio: null }
  return { declared: true, ratio: parseGenerationAspectRatio(text) }
}
const positiveSizeRatio = (raw: unknown): number | null => {
  if (typeof raw !== 'string' || !/^\d+\s*[x×]\s*\d+$/i.test(raw.trim())) return null
  const [width, height] = raw.trim().split(/[x×]/i).map(Number)
  return width > 0 && height > 0 ? width / height : null
}

/** Actual ratio of the first real image/video input material, in first-frame/reference order. */
export function studioInputMaterialAspectRatio(data: RatioSource): number | null {
  const options = data.generationOptions
  const refs = Array.isArray(data.composerRefs) ? data.composerRefs : []
  const visual = refs.filter((ref) => ref && (ref.mediaKind === 'image' || ref.mediaKind === 'video'))
  const ordered = [
    ...visual.filter((ref) => ref.inputRole === 'first_frame'),
    ...visual.filter((ref) => ref.inputRole !== 'first_frame' && ref.inputRole !== 'last_frame'),
    ...visual.filter((ref) => ref.inputRole === 'last_frame'),
  ]
  for (const ref of ordered) {
    const ratio = positive(ref.mediaAspectRatio) ?? studioDecodedMediaAspectRatio(ref.previewUrl)
    if (ratio) return ratio
  }
  for (const key of ['startFrameUrl', 'endFrameUrl'] as const) {
    const ratio = studioDecodedMediaAspectRatio(value(options, key) as string | undefined)
    if (ratio) return ratio
  }
  return null
}

/**
 * Generic preview ratio for the schema-driven canvas: never tied to a model code.
 * Existing real media wins for display; an explicit schema ratio (including auto/adaptive)
 * suppresses the legacy generationOptions.aspectRatio fallback. Input material ratio is a
 * display-only follow for image-to-image/edit/first-last-frame nodes without their own ratio.
 */
export function studioPreviewAspectRatio(data: RatioSource, options?: StudioPreviewRatioOptions): number | null {
  const params = value(data.generationOptions, 'modelParameters')
  const settings = value(params, 'settings')
  const mediaRatio = positive(options?.intrinsicAspectRatio) ?? positive(data.mediaAspectRatio)
  if (mediaRatio) return mediaRatio
  const declarations = [
    declaredRatio(value(params, 'aspect_ratio')),
    declaredRatio(value(params, 'ratio')),
    declaredRatio(value(settings, 'aspect_ratio')),
    declaredRatio(value(settings, 'ratio')),
    declaredRatio(value(params, 'aspectRatio')),
    declaredRatio(value(settings, 'aspectRatio')),
  ]
  const explicitRatio = declarations.find((item) => item.ratio !== null)?.ratio ?? null
  if (explicitRatio) return explicitRatio
  const size = value(params, 'size') ?? value(settings, 'size')
  const sizeRatio = positiveSizeRatio(size)
  if (sizeRatio) return sizeRatio
  const hasDeclaredRatio = declarations.some((item) => item.declared) || typeof size === 'string' && size.trim() !== ''
  const inputRatio = positive(options?.inputAspectRatio) ?? studioInputMaterialAspectRatio(data)
  if (inputRatio) return inputRatio
  if (hasDeclaredRatio) return null
  // Only nodes without any explicit new schema ratio field keep the legacy option.
  const legacy = parseGenerationAspectRatio(typeof value(data.generationOptions, 'aspectRatio') === 'string' ? value(data.generationOptions, 'aspectRatio') as string : undefined)
  if (legacy) return legacy
  return studioDecodedMediaAspectRatio(data.mediaUrl)
}
