import {translate as translateGlobal} from '@/locales'
import {userStoryboardCreate} from '@/utils/business-api'
import {buildStoryboardCreateRequest} from '@/utils/storyboard-create-request'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode} from '@/types'

export async function ensureFreeStoryboardBinding(input: {
    nodeId: string
    projectId: number | null | undefined
    episodeId: number | null | undefined
    title?: string
}): Promise<{storyboardId: number} | {error: string}> {
    const store = useUiStore.getState()
    const node = store.nodes.find((item) => item.id === input.nodeId)
    if (!node) return {error: translateGlobal('components.utils.studio.ensure.free.storyboard.binding.4eadc7a5')}

    const existing = Number(node.data.storyboardId)
    if (Number.isFinite(existing) && existing > 0) {
        return {storyboardId: existing}
    }

    const projectId = Number(input.projectId)
    const episodeId = Number(input.episodeId)
    if (!Number.isFinite(projectId) || projectId <= 0 || !Number.isFinite(episodeId) || episodeId < 0) {
        return {error: translateGlobal('components.utils.studio.ensure.free.storyboard.binding.72d0d787')}
    }

    try {
        const created = await userStoryboardCreate(
            buildStoryboardCreateRequest(
                {projectId, episodeId},
                input.title?.trim() ||
                    node.data.title ||
                    translateGlobal('components.utils.studio.ensure.free.storyboard.binding.24e9790f')
            )
        )
        const storyboardId = Number(created?.id)
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) {
            return {error: translateGlobal('components.utils.studio.ensure.free.storyboard.binding.198bce64')}
        }
        useUiStore.getState().updateNodeData(input.nodeId, {
            storyboardId: String(storyboardId)
        })
        return {storyboardId}
    } catch (error: unknown) {
        const message = error instanceof Error ? error.message.trim() : ''
        return {error: message || translateGlobal('components.utils.studio.ensure.free.storyboard.binding.198bce64')}
    }
}

export function readNodeStoryboardBindingId(node: CanvasNode): number | null {
    const id = Number(node.data.storyboardId)
    return Number.isFinite(id) && id > 0 ? id : null
}
