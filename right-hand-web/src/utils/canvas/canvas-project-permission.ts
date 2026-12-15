import type { CanvasProjectRole } from '@/types/canvas-api'

export function canvasProjectCanEdit(role: CanvasProjectRole | null | undefined): boolean {
  return role !== 'VIEWER'
}

export function canvasProjectCanMutate(
  role: CanvasProjectRole | null | undefined,
  connected: boolean
): boolean {
  return Boolean(role && role !== 'VIEWER' && connected)
}

export function canvasAttachmentUploadDisabledReason(role: CanvasProjectRole | null | undefined): string {
  if (!role) return '画布权限加载中'
  return role === 'OWNER' || role === 'EDITOR' ? '' : '当前账号只有查看权限'
}
