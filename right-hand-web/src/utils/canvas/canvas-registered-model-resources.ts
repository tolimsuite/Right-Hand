import {translate as translateGlobal} from '@/locales'
import type {CanvasModelUploadResult} from '@/types/canvas-api'
import {unwrap} from '@/utils/business/shared'
import {canvasApiReadPost} from './canvas-api-client'

export type CanvasRegisteredModelResource = Pick<CanvasModelUploadResult, 'resourceId' | 'workspaceId' | 'bundle'>

export async function canvasRegisteredModelResourcesRead(
    workspaceId: string,
    resourceIds: string[]
): Promise<CanvasRegisteredModelResource[]> {
    const ids = [...new Set(resourceIds)].sort()
    if (!ids.length) return []
    if (ids.length > 100 || ![workspaceId, ...ids].every((id) => /^[1-9]\d{0,18}$/.test(id)))
        throw new Error(
            translateGlobal('components.supporting.utils.canvas.canvas.registered.model.resources.ced1e8fb')
        )
    const rows = await canvasApiReadPost<CanvasRegisteredModelResource[]>('/api/user/canvas/model/resources/read', {
        workspaceId,
        resourceIds: ids
    }).then(unwrap)
    if (
        !Array.isArray(rows) ||
        rows.length !== ids.length ||
        rows.some((row) => !row || typeof row !== 'object') ||
        new Set(rows.map((row) => String(row.resourceId))).size !== ids.length ||
        rows.some((row) => String(row.workspaceId) !== workspaceId || !ids.includes(String(row.resourceId)))
    )
        throw new Error(
            translateGlobal('components.supporting.utils.canvas.canvas.registered.model.resources.6ecbe5d2')
        )
    return rows
}
