import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter } from '@/types/modelParameters'
import type { StudioCanvasNode } from '@/types/studio'
import {
  buildStudioCanvasGenerationQuote,
  CanvasQuoteParametersNotReadyError
} from './studioCanvasGenerationQuote'

const rtcParameters: ModelParameter[] = [
  { name: 'duration', label: 'Duration', type: 'number', required: true, minimum: 4, maximum: 15, step: 1, widget: 'duration-slider' },
  { name: 'resolution', label: 'Resolution', type: 'string', required: true, choices: ['480P', '720P', '1080P'], widget: 'choice-tiles' },
  { name: 'ratio', label: 'Ratio', type: 'string', choices: ['16:9', '9:16', 'adaptive'], defaultValue: '16:9', widget: 'aspect-ratio' }
]

function rtcModel(parameterRules: UserModelListItem['parameterRules'] = []): UserModelListItem {
  const available = {
    code: 'wand_vega_video_rtc_text_to_video', label: 'Vega RTC text-to-video', generateMode: 'text_to_video',
    parameterSchema: rtcParameters, parameterRules
  }
  return {
    id: 119,
    modelCode: 'wand-vega-video-1.0-rtc',
    modelName: 'WAND-Vega-Video-1.0-RTC',
    modelType: 'video',
    capabilityCode: 'wand_vega_video_rtc_text_to_video',
    generateMode: 'text_to_video',
    parameterSchema: rtcParameters,
    parameterRules,
    availableCapabilities: [available]
  } as unknown as UserModelListItem
}

function rtcNode(modelParameters?: Record<string, unknown>): StudioCanvasNode {
  return {
    id: 'rtc-node',
    position: { x: 0, y: 0 },
    data: {
      kind: 'video',
      title: 'empty RTC draft',
      prompt: '生成',
      model: 'wand-vega-video-1.0-rtc',
      generationOptions: { videoCapability: 'text_to_video', modelParameters }
    }
  } as unknown as StudioCanvasNode
}

function quote(model: UserModelListItem, node: StudioCanvasNode) {
  return buildStudioCanvasGenerationQuote({
    kind: 'video', node, model, prompt: '生成',
    snapshot: { projectId: '1', workspaceId: '2', nodes: [node], resource: () => undefined, version: () => undefined }
  })
}

describe('N6 canvas quote readiness', () => {
  it('blocks an empty RTC draft instead of building an invalid quote request', () => {
    const node = rtcNode()
    let thrown: unknown
    try { quote(rtcModel(), node) } catch (error) { thrown = error }
    expect(thrown).toBeInstanceOf(CanvasQuoteParametersNotReadyError)
    expect((thrown as Error).message).toBe('请填写视频时长')
  })

  it('blocks while either required duration or resolution is still missing', () => {
    expect(() => quote(rtcModel(), rtcNode({ duration: 5 }))).toThrow(CanvasQuoteParametersNotReadyError)
    expect(() => quote(rtcModel(), rtcNode({ resolution: '720P' }))).toThrow(CanvasQuoteParametersNotReadyError)
  })

  it('quotes once all required fields are supplied and keeps the schema defaults', () => {
    const request = quote(rtcModel(), rtcNode({ duration: 5, resolution: '720P' })) as Record<string, unknown>
    expect(request).toMatchObject({
      modelName: 'wand-vega-video-1.0-rtc',
      capabilityCode: 'text_to_video',
      durationSeconds: 5,
      aspectRatio: '16:9',
      parameters: { resolution: '720P' }
    })
  })

  it('blocks a quote when a declared parameter rule is violated', () => {
    const rules = [{
      match: 'all',
      conditions: [{ field: 'resolution', operator: 'eq', value: '1080P' }],
      actions: [{ field: 'duration', operator: 'maximum', value: 10 }]
    }] as UserModelListItem['parameterRules']
    expect(() => quote(rtcModel(rules), rtcNode({ duration: 12, resolution: '1080P' }))).toThrow(CanvasQuoteParametersNotReadyError)
    expect(() => quote(rtcModel(rules), rtcNode({ duration: 10, resolution: '1080P' }))).not.toThrow()
  })

  it('applies the same required-field guard to other image schemas without defaults', () => {
    const schema: ModelParameter[] = [
      { name: 'quality', label: 'Quality', type: 'string', required: true, choices: ['draft', 'final'] }
    ]
    const model = {
      id: 2, modelCode: 'image-required-no-default', modelName: 'Image required', modelType: 'image',
      capabilityCode: 'text_to_image', generateMode: 'text_to_image', parameterSchema: schema, parameterRules: [],
      availableCapabilities: [{ code: 'text_to_image', label: 'Text to image', generateMode: 'text_to_image', parameterSchema: schema, parameterRules: [] }]
    } as unknown as UserModelListItem
    const node = {
      id: 'image-required', position: { x: 0, y: 0 }, data: {
        kind: 'image', title: 'image', prompt: '画一只猫', model: model.modelCode, generationOptions: {}
      }
    } as unknown as StudioCanvasNode
    expect(() => buildStudioCanvasGenerationQuote({
      kind: 'image', node, model, prompt: '画一只猫',
      snapshot: { projectId: '1', workspaceId: '2', nodes: [node], resource: () => undefined, version: () => undefined }
    })).toThrow(CanvasQuoteParametersNotReadyError)
    const readyNode = { ...node, data: { ...node.data, generationOptions: { modelParameters: { quality: 'final' } } } } as unknown as StudioCanvasNode
    expect(buildStudioCanvasGenerationQuote({
      kind: 'image', node: readyNode, model, prompt: '画一只猫',
      snapshot: { projectId: '1', workspaceId: '2', nodes: [readyNode], resource: () => undefined, version: () => undefined }
    })).toMatchObject({ parameters: { quality: 'final' } })
  })
})
