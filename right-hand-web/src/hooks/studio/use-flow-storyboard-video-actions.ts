'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useState} from 'react'
import {message} from 'antd'
import {
    runStoryboardGridVideoGenerateTask,
    runStoryboardImageVideoGenerateTask,
    runStoryboardMultiVideoGenerateTask
} from '@/hooks/use-storyboard-video-generate-task'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {UserModelListItem} from '@/types/business-api'
import {
    normalizeCreationMode,
    resolveBatchStoryboardVideoModelFuncCodes,
    skipsStoryboardImageGeneration
} from '@/utils/creation-mode-ui-rules'
import {userModelListByFuncCodes} from '@/utils/business-api'
import {pickFirstNonEmptyModelPool, uniqueTrimmedCodes} from '@/utils/model-list-by-func-batch'
import {parseModelCapability} from '@/utils/model-capability'
import {readRecommendedDurationSeconds, resolveVideoDurationOption} from '@/utils/resolve-video-duration-option'
import {fetchUserStoryboardDetailOnce} from '@/utils/storyboard-detail-once'
import {
    FLOW_GENERATE_VIDEO_EVENT as STUDIO_FLOW_GENERATE_VIDEO_EVENT,
    resolvePairedStoryboardImageUrl
} from '@/utils/studio/flow-storyboard-media'
import {resolveComposerModelFromNode as resolveStudioComposerModelFromNode} from '@/utils/studio/composer-default-model'
import {buildStoryboardVideoSubmission as buildStudioStoryboardVideoSubmission} from '@/utils/studio/composer-submission'
import {useStudioFlowNodeTask} from './use-flow-node-task'

export function useStudioFlowStoryboardVideoActions(node: StudioCanvasNode) {
    const translate = useTranslation()
    const projectId = useCreationStore((state) => state.currentProjectId)
    const episodeId = useCreationStore((state) => state.currentEpisodeId)
    const creationMode = useCreationStore((state) => state.formData.globalSetting.creationMode)
    const nodes = useStudioUiStore((state) => state.nodes)
    const [modelsLoading, setModelsLoading] = useState(true)
    const [models, setModels] = useState<UserModelListItem[]>([])
    const {runOnNode} = useStudioFlowNodeTask(node.id, node.data.title)
    const storyboardId = Number(node.data.flowBinding?.serverId ?? node.data.storyboardId)
    const storyboardImageUrl = useMemo(() => resolvePairedStoryboardImageUrl(node, nodes), [node, nodes])
    const mode = normalizeCreationMode(creationMode)
    const needsImage = !skipsStoryboardImageGeneration(mode)

    useEffect(() => {
        let active = true
        const pid = Number(projectId)
        const eid = Number(episodeId)
        const codes = uniqueTrimmedCodes(resolveBatchStoryboardVideoModelFuncCodes(mode))
        void userModelListByFuncCodes(
            codes,
            Number.isFinite(pid) && pid > 0
                ? {projectId: pid, ...(Number.isFinite(eid) && eid >= 0 ? {episodeId: eid} : {})}
                : undefined
        )
            .then((groups) => {
                if (!active) return
                setModels(pickFirstNonEmptyModelPool(groups, codes))
            })
            .catch(() => {
                if (active) setModels([])
            })
            .finally(() => {
                if (active) setModelsLoading(false)
            })
        return () => {
            active = false
        }
    }, [episodeId, mode, projectId])

    const submitDisabledReason = useMemo(() => {
        if (!Number.isFinite(storyboardId) || storyboardId <= 0)
            return translate('components.supporting.hooks.studio.use.flow.storyboard.video.actions.032a5351')
        if (modelsLoading)
            return translate('components.supporting.hooks.studio.use.flow.storyboard.video.actions.d5286186')
        if (!models.length)
            return translate('components.supporting.hooks.studio.use.flow.storyboard.video.actions.7a6be1f9')
        if (needsImage && !storyboardImageUrl)
            return translate('components.supporting.hooks.studio.use.flow.storyboard.video.actions.be5d6c7d')
        return null
    }, [models.length, modelsLoading, needsImage, storyboardId, storyboardImageUrl, translate])

    const resolveSubmission = useCallback(
        (prompt: string) => {
            if (submitDisabledReason) return null
            const latestNode = useStudioUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            const model = resolveStudioComposerModelFromNode(models, latestNode) ?? models[0]
            if (!model) return null
            return buildStudioStoryboardVideoSubmission({
                node: latestNode,
                model,
                storyboardId,
                prompt,
                creationMode: mode,
                needsImage,
                storyboardImageUrl
            })
        },
        [mode, models, needsImage, node, storyboardId, storyboardImageUrl, submitDisabledReason]
    )

    const resolveBillingRequest = useCallback(
        (prompt: string) => resolveSubmission(prompt)?.billingRequest ?? null,
        [resolveSubmission]
    )

    const resolveSubmissionForGenerate = useCallback(
        async (prompt: string) => {
            const latestNode = useStudioUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            const model = resolveStudioComposerModelFromNode(models, latestNode) ?? models[0]
            if (!model) return null

            let recommendedDurationSeconds = latestNode.data.recommendedDurationSeconds ?? null
            let recommendedDurationSource = latestNode.data.recommendedDurationSource
            let recommendedDurationDescription = latestNode.data.recommendedDurationDescription
            try {
                const detail = await fetchUserStoryboardDetailOnce(storyboardId, {force: true})
                recommendedDurationSeconds = readRecommendedDurationSeconds(detail)
                recommendedDurationSource = detail.recommendedDurationSource
                recommendedDurationDescription = detail.recommendedDurationDescription
            } catch {}

            const snapshot = parseModelCapability(model)
            const duration =
                recommendedDurationSeconds == null
                    ? (latestNode.data.generationOptions?.duration ?? snapshot.defaultDurationSeconds)
                    : resolveVideoDurationOption({
                          recommendedDurationSeconds,
                          durationOptions: snapshot.durationOptions,
                          defaultDurationSeconds: snapshot.defaultDurationSeconds
                      })
            const effectiveNode: StudioCanvasNode = {
                ...latestNode,
                data: {
                    ...latestNode.data,
                    recommendedDurationSeconds,
                    recommendedDurationSource,
                    recommendedDurationDescription,
                    generationOptions: {
                        ...latestNode.data.generationOptions,
                        duration
                    }
                }
            }
            useStudioUiStore.getState().updateNodeData(node.id, {
                recommendedDurationSeconds,
                recommendedDurationSource,
                recommendedDurationDescription,
                generationOptions: effectiveNode.data.generationOptions
            })
            return buildStudioStoryboardVideoSubmission({
                node: effectiveNode,
                model,
                storyboardId,
                prompt,
                creationMode: mode,
                needsImage,
                storyboardImageUrl
            })
        },
        [mode, models, needsImage, node, storyboardId, storyboardImageUrl]
    )

    const generate = useCallback(
        async (prompt: string) => {
            if (submitDisabledReason) {
                message.warning(submitDisabledReason)
                return false
            }
            const submission = await resolveSubmissionForGenerate(prompt)
            if (!submission) return false
            return runOnNode({
                label: translate('components.supporting.hooks.studio.use.flow.storyboard.video.actions.201273e6'),
                mediaKind: 'video',
                execute: async (callbacks) => {
                    const result =
                        submission.kind === 'grid'
                            ? await runStoryboardGridVideoGenerateTask({body: submission.body, ...callbacks})
                            : submission.kind === 'image'
                              ? await runStoryboardImageVideoGenerateTask({
                                    body: submission.body,
                                    ...callbacks
                                })
                              : await runStoryboardMultiVideoGenerateTask({body: submission.body, ...callbacks})
                    if (!result.ok) return result
                    const data = result.data as {videoUrl?: string; finalVideoUrl?: string} | undefined
                    return {
                        ok: true,
                        videoUrl: String(data?.videoUrl || data?.finalVideoUrl || '').trim() || undefined
                    }
                }
            })
        },
        [resolveSubmissionForGenerate, runOnNode, submitDisabledReason, translate]
    )

    useEffect(() => {
        const handleGenerate = (event: Event) => {
            const nodeId = String((event as CustomEvent<{nodeId?: string}>).detail?.nodeId ?? '')
            if (nodeId !== node.id) return
            void generate(node.data.prompt)
        }
        window.addEventListener(STUDIO_FLOW_GENERATE_VIDEO_EVENT, handleGenerate)
        return () => window.removeEventListener(STUDIO_FLOW_GENERATE_VIDEO_EVENT, handleGenerate)
    }, [generate, node.data.prompt, node.id])

    return {models, modelsLoading, submitDisabledReason, resolveBillingRequest, generate}
}
