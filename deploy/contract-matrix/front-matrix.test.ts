import { describe, expect, it } from 'file:///G:/Project/Right-Hand/right-hand-web/web/node_modules/vitest/dist/index.js'
import fs from 'node:fs'
import { buildCanvasGenerationRequest } from '@/utils/studio/canvasGeneration'
import { modelForCapability } from '@/utils/modelCapability'
import { canvasModelParameterFields, canvasModelParameterErrors, schemaFieldDefault } from '@/utils/studio/modelParameterSchema'

const ROOT = 'G:/Project/Right-Hand'
const outPath = ROOT + '/.right-hand-local/p17-front-layer.json'
const data = JSON.parse(fs.readFileSync(ROOT + '/.right-hand-local/p17-usermodels.json', 'utf8'))
const allModels = Array.isArray(data.data) ? data.data : data.data?.rows || []
const uploadedDoc = JSON.parse(fs.readFileSync(ROOT + '/.right-hand-local/p17-uploaded-resources.json', 'utf8'))
const uploaded = uploadedDoc.resources
const projectId = String(uploadedDoc.projectId || uploadedDoc.workspaceId || process.env.P17_PROJECT_ID || '2')
const workspaceId = String(uploadedDoc.workspaceId || process.env.P17_WORKSPACE_ID || projectId)
const rid = (name) => String(uploaded[name].resourceId)

function setPath(target, path, value) {
  const parts = path.split('.')
  let node = target
  for (let i = 0; i < parts.length - 1; i++) {
    if (!node[parts[i]] || typeof node[parts[i]] !== 'object' || Array.isArray(node[parts[i]])) node[parts[i]] = {}
    node = node[parts[i]]
  }
  node[parts[parts.length - 1]] = value
}
function deletePath(target, path) {
  const parts = path.split('.')
  let node = target
  for (let i = 0; i < parts.length - 1; i++) {
    if (!node || typeof node !== 'object') return
    node = node[parts[i]]
  }
  if (node && typeof node === 'object') delete node[parts[parts.length - 1]]
}
function clone(v) { return JSON.parse(JSON.stringify(v)) }
function leaves(fields, prefix = '') {
  const out = []
  for (const field of fields) {
    if (field.hidden) continue
    const path = prefix + field.name
    if (field.type === 'object' && field.properties?.length) out.push(...leaves(field.properties, path + '.'))
    else out.push({ path, field })
  }
  return out
}
function nonDefault(field, name) {
  const def = schemaFieldDefault(null, field)
  const choices = field.choices?.map((c) => c.value) ?? []
  if (field.type === 'boolean') {
    if (def === true) return choices.includes(false) ? false : null
    if (choices.length && !choices.includes(true)) return null
    return true
  }
  if (field.type === 'number' || field.type === 'integer') {
    if (choices.length) {
      const alt = choices.find((v) => v !== def && Number.isFinite(Number(v)))
      return alt === undefined ? null : Number(alt)
    }
    const min = field.minimum ?? 0
    const max = field.maximum ?? (typeof def === 'number' ? Math.max(def + 10, min + 10) : min + 10)
    const step = field.step ?? 1
    const base = typeof def === 'number' ? def : min - step
    let candidate = base + step
    if (!Number.isFinite(candidate) || candidate > max) candidate = base - step
    if (!Number.isFinite(candidate) || candidate < min || candidate > max) return null
    if (field.type === 'integer' || Number.isInteger(step)) candidate = Math.round(candidate)
    if (['n', 'expectedImageCount'].includes(name) && candidate <= 0) candidate = Math.max(1, Number(def ?? 0) + 1)
    return candidate
  }
  if (field.type === 'string') {
    if (choices.length) return choices.find((v) => v !== def) ?? null
    if (name === 'size') return '1024x1024'
    if (name === 'aspect_ratio' || name === 'ratio' || name === 'aspectRatio') return '16:9'
    return 'p17-test'
  }
  if (field.type === 'array') {
    if (!field.choices?.length && !field.items) return ['p17-test']
    const item = field.items ?? field.choices?.[0]
    if (!item) return ['p17-test']
    if (item.type === 'object' && item.properties?.length) {
      const obj = {}
      for (const child of leaves(item.properties)) { const v = nonDefault(child.field, child.path.split('.').pop() || child.field.name); if (v !== null) setPath(obj, child.path, v) }
      return [obj]
    }
    if (item.type === 'number' || item.type === 'integer') return [1]
    if (item.type === 'boolean') return [true]
    return ['p17-test']
  }
  if (field.type === 'object' && field.properties?.length) {
    const obj = {}
    for (const child of leaves(field.properties)) { const v = nonDefault(child.field, child.path.split('.').pop() || child.field.name); if (v !== null) setPath(obj, child.path, v) }
    return obj
  }
  return null
}

function referencesFor(model, cap) {
  const mode = String(cap.generateMode || model.generateMode || '')
  const params = new Set((cap.parameterSchema || []).map((p) => p.name))
  const refs = []
  let suffix = ''
  if (mode === 'first_last_frame_to_video') {
    refs.push({ resourceId: rid('first-frame.png'), mention: 'first', role: 'FIRST_FRAME' })
    refs.push({ resourceId: rid('last-frame.png'), mention: 'last', role: 'LAST_FRAME' })
  } else if (mode === 'image_to_video') {
    refs.push({ resourceId: rid('first-frame.png'), mention: 'portrait', role: 'FIRST_FRAME' })
  } else if (mode === 'reference_to_video') {
    if (params.has('video_references') && params.has('audio_references')) {
      const name = rid('reference-image.png')
      const clip = rid('reference-video.mp4')
      const sound = rid('reference-audio.wav')
      refs.push({ resourceId: name, mention: 'image', role: 'REFERENCE' })
      refs.push({ resourceId: clip, mention: 'clip', role: 'REFERENCE' })
      refs.push({ resourceId: sound, mention: 'sound', role: 'REFERENCE' })
      suffix = ' @image @clip @sound'
    } else {
      refs.push({ resourceId: rid('reference-image.png'), mention: 'ref1', role: 'REFERENCE' })
    }
  } else if (mode === 'omni_video') {
    refs.push({ resourceId: rid('reference-image.png'), mention: 'ref1', role: 'REFERENCE' })
  }
  if (model.modelType === 'image' && mode !== 'text_to_image') {
    refs.push({ resourceId: rid('reference-image.png'), mention: 'ref1', role: 'REFERENCE' })
  }
  if (mode === 'image_to_video' && (params.has('audio_url') || model.modelCode === 'yt-video-humanactor')) {
    refs.push({ resourceId: rid('reference-audio.wav'), mention: 'voice', role: 'REFERENCE' })
  }
  return { refs, suffix }
}

describe('p17 full passthrough contract frontend layer', () => {
  it('generates least-privilege payloads and field assertions for all active image/video capabilities', () => {
    const models = allModels.filter((m) => ['image', 'video'].includes(m.modelType))
    const capabilities = []
    const issues = []
    for (const m of models) {
      for (const cap of m.availableCapabilities || []) {
        const mc = modelForCapability(m, cap.code) || m
        const baseFields = canvasModelParameterFields(mc, {})
        const leafEntries = leaves(baseFields)
        const rec = { modelCode: m.modelCode, modelType: m.modelType, capabilityCode: cap.code, generateMode: cap.generateMode || mc.generateMode, fields: [], protocolFields: [], hiddenUnsupported: [], scenarios: [] }
        const hiddenNotes = cap.presentation?.hiddenUnsupportedParameters || []
        rec.hiddenUnsupported = hiddenNotes.map((note) => ({ path: note.path, reasonCode: note.reasonCode, reason: note.reason }))
        const visiblePaths = new Set(leafEntries.map((e) => e.path))
        const rawWalk = (params, prefix = '') => {
          for (const p of params || []) {
            const path = prefix + p.name
            if (!visiblePaths.has(path)) rec.protocolFields.push({ path, type: p.type, widget: p.widget || '', hidden: p.widget === 'hidden', required: !!p.required, choices: p.choices ?? null, defaultValue: p.defaultValue ?? null })
            if (p.properties?.length) rawWalk(p.properties, path + '.')
          }
        }
        rawWalk(cap.parameterSchema || mc.parameterSchema || [])
        const rawAll = {}
        const testValues = {}
        for (const { path, field } of leafEntries) {
          const val = nonDefault(field, field.name)
          const fixed = val === null
          rec.fields.push({ path, name: field.name, type: field.type, label: field.label, widget: field.widget || '', choices: field.choices?.map((c) => c.value) ?? null, defaultValue: field.defaultValue ?? null, required: !!field.required, minimum: field.minimum ?? null, maximum: field.maximum ?? null, step: field.step ?? null, testValue: val, fixed, visible: true, status: 'testable' })
          if (!fixed) { setPath(rawAll, path, val); testValues[path] = val }
        }
        const staleHidden = {}
        for (const note of hiddenNotes) staleHidden[note.path] = 'https://p17.invalid/stale/' + encodeURIComponent(note.path)
        let working = clone(rawAll)
        let errors = canvasModelParameterErrors(mc, working)
        const pending = []
        let guard = 0
        while (Object.keys(errors).length && guard++ < 30) {
          const keys = Object.keys(errors).filter((k) => k !== '__unknown__')
          if (!keys.length) break
          for (const key of keys) { deletePath(working, key); if (!pending.includes(key)) pending.push(key) }
          errors = canvasModelParameterErrors(mc, working)
        }
        const scenarios = [{ name: 'all-non-default', raw: working, fields: Object.keys(working).length ? leafEntries.map((e) => e.path).filter((p) => !pending.includes(p)) : [] }]
        for (const path of pending) {
          const fallback = {}
          for (const { path: rp, field: rf } of leafEntries) {
            if (!rf.required) continue
            const val = testValues[rp] !== undefined ? testValues[rp] : schemaFieldDefault(mc, rf)
            if (val !== undefined && val !== null) setPath(fallback, rp, val)
          }
          setPath(fallback, path, testValues[path])
          const errs = canvasModelParameterErrors(mc, fallback)
          if (Object.keys(errs).length) { rec.fields.find((f) => f.path === path).error = errs; issues.push({ model: m.modelCode, cap: cap.code, path, stage: 'test-value-construction', errors: errs }); continue }
          scenarios.push({ name: 'field:' + path, raw: fallback, fields: [path] })
        }
        const { refs, suffix } = referencesFor(m, cap)
        for (const sc of scenarios) {
          const marker = 'p17 matrix prompt ' + m.modelCode + ' ' + cap.code + ' ' + sc.name
          const rawWithStale = clone(sc.raw)
          for (const [path, value] of Object.entries(staleHidden)) setPath(rawWithStale, path, value)
          const staleErrors = canvasModelParameterErrors(mc, rawWithStale)
          if (Object.keys(staleErrors).length) issues.push({ model: m.modelCode, cap: cap.code, scenario: sc.name, stage: 'stale-hidden-errors', errors: staleErrors })
          const node = { id: 'p17-' + m.modelCode + '-' + cap.code + '-' + sc.name, position: { x: 0, y: 0 }, data: { kind: m.modelType, title: 'p17', prompt: marker, model: m.modelCode, generationOptions: { modelParameters: rawWithStale } } }
          let request
          try {
            request = buildCanvasGenerationRequest({ kind: m.modelType, projectId, workspaceId, clientRequestId: 'p17-' + m.modelCode + '-' + cap.code + '-' + sc.name, prompt: marker + suffix, node, model: mc, references: refs, capabilityCode: cap.code })
          } catch (e) { issues.push({ model: m.modelCode, cap: cap.code, scenario: sc.name, stage: 'build', error: String(e).slice(0, 300) }); rec.scenarios.push({ name: sc.name, raw: rawWithStale, error: String(e).slice(0, 300) }); continue }
          const serialized = JSON.stringify(request)
          const leaked = Object.entries(staleHidden).filter(([, value]) => serialized.includes(String(value))).map(([path]) => path)
          if (leaked.length) issues.push({ model: m.modelCode, cap: cap.code, scenario: sc.name, stage: 'hidden-value-leaked', leaked })
          rec.scenarios.push({ name: sc.name, raw: rawWithStale, request, referenceInputs: refs, testPaths: sc.fields, captureMarker: marker, hiddenNotTransmitted: leaked.length === 0, staleHiddenCount: Object.keys(staleHidden).length })
        }
        capabilities.push(rec)
      }
    }
    fs.writeFileSync(outPath, JSON.stringify({ generatedAt: new Date().toISOString(), modelCount: models.length, capabilityCount: capabilities.length, capabilities, issues }, null, 1))
    const hiddenCount = capabilities.reduce((n, c) => n + c.hiddenUnsupported.length, 0)
    const hiddenMiss = capabilities.reduce((n, c) => n + c.scenarios.filter((s) => s.hiddenNotTransmitted === false).length, 0)
    console.log('P17_FRONT', JSON.stringify({ models: models.length, caps: capabilities.length, scenarios: capabilities.reduce((n, c) => n + c.scenarios.length, 0), fields: capabilities.reduce((n, c) => n + c.fields.length, 0), protocolFields: capabilities.reduce((n, c) => n + c.protocolFields.length, 0), hiddenUnsupported: hiddenCount, hiddenMiss, issues: issues.length }))
    expect(capabilities.length).toBe(98)
    expect(hiddenMiss).toBe(0)
    expect(issues).toEqual([])
  })
})
