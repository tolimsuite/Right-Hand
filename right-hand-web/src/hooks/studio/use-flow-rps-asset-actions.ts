'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useMemo, useState} from 'react'
import {message} from 'antd'
import {runEditImageTask} from '@/hooks/use-edit-image-task'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {UserModelListItem} from '@/types/business-api'
import {AI_MODEL_FUNC_CODE} from '@/utils/ai-model-func-codes'
import {userModelListByFuncCodes} from '@/utils/business-api'
import {modelsFromListByFuncGroups, uniqueTrimmedCodes} from '@/utils/model-list-by-func-batch'
import {resolveComposerModelFromNode as resolveStudioComposerModelFromNode} from '@/utils/studio/composer-default-model'
import {buildRpsImageSubmission as buildStudioRpsImageSubmission} from '@/utils/studio/composer-submission'
import {useStudioFlowNodeTask} from './use-flow-node-task'

export function useStudioFlowRpsAssetActions(node: StudioCanvasNode) {
    const translate = useTranslation()
    const projectId = useCreationStore((state) => state.currentProjectId)
    const episodeId = useCreationStore((state) => state.currentEpisodeId)
    const [modelsLoading, setModelsLoading] = useState(true)
    const [models, setModels] = useState<UserModelListItem[]>([])
    const {runOnNode} = useStudioFlowNodeTask(node.id, node.data.title)
    const formId = node.data.flowAssetForms?.[0]?.formId

    useEffect(() => {
        let active = true
        const pid = Number(projectId)
        const eid = Number(episodeId)
        void userModelListByFuncCodes(
            uniqueTrimmedCodes([AI_MODEL_FUNC_CODE.IMAGE_EDIT]),
            Number.isFinite(pid) && pid > 0
                ? {projectId: pid, ...(Number.isFinite(eid) && eid >= 0 ? {episodeId: eid} : {})}
                : undefined
        )
            .then((groups) => {
                if (!active) return
                setModels(modelsFromListByFuncGroups(groups, AI_MODEL_FUNC_CODE.IMAGE_EDIT))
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
    }, [episodeId, projectId])

    const submitDisabledReason = useMemo(() => {
        if (!formId) return translate('components.supporting.hooks.studio.use.flow.rps.asset.actions.2e90d46b')
        if (modelsLoading) return translate('components.supporting.hooks.studio.use.flow.rps.asset.actions.543be104')
        if (!models.length) return translate('components.supporting.hooks.studio.use.flow.rps.asset.actions.160db41f')
        return null
    }, [formId, models.length, modelsLoading, translate])

    const resolveSubmission = useCallback(
        (prompt: string) => {
            if (submitDisabledReason || !formId) return null
            const latestNode = useStudioUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
            const model = resolveStudioComposerModelFromNode(models, latestNode) ?? models[0]
            if (!model) return null
            return buildStudioRpsImageSubmission({node: latestNode, model, formId, prompt})
        },
        [formId, models, node, submitDisabledReason]
    )

    const resolveBillingRequest = useCallback(
        (prompt: string) => resolveSubmission(prompt)?.billingRequest ?? null,
        [resolveSubmission]
    )

    const generate = useCallback(
        async (prompt: string) => {
            if (submitDisabledReason || !formId) {
                message.warning(
                    submitDisabledReason ||
                        translate('components.supporting.hooks.studio.use.flow.rps.asset.actions.d60b9dc2')
                )
                return false
            }
            const submission = resolveSubmission(prompt)
            if (!submission) return false
            return runOnNode({
                label: translate('components.supporting.hooks.studio.use.flow.rps.asset.actions.f83113c5'),
                mediaKind: 'image',
                execute: (callbacks) =>
                    runEditImageTask({
                        ...submission.body,
                        ...callbacks
                    }).then((result) => {
                        if (!result.ok) return result
                        const item = result.items.at(-1)
                        return {
                            ok: true,
                            imageUrl: item?.imageUrl ?? null,
                            recordId: item?.imageId ?? null,
                            items: result.items.map((entry) => ({
                                imageUrl: entry.imageUrl,
                                recordId: entry.imageId,
                                imageId: entry.imageId
                            }))
                        }
                    })
            })
        },
        [formId, resolveSubmission, runOnNode, submitDisabledReason, translate]
    )

    return {models, modelsLoading, submitDisabledReason, resolveBillingRequest, generate}
}
