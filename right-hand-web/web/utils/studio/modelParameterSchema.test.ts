import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter, ModelParameterRule } from '@/types/modelParameters'
import {
  canvasModelDeclaresParameters, canvasModelDeclaresReferenceInput, canvasModelEffectiveParameterValues, canvasModelParameterErrors,
  canvasModelParameterFields, canvasModelParameterValues, canvasSchemaChipLabel, schemaFieldDefault,
  canvasSchemaVisualRole, canvasVideoDurationControl, canvasVideoSchemaChipLabel, canvasVideoSchemaControl, canvasVideoSchemaFieldGroup,
  videoSchemaChoiceDisplayLabel,
} from './modelParameterSchema'

const model = (parameterSchema: ModelParameter[], parameterRules: ModelParameterRule[] = [], overrides: Partial<UserModelListItem> = {}): UserModelListItem => ({
  id: 1, modelCode: 'schema-model', modelName: 'Schema model', modelType: 'video', capabilityCode: 'text_to_video', generateMode: 'text_to_video', parameterSchema, parameterRules, ...overrides,
})
describe('canvas model parameter schema', () => {
  it('exposes structured model inputs instead of hiding them as canvas reference fields', () => {
    const m = model([
      { name: 'prompt', type: 'string', required: true },
      { name: 'content', label: 'Content', type: 'array', required: true, widget: 'image' },
      { name: 'messages', label: 'Messages', type: 'array', required: true, widget: 'image' },
      { name: 'images', label: 'Images', type: 'array', required: true, widget: 'image' },
      { name: 'first_frame_image', label: 'First frame', type: 'string', required: true, widget: 'image' },
      { name: 'image_url', label: 'Image URL', type: 'string', widget: 'image' },
      { name: 'settings', label: 'Settings', type: 'object', required: true },
      { name: 'stream', type: 'boolean' },
    ])
    const fields = canvasModelParameterFields(m)
    // Protocol payload arrays are built from prompt + canvas references; never hand-written JSON.
    expect(fields.map((field) => field.name)).toEqual(['settings'])
    expect(fields.find((field) => field.name === 'settings')).toMatchObject({ kind: 'json', type: 'object', required: true })
    expect(canvasModelDeclaresReferenceInput(m)).toBe(true)
    expect(canvasModelParameterErrors(m, {})).toMatchObject({ settings: '请填写输出设置' })
    expect(canvasModelParameterErrors(m, { settings: 'text' })).toMatchObject({ settings: '请输入 JSON 对象' })
    const effective = canvasModelEffectiveParameterValues(m, { content: [{ type: 'text', text: 'hi' }], messages: [{ role: 'user' }], settings: { duration: 5 }, images: ['ignored'] })
    expect(effective.settings).toEqual({ duration: 5 })
    expect(effective.content).toBeUndefined()
    expect(effective.messages).toBeUndefined()
    expect(effective.images).toBeUndefined()
    expect(Object.keys(canvasModelParameterValues(m, { content: [{ type: 'text', text: 'hi' }], stream: true, unknown: 'x' }))).toEqual([])
  })

  it('keeps text models on text-only whitelisted schema fields', () => {
    const m = model([
      { name: 'prompt', type: 'string', required: true },
      { name: 'reasoningEnabled', type: 'boolean', choices: ['true', 'false'] },
      { name: 'reasoningLevel', type: 'string', choices: ['low', 'high'] },
      { name: 'messages', type: 'array' },
      { name: 'size', type: 'string', choices: ['1k', '2k'] },
      { name: 'duration', type: 'number' },
    ], [], { modelType: 'text', capabilityCode: 'chat', generateMode: 'chat' })
    expect(canvasModelDeclaresParameters(m)).toBe(true)
    expect(canvasModelParameterFields(m).map((field) => field.name)).toEqual(['reasoningEnabled', 'reasoningLevel'])
    expect(canvasModelParameterFields(m)[0].choices?.map((choice) => choice.value)).toEqual([true, false])
  })

  it('honors parameterRules for required, forbidden, narrowed choices and numeric bounds', () => {
    const rules: ModelParameterRule[] = [{
      match: 'all',
      conditions: [{ field: 'mode', operator: 'eq', value: 'series' }],
      actions: [
        { field: 'detail', operator: 'required' },
        { field: 'extra', operator: 'forbidden' },
        { field: 'format', operator: 'choices', value: ['png'] },
        { field: 'duration', operator: 'maximum', value: 9 },
      ],
    }]
    const m = model([
      { name: 'mode', type: 'string', choices: ['normal', 'series'] },
      { name: 'detail', type: 'string' },
      { name: 'extra', type: 'string' },
      { name: 'format', type: 'string', choices: ['png', 'jpg'] },
      { name: 'duration', type: 'number', minimum: 1 },
    ], rules)
    expect(canvasModelParameterFields(m, { mode: 'normal' }).map((field) => field.name)).toEqual(['mode', 'detail', 'extra', 'format', 'duration'])
    const normal = canvasModelParameterFields(m, { mode: 'normal' })
    expect(normal.find((field) => field.name === 'detail')?.required).toBe(false)
    expect(normal.find((field) => field.name === 'format')?.choices?.map((choice) => choice.value)).toEqual(['png', 'jpg'])
    expect(canvasModelParameterErrors(m, { mode: 'normal' })).toEqual({})

    const series = canvasModelParameterFields(m, { mode: 'series' })
    expect(series.find((field) => field.name === 'detail')?.required).toBe(true)
    expect(series.some((field) => field.name === 'extra')).toBe(false)
    expect(series.find((field) => field.name === 'format')?.choices?.map((choice) => choice.value)).toEqual(['png'])
    expect(series.find((field) => field.name === 'duration')?.maximum).toBe(9)
    expect(canvasModelParameterErrors(m, { mode: 'series' })).toMatchObject({ detail: '请填写detail' })
    expect(canvasModelParameterErrors(m, { mode: 'series', detail: 'x', format: 'jpg' })).toMatchObject({ format: '请选择当前参数组合允许的选项' })
    expect(canvasModelParameterErrors(m, { mode: 'series', detail: 'x', duration: 12 })).toMatchObject({ duration: '不能大于 9' })
    expect(canvasModelParameterErrors(m, { mode: 'series', detail: 'x', extra: 'old' })).toMatchObject({ extra: expect.stringContaining('不支持此项') })
    expect(canvasModelParameterFields(m, { mode: 'series', extra: 'old' }).find((field) => field.name === 'extra')?.forbidden).toBe(true)
    expect(canvasModelParameterErrors(m, { mode: 'series', detail: 'x', format: 'png', duration: 9 })).toEqual({})
    // Stale forbidden values never reach the request builder, even while the UI asks the user to clear them.
    const effective = canvasModelEffectiveParameterValues(m, { mode: 'series', detail: 'x', format: 'png', duration: 9, extra: 'old' })
    expect(effective.extra).toBeUndefined()
    expect(effective.detail).toBe('x')
  })

  it('validates required fields, types and ranges of standalone value constraints', () => {
    const m = model([
      { name: 'voice', type: 'string', required: true },
      { name: 'n', type: 'integer', minimum: 1, maximum: 3 },
      { name: 'flag', type: 'boolean' },
      { name: 'kind', type: 'string', choices: ['a', 'b'] },
    ])
    expect(canvasModelParameterErrors(m, {})).toEqual({ voice: '请填写voice' })
    expect(canvasModelParameterErrors(m, { voice: 'x', n: 1.5 })).toMatchObject({ n: '请输入整数' })
    expect(canvasModelParameterErrors(m, { voice: 'x', n: 0 })).toMatchObject({ n: '不能小于 1' })
    expect(canvasModelParameterErrors(m, { voice: 'x', n: 4 })).toMatchObject({ n: '不能大于 3' })
    expect(canvasModelParameterErrors(m, { voice: 'x', flag: 'true' })).toMatchObject({ flag: '请选择开启或关闭' })
    expect(canvasModelParameterErrors(m, { voice: 'x', kind: 'c' })).toMatchObject({ kind: '请选择当前参数组合允许的选项' })
    expect(canvasModelParameterErrors(m, { voice: 'x', n: 2, flag: true, kind: 'a' })).toEqual({})
    const fields = canvasModelParameterFields(m, { voice: 'x' })
    expect(canvasSchemaChipLabel(m, fields, { voice: 'x', n: 2 })).toBe('x · 2')
  })

  it('does not reuse legacy normalized capability defaults for schema fields without choices', () => {
    const m = model([
      { name: 'n', type: 'number' },
      { name: 'size', type: 'string' },
      { name: 'aspect_ratio', type: 'string' },
      { name: 'duration', type: 'number' },
    ], [], {
      capability: {
        defaultSize: '2K', defaultAspectRatio: '1:1', defaultDurationSeconds: 5,
        defaultOutputCount: 1, maxOutputCount: 1,
        sizeOptions: ['1K', '2K', '4K'], aspectRatioOptions: ['16:9', '1:1'], durationOptions: [5],
      },
      defaultSizeCode: '2K', defaultAspectRatio: '1:1', defaultDurationSeconds: 5, defaultOutputCount: 1, maxOutputCount: 1,
    })
    const fields = canvasModelParameterFields(m)
    expect(fields.map((field) => field.kind)).toEqual(['number', 'text', 'text', 'number'])
    for (const field of fields) expect(field.choices).toBeUndefined()
    for (const field of fields) expect(schemaFieldDefault(m, field)).toBeUndefined()
    expect(canvasModelEffectiveParameterValues(m, {})).toEqual({})
    expect(canvasSchemaChipLabel(m, fields, {})).toBe('模型参数')
  })

  it('uses only a schema field defaultValue and never normalized capability defaults', () => {
    const m = model([
      { name: 'aspect_ratio', type: 'string', choices: ['16:9', '1:1'] },
      { name: 'size', type: 'string' },
    ], [], {
      capability: { defaultAspectRatio: '1:1', defaultSize: '2K' },
      defaultAspectRatio: '1:1', defaultSizeCode: '2K',
    })
    const fields = canvasModelParameterFields(m)
    expect(fields.find((field) => field.name === 'aspect_ratio')).toMatchObject({ kind: 'select' })
    expect(fields.find((field) => field.name === 'aspect_ratio')?.choices?.map((choice) => choice.value)).toEqual(['16:9', '1:1'])
    expect(schemaFieldDefault(m, fields[0])).toBeUndefined()
    expect(schemaFieldDefault(m, fields[1])).toBeUndefined()
    expect(canvasSchemaChipLabel(m, fields, {})).toBe('模型参数')

    const withDefault = model([
      { name: 'aspect_ratio', type: 'string', choices: ['16:9', '1:1'], defaultValue: '16:9' },
      { name: 'n', type: 'number', defaultValue: 4 },
    ], [], { defaultAspectRatio: '1:1', defaultOutputCount: 1 })
    const withDefaultFields = canvasModelParameterFields(withDefault)
    expect(schemaFieldDefault(withDefault, withDefaultFields[0])).toBe('16:9')
    expect(schemaFieldDefault(withDefault, withDefaultFields[1])).toBe(4)
    expect(canvasModelEffectiveParameterValues(withDefault, {})).toEqual({ aspect_ratio: '16:9', n: 4 })
    expect(canvasSchemaChipLabel(withDefault, withDefaultFields, {})).toBe('16:9 · 4')
  })

  it('keeps hidden protocol metadata out of user values and summary while sending schema defaults', () => {
    const rules: ModelParameterRule[] = [
      { match: 'all', conditions: [{ field: 'output_format', operator: 'eq', value: 'png' }], actions: [{ field: 'output_compression', operator: 'forbidden' }] },
      { match: 'all', conditions: [{ field: 'size', operator: 'present' }, { field: 'size', operator: 'neq', value: 'auto' }], actions: [{ field: 'aspect_ratio', operator: 'forbidden' }, { field: 'area', operator: 'forbidden' }] },
    ]
    const m = model([
      { name: 'aspect_ratio', type: 'string', defaultValue: 'auto', description: 'Aspect ratio X:Y or auto' },
      { name: 'size', type: 'string', description: 'Width x Height or auto' },
      { name: 'area', type: 'string', choices: ['1K', '2K', '4K'], defaultValue: '4K' },
      { name: 'output_format', type: 'string', choices: ['jpeg', 'png', 'webp'], defaultValue: 'jpeg' },
      { name: 'response_format', type: 'string', choices: ['url', 'b64_json'], defaultValue: 'url', widget: 'hidden' },
      { name: 'output_compression', type: 'number', minimum: 0, maximum: 100, step: 1, defaultValue: 95 },
    ], rules, { modelType: 'image' })
    const fields = canvasModelParameterFields(m)
    expect(fields.find((field) => field.name === 'response_format')).toMatchObject({ hidden: true, kind: 'select' })
    expect(fields.find((field) => field.name === 'aspect_ratio')).toMatchObject({ kind: 'text', choices: undefined })
    expect(schemaFieldDefault(m, fields.find((field) => field.name === 'aspect_ratio')!)).toBe('auto')

    // Old drafts carrying a protocol choice are cleared for UI state and ignored in favour of the schema default.
    expect(canvasModelParameterValues(m, { response_format: 'b64_json', aspect_ratio: '16:9' })).toEqual({ aspect_ratio: '16:9' })
    expect(canvasModelEffectiveParameterValues(m, { response_format: 'b64_json' })).toMatchObject({ response_format: 'url', output_compression: 95 })
    expect(canvasModelParameterErrors(m, { response_format: 'b64_json' })).toEqual({})
    expect(canvasSchemaChipLabel(m, fields, {})).not.toContain('url')

    // Forbidden defaults stay out of the payload; non-forbidden hidden defaults stay in it.
    const png = canvasModelEffectiveParameterValues(m, { output_format: 'png' })
    expect(png).not.toHaveProperty('output_compression')
    expect(png.response_format).toBe('url')
    const concreteSize = canvasModelEffectiveParameterValues(m, { size: '1024x1024' })
    expect(concreteSize).not.toHaveProperty('aspect_ratio')
    expect(concreteSize).not.toHaveProperty('area')
    expect(concreteSize).toMatchObject({ response_format: 'url', output_compression: 95 })
  })

  it('hides duplicate video generation_mode controls but keeps their defaults for effective values and validation', () => {
    const m = model([
      { name: 'generation_mode', type: 'string', required: true, defaultValue: 'text_to_video', choices: ['text_to_video', 'image_to_video'] },
      { name: 'ratio', type: 'string', choices: ['16:9', '9:16'], defaultValue: '16:9' },
    ])
    const fields = canvasModelParameterFields(m)
    expect(fields.find((field) => field.name === 'generation_mode')).toMatchObject({ hidden: true })
    expect(canvasModelParameterValues(m, { generation_mode: 'image_to_video', ratio: '9:16' })).toEqual({ ratio: '9:16' })
    expect(canvasModelEffectiveParameterValues(m, { generation_mode: 'image_to_video' })).toMatchObject({
      generation_mode: 'text_to_video',
      ratio: '16:9',
    })
    expect(canvasModelParameterErrors(m, { generation_mode: 'image_to_video' })).toEqual({})
    expect(canvasSchemaChipLabel(m, fields, {})).not.toContain('text_to_video')

    // A required field with no default stays visible so hiding can never create a missing required value.
    const requiredWithoutDefault = model([
      { name: 'generation_mode', type: 'string', required: true, choices: ['text_to_video', 'image_to_video'] },
    ])
    expect(canvasModelParameterFields(requiredWithoutDefault).find((field) => field.name === 'generation_mode')?.hidden).toBeUndefined()
    expect(canvasModelParameterErrors(requiredWithoutDefault, {})).toEqual({ generation_mode: '请选择生成模式' })

    // Model-specific image generation_mode (for example Hy-Image modes) remains a user-selectable field.
    const image = model([
      { name: 'generation_mode', label: '生成模式', type: 'string', choices: ['single_realistic', 'multi'], widget: 'choice-tiles' },
    ], [], { modelType: 'image' })
    expect(canvasModelParameterFields(image).find((field) => field.name === 'generation_mode')?.hidden).toBeUndefined()
  })

  it('renders backend-declared numeric and boolean choices as selects, while free numbers stay numeric inputs', () => {
    const m = model([
      { name: 'sampleRate', type: 'integer', choices: [8000, 16000] },
      { name: 'flag', type: 'boolean', choices: ['true', 'false'] },
      { name: 'seed', type: 'number' },
    ])
    const fields = canvasModelParameterFields(m)
    expect(fields[0]).toMatchObject({ kind: 'select', choices: [{ value: 8000 }, { value: 16000 }] })
    expect(fields[1].kind).toBe('select')
    expect(fields[1].choices?.map((choice) => choice.value)).toEqual([true, false])
    expect(fields[2].kind).toBe('number')
  })

  it('keeps unenumerated strings as text fields even with long descriptions and reports missing numeric constraints', () => {
    const longDescription = '宽×高，或 auto。'.repeat(30)
    const m = model([
      { name: 'size', type: 'string', description: longDescription },
      { name: 'aspect_ratio', type: 'string', description: longDescription },
      { name: 'area', type: 'string', choices: ['1K', '2K', '4K'] },
      { name: 'output_format', type: 'string', choices: ['jpeg', 'png', 'webp'] },
      { name: 'n', type: 'number' },
      { name: 'seed', type: 'number' },
      { name: 'aigc_watermark', type: 'boolean', choices: ['true', 'false'] },
      { name: 'disable_prompt_enhanced', type: 'boolean' },
    ], [], {
      capability: { sizeOptions: ['16:9'], aspectRatioOptions: ['1:1'], defaultSize: '2K', defaultAspectRatio: '1:1' },
      defaultSizeCode: '2K', defaultAspectRatio: '1:1',
    })
    const fields = canvasModelParameterFields(m)
    expect(fields.find((field) => field.name === 'size')).toMatchObject({ kind: 'text', choices: undefined })
    expect(fields.find((field) => field.name === 'aspect_ratio')).toMatchObject({ kind: 'text', choices: undefined })
    expect(fields.find((field) => field.name === 'area')).toMatchObject({ kind: 'select' })
    expect(fields.find((field) => field.name === 'area')?.choices?.map((choice) => choice.value)).toEqual(['1K', '2K', '4K'])
    expect(fields.find((field) => field.name === 'output_format')?.kind).toBe('select')
    expect(fields.find((field) => field.name === 'n')).toMatchObject({ kind: 'number', numericConstraintsMissing: true })
    expect(fields.find((field) => field.name === 'aigc_watermark')).toMatchObject({ kind: 'select' })
    expect(fields.find((field) => field.name === 'disable_prompt_enhanced')?.kind).toBe('select')
    expect(canvasModelParameterErrors(m, {})).toEqual({})
    // Missing bounds never surface developer-facing errors; optional values stay editable.
    expect(canvasModelParameterErrors(m, { n: 3 })).toEqual({})
    expect(canvasModelParameterErrors(m, { n: 0 })).toMatchObject({ n: '生成数量必须大于 0' })
    expect(canvasModelParameterErrors(m, { n: 3.5 })).toMatchObject({ n: '请输入整数' })
    expect(canvasModelParameterErrors(m, { seed: 7 })).toEqual({})
    const withDefault = model([{ name: 'n', type: 'number', defaultValue: 2 }])
    expect(canvasModelParameterErrors(withDefault, {})).toEqual({})
  })

  it('validates numeric steps and the explicit maxOutputCount without changing the value', () => {
    const m = model([
      { name: 'scale', type: 'number', minimum: 0, step: 0.5 },
      { name: 'n', type: 'number', minimum: 1, maximum: 10, step: 1 },
    ], [], { maxOutputCount: 2 })
    expect(canvasModelParameterErrors(m, { scale: 0.5, n: 2 })).toEqual({})
    expect(canvasModelParameterErrors(m, { scale: 1.5, n: 1 })).toEqual({})
    expect(canvasModelParameterErrors(m, { scale: 0.3, n: 1 })).toMatchObject({ scale: '请输入步长 0.5 的整数倍' })
    expect(canvasModelParameterErrors(m, { scale: 0.5, n: 3 })).toMatchObject({ n: '生成数量不能超过 2' })
  })

  it('exposes widget and derives video-only controls from schema choices and names', () => {
    const m = model([
      { name: 'ratio', type: 'string', widget: 'aspect-ratio', choices: ['adaptive', '16:9', '9:16'] },
      { name: 'duration', type: 'integer', widget: 'duration-slider', choices: [-1, 5, 8, 10] },
      { name: 'generate_audio_switch', type: 'boolean', widget: 'audio-toggle' },
      { name: 'resolution', type: 'string', choices: ['480p', '720p', '1080p', '4k'] },
      { name: 'output_format', type: 'string', choices: ['mp4'] },
      { name: 'return_last_frame', type: 'boolean' },
      { name: 'free_text', type: 'string', description: '16:9 or 9:16' },
      { name: 'no_choices_ratio', type: 'string', widget: 'aspect-ratio' },
      { name: 'custom_length', type: 'integer', widget: 'duration-slider', choices: [4, 8] },
      { name: 'quality', type: 'string', widget: 'choice-tiles', choices: ['sd', 'hd'] },
    ], [], { modelType: 'video' })
    const fields = canvasModelParameterFields(m)
    const byName = (name: string) => fields.find((field) => field.name === name)!
    expect(byName('ratio')).toMatchObject({ widget: 'aspect-ratio' })
    expect(canvasVideoSchemaControl(byName('ratio'))).toBe('aspect-ratio')
    expect(canvasVideoSchemaControl(byName('duration'))).toBe('duration-slider')
    expect(canvasVideoSchemaControl(byName('generate_audio_switch'))).toBe('audio-toggle')
    expect(canvasVideoSchemaControl(byName('resolution'))).toBe('choice-tiles')
    expect(canvasVideoSchemaControl(byName('return_last_frame'))).toBe('choice-tiles')
    expect(canvasVideoSchemaControl(byName('no_choices_ratio'))).toBe('basic')
    expect(canvasVideoSchemaControl(byName('custom_length'))).toBe('duration-slider')
    expect(canvasVideoSchemaControl(byName('quality'))).toBe('choice-tiles')
    expect(canvasVideoSchemaFieldGroup(byName('ratio'))).toBe('aspect-ratio')
    expect(canvasVideoSchemaFieldGroup(byName('duration'))).toBe('duration')
    expect(canvasVideoSchemaFieldGroup(byName('generate_audio_switch'))).toBe('audio')
    expect(canvasVideoSchemaFieldGroup(byName('resolution'))).toBe('quality')
    expect(canvasVideoSchemaFieldGroup(byName('output_format'))).toBe('other')
    expect(canvasVideoSchemaFieldGroup(byName('custom_length'))).toBe('duration')
    expect(videoSchemaChoiceDisplayLabel(byName('ratio'), byName('ratio').choices![0])).toBe('自适应')
    expect(videoSchemaChoiceDisplayLabel(byName('resolution'), byName('resolution').choices![2])).toBe('1080P')
    expect(byName('resolution').choices![2].value).toBe('1080p')
    expect(videoSchemaChoiceDisplayLabel(byName('return_last_frame'), { value: true, label: 'true' })).toBe('开启')

    const legacyNamed = model([
      { name: 'aspect_ratio', type: 'string', choices: ['16:9', '9:16'] },
      { name: 'generate_audio', type: 'boolean' },
      { name: 'resolution', type: 'string' },
    ], [], { modelType: 'video' })
    const legacyFields = canvasModelParameterFields(legacyNamed)
    expect(canvasVideoSchemaControl(legacyFields.find((field) => field.name === 'aspect_ratio')!)).toBe('aspect-ratio')
    expect(canvasVideoSchemaControl(legacyFields.find((field) => field.name === 'generate_audio')!)).toBe('audio-toggle')
    expect(canvasVideoSchemaControl(legacyFields.find((field) => field.name === 'resolution')!)).toBe('basic')
    // A long description never becomes a ratio guess when choices are missing.
    expect(canvasVideoSchemaControl(byName('free_text'))).toBe('basic')
  })

  it('builds duration controls from choices or min/max/step without inventing a range', () => {
    const durationModel = (fields: ModelParameter[]) => model(fields, [], { modelType: 'video' })
    const fieldFor = (fields: ModelParameter[]) => canvasModelParameterFields(durationModel(fields))[0]
    const discrete = fieldFor([{ name: 'duration', type: 'integer', choices: [-1, 10, 5, 8, 8] }])
    expect(canvasVideoDurationControl(discrete)).toEqual({ kind: 'discrete', values: [5, 8, 10], supportsAutomatic: true })
    const automatic = fieldFor([{ name: 'duration', type: 'number', choices: [-1] }])
    expect(canvasVideoDurationControl(automatic)).toEqual({ kind: 'fixed', values: [], supportsAutomatic: true })
    const fixed = fieldFor([{ name: 'duration', type: 'number', choices: [5] }])
    expect(canvasVideoDurationControl(fixed)).toEqual({ kind: 'fixed', values: [5], supportsAutomatic: false })
    const range = fieldFor([{ name: 'duration', type: 'number', minimum: 4, maximum: 15, step: 1 }])
    expect(canvasVideoDurationControl(range)).toEqual({
      kind: 'range', values: [], supportsAutomatic: false, minimum: 4, maximum: 15, step: 1,
    })
    expect(canvasVideoSchemaControl(range)).toBe('duration-slider')
    const noStep = fieldFor([{ name: 'duration', type: 'number', minimum: 4, maximum: 15 }])
    expect(canvasVideoDurationControl(noStep).kind).toBe('unsupported')
    expect(canvasVideoSchemaControl(noStep)).toBe('basic')
    const descriptionOnly = fieldFor([{ name: 'duration', type: 'number', widget: 'duration-slider', description: '4–15 seconds' }])
    expect(canvasVideoDurationControl(descriptionOnly).kind).toBe('unsupported')
    expect(canvasVideoSchemaControl(descriptionOnly)).toBe('basic')
  })

  it('routes unconstrained video duration fields to a read-only default role instead of a numeric input', () => {
    const m = model([
      { name: 'duration', type: 'number', defaultValue: 5 },
      { name: 'durationSeconds', type: 'integer', widget: 'duration-slider' },
    ], [], { modelType: 'video' })
    const fields = canvasModelParameterFields(m)
    expect(canvasSchemaVisualRole(m, fields[0])).toBe('duration-default')
    expect(canvasSchemaVisualRole(m, fields[1])).toBe('duration-default')
    expect(canvasVideoDurationControl(fields[0]).kind).toBe('unsupported')
    const fixedModel = model([{ name: 'duration', type: 'integer', choices: [5], defaultValue: 5 }], [], { modelType: 'video' })
    expect(canvasSchemaVisualRole(fixedModel, canvasModelParameterFields(fixedModel)[0])).toBe('duration')
  })

  it('prioritizes video chip summaries as ratio, clarity, duration, audio, then other fields', () => {
    const m = model([
      { name: 'output_format', type: 'string', choices: ['mp4'], defaultValue: 'mp4' },
      { name: 'duration', type: 'integer', choices: [-1, 5, 8], defaultValue: -1 },
      { name: 'generate_audio', type: 'boolean', defaultValue: false },
      { name: 'resolution', type: 'string', choices: ['480p', '1080p'], defaultValue: '1080p' },
      { name: 'aspect_ratio', type: 'string', choices: ['16:9', 'adaptive'], defaultValue: '16:9' },
    ], [], { modelType: 'video' })
    const fields = canvasModelParameterFields(m)
    expect(canvasVideoSchemaChipLabel(m, fields, {})).toBe('16:9 · 1080P · 自动时长')
    expect(canvasVideoSchemaChipLabel(m, fields, { duration: 8 })).toBe('16:9 · 1080P · 8 秒')
    expect(canvasVideoSchemaChipLabel(m, fields, { aspect_ratio: 'adaptive', duration: -1 })).toBe('自适应 · 1080P · 自动时长')
  })
})

describe('nested required object semantics', () => {
  const nestedModel = model([
    { name: 'implicit_label', type: 'object', properties: [
      { name: 'producer_id', type: 'string', required: true },
      { name: 'produce_id', type: 'string', required: true },
    ] },
    { name: 'moderation', type: 'object', properties: [
      { name: 'value', type: 'boolean', required: true, defaultValue: true },
    ] },
  ], [], { modelType: 'image', capabilityCode: 'text_to_image', generateMode: 'text_to_image' })

  it('does not require children until the optional parent object is actually present', () => {
    expect(canvasModelParameterErrors(nestedModel, {})).toEqual({})
    expect(canvasModelEffectiveParameterValues(nestedModel, {})).toEqual({ moderation: { value: true } })
    expect(canvasModelParameterErrors(nestedModel, { implicit_label: { producer_id: 'p' } })).toMatchObject({
      'implicit_label.produce_id': '请填写业务追踪标识',
    })
    expect(canvasModelParameterErrors(nestedModel, { implicit_label: { producer_id: 'p', produce_id: 'q' } })).toEqual({})
  })
})

describe('hidden nested raw URL controls', () => {
  const visibilityModel = model([
    { name: 'wm_url', type: 'string', widget: 'hidden' },
    { name: 'logo_param', type: 'object', properties: [
      { name: 'logo_url', type: 'string', widget: 'hidden' },
      { name: 'logo_image', type: 'string', widget: 'hidden' },
      { name: 'logo_rect', type: 'object', properties: [
        { name: 'x', type: 'integer' },
        { name: 'width', type: 'integer' },
      ] },
    ] },
  ], [], { modelType: 'video' })

  it('drops stale hidden raw URL values before UI state and request assembly', () => {
    const stale = {
      wm_url: 'https://example.test/watermark.png',
      logo_param: {
        logo_url: 'https://example.test/logo.png',
        logo_image: 'raw-base64',
        logo_rect: { x: 12, width: 80 },
      },
    }
    expect(canvasModelParameterValues(visibilityModel, stale)).toEqual({ logo_param: { logo_rect: { x: 12, width: 80 } } })
    expect(canvasModelEffectiveParameterValues(visibilityModel, stale)).toEqual({ logo_param: { logo_rect: { x: 12, width: 80 } } })
    expect(canvasModelParameterErrors(visibilityModel, stale)).toEqual({})
  })
})

describe('structured named-reference subjects', () => {
  const subjectModel = model([
    { name: 'prompt', type: 'string' },
    { name: 'subjects', label: '主体参考', type: 'array', widget: 'image', items: { name: 'item', type: 'string' } },
  ], [], { modelType: 'video', generateMode: 'reference_to_video' })

  it('exposes structured subjects instead of a raw protocol array and validates its official fields', () => {
    const fields = canvasModelParameterFields(subjectModel)
    expect(fields.find(field => field.name === 'subjects')).toMatchObject({ type: 'array', kind: 'json' })
    expect(canvasSchemaVisualRole(subjectModel, fields.find(field => field.name === 'subjects')!)).toBe('subjects')
    const valid = [{ name: 'girl', images: ['girl_image'], videos: ['girl_motion'], voice_id: 'voice-1' }]
    expect(canvasModelEffectiveParameterValues(subjectModel, { subjects: valid }).subjects).toEqual(valid)
    expect(canvasModelParameterErrors(subjectModel, { subjects: valid })).toEqual({})
    expect(canvasModelParameterErrors(subjectModel, { subjects: [{ name: '', images: ['girl_image'] }] })).toMatchObject({ subjects: '请填写主体名称' })
    expect(canvasModelParameterErrors(subjectModel, { subjects: [{ name: 'girl', images: ['https://example.test/raw.png'] }] })).toMatchObject({ subjects: expect.stringContaining('不要填写 URL') })
    expect(canvasModelParameterErrors(subjectModel, { subjects: [{ name: 'girl', images: ['girl_image'], caption: 'unknown' }] })).toMatchObject({ subjects: expect.stringContaining('不支持的字段') })
    expect(canvasModelParameterErrors(subjectModel, { subjects: [{ name: 'girl' }] })).toMatchObject({ subjects: expect.stringContaining('请为主体添加') })
  })
})

describe('required field messages and canvas-fed reference audio', () => {
  it('names the missing required field with the same title the form shows', () => {
    expect(canvasModelParameterErrors(model([
      { name: 'resolution', label: '分辨率', type: 'string', required: true, choices: ['768P', '2K'] },
    ]), {})).toEqual({ resolution: '请选择生成品质' })
    expect(canvasModelParameterErrors(model([
      { name: 'duration', label: '时长', type: 'number', required: true, minimum: 4, maximum: 15, step: 1 },
    ]), {})).toEqual({ duration: '请填写视频时长' })
    expect(canvasModelParameterErrors(model([
      { name: 'settings', label: '输出设置', type: 'object', required: true, properties: [
        { name: 'skill', label: '长图场景', type: 'string', required: true, choices: ['ecommerce', 'webpage'] },
        { name: 'resolution', label: '清晰度', type: 'string', defaultValue: '1k', choices: ['1k', '2k'] },
      ] },
    ]), {})).toEqual({ 'settings.skill': '请选择长图场景' })
  })

  it('treats required audio_url as canvas reference audio, not a visible schema parameter', () => {
    const m = model([
      { name: 'prompt', label: '提示词', type: 'string', required: true },
      { name: 'audio_url', label: '音频地址', type: 'string', required: true, widget: 'hidden' },
    ], [], { modelType: 'video', capabilityCode: 'image_to_video' })
    expect(canvasModelParameterFields(m)).toEqual([])
    expect(canvasModelParameterErrors(m, {})).toEqual({})
    expect(canvasModelDeclaresReferenceInput(m)).toBe(true)
  })
})
