import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'
import {
  boundsOfStudioRects,
  buildStudioAlignmentGuideSegments,
  findStudioAlignment,
  type StudioAlignmentRect
} from './studioAlignment'

const canvasCss = readFileSync(new URL('../../components/studio/studio-canvas.css', import.meta.url), 'utf8')
const baseCss = readFileSync(new URL('../../components/studio/studio-base.css', import.meta.url), 'utf8')
const themeCss = readFileSync(new URL('../../components/studio/theme/studio-free-themes.css', import.meta.url), 'utf8')
const canvasSource = readFileSync(
  new URL('../../components/studio/canvas/StudioCanvas.tsx', import.meta.url),
  'utf8'
)

function rect(id: string, x: number, y: number, width: number, height: number): StudioAlignmentRect {
  return { id, x, y, width, height }
}

describe('buildStudioAlignmentGuideSegments', () => {
  it('spans a vertical guide across the moving and aligned candidate node union including the gap', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const candidate = rect('candidate', 100, 300, 200, 80)

    const segments = buildStudioAlignmentGuideSegments({
      moving,
      candidates: [candidate, rect('unrelated', 900, 900, 80, 80)],
      verticalGuides: [100],
      horizontalGuides: []
    })

    // moving 100..200 + gap 200..300 + candidate 300..380
    expect(segments.vertical).toEqual([{ position: 100, start: 100, end: 380 }])
    expect(segments.horizontal).toEqual([])
  })

  it('spans a horizontal guide across the moving and aligned candidate node union including the gap', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const candidate = rect('candidate', 400, 100, 200, 80)

    const segments = buildStudioAlignmentGuideSegments({
      moving,
      candidates: [candidate],
      verticalGuides: [],
      horizontalGuides: [100]
    })

    // moving 100..300 + gap 300..400 + candidate 400..600
    expect(segments.horizontal).toEqual([{ position: 100, start: 100, end: 600 }])
  })

  it('uses full union spans for top/bottom and left/right/center anchor matches', () => {
    const moving = rect('moving', 100, 100, 200, 100)

    const bottomAligned = rect('bottom', 400, 120, 200, 80)
    expect(buildStudioAlignmentGuideSegments({
      moving,
      candidates: [bottomAligned],
      verticalGuides: [],
      horizontalGuides: [200]
    }).horizontal).toEqual([{ position: 200, start: 100, end: 600 }])

    const rightAligned = rect('right', 180, 300, 120, 80)
    expect(buildStudioAlignmentGuideSegments({
      moving,
      candidates: [rightAligned],
      verticalGuides: [300],
      horizontalGuides: []
    }).vertical).toEqual([{ position: 300, start: 100, end: 380 }])

    const centerAligned = rect('center', 150, 300, 100, 80)
    expect(buildStudioAlignmentGuideSegments({
      moving,
      candidates: [centerAligned],
      verticalGuides: [200],
      horizontalGuides: []
    }).vertical).toEqual([{ position: 200, start: 100, end: 380 }])
  })

  it('spans every candidate sharing the same guide and supports multiple guides', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const candidates = [
      rect('top', 100, 300, 180, 60),
      rect('bottom', 100, 500, 180, 50),
      rect('right-match', 300, 400, 100, 100)
    ]

    const segments = buildStudioAlignmentGuideSegments({
      moving,
      candidates,
      verticalGuides: [100, 300],
      horizontalGuides: []
    })

    expect(segments.vertical).toEqual([
      { position: 100, start: 100, end: 550 },
      { position: 300, start: 100, end: 500 }
    ])
  })

  it('uses the combined selection bounds for multi-node drags', () => {
    const selected = [rect('a', 100, 120, 80, 60), rect('b', 260, 80, 120, 100)]
    const moving = boundsOfStudioRects(selected)!
    const candidate = rect('candidate', 100, 420, 80, 80)
    const side = rect('side', 500, 80, 100, 80)

    const segments = buildStudioAlignmentGuideSegments({
      moving,
      candidates: [candidate, side],
      verticalGuides: [100],
      horizontalGuides: [80]
    })

    expect(moving).toMatchObject({ x: 100, y: 80, width: 280, height: 100 })
    expect(segments.vertical).toEqual([{ position: 100, start: 80, end: 500 }])
    expect(segments.horizontal).toEqual([{ position: 80, start: 100, end: 600 }])
  })

  it('returns no lines when no guide exists', () => {
    const moving = rect('moving', 10, 20, 30, 40)
    expect(buildStudioAlignmentGuideSegments({
      moving,
      candidates: [rect('candidate', 500, 500, 30, 40)],
      verticalGuides: [],
      horizontalGuides: []
    })).toEqual({ vertical: [], horizontal: [] })

    const segments = buildStudioAlignmentGuideSegments({
      moving,
      candidates: [rect('candidate', 10, 200, 30, 40)],
      verticalGuides: [10],
      horizontalGuides: []
    })
    expect(segments.vertical[0]).toEqual({ position: 10, start: 20, end: 240 })
  })
})

describe('findStudioAlignment', () => {
  it('matches same-type anchors within the threshold', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const aligned = rect('aligned', 105, 400, 120, 60)
    const result = findStudioAlignment(moving, [aligned], 8)

    expect(result.dx).toBe(5)
    expect(result.dy).toBe(0)
    expect(result.verticalAnchor).toBe('left')
    expect(result.verticalGuides).toEqual([105])
    expect(result.horizontalGuides).toEqual([])
  })

  it('does not match anchors beyond the threshold on same or cross anchors', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const outside = rect('outside', 109, 400, 200, 100)
    expect(findStudioAlignment(moving, [outside], 8).dx).toBe(0)
    expect(findStudioAlignment(moving, [outside], 8).verticalGuides).toEqual([])
    expect(findStudioAlignment(moving, [outside], 9).dx).toBe(9)

    const crossOutside = rect('cross-outside', 309, 400, 100, 80)
    expect(findStudioAlignment(moving, [crossOutside], 8).dx).toBe(0)
    expect(findStudioAlignment(moving, [crossOutside], 8).verticalGuides).toEqual([])
    const crossAtThreshold = findStudioAlignment(moving, [crossOutside], 9)
    expect(crossAtThreshold.dx).toBe(9)
    expect(crossAtThreshold.verticalGuides).toEqual([309])
    expect(crossAtThreshold.verticalAnchor).toBe('right')
    expect(crossAtThreshold.verticalCandidateAnchor).toBe('left')
  })

  it('aligns center anchors independently from edge anchors', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const candidate = rect('candidate', 154, 300, 100, 80)
    const result = findStudioAlignment(moving, [candidate], 8)

    expect(result.dx).toBe(4)
    expect(result.verticalAnchor).toBe('center')
    expect(result.verticalGuides).toEqual([204])
  })

  it('aligns right-to-left cross anchors when adjacent or vertically offset', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const adjacent = rect('adjacent', 300, 400, 100, 80)
    const adjacentResult = findStudioAlignment(moving, [adjacent], 8)

    expect(adjacentResult.dx).toBe(0)
    expect(adjacentResult.verticalAnchor).toBe('right')
    expect(adjacentResult.verticalCandidateAnchor).toBe('left')
    expect(adjacentResult.verticalGuides).toEqual([300])
    expect(adjacentResult.horizontalGuides).toEqual([])
    expect(buildStudioAlignmentGuideSegments({
      moving: { ...moving, x: moving.x + adjacentResult.dx, y: moving.y + adjacentResult.dy },
      candidates: [adjacent],
      verticalGuides: adjacentResult.verticalGuides,
      horizontalGuides: adjacentResult.horizontalGuides
    }).vertical).toEqual([{ position: 300, start: 100, end: 480 }])

    const offset = rect('offset', 304, 460, 100, 80)
    const offsetResult = findStudioAlignment(moving, [offset], 8)
    expect(offsetResult.dx).toBe(4)
    expect(offsetResult.verticalAnchor).toBe('right')
    expect(offsetResult.verticalCandidateAnchor).toBe('left')
    expect(offsetResult.verticalGuides).toEqual([304])
    expect(buildStudioAlignmentGuideSegments({
      moving: { ...moving, x: moving.x + offsetResult.dx, y: moving.y + offsetResult.dy },
      candidates: [offset],
      verticalGuides: offsetResult.verticalGuides,
      horizontalGuides: offsetResult.horizontalGuides
    }).vertical).toEqual([{ position: 304, start: 100, end: 540 }])
  })

  it('aligns bottom-to-top cross anchors and spans the horizontal guide across the gap', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const candidate = rect('candidate', 400, 204, 120, 80)
    const result = findStudioAlignment(moving, [candidate], 8)

    expect(result.dy).toBe(4)
    expect(result.horizontalAnchor).toBe('bottom')
    expect(result.horizontalCandidateAnchor).toBe('top')
    expect(result.horizontalGuides).toEqual([204])
    expect(result.verticalGuides).toEqual([])
    expect(buildStudioAlignmentGuideSegments({
      moving: { ...moving, x: moving.x + result.dx, y: moving.y + result.dy },
      candidates: [candidate],
      verticalGuides: result.verticalGuides,
      horizontalGuides: result.horizontalGuides
    }).horizontal).toEqual([{ position: 204, start: 100, end: 520 }])

    const touching = rect('touching', 400, 200, 120, 80)
    const touchingResult = findStudioAlignment(moving, [touching], 8)
    expect(touchingResult.dy).toBe(0)
    expect(touchingResult.horizontalAnchor).toBe('bottom')
    expect(touchingResult.horizontalCandidateAnchor).toBe('top')
    expect(touchingResult.horizontalGuides).toEqual([200])
  })

  it('aligns moving centers to candidate edges and moving edges to candidate centers', () => {
    const moving = rect('moving', 100, 100, 200, 100)

    const centerToRightEdge = rect('center-to-edge-x', 140, 400, 60, 80)
    const xCenterToEdge = findStudioAlignment(moving, [centerToRightEdge], 8)
    expect(xCenterToEdge.dx).toBe(0)
    expect(xCenterToEdge.verticalAnchor).toBe('center')
    expect(xCenterToEdge.verticalCandidateAnchor).toBe('right')
    expect(xCenterToEdge.verticalGuides).toEqual([200])

    const rightEdgeToCenter = rect('edge-to-center-x', 250, 400, 100, 80)
    const xEdgeToCenter = findStudioAlignment(moving, [rightEdgeToCenter], 8)
    expect(xEdgeToCenter.dx).toBe(0)
    expect(xEdgeToCenter.verticalAnchor).toBe('right')
    expect(xEdgeToCenter.verticalCandidateAnchor).toBe('center')
    expect(xEdgeToCenter.verticalGuides).toEqual([300])

    const centerToBottomEdge = rect('center-to-edge-y', 400, 110, 120, 40)
    const yCenterToEdge = findStudioAlignment(moving, [centerToBottomEdge], 8)
    expect(yCenterToEdge.dy).toBe(0)
    expect(yCenterToEdge.horizontalAnchor).toBe('center')
    expect(yCenterToEdge.horizontalCandidateAnchor).toBe('bottom')
    expect(yCenterToEdge.horizontalGuides).toEqual([150])
    expect(buildStudioAlignmentGuideSegments({
      moving: { ...moving, x: moving.x + yCenterToEdge.dx, y: moving.y + yCenterToEdge.dy },
      candidates: [centerToBottomEdge],
      verticalGuides: yCenterToEdge.verticalGuides,
      horizontalGuides: yCenterToEdge.horizontalGuides
    }).horizontal).toEqual([{ position: 150, start: 100, end: 520 }])

    const topEdgeToCenter = rect('edge-to-center-y', 400, 60, 120, 80)
    const yEdgeToCenter = findStudioAlignment(moving, [topEdgeToCenter], 8)
    expect(yEdgeToCenter.dy).toBe(0)
    expect(yEdgeToCenter.horizontalAnchor).toBe('top')
    expect(yEdgeToCenter.horizontalCandidateAnchor).toBe('center')
    expect(yEdgeToCenter.horizontalGuides).toEqual([100])
  })

  it('aligns left-to-right and top-to-bottom reverse cross anchors', () => {
    const moving = rect('moving', 100, 100, 200, 100)

    const leftToRight = rect('left-to-right', -200, 400, 300, 80)
    const xResult = findStudioAlignment(moving, [leftToRight], 8)
    expect(xResult.dx).toBe(0)
    expect(xResult.verticalAnchor).toBe('left')
    expect(xResult.verticalCandidateAnchor).toBe('right')
    expect(xResult.verticalGuides).toEqual([100])
    expect(buildStudioAlignmentGuideSegments({
      moving: { ...moving, x: moving.x + xResult.dx, y: moving.y + xResult.dy },
      candidates: [leftToRight],
      verticalGuides: xResult.verticalGuides,
      horizontalGuides: xResult.horizontalGuides
    }).vertical).toEqual([{ position: 100, start: 100, end: 480 }])

    const topToBottom = rect('top-to-bottom', 400, 40, 120, 60)
    const yResult = findStudioAlignment(moving, [topToBottom], 8)
    expect(yResult.dy).toBe(0)
    expect(yResult.horizontalAnchor).toBe('top')
    expect(yResult.horizontalCandidateAnchor).toBe('bottom')
    expect(yResult.horizontalGuides).toEqual([100])
    expect(buildStudioAlignmentGuideSegments({
      moving: { ...moving, x: moving.x + yResult.dx, y: moving.y + yResult.dy },
      candidates: [topToBottom],
      verticalGuides: yResult.verticalGuides,
      horizontalGuides: yResult.horizontalGuides
    }).horizontal).toEqual([{ position: 100, start: 100, end: 520 }])
  })

  it('prefers same-anchor matches on distance ties but still chooses a nearer cross-anchor match', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const cross = rect('cross', 46, 400, 50, 80)
    const same = rect('same', 104, 500, 50, 80)
    const tieResult = findStudioAlignment(moving, [cross, same], 8)

    expect(tieResult.dx).toBe(4)
    expect(tieResult.verticalAnchor).toBe('left')
    expect(tieResult.verticalCandidateAnchor).toBe('left')
    expect(tieResult.verticalGuides).toEqual([104])

    const nearerCross = rect('nearer-cross', 52, 400, 50, 80)
    const fartherSame = rect('farther-same', 105, 500, 50, 80)
    const nearerResult = findStudioAlignment(moving, [fartherSame, nearerCross], 8)
    expect(nearerResult.dx).toBe(2)
    expect(nearerResult.verticalAnchor).toBe('left')
    expect(nearerResult.verticalCandidateAnchor).toBe('right')
    expect(nearerResult.verticalGuides).toEqual([102])
  })

  it('collects every guide and candidate that aligns at the best axis delta', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const first = rect('first', 106, 400, 100, 60)
    const second = rect('second', 306, 600, 80, 60)
    const result = findStudioAlignment(moving, [first, second], 8)

    expect(result.dx).toBe(6)
    expect(result.verticalAnchor).toBe('left')
    expect(result.verticalCandidateAnchor).toBe('left')
    expect(result.verticalGuides).toEqual([106, 206, 306])
    expect(result.horizontalGuides).toEqual([])
    expect(buildStudioAlignmentGuideSegments({
      moving: { ...moving, x: moving.x + result.dx, y: moving.y + result.dy },
      candidates: [first, second],
      verticalGuides: result.verticalGuides,
      horizontalGuides: result.horizontalGuides
    }).vertical).toEqual([
      { position: 106, start: 100, end: 460 },
      { position: 206, start: 100, end: 460 },
      { position: 306, start: 100, end: 660 }
    ])
  })

  it('applies cross-anchor snapping to combined multi-selection bounds', () => {
    const selected = [rect('a', 100, 120, 80, 60), rect('b', 260, 80, 120, 100)]
    const moving = boundsOfStudioRects(selected)!
    const candidate = rect('candidate', 384, 24, 100, 60)
    const result = findStudioAlignment(moving, [candidate], 8)

    expect(moving).toMatchObject({ x: 100, y: 80, width: 280, height: 100 })
    expect(result.dx).toBe(4)
    expect(result.dy).toBe(4)
    expect(result.verticalAnchor).toBe('right')
    expect(result.verticalCandidateAnchor).toBe('left')
    expect(result.horizontalAnchor).toBe('top')
    expect(result.horizontalCandidateAnchor).toBe('bottom')
    expect(result.verticalGuides).toEqual([384])
    expect(result.horizontalGuides).toEqual([84])
    const segments = buildStudioAlignmentGuideSegments({
      moving: { ...moving, x: moving.x + result.dx, y: moving.y + result.dy },
      candidates: [candidate],
      verticalGuides: result.verticalGuides,
      horizontalGuides: result.horizontalGuides
    })
    expect(segments.vertical).toEqual([{ position: 384, start: 24, end: 184 }])
    expect(segments.horizontal).toEqual([{ position: 84, start: 104, end: 484 }])
  })
})

describe('LibTV alignment guide styling', () => {
  const guideStart = canvasCss.indexOf('.studio-alignment-guides {')
  const guideEnd = canvasCss.indexOf('.studio-node-card__empty {', guideStart)
  const guideCss = canvasCss.slice(guideStart, guideEnd)

  it('renders thin blue dashed lines with no glow, shadow, endpoints or labels', () => {
    expect(guideStart).toBeGreaterThanOrEqual(0)
    expect(guideEnd).toBeGreaterThan(guideStart)
    expect(guideCss).toContain('z-index: 12;')
    expect(guideCss).toContain('pointer-events: none;')
    expect(guideCss).toContain('width: 1px;')
    expect(guideCss).toContain('height: 1px;')
    expect(guideCss).toContain('var(--studio-alignment-guide, #4c6bff)')
    expect(guideCss).toContain('repeating-linear-gradient(to bottom')
    expect(guideCss).toContain('repeating-linear-gradient(to right')
    expect(guideCss).toContain('0 4px,transparent 4px 8px')
    expect([...guideCss.matchAll(/box-shadow:\s*([^;]+)/g)].map((match) => match[1].trim())).toEqual(['none'])
    expect(guideCss).not.toContain('border-radius')
    expect(guideCss).not.toContain('::before')
    expect(guideCss).not.toContain('::after')
    expect(canvasCss).not.toContain('#e44bb2')
    expect(canvasCss).not.toContain('228,75,178')
    expect(canvasCss).not.toContain('228, 75, 178')
  })

  it('defines a LibTV blue guide token and keeps it visible in the light theme', () => {
    expect(baseCss).toContain('--studio-alignment-guide: #4c6bff;')
    expect(themeCss).toContain('--studio-alignment-guide: #2f49d6;')
    expect(themeCss).toContain('--studio-alignment-guide: #4c6bff;')
    expect(baseCss).not.toContain('#e44bb2')
    expect(themeCss).not.toContain('#e44bb2')
  })

  it('renders only guide lines inside the aria-hidden overlay and clears them on drag stop', () => {
    const renderStart = canvasSource.indexOf('{alignmentGuides ? (')
    const renderEnd = canvasSource.indexOf(') : null}', renderStart)
    const guideMarkup = canvasSource.slice(renderStart, renderEnd)

    expect(renderStart).toBeGreaterThanOrEqual(0)
    expect(renderEnd).toBeGreaterThan(renderStart)
    expect(guideMarkup).toContain('className="studio-alignment-guides"')
    expect(guideMarkup).toContain('aria-hidden="true"')
    expect(guideMarkup).toContain('studio-alignment-guides__vertical')
    expect(guideMarkup).toContain('studio-alignment-guides__horizontal')
    expect(guideMarkup).not.toContain('<span')
    expect(guideMarkup).not.toContain('<svg')
    expect(guideMarkup).not.toContain('<circle')
    expect(guideMarkup).not.toContain('<label')
    expect(guideMarkup).not.toContain('aria-label=')
    expect(guideMarkup).not.toContain('title=')

    const sliceBetween = (startMarker: string, endMarker: string) => {
      const start = canvasSource.indexOf(startMarker)
      const end = canvasSource.indexOf(endMarker, start + startMarker.length)
      expect(start).toBeGreaterThanOrEqual(0)
      expect(end).toBeGreaterThan(start)
      return canvasSource.slice(start, end)
    }

    expect(sliceBetween('const handleNodeDragStop', 'const handleSelectionDragStart')).toContain('clearAlignmentGuides()')
    expect(sliceBetween('const handleSelectionDragStop', 'const handleEdgeContextMenu')).toContain('clearAlignmentGuides()')
    expect(sliceBetween('const clearAlignmentGuides', 'const handleNodeDragStart'))
      .toContain('setAlignmentGuides((current) => (current == null ? current : null))')
  })
})
