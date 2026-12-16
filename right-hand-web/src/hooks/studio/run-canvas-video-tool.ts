import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import type {CanvasProjectWorkspaceRuntime} from './use-canvas-project-workspace'
import type {RunVideoOperationInput} from './use-video-operation'
import {canvasUserModelListByFuncCodes} from '@/utils/business/model'
import {useUiStore} from '@/stores/canvas/ui'
import {modelForCapability, modelSupportsCapability} from '@/utils/model-capability'
import {resolveVideoGenerationRequestSettings} from '@/utils/video-generation-request'
import type {UserModelListItem} from '@/types/business-api'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {canvasQuoteVideoTool} from '@/utils/business/canvas'
import {selectedSubject} from '@/utils/studio/video-subject'

type Route = {funcCode: string; capabilityCode: string; operation: string}

const ROUTES: Record<string, Route> = {
    ENHANCE: {funcCode: 'video_enhance', capabilityCode: 'video_enhance', operation: 'ENHANCE'},
    DEPTH_CAPTURE: {funcCode: 'video_depth_map', capabilityCode: 'video_depth_map', operation: 'DEPTH_CAPTURE'},
    REMOVE_SUBTITLE_AUTO: {
        funcCode: 'video_subtitle_remove',
        capabilityCode: 'video_subtitle_remove',
        operation: 'SUBTITLE_AUTO'
    },
    REMOVE_SUBTITLE_REGION: {
        funcCode: 'video_subtitle_remove',
        capabilityCode: 'video_subtitle_remove',
        operation: 'SUBTITLE_REGION'
    },
    RESHOOT: {funcCode: 'canvas.video.reshoot', capabilityCode: 'video_edit', operation: 'RESHOOT'},
    CONTINUE: {funcCode: 'canvas.video.continue', capabilityCode: 'video_extend', operation: 'CONTINUE'},
    SUBJECT_REMOVE: {funcCode: 'canvas.video.subject_edit', capabilityCode: 'video_edit', operation: 'SUBJECT_REMOVE'},
    SUBJECT_MODIFY: {funcCode: 'canvas.video.subject_edit', capabilityCode: 'video_edit', operation: 'SUBJECT_MODIFY'},
    SUBJECT_REPLACE: {
        funcCode: 'canvas.video.subject_edit',
        capabilityCode: 'video_edit',
        operation: 'SUBJECT_REPLACE'
    },
    SUBJECT_MATTING: {
        funcCode: 'video_portrait_segmentation',
        capabilityCode: 'portrait_foreground',
        operation: 'PORTRAIT_FOREGROUND'
    },
    VOICE_ONLY: {funcCode: 'audio_voice_separation', capabilityCode: 'voice_only', operation: 'VOICE_ONLY'},
    BACKGROUND_ONLY: {
        funcCode: 'audio_voice_separation',
        capabilityCode: 'background_only',
        operation: 'BACKGROUND_ONLY'
    }
}

export function canvasVideoToolRoute(operation: string): Route | null {
    return ROUTES[operation] ?? null
}

async function videoDurationMs(url: string): Promise<number> {
    return new Promise((resolve, reject) => {
        const video = document.createElement('video')
        const timeout = window.setTimeout(() => {
            cleanup()
            reject(new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.bd65e915')))
        }, 15_000)
        const cleanup = () => {
            window.clearTimeout(timeout)
            video.onloadedmetadata = null
            video.onerror = null
            video.removeAttribute('src')
            video.load()
        }
        video.preload = 'metadata'
        video.onloadedmetadata = () => {
            const duration = Math.floor(video.duration * 1000)
            cleanup()
            if (!Number.isFinite(duration) || duration < 1000)
                reject(new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.398d2e08')))
            else resolve(duration)
        }
        video.onerror = () => {
            cleanup()
            reject(new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.5e0d2cad')))
        }
        video.src = url
    })
}

export async function canvasVideoToolParameters(input: RunVideoOperationInput): Promise<Record<string, unknown>> {
    switch (input.operation) {
        case 'ENHANCE':
            if (input.interpolationMode !== 'high_quality' && (input.slowMotionFactor ?? 1) > 1) {
                throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.1ed055ab'))
            }
            return {
                targetResolution:
                    input.resolution === '1080' ? '1080p' : input.resolution === '720' ? '720p' : input.resolution,
                interpolationMode: input.interpolationMode === 'high_quality' ? 'HIGH_QUALITY' : 'NONE',
                ...(input.interpolationMode === 'high_quality' && input.frameRate ? {targetFps: input.frameRate} : {}),
                slowMotionFactor: input.slowMotionFactor ?? 1
            }
        case 'REMOVE_SUBTITLE_AUTO':
            return {eraseMode: 'AUTO', subtitleModel: 'standard'}
        case 'REMOVE_SUBTITLE_REGION': {
            if (!input.regions?.length)
                throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.d6f22866'))
            const endMs = (await videoDurationMs(input.source.data.mediaUrl || '')) - 1
            return {
                eraseMode: 'CUSTOM',
                subtitleModel: 'area',
                areas: [
                    {
                        beginMs: 0,
                        endMs,
                        boxes: input.regions.map(({rect}) => ({
                            x1: rect.x,
                            y1: rect.y,
                            x2: rect.x + rect.w,
                            y2: rect.y + rect.h
                        }))
                    }
                ]
            }
        }
        case 'RESHOOT':
            if (!input.clipRange)
                throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.d56360cc'))
            return {...input.generationSettings?.options}
        case 'CONTINUE':
            return {...input.generationSettings?.options}
        case 'SUBJECT_REMOVE':
        case 'SUBJECT_MODIFY':
        case 'SUBJECT_REPLACE':
            return {}
        default:
            return {}
    }
}

export function canvasVideoToolWithModelSettings(
    input: RunVideoOperationInput,
    model: UserModelListItem
): RunVideoOperationInput {
    if (input.operation !== 'RESHOOT' && input.operation !== 'CONTINUE') return input
    const capability = input.operation === 'RESHOOT' ? 'video_edit' : 'video_extend'
    const settings = input.generationSettings
    const generationSettings = resolveVideoGenerationRequestSettings(
        {
            quality: settings?.options.resolution,
            duration: settings?.durationSeconds,
            aspectRatio: settings?.aspectRatio
        },
        modelForCapability(model, capability)!
    )
    if (settings && JSON.stringify(settings) !== JSON.stringify(generationSettings))
        throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.47b23ddd'))
    return {...input, generationSettings}
}

export async function canvasVideoToolRequest(
    input: RunVideoOperationInput,
    modelCode: string,
    capabilityCode: string,
    imageIds: string[]
) {
    const settings =
        input.operation === 'RESHOOT' || input.operation === 'CONTINUE' ? input.generationSettings : undefined
    return {
        modelName: modelCode,
        capabilityCode,
        prompt: canvasVideoToolPrompt(input, imageIds),
        ...(settings?.durationSeconds != null ? {durationSeconds: settings.durationSeconds} : {}),
        ...(settings?.aspectRatio ? {aspectRatio: settings.aspectRatio} : {}),
        options: await canvasVideoToolParameters(input)
    }
}

export function canvasVideoToolPrompt(input: RunVideoOperationInput, imageIds: string[]): string {
    const promptBase =
        input.operation === 'SUBJECT_MATTING'
            ? ''
            : input.operation === 'RESHOOT' && input.clipRange
              ? (() => {
                    const start = Math.floor(input.clipRange!.startSeconds)
                    const end = Math.ceil(input.clipRange!.endSeconds)
                    if (end <= start)
                        throw new Error(
                            translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.cae0528f')
                        )
                    return translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.45659171', {
                        p0: start ?? '',
                        p1: end ?? '',
                        p2:
                            (input.prompt?.trim() ||
                                translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.c2f3d925')) ??
                            ''
                    })
                })()
              : input.operation === 'CONTINUE'
                ? translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.96d757eb', {
                      p0: (input.prompt?.trim() || '') ?? ''
                  })
                : (input.prompt?.trim() ?? '')
    const subjectMarks =
        input.operation.startsWith('SUBJECT_') && input.operation !== 'SUBJECT_MATTING'
            ? (input.subjectEdits ?? [])
                  .map((mark, index) => {
                      const subject = selectedSubject(mark)
                      if (!subject || !mark.confirmed)
                          throw new Error(
                              translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.f9317446')
                          )
                      const {x, y, w, h} = subject.rect
                      const action =
                          input.operation === 'SUBJECT_REMOVE'
                              ? translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.b8c5902f')
                              : input.operation === 'SUBJECT_MODIFY'
                                ? translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.8e9bb373', {
                                      p0: mark.instruction.trim()
                                  })
                                : translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.97de5294', {
                                      p0: imageIds.indexOf(mark.replacementResourceId || '') + 1
                                  })
                      if (input.operation === 'SUBJECT_MODIFY' && !mark.instruction.trim())
                          throw new Error(
                              translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.2d471f9d')
                          )
                      return translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.7c0cb81e', {
                          p0: index + 1,
                          p1: mark.frameSeconds.toFixed(2),
                          p2: subject.label,
                          p3: Math.round(x * 100),
                          p4: Math.round(y * 100),
                          p5: Math.round(w * 100),
                          p6: Math.round(h * 100),
                          p7: action
                      })
                  })
                  .join('\n')
            : ''
    return [promptBase, subjectMarks].filter(Boolean).join('\n')
}

export async function runCanvasVideoTool(
    input: RunVideoOperationInput,
    runtime: CanvasProjectWorkspaceRuntime
): Promise<boolean> {
    const route = canvasVideoToolRoute(input.operation)
    if (!route) {
        message.error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.8558e973'))
        return false
    }
    const projectId = runtime.project?.projectId
    if (!projectId) {
        message.error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.1cc4d143'))
        return false
    }
    const initial = useUiStore.getState().nodes.find((item) => item.id === input.targetNodeId)
    if (!initial || initial.data.videoToolOptions?.sourceNodeId !== input.source.id) {
        message.error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.6b042c4f'))
        return false
    }
    const scopeKey = useUiStore.getState().scopeKey
    const targetPrompt = initial.data.prompt
    const targetEdit = JSON.stringify(initial.data.videoSubjectEdit)
    const isCurrent = () => {
        const state = useUiStore.getState()
        const source = state.nodes.find((item) => item.id === input.source.id)
        const target = state.nodes.find((item) => item.id === input.targetNodeId)
        return (
            state.scopeKey === scopeKey &&
            source?.data.mediaUrl === input.source.data.mediaUrl &&
            Boolean(source?.data.mediaUrl) &&
            target?.data.videoToolOptions?.sourceNodeId === input.source.id &&
            target.data.prompt === targetPrompt &&
            JSON.stringify(target.data.videoSubjectEdit) === targetEdit
        )
    }
    if (!isCurrent()) {
        message.error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.47dcce39'))
        return false
    }
    runtime.reserveGenerationNode(input.targetNodeId)
    try {
        const groups = await canvasUserModelListByFuncCodes([route.funcCode], String(projectId))
        const group = groups.find((item) => item.funcCode === route.funcCode)
        const models = (group?.models ?? []).filter((item) => modelSupportsCapability(item, route.capabilityCode))
        const requested = String(input.modelCode || '').trim()
        const selected = requested
            ? models.find((item) => item.modelCode === requested)
            : (models.find((item) => item.modelCode === group?.defaultModelCode) ?? models[0])
        if (!selected) {
            throw new Error(
                requested
                    ? translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.5a5d0114')
                    : translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.d22b34df')
            )
        }
        const sourceResource = await runtime.resolveResourceReference(nodeToComposerRef(input.source), {isCurrent})
        if (sourceResource.mediaType !== 'VIDEO')
            throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.66983f32'))
        const replacementIds =
            input.operation === 'SUBJECT_REPLACE'
                ? (input.subjectEdits ?? []).map((mark) => mark.replacementResourceId)
                : []
        if (replacementIds.some((id) => !id))
            throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.62a9c0fc'))
        const imageIds = [...new Set(replacementIds.filter((id): id is string => Boolean(id)))]
        const node = useUiStore.getState().nodes.find((item) => item.id === input.targetNodeId)
        if (
            !node ||
            !isCurrent() ||
            (node.data.model !== initial.data.model && node.data.model !== selected.modelCode)
        ) {
            throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.6b042c4f'))
        }
        useUiStore.getState().updateNodeData(input.targetNodeId, {
            model: selected.modelCode,
            modelName: selected.modelName,
            modelCostCredits: selected.costCredits,
            modelIsFree: selected.isFree
        })
        const request = await canvasVideoToolRequest(
            canvasVideoToolWithModelSettings(input, selected),
            selected.modelCode,
            route.capabilityCode,
            imageIds
        )
        await runtime.saveNow()
        const workspaceId = runtime.project?.workspace?.workspaceId
        const sourceExpectedVersion = runtime.getNodeVersion(input.source.id)
        if (!workspaceId || !sourceExpectedVersion)
            throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.dd3baffb'))
        if (!isCurrent())
            throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.2f627511'))
        await canvasQuoteVideoTool({
            workspaceId,
            resourceIds: [sourceResource.resourceId, ...imageIds],
            videoTool: {
                operation: route.operation,
                sourceObjectId: input.source.id,
                sourceExpectedVersion,
                sourceResourceId: sourceResource.resourceId
            },
            request
        })
        const quotedTarget = useUiStore.getState().nodes.find((item) => item.id === input.targetNodeId)
        if (
            !isCurrent() ||
            quotedTarget?.data.model !== selected.modelCode ||
            runtime.getNodeVersion(input.source.id) !== sourceExpectedVersion
        ) {
            throw new Error(translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.2f627511'))
        }
        return await runtime.generateNode('video', input.targetNodeId, targetPrompt, {
            videoTool: {
                sourceNodeId: input.source.id,
                sourceExpectedVersion,
                sourceResourceId: String(sourceResource.resourceId),
                modelCode: selected.modelCode,
                funcCode: route.funcCode,
                capabilityCode: route.capabilityCode,
                operation: route.operation,
                requestPrompt: request.prompt,
                parameters: request.options,
                durationSeconds: request.durationSeconds,
                aspectRatio: request.aspectRatio,
                referenceImageResourceIds: imageIds
            }
        })
    } catch (error) {
        const reason =
            error instanceof Error
                ? error.message
                : translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.021d7214')
        if (
            useUiStore.getState().scopeKey === scopeKey &&
            useUiStore.getState().nodes.some((node) => node.id === input.targetNodeId)
        ) {
            useUiStore.getState().updateNodeData(input.targetNodeId, {
                status: 'failed',
                errorMessage: reason,
                resultSummary: translateGlobal('components.supporting.hooks.studio.run.canvas.video.tool.1e22c874')
            })
        }
        message.error(reason)
        return false
    } finally {
        runtime.releaseGenerationNode(input.targetNodeId)
    }
}
