'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useRef} from 'react'
import type {CanvasProjectWorkspaceRuntime} from './use-canvas-project-workspace'
import type {RunVideoOperationInput} from './use-video-operation'
import {canvasQuoteVideoTool} from '@/utils/business/canvas'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode} from '@/types'
import {useCanvasQuoteReferencePreparation} from './use-canvas-quote-reference-preparation'
import {canvasVideoToolRequest, canvasVideoToolRoute} from './run-canvas-video-tool'
import {useCanvasQuote} from './use-canvas-quote'
import {canvasResourceMatchesNodeMedia} from '@/utils/canvas/canvas-current-result-resource'

export function useCanvasVideoToolQuote(
    input: RunVideoOperationInput | null,
    runtime: CanvasProjectWorkspaceRuntime | null
) {
    const translate = useTranslation()
    const workspaceId = runtime?.project?.workspace?.workspaceId
    const ownerNodeId = useUiStore((state) => state.activeNodeId)
    const sourceResource =
        input &&
        runtime
            ?.nodeResources(input.source.id)
            .find(
                (resource) =>
                    resource.mediaType === 'VIDEO' && canvasResourceMatchesNodeMedia(resource, input.source.data)
            )
    const sourceVersion = input && runtime?.getNodeVersion(input.source.id)
    const preparation = useCanvasQuoteReferencePreparation(
        input?.source ?? ({id: '', data: {}} as CanvasNode),
        runtime,
        {
            onlySelf: true,
            ownerNodeId: ownerNodeId ?? '',
            auto: Boolean(input && (!sourceResource || !sourceVersion))
        }
    )
    const key = useMemo(
        () =>
            input && workspaceId
                ? JSON.stringify({
                      workspaceId,
                      sourceId: input.source.id,
                      sourceVersion,
                      sourceUrl: input.source.data.mediaUrl,
                      sourceResourceId: sourceResource?.resourceId,
                      operation: input.operation,
                      modelCode: input.modelCode,
                      generationSettings: input.generationSettings,
                      resolution: input.resolution,
                      interpolationMode: input.interpolationMode,
                      frameRate: input.frameRate,
                      slowMotionFactor: input.slowMotionFactor,
                      regions: input.regions,
                      clipRange: input.clipRange,
                      prompt: input.prompt,
                      subjectEdits: input.subjectEdits
                  })
                : '',
        [input, sourceResource?.resourceId, sourceVersion, workspaceId]
    )
    const stableInput = useMemo(() => input, [key])
    const runtimeRef = useRef(runtime)
    useEffect(() => {
        runtimeRef.current = runtime
    }, [runtime])

    const quote = useCanvasQuote(
        'video-tool',
        key ? (JSON.parse(key) as Record<string, unknown>) : null,
        async (_request, signal) => {
            const currentRuntime = runtimeRef.current
            const source = stableInput
            if (
                !source ||
                !currentRuntime ||
                !workspaceId ||
                !source.modelCode ||
                !sourceVersion ||
                String(currentRuntime.project?.workspace?.workspaceId) !== String(workspaceId) ||
                currentRuntime.getNodeVersion(source.source.id) !== sourceVersion
            )
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.video.tool.quote.bb6f7db5'))
            signal.throwIfAborted()
            const route = canvasVideoToolRoute(source.operation)
            if (!route)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.video.tool.quote.6cf4020c'))
            if (!sourceResource || sourceResource.mediaType !== 'VIDEO')
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.video.tool.quote.7020657b'))
            const replacementIds =
                source.operation === 'SUBJECT_REPLACE'
                    ? (source.subjectEdits ?? []).map((mark) => mark.replacementResourceId)
                    : []
            if (replacementIds.some((id) => !id))
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.video.tool.quote.62a9c0fc'))
            const imageIds = [...new Set(replacementIds.filter((id): id is string => Boolean(id)))]
            const request = await canvasVideoToolRequest(source, source.modelCode, route.capabilityCode, imageIds)
            signal.throwIfAborted()
            const registeredSourceVersion = currentRuntime.getNodeVersion(source.source.id)
            if (!registeredSourceVersion || registeredSourceVersion !== sourceVersion)
                throw new Error(translate('components.supporting.hooks.studio.use.canvas.video.tool.quote.17a62aab'))
            return canvasQuoteVideoTool(
                {
                    workspaceId,
                    resourceIds: [sourceResource.resourceId, ...imageIds],
                    videoTool: {
                        operation: route.operation,
                        sourceObjectId: source.source.id,
                        sourceExpectedVersion: registeredSourceVersion,
                        sourceResourceId: sourceResource.resourceId
                    },
                    request
                },
                signal
            )
        },
        key && !sourceVersion
            ? translate('components.supporting.hooks.studio.use.canvas.video.tool.quote.dd3baffb')
            : key && !input?.modelCode
              ? translate('components.supporting.hooks.studio.use.canvas.video.tool.quote.6547178e')
              : key && !sourceResource
                ? translate('components.supporting.hooks.studio.use.canvas.video.tool.quote.7020657b')
                : ''
    )
    return {
        ...quote,
        quote: preparation.busy || preparation.error ? null : quote.quote,
        loading: preparation.busy || quote.loading,
        status: preparation.busy ? ('LOADING' as const) : preparation.error ? ('BLOCKED' as const) : quote.status,
        error: preparation.error || quote.error,
        preparingReferences: preparation.busy
    }
}
