'use client'

import {useTranslation} from '@/locales'
import {UserOutlined} from '@ant-design/icons'
import {useEffect, useState} from 'react'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useVideoOperation as useStudioVideoOperation} from '@/hooks/studio/use-video-operation'
import {useCanvasVideoToolQuote} from '@/hooks/studio/use-canvas-video-tool-quote'
import {
    SUBJECT_MODES,
    subjectEditProblem,
    subjectEditPrompt,
    subjectEditRequestPrompt
} from '@/utils/studio/video-subject'
import {StudioComposerFrame} from './studio-composer-frame'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioModelPicker} from './studio-model-picker'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {resolveComposerModelFromNode as resolveStudioComposerModelFromNode} from '@/utils/studio/composer-default-model'
import {useCanvasModelsByFunc as useStudioCanvasModelsByFunc} from '@/hooks/studio/use-catalog'
import {modelSupportsCapability} from '@/utils/model-capability'
import {canvasResourceMatchesNodeMedia} from '@/utils/canvas/canvas-current-result-resource'
import '@/components/canvas/node/video/video-subject-styles'

export function StudioVideoSubjectComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const funcCode =
        node.data.videoSubjectEdit?.mode === 'matting' ? 'video_portrait_segmentation' : 'canvas.video.subject_edit'
    const capabilityCode = node.data.videoSubjectEdit?.mode === 'matting' ? 'portrait_foreground' : 'video_edit'
    const catalog = useStudioCanvasModelsByFunc(
        funcCode,
        String(canvasRuntime?.project?.projectId ?? ''),
        Boolean(canvasRuntime)
    )
    const pool = {...catalog, models: catalog.data.filter((model) => modelSupportsCapability(model, capabilityCode))}
    const operation = useStudioVideoOperation()
    const [quoteDraft, setQuoteDraft] = useState(() => ({
        nodeId: node.id,
        source: node.data.prompt,
        value: node.data.prompt
    }))
    const quotePrompt =
        quoteDraft.nodeId === node.id && quoteDraft.source === node.data.prompt ? quoteDraft.value : node.data.prompt
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const edit = node.data.videoSubjectEdit
    const originalSource = useStudioUiStore((state) =>
        edit ? state.nodes.find((item) => item.id === edit.sourceNodeId) : undefined
    )
    useEffect(() => {
        if (edit && !node.data.prompt.trim()) {
            updateNodeData(node.id, {prompt: subjectEditPrompt(edit).replace(edit.sourceTitle, `@${edit.sourceTitle}`)})
        }
    }, [edit, node.data.prompt, node.id, updateNodeData])
    const sourceResourceId = node.data.videoToolOptions?.sourceResourceId
    const sameCanvasSource =
        edit &&
        originalSource?.data.kind === 'video' &&
        originalSource.data.mediaUrl &&
        (sourceResourceId
            ? canvasRuntime
                  ?.nodeResources(originalSource.id)
                  .some(
                      (resource) =>
                          resource.mediaType === 'VIDEO' &&
                          String(resource.resourceId) === sourceResourceId &&
                          canvasResourceMatchesNodeMedia(resource, originalSource.data)
                  )
            : (edit.sourceRecordId == null || edit.sourceRecordId === originalSource.data.recordId) &&
              (!edit.sourceVideoUrl || edit.sourceVideoUrl === originalSource.data.mediaUrl))
    const sourceSnapshot: StudioCanvasNode | null = canvasRuntime
        ? sameCanvasSource
            ? originalSource
            : null
        : edit
          ? {
                ...node,
                id: edit.sourceNodeId,
                data: {
                    ...node.data,
                    title: edit.sourceTitle,
                    mediaUrl: edit.sourceVideoUrl,
                    recordId: edit.sourceRecordId,
                    videoSubjectEdit: undefined
                }
            }
          : null
    const toolQuote = useCanvasVideoToolQuote(
        edit && sourceSnapshot && !pool.loading && pool.models.some((model) => model.modelCode === node.data.model)
            ? {
                  source: sourceSnapshot,
                  targetNodeId: node.id,
                  operation: SUBJECT_MODES[edit.mode].operation,
                  label: SUBJECT_MODES[edit.mode].label,
                  modelCode: node.data.model,
                  clipRange: edit.range,
                  subjectEdits: edit.marks,
                  prompt: subjectEditRequestPrompt(edit, quotePrompt)
              }
            : null,
        canvasRuntime
    )
    if (!edit) return null
    const definition = SUBJECT_MODES[edit.mode]
    const problem = subjectEditProblem(edit)
    const busy = operation.busy || node.data.status === 'generating' || node.data.status === 'queued'
    return (
        <StudioComposerFrame
            node={node}
            allowEmptySubmit
            placeholder={translate('components.studio.composer.studio.video.subject.composer.f52ab716')}
            quoteOverride={toolQuote}
            onPromptDraftChange={(value) =>
                setQuoteDraft({
                    nodeId: node.id,
                    source: node.data.prompt,
                    value
                })
            }
            pricingModel={canvasRuntime ? resolveStudioComposerModelFromNode(pool.models, node) : undefined}
            pricingLoading={Boolean(canvasRuntime && pool.loading)}
            submitDisabledReason={
                busy
                    ? translate('components.studio.composer.studio.video.subject.composer.c17729fa')
                    : pool.loading
                      ? translate('components.studio.composer.studio.video.subject.composer.b475b5f0')
                      : !sourceSnapshot
                        ? translate('components.studio.composer.studio.video.subject.composer.f4f0d118')
                        : pool.error ||
                          problem ||
                          (canvasRuntime && !pool.models.some((model) => model.modelCode === node.data.model)
                              ? translate('components.studio.composer.studio.video.subject.composer.452aa453')
                              : '')
            }
            onSubmit={
                sourceSnapshot
                    ? (prompt) =>
                          operation.run({
                              source: sourceSnapshot,
                              targetNodeId: node.id,
                              operation: definition.operation,
                              label: definition.label,
                              modelCode: node.data.model,
                              clipRange: edit.range,
                              subjectEdits: edit.marks,
                              prompt: subjectEditRequestPrompt(edit, prompt)
                          })
                    : undefined
            }
            topLeft={<StudioComposerChip icon={<UserOutlined />} label={definition.label} arrow={false} />}
            bottomLeft={
                <StudioModelPicker
                    value={node.data.model}
                    mediaKind="video"
                    options={canvasRuntime ? pool.models : undefined}
                    preferredModelCode={canvasRuntime ? pool.defaultModelCode : undefined}
                    optionsLoading={Boolean(canvasRuntime && pool.loading)}
                    optionsError={canvasRuntime ? pool.error : undefined}
                    onChange={(model, item) =>
                        updateNodeData(node.id, {
                            model,
                            modelName: item.modelName,
                            modelCostCredits: item.costCredits,
                            modelIsFree: item.isFree
                        })
                    }
                />
            }
        />
    )
}
