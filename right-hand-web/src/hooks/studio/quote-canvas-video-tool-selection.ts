import {translate as translateGlobal} from '@/locales'
import {Modal} from 'antd'
import type {BillingQuoteVO} from '@/types/business-api'
import type {CanvasProjectWorkspaceRuntime} from './use-canvas-project-workspace'
import type {RunVideoOperationInput} from './use-video-operation'
import {canvasUserModelListByFuncCodes} from '@/utils/business/model'
import {modelSupportsCapability} from '@/utils/model-capability'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {canvasQuoteVideoTool} from '@/utils/business/canvas'
import {canvasQuoteCredits} from '@/utils/studio/canvas-quote-display'
import {canvasVideoToolRequest, canvasVideoToolRoute, canvasVideoToolWithModelSettings} from './run-canvas-video-tool'

export async function quoteCanvasVideoToolSelection(
    input: RunVideoOperationInput,
    runtime: CanvasProjectWorkspaceRuntime
): Promise<{modelCode: string; modelName: string; quote: BillingQuoteVO}> {
    const route = canvasVideoToolRoute(input.operation)
    const projectId = runtime.project?.projectId
    const workspaceId = runtime.project?.workspace?.workspaceId
    if (!route || !projectId || !workspaceId)
        throw new Error(
            translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.f3204ba9')
        )
    const groups = await canvasUserModelListByFuncCodes([route.funcCode], String(projectId))
    const group = groups.find((item) => item.funcCode === route.funcCode)
    const models = (group?.models ?? []).filter((item) => modelSupportsCapability(item, route.capabilityCode))
    const requested = String(input.modelCode || '').trim()
    const selected = requested
        ? models.find((item) => item.modelCode === requested)
        : (models.find((item) => item.modelCode === group?.defaultModelCode) ?? models[0])
    if (!selected)
        throw new Error(
            requested
                ? translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.5a5d0114')
                : translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.3dd5fe6d')
        )
    const source = await runtime.resolveResourceReference(nodeToComposerRef(input.source))
    if (source.mediaType !== 'VIDEO')
        throw new Error(
            translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.66983f32')
        )
    const replacementIds =
        input.operation === 'SUBJECT_REPLACE'
            ? (input.subjectEdits ?? []).map((mark) => mark.replacementResourceId)
            : []
    if (replacementIds.some((id) => !id))
        throw new Error(
            translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.62a9c0fc')
        )
    const imageIds = [...new Set(replacementIds.filter((id): id is string => Boolean(id)))]
    const sourceExpectedVersion = runtime.getNodeVersion(input.source.id)
    if (!sourceExpectedVersion)
        throw new Error(
            translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.dd3baffb')
        )
    const quote = await canvasQuoteVideoTool({
        workspaceId,
        resourceIds: [source.resourceId, ...imageIds],
        videoTool: {
            operation: route.operation,
            sourceObjectId: input.source.id,
            sourceExpectedVersion,
            sourceResourceId: source.resourceId
        },
        request: await canvasVideoToolRequest(
            canvasVideoToolWithModelSettings(input, selected),
            selected.modelCode,
            route.capabilityCode,
            imageIds
        )
    })
    if (canvasQuoteCredits(quote) == null)
        throw new Error(
            translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.5cb4edf3')
        )
    return {modelCode: selected.modelCode, modelName: selected.modelName || selected.modelCode, quote}
}

export async function confirmCanvasVideoToolQuote(
    input: RunVideoOperationInput,
    runtime: CanvasProjectWorkspaceRuntime
): Promise<string | null> {
    const priced = await quoteCanvasVideoToolSelection(input, runtime)
    const credits = canvasQuoteCredits(priced.quote)
    if (credits == null)
        throw new Error(
            translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.5cb4edf3')
        )
    return new Promise((resolve) => {
        Modal.confirm({
            title: translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.b38cd19c', {
                p0: input.label ?? ''
            }),
            content: translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.4d0e796d', {
                p0: priced.modelName ?? '',
                p1:
                    (credits === 0
                        ? translateGlobal(
                              'components.supporting.hooks.studio.quote.canvas.video.tool.selection.1cbbbe94'
                          )
                        : translateGlobal(
                              'components.supporting.hooks.studio.quote.canvas.video.tool.selection.386d662d',
                              {p0: credits ?? ''}
                          )) ?? ''
            }),
            okText: translateGlobal('components.supporting.hooks.studio.quote.canvas.video.tool.selection.c5fbf07a'),
            cancelText: translateGlobal(
                'components.supporting.hooks.studio.quote.canvas.video.tool.selection.a10537c5'
            ),
            onOk: () => resolve(priced.modelCode),
            onCancel: () => resolve(null)
        })
    })
}
