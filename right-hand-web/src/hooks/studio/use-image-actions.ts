'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useState} from 'react'
import {message} from 'antd'
import {runStoryboardEditImageTask} from '@/hooks/use-storyboard-edit-image-task'
import {runStoryboardImageGenerateTask} from '@/hooks/use-storyboard-image-generate-task'
import {runStoryboardImageUpscaleTask} from '@/hooks/use-storyboard-image-upscale-task'
import {runStoryboardMultiViewGridImageTask} from '@/hooks/use-storyboard-multi-view-grid-image-task'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore} from '@/stores/canvas/ui'
import type {UserModelListItem} from '@/types/business-api'
import type {CanvasNode, ImagePurpose} from '@/types'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {
    AI_MODEL_FUNC_CODE,
    IMAGE_MULTI_GRID_FUNC_CODE_FALLBACKS,
    STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS
} from '@/utils/ai-model-func-codes'
import {userModelListByFuncCodes} from '@/utils/business-api'
import {
    modelsFromListByFuncGroups,
    pickFirstNonEmptyModelPool,
    uniqueTrimmedCodes
} from '@/utils/model-list-by-func-batch'
import {imageActionDisabledReason, resolveStoryboardImageBinding} from '@/utils/studio/image-action-capabilities'
import {ensureFreeStoryboardBinding} from '@/utils/studio/ensure-free-storyboard-binding'
import {resolveComposerModelFromNode} from '@/utils/studio/composer-default-model'
import {buildStoryboardEditImageSubmission, buildStoryboardImageSubmission} from '@/utils/studio/composer-submission'
import {planStoryboardCompositionSubmit} from '@/utils/studio/storyboard-composition-submit'
import {splitImageGrid} from '@/utils/studio/image-grid'
import type {TaskSseProgressInput} from '@/utils/task-sse-progress-text'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {runImageActionTask} from '@/hooks/studio/image-node-submit'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useModels} from '@/hooks/studio/use-catalog'
import {canvasGenerationCapability, compatibleCanvasGenerationModels} from '@/utils/studio/canvas-generation-models'
import {modelSupportsCapability} from '@/utils/model-capability'

type PoolName = 'edit' | 'upscale' | 'multiView' | 'nineGrid' | 'storyboard'
type ModelPools = Record<PoolName, UserModelListItem[]>

const EMPTY_POOLS: ModelPools = {edit: [], upscale: [], multiView: [], nineGrid: [], storyboard: []}

export function useImageActions(node: CanvasNode, options?: {resultNodeId?: string | null}) {
    const translate = useTranslation()
    const resultNodeId = options?.resultNodeId ?? null
    const canvasRuntime = useCanvasProjectRuntime()
    const hasCanvasImageReference = Boolean(
        node.data.mediaUrl || node.data.composerRefs?.some((ref) => ref.mediaKind === 'image')
    )
    const canvasModels = useModels('image', {
        enabled: Boolean(canvasRuntime),
        generateMode: canvasGenerationCapability('image', hasCanvasImageReference),
        canvas: Boolean(canvasRuntime)
    })
    const canvasUpscaleModels = useModels('image', {
        enabled: Boolean(canvasRuntime),
        generateMode: 'image_upscale',
        canvas: true
    })
    const panels = useCreationStore((state) => state.formData.storyboardScript.panels)
    const projectId = useCreationStore((state) => state.currentProjectId)
    const episodeId = useCreationStore((state) => state.currentEpisodeId)
    const deriveImageNode = useUiStore((state) => state.deriveImageNode)
    const addNode = useUiStore((state) => state.addNode)
    const addConnection = useUiStore((state) => state.addConnection)
    const [pools, setPools] = useState<ModelPools>(EMPTY_POOLS)
    const [modelsLoading, setModelsLoading] = useState(true)
    const [localGridBusy, setLocalGridBusy] = useState(false)
    const binding = useMemo(() => resolveStoryboardImageBinding(node, panels), [node, panels])

    useEffect(() => {
        let active = true
        const codes = uniqueTrimmedCodes([
            ...STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS,
            AI_MODEL_FUNC_CODE.IMAGE_EDIT,
            AI_MODEL_FUNC_CODE.IMAGE_UPSCALE,
            AI_MODEL_FUNC_CODE.IMAGE_MULTI_VIEW,
            ...IMAGE_MULTI_GRID_FUNC_CODE_FALLBACKS
        ])
        const pid = Number(projectId)
        const eid = Number(episodeId)
        void Promise.resolve()
            .then(() => {
                if (active) setModelsLoading(true)
                return userModelListByFuncCodes(
                    codes,
                    Number.isFinite(pid) && pid > 0
                        ? {projectId: pid, ...(Number.isFinite(eid) && eid >= 0 ? {episodeId: eid} : {})}
                        : undefined
                )
            })
            .then((groups) => {
                if (!active) return
                setPools({
                    edit: modelsFromListByFuncGroups(groups, AI_MODEL_FUNC_CODE.IMAGE_EDIT),
                    upscale: modelsFromListByFuncGroups(groups, AI_MODEL_FUNC_CODE.IMAGE_UPSCALE),
                    multiView: modelsFromListByFuncGroups(groups, AI_MODEL_FUNC_CODE.IMAGE_MULTI_VIEW),
                    nineGrid: pickFirstNonEmptyModelPool(groups, IMAGE_MULTI_GRID_FUNC_CODE_FALLBACKS),
                    storyboard: pickFirstNonEmptyModelPool(groups, STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS)
                })
            })
            .catch(() => {
                if (active) setPools(EMPTY_POOLS)
            })
            .finally(() => {
                if (active) setModelsLoading(false)
            })
        return () => {
            active = false
        }
    }, [episodeId, projectId])

    const reasonFor = useCallback(
        (action: PoolName | 'grid') => {
            const canvasMode = useUiStore.getState().canvasMode
            if (action === 'grid') {
                if (canvasRuntime && !canvasRuntime.canEdit)
                    return translate('components.supporting.hooks.studio.use.image.actions.1ec4b019')
                if (canvasRuntime && !canvasRuntime.canMutate)
                    return translate('components.supporting.hooks.studio.use.image.actions.396a4714')
                return node.data.mediaUrl
                    ? null
                    : translate('components.supporting.hooks.studio.use.image.actions.9657b90a')
            }
            if (canvasRuntime) {
                if (!canvasRuntime.canEdit)
                    return translate('components.supporting.hooks.studio.use.image.actions.1ec4b019')
                if (!canvasRuntime.canUseFeature('canvas.generate'))
                    return translate('components.supporting.hooks.studio.use.image.actions.ee5e93f1')
                if (canvasRuntime.isNodeBusy(node.id))
                    return translate('components.supporting.hooks.studio.use.image.actions.0111368f')
                if (action === 'upscale') {
                    if (!resultNodeId) return translate('components.supporting.hooks.studio.use.image.actions.18267801')
                    if (!node.data.mediaUrl)
                        return translate('components.supporting.hooks.studio.use.image.actions.9657b90a')
                    if (canvasRuntime.isNodeBusy(resultNodeId))
                        return translate('components.supporting.hooks.studio.use.image.actions.ee70073c')
                    if (canvasUpscaleModels.loading)
                        return translate('components.supporting.hooks.studio.use.image.actions.36ecc8b2')
                    if (!canvasUpscaleModels.data.some((model) => modelSupportsCapability(model, 'image_upscale')))
                        return translate('components.supporting.hooks.studio.use.image.actions.3ca0fa06')
                } else if (action === 'storyboard' || action === 'edit') {
                    if (canvasModels.loading)
                        return translate('components.supporting.hooks.studio.use.image.actions.1760667c')
                    const hasImageReference = Boolean(
                        node.data.mediaUrl || node.data.composerRefs?.some((ref) => ref.mediaKind === 'image')
                    )
                    if (!compatibleCanvasGenerationModels(canvasModels.data, 'image', hasImageReference).length) {
                        return hasImageReference
                            ? translate('components.supporting.hooks.studio.use.image.actions.1e7994bd')
                            : translate('components.supporting.hooks.studio.use.image.actions.b9d042fb')
                    }
                } else {
                    if (modelsLoading) return translate('components.supporting.hooks.studio.use.image.actions.a559d03d')
                    if (!pools[action].length)
                        return translate('components.supporting.hooks.studio.use.image.actions.7a97113f')
                }
                return null
            }
            if (action === 'storyboard') {
                if (canvasMode !== 'free' && !binding.storyboardId) {
                    return translate('components.supporting.hooks.studio.use.image.actions.f1330ae0')
                }
                if (modelsLoading) return translate('components.supporting.hooks.studio.use.image.actions.a559d03d')
                if (!pools.storyboard.length)
                    return translate('components.supporting.hooks.studio.use.image.actions.01e100bc')
                return null
            }
            return imageActionDisabledReason({
                node,
                binding,
                requiresRecord: action === 'upscale',
                modelAvailable: modelsLoading ? false : pools[action].length > 0,
                canvasMode
            })
        },
        [binding, canvasModels, canvasRuntime, canvasUpscaleModels, modelsLoading, node, pools, resultNodeId, translate]
    )

    const resolveStoryboardIdForSubmit = useCallback(async (): Promise<number | null> => {
        const latestNode = useUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
        const existing = Number(latestNode.data.storyboardId)
        if (Number.isFinite(existing) && existing > 0) return existing

        const canvasMode = useUiStore.getState().canvasMode
        if (canvasMode !== 'free') {
            message.warning(translate('components.supporting.hooks.studio.use.image.actions.4ed67655'))
            return null
        }

        const ensured = await ensureFreeStoryboardBinding({
            nodeId: node.id,
            projectId,
            episodeId,
            title: latestNode.data.title
        })
        if ('error' in ensured) {
            message.warning(ensured.error)
            return null
        }
        return ensured.storyboardId
    }, [episodeId, node, projectId, translate])

    const writeImageResultToNode = useCallback(
        (targetId: string, label: string, prompt: string, purpose?: ImagePurpose) => {
            const store = useUiStore.getState()
            const target = store.nodes.find((item) => item.id === targetId)
            if (!target) return null
            store.updateNodeData(targetId, {
                status: 'queued',
                prompt: prompt.trim() || target.data.prompt,
                imagePurpose: purpose ?? target.data.imagePurpose ?? 'generic',
                resultSummary: undefined,
                errorMessage: undefined,
                mediaUrl: undefined
            })
            store.selectNodes([targetId])
            return targetId
        },
        []
    )

    const createDerived = useCallback(
        (
            label: string,
            prompt: string,
            purpose?: ImagePurpose,
            generationOptions?: CanvasNode['data']['generationOptions']
        ) => {
            if (resultNodeId) {
                return writeImageResultToNode(resultNodeId, label, prompt, purpose)
            }
            const latestNode = useUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            if (latestNode.data.storyboardCompositionId && !String(latestNode.data.mediaUrl || '').trim()) {
                return writeImageResultToNode(latestNode.id, label, prompt, purpose)
            }
            return deriveImageNode(
                node.id,
                structuredClone(generationOptions ?? latestNode.data.generationOptions ?? {}),
                purpose ?? latestNode.data.imagePurpose ?? 'generic',
                label,
                prompt
            )
        },
        [deriveImageNode, node, resultNodeId, writeImageResultToNode]
    )

    const runTask = useCallback(
        async (input: {
            label: string
            prompt: string
            purpose?: ImagePurpose
            generationOptions?: CanvasNode['data']['generationOptions']
            model?: UserModelListItem
            execute: (callbacks: {
                onSubmitted: (info: {taskId: number}) => void
                onProgress: (info: TaskSseProgressInput & {percent?: number}) => void
            }) => Promise<{
                ok: boolean
                errorMessage?: string
                deferred?: boolean
                imageUrl?: string | null
                recordId?: number | null
                items?: Array<{imageUrl?: string; recordId?: number; imageId?: number}>
            }>
        }) => {
            const targetId = createDerived(input.label, input.prompt, input.purpose, input.generationOptions)
            if (!targetId) return false
            if (input.model)
                useUiStore.getState().updateNodeData(targetId, {
                    model: input.model.modelCode,
                    modelName: input.model.modelName,
                    modelCostCredits: undefined,
                    modelIsFree: undefined
                })
            return runImageActionTask({
                sourceNodeId: node.id,
                sourceTitle: node.data.title,
                targetId,
                label: input.label,
                execute: input.execute
            })
        },
        [createDerived, node.data.title, node.id]
    )

    const edit = useCallback(
        async (
            prompt: string,
            label = translate('components.supporting.hooks.studio.use.image.actions.8fe324b6'),
            purpose?: ImagePurpose,
            options?: {
                referenceImage?: string
                generationOptions?: CanvasNode['data']['generationOptions']
                modelCode?: string
                expectedSourceUrl?: string
                isCurrent?: () => boolean
            }
        ) => {
            const reason = reasonFor('edit')
            if (reason) {
                message.warning(reason)
                return false
            }
            if (canvasRuntime) {
                const latestNode = useUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
                return canvasRuntime.generateNode('image', latestNode.id, prompt)
            }
            const requestKey = `${useUiStore.getState().scopeKey}:${node.id}`
            return runRequestSingleFlight(`${requestKey}:image-edit-submit`, async () => {
                const storyboardId = await resolveStoryboardIdForSubmit()
                if (!storyboardId || (options?.isCurrent && !options.isCurrent())) return false
                const latestNode = useUiStore.getState().nodes.find((item) => item.id === node.id)
                if (
                    !latestNode ||
                    (options?.expectedSourceUrl && latestNode.data.mediaUrl !== options.expectedSourceUrl)
                )
                    return false
                const model = options?.modelCode
                    ? pools.edit.find((item) => item.modelCode === options.modelCode)
                    : (resolveComposerModelFromNode(pools.edit, latestNode) ?? pools.edit[0])
                if (!model) return false
                const generationOptions = {...latestNode.data.generationOptions, ...options?.generationOptions}
                const submission = buildStoryboardEditImageSubmission({
                    node: {...latestNode, data: {...latestNode.data, generationOptions}},
                    model,
                    storyboardId,
                    prompt,
                    referenceImage: options?.referenceImage
                })
                if (!submission) return false
                return await runTask({
                    label,
                    prompt,
                    purpose,
                    generationOptions,
                    model,
                    execute: (callbacks) => runStoryboardEditImageTask({...submission.body, ...callbacks})
                })
            })
        },
        [canvasRuntime, node, pools.edit, reasonFor, resolveStoryboardIdForSubmit, runTask, translate]
    )

    const upscale = useCallback(
        async (settings?: {modelCode: string; sourceWidth: number; sourceHeight: number; scale: 2 | 4 | 6}) => {
            const reason = reasonFor('upscale')
            if (reason) {
                message.warning(reason)
                return false
            }
            if (canvasRuntime) {
                if (!resultNodeId || !settings) {
                    message.warning(translate('components.supporting.hooks.studio.use.image.actions.6f7688be'))
                    return false
                }
                return canvasRuntime.generateNode('image', resultNodeId, '', {
                    imageUpscale: {sourceNodeId: node.id, ...settings}
                })
            }
            const model = pools.upscale.find((item) => item.modelCode === settings?.modelCode) ?? pools.upscale[0]!
            return runTask({
                label: translate('components.supporting.hooks.studio.use.image.actions.70b26cf9'),
                prompt: node.data.prompt,
                execute: (callbacks) =>
                    runStoryboardImageUpscaleTask({
                        genRecordId: binding.genRecordId!,
                        modelCode: model.modelCode,
                        resolution: model.defaultSizeCode || '2K',
                        ...callbacks
                    })
            })
        },
        [
            binding.genRecordId,
            canvasRuntime,
            node.data.prompt,
            node.id,
            pools.upscale,
            reasonFor,
            resultNodeId,
            runTask,
            translate
        ]
    )

    const multiView = useCallback(
        async (
            anglePrompt: string,
            options?: {
                imageUrl?: string
                label?: string
                purpose?: ImagePurpose
                model?: UserModelListItem
            }
        ) => {
            const model = options?.model ?? pools.multiView[0]
            if (!model) {
                message.warning(
                    reasonFor('multiView') || translate('components.supporting.hooks.studio.use.image.actions.d85c27ad')
                )
                return false
            }
            const reason = options?.model ? null : reasonFor('multiView')
            if (reason) {
                message.warning(reason)
                return false
            }
            const prompt = anglePrompt.trim()
            if (!prompt) {
                message.warning(translate('components.supporting.hooks.studio.use.image.actions.f1ae097c'))
                return false
            }
            if (canvasRuntime) return canvasRuntime.generateNode('image', node.id, anglePrompt)
            const storyboardId = await resolveStoryboardIdForSubmit()
            if (!storyboardId) return false
            const latestNode = useUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            const imageUrl = String(options?.imageUrl || latestNode.data.mediaUrl || '').trim()
            if (!imageUrl) {
                message.warning(translate('components.supporting.hooks.studio.use.image.actions.9657b90a'))
                return false
            }
            return runTask({
                label: options?.label || translate('components.supporting.hooks.studio.use.image.actions.681dbb1a'),
                prompt: translate('components.supporting.hooks.studio.use.image.actions.5baa677a', {
                    p0: latestNode.data.prompt ?? '',
                    p1: prompt ?? ''
                }).trim(),
                purpose: options?.purpose,
                execute: (callbacks) =>
                    runStoryboardMultiViewGridImageTask({
                        storyboardId,
                        imageUrl,
                        angles: [prompt],
                        modelCode: model.modelCode,
                        aspectRatio:
                            latestNode.data.generationOptions?.aspectRatio || model.defaultAspectRatio || '1:1',
                        ...callbacks
                    })
            })
        },
        [canvasRuntime, node, pools.multiView, reasonFor, resolveStoryboardIdForSubmit, runTask, translate]
    )

    const runStoryboardComposition = useCallback(
        async (userPrompt: string) => {
            const latest = useUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            const planned = planStoryboardCompositionSubmit({node: latest, userPrompt})
            if ('error' in planned) {
                message.warning(planned.error)
                return false
            }

            if (planned.route === 'multi_view' || planned.route === 'nine_grid') {
                const gridModel =
                    planned.route === 'nine_grid'
                        ? (pools.nineGrid[0] ?? pools.multiView[0])
                        : (pools.multiView[0] ?? pools.nineGrid[0])
                if (gridModel) {
                    return multiView(planned.finalPrompt, {
                        imageUrl: planned.referenceImage,
                        label: planned.label,
                        purpose: planned.purpose,
                        model: gridModel
                    })
                }
                return edit(planned.finalPrompt, planned.label, planned.purpose, {
                    referenceImage: planned.referenceImage
                })
            }

            return edit(planned.finalPrompt, planned.label, planned.purpose, {
                referenceImage: planned.referenceImage
            })
        },
        [edit, multiView, node, pools.multiView, pools.nineGrid]
    )

    const regenerate = useCallback(
        async (promptOverride?: string) => {
            const reason = reasonFor('storyboard')
            if (reason) {
                message.warning(reason)
                return false
            }
            const latestNode = useUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            const prompt = promptOverride?.trim() || latestNode.data.prompt
            if (canvasRuntime) {
                const canvasPrompt = promptOverride ?? latestNode.data.prompt
                return canvasRuntime.generateNode('image', latestNode.id, canvasPrompt)
            }
            const storyboardId = await resolveStoryboardIdForSubmit()
            if (!storyboardId) return false
            const model = resolveComposerModelFromNode(pools.storyboard, latestNode) ?? pools.storyboard[0]
            if (!model) return false
            const pid = Number(projectId)
            const eid = Number(episodeId)
            const submission = buildStoryboardImageSubmission({
                node: latestNode,
                model,
                storyboardId,
                prompt
            })
            return runTask({
                label: translate('components.supporting.hooks.studio.use.image.actions.68a267f5'),
                prompt,
                execute: (callbacks) =>
                    runStoryboardImageGenerateTask({
                        body: submission.body,
                        projectEpisode:
                            Number.isFinite(pid) && pid > 0 && Number.isFinite(eid) && eid >= 0
                                ? {projectId: pid, episodeId: eid}
                                : null,
                        ...callbacks
                    })
            })
        },
        [
            canvasRuntime,
            episodeId,
            node,
            pools.storyboard,
            projectId,
            reasonFor,
            resolveStoryboardIdForSubmit,
            runTask,
            translate
        ]
    )

    const resolveBillingRequest = useCallback(
        (prompt: string) => {
            if (canvasRuntime) return null
            const latestNode = useUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            const storyboardId = Number(latestNode.data.storyboardId)
            if (!Number.isFinite(storyboardId) || storyboardId <= 0) return null
            if (latestNode.data.mediaUrl) {
                const model = resolveComposerModelFromNode(pools.edit, latestNode) ?? pools.edit[0]
                return model
                    ? (buildStoryboardEditImageSubmission({
                          node: latestNode,
                          model,
                          storyboardId,
                          prompt
                      })?.billingRequest ?? null)
                    : null
            }
            const model = resolveComposerModelFromNode(pools.storyboard, latestNode) ?? pools.storyboard[0]
            return model
                ? buildStoryboardImageSubmission({
                      node: latestNode,
                      model,
                      storyboardId,
                      prompt
                  }).billingRequest
                : null
        },
        [canvasRuntime, node, pools.edit, pools.storyboard]
    )

    const splitGrid = useCallback(
        async (size: 2 | 3) => {
            const reason = reasonFor('grid')
            if (reason || localGridBusy) {
                if (reason) message.warning(reason)
                return false
            }
            setLocalGridBusy(true)
            try {
                if (canvasRuntime) {
                    await runRequestSingleFlight(
                        `image-grid:${useUiStore.getState().scopeKey}:${node.id}:${size}`,
                        async () => {
                            const result = await canvasRuntime.splitImage(node.id, size, size)
                            if (result.outputs.length !== size * size)
                                throw new Error(
                                    translate('components.supporting.hooks.studio.use.image.actions.c25af329')
                                )
                            const source = useUiStore.getState().nodes.find((item) => item.id === node.id)
                            if (!source)
                                throw new Error(
                                    translate('components.supporting.hooks.studio.use.image.actions.b3c8d4cf')
                                )
                            const sourceResourceId = String(
                                source.data.canvasPrimaryResourceId || source.data.canvasResourceIds?.[0] || ''
                            )
                            useUiStore.getState().beginGraphTransaction()
                            try {
                                for (const output of result.outputs) {
                                    const row = output.row ?? Math.floor(output.index / size)
                                    const col = output.col ?? output.index % size
                                    addNode(
                                        'image',
                                        {
                                            x: source.position.x + 310 + col * 42,
                                            y: source.position.y + row * 42
                                        },
                                        {
                                            title: translate(
                                                'components.supporting.hooks.studio.use.image.actions.efe644b4',
                                                {
                                                    p0: source.data.title ?? '',
                                                    p1: String(output.index + 1).padStart(2, '0') ?? ''
                                                }
                                            ),
                                            subtitle: translate(
                                                'components.supporting.hooks.studio.use.image.actions.0e33c9a6',
                                                {p0: source.data.title ?? ''}
                                            ),
                                            zoneId: source.data.zoneId,
                                            status: 'success',
                                            mediaKind: 'image',
                                            mediaUrl: output.resourceUrl,
                                            mediaAspectRatio: output.width / output.height,
                                            canvasResourceIds: [String(output.resourceId)],
                                            canvasPrimaryResourceId: String(output.resourceId),
                                            imagePurpose: 'reference',
                                            composerHidden: true,
                                            imageSplitOrigin: {
                                                sourceNodeId: source.id,
                                                sourceResourceId,
                                                row,
                                                col,
                                                x: output.x,
                                                y: output.y,
                                                width: output.width,
                                                height: output.height
                                            },
                                            resultSummary: translate(
                                                'components.supporting.hooks.studio.use.image.actions.1add434c',
                                                {
                                                    p0: size,
                                                    p1: size,
                                                    p2: output.index + 1
                                                }
                                            )
                                        },
                                        {nodeId: source.id, role: 'source', kind: 'reference'}
                                    )
                                }
                            } finally {
                                useUiStore.getState().commitGraphTransaction()
                            }
                            await canvasRuntime.saveNow()
                        }
                    )
                    message.success(
                        translate('components.supporting.hooks.studio.use.image.actions.d7dbfbb8', {p0: size * size})
                    )
                    return true
                }
                const files = await splitImageGrid(node.data.mediaUrl!, {
                    rows: size,
                    columns: size,
                    fileBaseName: `${node.data.title}-${size}x${size}`
                })
                const source = useUiStore.getState().nodes.find((item) => item.id === node.id)
                let successCount = 0
                for (let index = 0; index < files.length; index += 1) {
                    const mediaUrl = await uploadImageToOssWithToast(files[index]!, () => undefined)
                    if (!mediaUrl) continue
                    const targetId = addNode(
                        'image',
                        source
                            ? {
                                  x: source.position.x + 310 + (index % size) * 42,
                                  y: source.position.y + Math.floor(index / size) * 42
                              }
                            : undefined,
                        {
                            title: translate('components.supporting.hooks.studio.use.image.actions.efe644b4', {
                                p0: node.data.title,
                                p1: String(index + 1).padStart(2, '0')
                            }),
                            subtitle: translate('components.supporting.hooks.studio.use.image.actions.972f3101', {
                                p0: node.data.title
                            }),
                            zoneId: node.data.zoneId,
                            status: 'success',
                            mediaKind: 'image',
                            mediaUrl,
                            imagePurpose: node.data.imagePurpose ?? 'reference',
                            composerHidden: true,
                            prompt: node.data.prompt,
                            storyboardId: node.data.storyboardId,
                            resultSummary: translate('components.supporting.hooks.studio.use.image.actions.e37475dd', {
                                p0: size,
                                p1: size,
                                p2: index + 1
                            })
                        }
                    )
                    addConnection(
                        {source: node.id, target: targetId, sourceHandle: null, targetHandle: null},
                        'reference'
                    )
                    successCount += 1
                }
                if (!successCount)
                    throw new Error(translate('components.supporting.hooks.studio.use.image.actions.27588f15'))
                message.success(
                    translate('components.supporting.hooks.studio.use.image.actions.04571530', {p0: successCount})
                )
                return true
            } catch (error: unknown) {
                message.error(
                    (error as Error)?.message ||
                        translate('components.supporting.hooks.studio.use.image.actions.c41e71fd')
                )
                return false
            } finally {
                setLocalGridBusy(false)
            }
        },
        [addConnection, addNode, canvasRuntime, localGridBusy, node, reasonFor, translate]
    )

    return {
        binding,
        pools,
        canvasUpscaleModels,
        modelsLoading,
        localGridBusy,
        reasonFor,
        resolveBillingRequest,
        edit,
        upscale,
        multiView,
        regenerate,
        splitGrid,
        runStoryboardComposition
    }
}

export type ImageActions = ReturnType<typeof useImageActions>
