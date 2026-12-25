import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { MarkerType } from '@xyflow/react'
import { createStudioEdge, edgeColor, edgeDashArray } from './studioGraph'

const baseCss = readFileSync(new URL('../../components/studio/studio-base.css', import.meta.url), 'utf8')
const themeCss = readFileSync(new URL('../../components/studio/theme/studio-free-themes.css', import.meta.url), 'utf8')

describe('studio edge theme tokens', () => {
  it('maps every edge kind to its own theme token and dash pattern', () => {
    expect(edgeColor('reference')).toBe('var(--studio-edge-reference)')
    expect(edgeColor('sequence')).toBe('var(--studio-edge-sequence)')
    expect(edgeColor('flow')).toBe('var(--studio-edge-flow)')
    expect(new Set([edgeColor('reference'), edgeColor('sequence'), edgeColor('flow')]).size).toBe(3)
    expect(new Set([edgeDashArray('reference'), edgeDashArray('sequence'), edgeDashArray('flow')]).size).toBe(3)
    expect(edgeDashArray('flow')).toBe('none')
  })

  it('creates 2px full-opacity token edges with readable label colors', () => {
    const edge = createStudioEdge('source', 'target', 'reference')
    expect(edge.type).toBe('bezier')
    expect(edge.style).toEqual({ stroke: 'var(--studio-edge-reference)', strokeDasharray: '7 4', strokeWidth: 2, opacity: 1 })
    expect(edge.markerEnd).toEqual({ type: MarkerType.ArrowClosed, color: 'var(--studio-edge-reference)' })
    expect(edge.labelStyle).toMatchObject({ fill: 'var(--studio-edge-label-fill)' })
    expect(edge.labelBgStyle).toMatchObject({ fill: 'var(--studio-edge-label-bg)', fillOpacity: 1 })
  })

  it('defines ink-derived edge tokens in the studio base theme and both free themes', () => {
    expect(baseCss).toMatch(/--studio-edge-ink:\s*#/)
    expect(themeCss.match(/--studio-edge-ink:/g)).toHaveLength(2)
    for (const token of ['reference', 'sequence', 'flow', 'base', 'pulse', 'pulse-core', 'pulse-track', 'halo', 'label-bg']) {
      const definition = new RegExp('--studio-edge-' + token + ':[^;]+;')
      expect(baseCss).toMatch(definition)
      expect(themeCss.match(new RegExp(definition.source, 'g'))).toHaveLength(2)
    }
    expect(baseCss).toContain('color-mix(in srgb, var(--studio-edge-ink) 50%, #56c9ff)')
    expect(themeCss).toContain('color-mix(in srgb, var(--studio-edge-ink) 58%, #0c6d9d)')
    expect(themeCss).toContain('color-mix(in srgb, var(--studio-edge-ink) 50%, #56c9ff)')
  })
})