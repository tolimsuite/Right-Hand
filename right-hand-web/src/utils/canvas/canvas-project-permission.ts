import {translate as translateGlobal} from '@/locales'
import type {CanvasProjectRole} from '@/types/canvas-api'

export function canvasProjectCanEdit(role: CanvasProjectRole | null | undefined): boolean {
    return role !== 'VIEWER'
}

export function canvasProjectCanMutate(role: CanvasProjectRole | null | undefined, connected: boolean): boolean {
    return Boolean(role && role !== 'VIEWER' && connected)
}

export function canvasAttachmentUploadDisabledReason(role: CanvasProjectRole | null | undefined): string {
    if (!role) return translateGlobal('components.supporting.utils.canvas.canvas.project.permission.80b51771')
    return role === 'OWNER' || role === 'EDITOR'
        ? ''
        : translateGlobal('components.supporting.utils.canvas.canvas.project.permission.1ec4b019')
}
