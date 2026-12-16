'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useState} from 'react'
import {message} from 'antd'
import {runStoryboardImageGenerateTask} from '@/hooks/use-storyboard-image-generate-task'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {UserModelListItem} from '@/types/business-api'
import {STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS} from '@/utils/ai-model-func-codes'
import {userModelListByFuncCodes} from '@/utils/business-api'
import {pickFirstNonEmptyModelPool, uniqueTrimmedCodes} from '@/utils/model-list-by-func-batch'
import {resolveStoryboardImageBinding as resolveStudioStoryboardImageBinding} from '@/utils/studio/image-action-capabilities'
import {
    consumePendingFlowStoryboardImageGenerate as consumePendingStudioFlowStoryboardImageGenerate,
    FLOW_GENERATE_STORYBOARD_IMAGE_EVENT as STUDIO_FLOW_GENERATE_STORYBOARD_IMAGE_EVENT
} from '@/utils/studio/flow-storyboard-media'
import {resolveComposerModelFromNode as resolveStudioComposerModelFromNode} from '@/utils/studio/composer-default-model'
import {buildStoryboardImageSubmission as buildStudioStoryboardImageSubmission} from '@/utils/studio/composer-submission'
import {useStudioFlowNodeTask} from './use-flow-node-task'

export function useStudioFlowStoryboardImageActions(node: StudioCanvasNode) {
    const translate = useTranslation()
    const panels = useCreationStore((state) => state.formData.storyboardScript.panels)
    const projectId = useCreationStore((state) => state.currentProjectId)
    const episodeId = useCreationStore((state) => state.currentEpisodeId)
    const [modelsLoading, setModelsLoading] = useState(true)
    const [storyboardModels, setStoryboardModels] = useState<UserModelListItem[]>([])
    const {runOnNode} = useStudioFlowNodeTask(node.id, node.data.title)
    const binding = useMemo(() => resolveStudioStoryboardImageBinding(node, panels), [node, panels])

    useEffect(() => {
        let active = true
        const codes = uniqueTrimmedCodes([...STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS])
        const pid = Number(projectId)
        const eid = Number(episodeId)
        void userModelListByFuncCodes(
            codes,
            Number.isFinite(pid) && pid > 0
                ? {projectId: pid, ...(Number.isFinite(eid) && eid >= 0 ? {episodeId: eid} : {})}
                : undefined
        )
            .then((groups) => {
                if (!active) return
                setStoryboardModels(pickFirstNonEmptyModelPool(groups, STORYBOARD_IMAGE_FUNC_CODE_FALLBACKS))
            })
            .catch(() => {
                if (active) setStoryboardModels([])
            })
            .finally(() => {
                if (active) setModelsLoading(false)
            })
        return () => {
            active = false
        }
    }, [episodeId, projectId])

    const submitDisabledReason = useMemo(() => {
        if (!binding.storyboardId)
            return translate('components.supporting.hooks.studio.use.flow.storyboard.image.actions.5b7e8537')
        if (modelsLoading)
            return translate('components.supporting.hooks.studio.use.flow.storyboard.image.actions.bb3fb202')
        if (!storyboardModels.length)
            return translate('components.supporting.hooks.studio.use.flow.storyboard.image.actions.c37ecb3f')
        return null
    }, [binding.storyboardId, modelsLoading, storyboardModels.length, translate])

    const resolveSubmission = useCallback(
        (prompt: string) => {
            if (submitDisabledReason || !binding.storyboardId) return null
            const latestNode = useStudioUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            const model = resolveStudioComposerModelFromNode(storyboardModels, latestNode) ?? storyboardModels[0]
            if (!model) return null
            return buildStudioStoryboardImageSubmission({
                node: latestNode,
                model,
                storyboardId: binding.storyboardId,
                prompt
            })
        },
        [binding.storyboardId, node, storyboardModels, submitDisabledReason]
    )

    const resolveBillingRequest = useCallback(
        (prompt: string) => resolveSubmission(prompt)?.billingRequest ?? null,
        [resolveSubmission]
    )

    const regenerate = useCallback(
        async (prompt: string) => {
            if (submitDisabledReason) {
                message.warning(submitDisabledReason)
                return false
            }
            const submission = resolveSubmission(prompt)
            if (!submission) return false
            const pid = Number(projectId)
            const eid = Number(episodeId)
            return runOnNode({
                label: translate('components.supporting.hooks.studio.use.flow.storyboard.image.actions.3b597472'),
                mediaKind: 'image',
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
        [episodeId, projectId, resolveSubmission, runOnNode, submitDisabledReason, translate]
    )

    useEffect(() => {
        const run = () => {
            void regenerate(node.data.prompt)
        }
        if (consumePendingStudioFlowStoryboardImageGenerate(node.id)) run()
        const handleGenerate = (event: Event) => {
            const nodeId = String((event as CustomEvent<{nodeId?: string}>).detail?.nodeId ?? '')
            if (nodeId !== node.id) return
            consumePendingStudioFlowStoryboardImageGenerate(node.id)
            run()
        }
        window.addEventListener(STUDIO_FLOW_GENERATE_STORYBOARD_IMAGE_EVENT, handleGenerate)
        return () => window.removeEventListener(STUDIO_FLOW_GENERATE_STORYBOARD_IMAGE_EVENT, handleGenerate)
    }, [node.data.prompt, node.id, regenerate])

    return {
        binding,
        storyboardModels,
        modelsLoading,
        submitDisabledReason,
        resolveBillingRequest,
        regenerate
    }
}
