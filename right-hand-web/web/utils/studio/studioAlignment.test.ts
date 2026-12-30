import { describe, expect, it } from 'vitest'
import {
  boundsOfStudioRects,
  buildStudioAlignmentGuideSegments,
  type StudioAlignmentRect
} from './studioAlignment'

function rect(id: string, x: number, y: number, width: number, height: number): StudioAlignmentRect {
  return { id, x, y, width, height }
}

describe('buildStudioAlignmentGuideSegments', () => {
  it('limits a vertical guide to the moving and aligned candidate node bounds', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const candidate = rect('candidate', 100, 300, 200, 80)

    const segments = buildStudioAlignmentGuideSegments({
      moving,
      candidates: [candidate, rect('unrelated', 900, 900, 80, 80)],
      verticalGuides: [100],
      horizontalGuides: []
    })

    expect(segments.vertical).toEqual([{ position: 100, start: 100, end: 380 }])
    expect(segments.horizontal).toEqual([])
  })

  it('limits a horizontal guide to the moving and aligned candidate node bounds', () => {
    const moving = rect('moving', 100, 100, 200, 100)
    const candidate = rect('candidate', 400, 100, 200, 80)

    const segments = buildStudioAlignmentGuideSegments({
      moving,
      candidates: [candidate],
      verticalGuides: [],
      horizontalGuides: [100]
    })

    expect(segments.horizontal).toEqual([{ position: 100, start: 100, end: 600 }])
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

  it('returns no lines when no guide exists and never emits viewport-sized extents', () => {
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
