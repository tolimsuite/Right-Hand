import { describe, expect, it } from 'vitest'
import { modelParameterConstraints } from './modelParameterConstraints'
import { canvasModelParameterFields, canvasModelParameterValues } from './studio/modelParameterSchema'

const model = { parameterSchema: [{ name: 'settings', type: 'object', properties: [
  { name: 'resolution', type: 'string', choices: ['720p', '1080p', '4k'], defaultValue: '1080p' },
  { name: 'dynamic_range', type: 'string', choices: ['sdr', 'hdr'], defaultValue: 'sdr' }
]}], parameterRules: [{ match: 'all', conditions: [{ field: 'settings.resolution', operator: 'eq', value: '720p' }], actions: [{ field: 'settings.dynamic_range', operator: 'choices', value: ['sdr'] }] }] } as any

describe('Kling v4 HDR resolution condition', () => {
  it('allows only SDR when resolution is 720p', () => {
    const c = modelParameterConstraints(model, { settings: { resolution: '720p', dynamic_range: 'hdr' } })
    expect(c.get('settings.dynamic_range')?.choices).toEqual(['sdr'])
  })
  it('projects the nested constraint to the real video settings field', () => {
    const settings = canvasModelParameterFields(model, { settings: { resolution: '720p' } }).find(f => f.name === 'settings')
    const range = settings?.properties?.find(f => f.name === 'dynamic_range')
    expect(range?.choices?.map(c => c.value)).toEqual(['sdr'])
    const ok = canvasModelParameterFields(model, { settings: { resolution: '1080p' } }).find(f => f.name === 'settings')?.properties?.find(f => f.name === 'dynamic_range')
    expect(ok?.choices?.map(c => c.value)).toEqual(['sdr', 'hdr'])
  })
  it('falls back to the legal default when a selected HDR value becomes invalid at 720p', () => {
    const effective = canvasModelParameterValues(model, { settings: { resolution: '720p', dynamic_range: 'hdr' } })
    expect((effective.settings as any).dynamic_range).toBe('sdr')
    expect((canvasModelParameterValues(model, { settings: { resolution: '1080p', dynamic_range: 'hdr' } }).settings as any).dynamic_range).toBe('hdr')
  })
  it('keeps SDR and HDR when resolution is 1080p or 4k', () => {
    for (const resolution of ['1080p', '4k']) {
      const c = modelParameterConstraints(model, { settings: { resolution, dynamic_range: 'hdr' } })
      expect(c.get('settings.dynamic_range')?.choices).toEqual(['sdr', 'hdr'])
    }
  })
})
