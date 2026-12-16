import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import {loadImageSubmitPools, submitImageNode} from '@/hooks/studio/image-node-submit'
import {useUiStore} from '@/stores/canvas/ui'
import {canvasUserModelList} from '@/utils/business/model'
import {canvasErrorMessage} from '@/utils/canvas/canvas-error-message'
import {canvasGenerationCapability, compatibleCanvasGenerationModels} from '@/utils/studio/canvas-generation-models'
import {pickComposerDefaultModel} from '@/utils/studio/composer-default-model'
import {explicitModelSelection} from '@/utils/studio/explicit-model-selection'
import {isNodeBatchExecutable, listGroupExecutableNodeIds} from '@/utils/studio/group-actions'
import {planStoryboardCompositionSubmit} from '@/utils/studio/storyboard-composition-submit'

export type GroupImageExecution = {
    id: string
    title: string
    status: 'pending' | 'running' | 'completed' | 'accepted' | 'failed'
    reason?: string
}

type GroupImageRuntime = Pick<
    CanvasProjectWorkspaceRuntime,
    'canEdit' | 'canMutate' | 'canUseFeature' | 'isNodeBusy' | 'generateNodeResult'
>

const imageMode = (data: {mediaUrl?: string; composerRefs?: {mediaKind: string}[]}) =>
    canvasGenerationCapability(
        'image',
        Boolean(data.mediaUrl || data.composerRefs?.some((ref) => ref.mediaKind === 'image'))
    )

export async function executeGroupImages(input: {
    scopeKey: string
    groupId: string
    nodes: GroupImageExecution[]
    runtime: GroupImageRuntime
    onUpdate: (node: GroupImageExecution) => void
}) {
    const {scopeKey, groupId, nodes, runtime, onUpdate} = input
    const readNode = (id: string) => {
        const store = useUiStore.getState()
        if (store.scopeKey !== scopeKey)
            throw new Error(translateGlobal('components.supporting.hooks.studio.execute.group.images.886a8b10'))
        const node = store.nodes.find((item) => item.id === id)
        if (!node) throw new Error(translateGlobal('components.supporting.hooks.studio.execute.group.images.97ce2822'))
        if (!store.groups.some((group) => group.id === groupId && group.childIds.includes(id))) {
            throw new Error(translateGlobal('components.supporting.hooks.studio.execute.group.images.b1c0ee85'))
        }
        if (!isNodeBatchExecutable(node))
            throw new Error(translateGlobal('components.supporting.hooks.studio.execute.group.images.b2e1cb30'))
        if (runtime.isNodeBusy(id))
            throw new Error(translateGlobal('components.supporting.hooks.studio.execute.group.images.f6bab239'))
        return node
    }

    for (const entry of nodes) {
        onUpdate({...entry, status: 'running'})
        try {
            let node = readNode(entry.id)
            if (!runtime.canEdit || !runtime.canUseFeature('canvas.generate')) {
                throw new Error(translateGlobal('components.supporting.hooks.studio.execute.group.images.ee5e93f1'))
            }
            if (!runtime.canMutate)
                throw new Error(translateGlobal('components.supporting.hooks.studio.execute.group.images.396a4714'))

            if (!node.data.model?.trim()) {
                const mode = imageMode(node.data)
                const models = await canvasUserModelList({modelType: 'image', generateMode: mode})
                node = readNode(entry.id)
                if (!node.data.model?.trim()) {
                    if (imageMode(node.data) !== mode)
                        throw new Error(
                            translateGlobal('components.supporting.hooks.studio.execute.group.images.825826a5')
                        )
                    const available = compatibleCanvasGenerationModels(models, 'image', mode === 'image_to_image')
                    const model = pickComposerDefaultModel(available)
                    if (!model)
                        throw new Error(
                            mode === 'image_to_image'
                                ? translateGlobal('components.supporting.hooks.studio.execute.group.images.1e7994bd')
                                : translateGlobal('components.supporting.hooks.studio.execute.group.images.b9d042fb')
                        )
                    useUiStore
                        .getState()
                        .updateNodeData(
                            entry.id,
                            explicitModelSelection('image', model, node.data.generationOptions ?? {})
                        )
                }
            }

            let prompt = node.data.prompt ?? ''
            if (node.data.storyboardCompositionId) {
                const plan = planStoryboardCompositionSubmit({node, userPrompt: prompt})
                if ('error' in plan) throw new Error(plan.error)
                prompt = plan.finalPrompt
            }
            if (!prompt.trim())
                throw new Error(translateGlobal('components.supporting.hooks.studio.execute.group.images.a0b61bdc'))

            const result = await runtime.generateNodeResult('image', entry.id, prompt)
            if (result.status === 'blocked') throw new Error(result.reason)
            onUpdate({
                ...entry,
                status: result.status,
                reason: result.status === 'accepted' ? result.reason : undefined
            })
        } catch (error: unknown) {
            onUpdate({
                ...entry,
                status: 'failed',
                reason: canvasErrorMessage(
                    error,
                    translateGlobal('components.supporting.hooks.studio.execute.group.images.b3b13e5d')
                )
            })
        }
    }
}

export async function executeLegacyGroupImages(childIds: string[]): Promise<number> {
    const store = useUiStore.getState()
    const ids = listGroupExecutableNodeIds(store.nodes, childIds)
    if (!ids.length) {
        message.warning(translateGlobal('components.supporting.hooks.studio.execute.group.images.edb011b7'))
        return 0
    }
    message.info(
        translateGlobal('components.supporting.hooks.studio.execute.group.images.2d22bde7', {p0: ids.length ?? ''})
    )
    let pools
    try {
        pools = await loadImageSubmitPools()
    } catch {
        message.error(translateGlobal('components.supporting.hooks.studio.execute.group.images.8b794c87'))
        return 0
    }
    let ok = 0
    for (const id of ids) {
        try {
            if (await submitImageNode(id, pools)) ok += 1
        } catch {}
    }
    if (ok)
        message.success(
            translateGlobal('components.supporting.hooks.studio.execute.group.images.4e7e2ce3', {
                p0: ok ?? '',
                p1: ids.length ?? ''
            })
        )
    else message.warning(translateGlobal('components.supporting.hooks.studio.execute.group.images.012c374a'))
    return ok
}
