'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useState} from 'react'
import {editorSourceChanged} from '@/utils/studio/editor-source'
import {message} from 'antd'
import {useCanvasGatewayIdentity} from './use-canvas-gateway-identity'
import {canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore} from '@/stores/canvas/ui'
import type {UserModelListByFuncGroupVO} from '@/types/business-api'
import type {CanvasNode, ImagePurpose} from '@/types'
import type {CanvasImageEditInput} from './use-canvas-project-workspace'
import {canvasUserModelListByFuncCodes} from '@/utils/business/model'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {findModelCapability, modelSupportsCapability} from '@/utils/model-capability'

export const IMAGE_EDIT_FUNC_CODES = [
    'canvas.image.redraw',
    'canvas.image.erase',
    'canvas.image.expand',
    'canvas.image.relight',
    'canvas.image.touch_edit',
    'canvas.image.emotion',
    'canvas.image.portrait_texture',
    'canvas.image.multi_view',
    'canvas.image.style_apply'
] as const

type EditFuncCode = (typeof IMAGE_EDIT_FUNC_CODES)[number]
type PendingEdit = {
    funcCode: EditFuncCode
    capabilityCode: CanvasImageEditInput['capabilityCode']
    modelCode: string
    purpose: ImagePurpose
    label: string
    prompt: string
    expectedImageCount?: number
}

export function useCanvasImageEdit(sourceNode: CanvasNode) {
    const translate = useTranslation()
    const {canvasCurrentResultId: resultId, canvasPrimaryResourceId: resourceId, mediaUrl} = sourceNode.data
    const expectedSource = useMemo(() => ({resultId, resourceId, mediaUrl}), [resultId, resourceId, mediaUrl])
    const assertSourceCurrent = useCallback(
        (source: CanvasNode) => {
            const state = useUiStore.getState()
            const session = state.imageEditSession ?? state.touchEditSession ?? state.layerSplitSession
            if (
                editorSourceChanged(expectedSource, source) ||
                (session?.nodeId === source.id && editorSourceChanged(session.sourceIdentity, source))
            ) {
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.e09566f3'))
            }
        },
        [expectedSource, translate]
    )
    const runtime = useCanvasProjectRuntime()
    const {identity, connected} = useCanvasGatewayIdentity()
    const enabled = Boolean(runtime)
    const projectId = runtime?.project?.projectId
    const catalogKey = connected && projectId ? `${identity}:${projectId}` : ''
    const [catalogState, setCatalogState] = useState<{
        key: string
        groups: UserModelListByFuncGroupVO[]
        error: string
    }>({key: '', groups: [], error: ''})
    const catalog = useMemo(
        () => (catalogKey && catalogState.key === catalogKey ? catalogState.groups : []),
        [catalogState, catalogKey]
    )
    const loading = enabled && Boolean(catalogKey) && catalogState.key !== catalogKey
    const error = catalogKey && catalogState.key === catalogKey ? catalogState.error : ''
    const disabledReason =
        !connected && enabled
            ? translate('components.supporting.hooks.studio.use.canvas.image.edit.3af34dc2')
            : !runtime?.canEdit
              ? translate('components.supporting.hooks.studio.use.canvas.image.edit.1ec4b019')
              : !runtime.canUseFeature('canvas.generate')
                ? translate('components.supporting.hooks.studio.use.canvas.image.edit.ee5e93f1')
                : runtime.isNodeBusy(sourceNode.id)
                  ? translate('components.supporting.hooks.studio.use.canvas.image.edit.6eb19cb8')
                  : ''

    useEffect(() => {
        if (!enabled || !projectId || !catalogKey) return
        let active = true
        void canvasUserModelListByFuncCodes(IMAGE_EDIT_FUNC_CODES, String(projectId))
            .then((groups) => {
                if (active) setCatalogState({key: catalogKey, groups, error: ''})
            })
            .catch((reason: unknown) => {
                if (active)
                    setCatalogState({
                        key: catalogKey,
                        groups: [],
                        error:
                            reason instanceof Error
                                ? reason.message
                                : translate('components.supporting.hooks.studio.use.canvas.image.edit.059673a8')
                    })
            })
        return () => {
            active = false
        }
    }, [enabled, projectId, catalogKey])

    const select = useCallback(
        (funcCode: EditFuncCode, capabilityCode: CanvasImageEditInput['capabilityCode'], modelCode?: string) => {
            const group = catalog.find((item) => item.funcCode === funcCode)
            const models = (group?.models ?? []).filter((model) => modelSupportsCapability(model, capabilityCode))
            const model = modelCode
                ? models.find((item) => item.modelCode === modelCode)
                : (models.find((item) => item.modelCode === group?.defaultModelCode) ?? models[0])
            const capability = findModelCapability(model, capabilityCode)
            return {models, model, capability}
        },
        [catalog]
    )

    const reserve = useCallback(
        (input: PendingEdit) => {
            if (!runtime || disabledReason)
                throw new Error(
                    disabledReason || translate('components.supporting.hooks.studio.use.canvas.image.edit.cba884d6')
                )
            const {model} = select(input.funcCode, input.capabilityCode, input.modelCode)
            if (!model) throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.83e687e7'))
            const store = useUiStore.getState()
            const source = store.nodes.find((item) => item.id === sourceNode.id)
            if (!source?.data.mediaUrl || source.data.kind !== 'image')
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.a7460827'))
            assertSourceCurrent(source)
            const resultId = store.deriveImageNode(
                source.id,
                source.data.generationOptions ?? {},
                input.purpose,
                input.label,
                input.prompt
            )
            if (!resultId)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.27b62ba4'))
            store.updateNodeData(resultId, {
                model: model.modelCode,
                modelName: model.modelName,
                modelCostCredits: model.costCredits,
                modelIsFree: model.isFree,
                ...(input.expectedImageCount
                    ? {
                          generationOptions: {
                              ...source.data.generationOptions,
                              count: input.expectedImageCount
                          }
                      }
                    : {}),
                imageToolOptions: {sourceNodeId: source.id, modelCode: model.modelCode}
            })
            runtime.reserveGenerationNode(resultId)
            return resultId
        },
        [runtime, disabledReason, select, sourceNode.id, assertSourceCurrent, translate]
    )

    const submit = useCallback(
        async (
            input: Omit<CanvasImageEditInput, 'sourceNodeId' | 'funcCode'> & {
                funcCode: EditFuncCode
                label: string
                purpose: ImagePurpose
                prompt: string
                targetId?: string
            }
        ) => {
            if (!runtime || disabledReason) {
                if (input.targetId) runtime?.releaseGenerationNode(input.targetId)
                message.warning(
                    disabledReason || translate('components.supporting.hooks.studio.use.canvas.image.edit.cba884d6')
                )
                return false
            }
            const {model} = select(input.funcCode, input.capabilityCode, input.modelCode)
            if (!model) {
                if (input.targetId) runtime.releaseGenerationNode(input.targetId)
                message.warning(translate('components.supporting.hooks.studio.use.canvas.image.edit.83e687e7'))
                return false
            }
            const initialStore = useUiStore.getState()
            const initialSource = initialStore.nodes.find((item) => item.id === sourceNode.id)
            if (!initialSource?.data.mediaUrl || initialSource.data.kind !== 'image') {
                if (input.targetId) runtime.releaseGenerationNode(input.targetId)
                message.error(translate('components.supporting.hooks.studio.use.canvas.image.edit.a7460827'))
                return false
            }
            try {
                assertSourceCurrent(initialSource)
            } catch (reason) {
                if (input.targetId) runtime.releaseGenerationNode(input.targetId)
                message.error(
                    reason instanceof Error
                        ? reason.message
                        : translate('components.supporting.hooks.studio.use.canvas.image.edit.18f0bd7e')
                )
                return false
            }
            const resultId = input.targetId ?? reserve(input)
            const key = `${initialStore.scopeKey}:${resultId}:image-edit`
            return runRequestSingleFlight(key, async () => {
                const store = useUiStore.getState()
                const source = store.nodes.find((item) => item.id === sourceNode.id)
                if (!source?.data.mediaUrl || source.data.kind !== 'image')
                    throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.a7460827'))
                const target = store.nodes.find((item) => item.id === resultId)
                const targetSourceNodeId =
                    target?.data.imageToolOptions?.sourceNodeId ||
                    target?.data.composerRefs?.find((ref) => ref.nodeId)?.nodeId
                if (!target || targetSourceNodeId !== source.id || target.data.model !== model.modelCode) {
                    runtime.releaseGenerationNode(resultId)
                    throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.620c7a54'))
                }
                try {
                    assertSourceCurrent(source)
                    return await runtime.generateNode('image', resultId, input.prompt, {
                        imageEdit: {
                            sourceNodeId: source.id,
                            modelCode: model.modelCode,
                            funcCode: input.funcCode,
                            capabilityCode: input.capabilityCode,
                            imageEdit: input.imageEdit,
                            expectedImageCount: input.expectedImageCount,
                            size: input.size,
                            parameters: input.parameters
                        }
                    })
                } catch (reason: unknown) {
                    message.error(
                        reason instanceof Error
                            ? reason.message
                            : translate('components.supporting.hooks.studio.use.canvas.image.edit.38c3a04c')
                    )
                    return false
                } finally {
                    runtime.releaseGenerationNode(resultId)
                }
            })
        },
        [runtime, disabledReason, select, sourceNode.id, reserve, assertSourceCurrent, translate]
    )

    const ensureSourceResource = useCallback(async () => {
        if (!runtime) throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.3837b0c1'))
        if (!connected) throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.3af34dc2'))
        const current = useUiStore.getState().nodes.find((item) => item.id === sourceNode.id)
        if (!current?.data.mediaUrl)
            throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.a7460827'))
        assertSourceCurrent(current)
        const resource = await runtime.resolveResourceReference(nodeToComposerRef(current))
        if (canvasQuoteIdentity() !== identity)
            throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.c2aeaea5'))
        const latest = useUiStore.getState().nodes.find((item) => item.id === sourceNode.id)
        if (!latest) throw new Error(translate('components.supporting.hooks.studio.use.canvas.image.edit.a7460827'))
        assertSourceCurrent(latest)
        return resource
    }, [runtime, sourceNode.id, identity, connected, assertSourceCurrent, translate])

    const release = useCallback((nodeId: string) => runtime?.releaseGenerationNode(nodeId), [runtime])

    return {
        active: enabled,
        loading,
        error,
        disabledReason,
        select,
        reserve,
        release,
        submit,
        ensureSourceResource,
        project: runtime?.project,
        uploadResource: runtime?.uploadResource
    }
}
