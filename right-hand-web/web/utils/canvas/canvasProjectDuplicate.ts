import type { CanvasObjectRecord } from '@/types/canvas-api'
import { sanitizeCanvasClientValue } from './canvasWorkspaceAdapter'

export type CanvasDuplicateImportObject = {
  localObjectId: string
  objectType: 'NODE' | 'EDGE' | 'GROUP'
  payload: Record<string, unknown>
}

export type CanvasDuplicateImportRequest = {
  projectName: string
  projectDesc: string
  coverUrl?: string
  operationId: string
  objects: CanvasDuplicateImportObject[]
  omittedMediaCount: number
}

const SUPPORTED_OBJECT_TYPES = new Set(['NODE', 'EDGE', 'GROUP'])
const MEDIA_STRUCTURE_KEYS = new Set([
  'smartedit', 'smarteditorigin', 'gridstoryboard', 'layerseparation',
  'imagesplitorigin', 'framebreakdown', 'operationorigin', 'composerrefs',
  'canvasgenerationretry'
])

function hasReferenceValue(value: unknown): boolean {
  if (Array.isArray(value)) return value.length > 0
  if (value && typeof value === 'object') return Object.keys(value).length > 0
  return typeof value === 'string' ? value.trim().length > 0 : value != null
}

function isUrlValue(value: string): boolean {
  const normalized = value.trim().toLowerCase()
  return /^(https?:|data:|blob:|\/\/)/.test(normalized) || normalized.startsWith('/profile/')
}

function hasMediaReferences(value: unknown): boolean {
  if (Array.isArray(value)) return value.some(hasMediaReferences)
  if (typeof value === 'string') return isUrlValue(value)
  if (!value || typeof value !== 'object') return false
  return Object.entries(value as Record<string, unknown>).some(([key, child]) => {
    const lower = key.toLowerCase()
    if ((lower.endsWith('resourceid') || lower.endsWith('resourceids') || lower === 'mediaid'
      || MEDIA_STRUCTURE_KEYS.has(lower) || lower.endsWith('url') || lower.endsWith('urls')) && hasReferenceValue(child)) return true
    return hasMediaReferences(child)
  })
}

function stripMediaReferences(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(stripMediaReferences).filter((item) => item !== undefined)
  }
  if (value && typeof value === 'object') {
    const result: Record<string, unknown> = {}
    for (const [key, child] of Object.entries(value as Record<string, unknown>)) {
      const lower = key.toLowerCase()
      if (lower.endsWith('resourceid') || lower.endsWith('resourceids') || lower === 'mediaid' || MEDIA_STRUCTURE_KEYS.has(lower)) continue
      const next = stripMediaReferences(child)
      if (next !== undefined) result[key] = next
    }
    return result
  }
  return value
}

export function duplicateCanvasProjectName(sourceName?: string | null): string {
  const base = (sourceName || '').trim() || '未命名画布'
  const suffix = ' 副本'
  return `${base.slice(0, 100 - suffix.length).trimEnd()}${suffix}`
}

export function buildCanvasProjectDuplicateImport(input: {
  sourceName?: string | null
  coverUrl?: string | null
  objects?: readonly Pick<CanvasObjectRecord, 'objectId' | 'objectType' | 'content'>[] | null
  operationId: string
}): CanvasDuplicateImportRequest {
  const sourceName = (input.sourceName || '').trim() || '未命名画布'
  const projectName = duplicateCanvasProjectName(sourceName)
  const objects: CanvasDuplicateImportObject[] = []
  let omittedMediaCount = 0
  for (const object of input.objects || []) {
    if (!SUPPORTED_OBJECT_TYPES.has(object.objectType) || !object.objectId?.trim()) continue
    if (!object.content || typeof object.content !== 'object' || Array.isArray(object.content)) continue
    if (object.objectType === 'NODE' && hasMediaReferences(object.content)) omittedMediaCount += 1
    const sanitized = sanitizeCanvasClientValue(stripMediaReferences(object.content))
    if (!sanitized || typeof sanitized !== 'object' || Array.isArray(sanitized)) continue
    objects.push({
      localObjectId: object.objectId,
      objectType: object.objectType,
      payload: sanitized as Record<string, unknown>
    })
  }
  const coverUrl = (input.coverUrl || '').trim()
  return {
    projectName,
    projectDesc: `复制自《${sourceName}》`.slice(0, 500),
    ...(coverUrl && coverUrl.length <= 500 ? { coverUrl } : {}),
    operationId: input.operationId,
    objects,
    omittedMediaCount
  }
}
