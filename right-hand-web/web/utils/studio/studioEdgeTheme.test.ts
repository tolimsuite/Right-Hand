import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { MarkerType } from '@xyflow/react'
import { createStudioEdge, edgeColor } from './studioGraph'

const baseCss = readFileSync(new URL('../../components/studio/studio-base.css', import.meta.url), 'utf8')
const canvasCss = readFileSync(new URL('../../components/studio/studio-canvas.css', import.meta.url), 'utf8')
const themeCss = readFileSync(new URL('../../components/studio/theme/studio-free-themes.css', import.meta.url), 'utf8')
const energyEdgeSource = readFileSync(
  new URL('../../components/studio/canvas/StudioEnergyEdge.tsx', import.meta.url),
  'utf8'
)

describe('studio edge theme tokens', () => {
  it('maps every edge kind to the muted upstream colors', () => {
    expect(edgeColor('reference')).toBe('#85809f')
    expect(edgeColor('sequence')).toBe('#9a8d73')
    expect(edgeColor('flow')).toBe('#718a9c')
    expect(new Set([edgeColor('reference'), edgeColor('sequence'), edgeColor('flow')]).size).toBe(3)
  })

  it('creates upstream 1.35px / 0.78-opacity edges without glow or dashed styling', () => {
    for (const [kind, expectedColor] of [
      ['reference', '#85809f'],
      ['sequence', '#9a8d73'],
      ['flow', '#718a9c']
    ] as const) {
      const edge = createStudioEdge('source', 'target', kind)
      expect(edge.type).toBe('bezier')
      expect(edge.style).toEqual({ stroke: expectedColor, strokeWidth: 1.35, opacity: 0.78 })
      expect(edge.markerEnd).toEqual({ type: MarkerType.ArrowClosed, color: expectedColor })
      expect(edge.labelStyle).toMatchObject({ fill: '#aeb4c1' })
      expect(edge.labelBgStyle).toMatchObject({ fill: '#11131a', fillOpacity: 0.92 })
    }
  })

  it('defines upstream edge tokens in the studio base theme and both free themes', () => {
    expect(baseCss).toContain('--studio-edge-base: #718a9c;')
    expect(baseCss).toContain('--studio-edge-flow: rgba(74, 231, 253, 0.92);')
    expect(baseCss).toContain('--studio-edge-flow-core: rgba(255, 255, 255, 0.92);')
    expect(baseCss).toContain('--studio-edge-flow-glow: rgba(74, 231, 253, 0.42);')
    expect(themeCss).toContain('--studio-edge-base: color-mix(in srgb, var(--studio-muted) 42%, transparent);')
    expect(themeCss).toContain('--studio-edge-flow: color-mix(in srgb, var(--studio-accent) 42%, #a4bde8);')
    expect(themeCss).toContain('--studio-edge-base: rgba(168, 179, 197, 0.52);')
    expect(themeCss).toContain('--studio-edge-flow: color-mix(in srgb, var(--studio-accent) 58%, #8ea6b8);')
    expect(baseCss).not.toContain('--studio-edge-halo:')
    expect(themeCss).not.toContain('--studio-edge-halo:')
    expect(baseCss).not.toContain('--studio-edge-glow:')
    expect(themeCss).not.toContain('--studio-edge-glow:')
  })

  it('restores upstream edge rendering: no EdgeText, no glow/halo paths, 1.5px default base and 1.5/zoom preview', () => {
    expect(energyEdgeSource).not.toContain('EdgeText')
    expect(energyEdgeSource).not.toContain('studio-energy-edge__glow')
    expect(energyEdgeSource).not.toContain('studio-energy-edge__halo')
    expect(energyEdgeSource).toContain("strokeWidth: style?.strokeWidth ?? 1.5, strokeDasharray: 'none'")
    expect(energyEdgeSource).toContain('strokeWidth={1.5 / zoom}')
    expect(energyEdgeSource).not.toContain('target={{ x: toX, y: toY }}')
    expect(canvasCss).not.toContain('.studio-energy-edge__glow')
    expect(canvasCss).not.toContain('.studio-energy-edge__halo')
  })
})
