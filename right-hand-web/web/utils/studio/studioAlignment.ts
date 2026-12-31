export type StudioAlignmentVerticalAnchor = 'left' | 'center' | 'right'
export type StudioAlignmentHorizontalAnchor = 'top' | 'center' | 'bottom'

export interface StudioAlignmentRect {
  id: string
  x: number
  y: number
  width: number
  height: number
}

export interface StudioAlignmentResult {
  dx: number
  dy: number
  verticalGuide?: number
  horizontalGuide?: number
  verticalGuides: number[]
  horizontalGuides: number[]
  verticalAnchor?: StudioAlignmentVerticalAnchor
  horizontalAnchor?: StudioAlignmentHorizontalAnchor
  verticalCandidateAnchor?: StudioAlignmentVerticalAnchor
  horizontalCandidateAnchor?: StudioAlignmentHorizontalAnchor
}

export interface StudioAlignmentGuideSegment {
  /** World-space x for a vertical guide, y for a horizontal guide. */
  position: number
  /** World-space start along the guide (y for vertical, x for horizontal). */
  start: number
  /** World-space end along the guide (y for vertical, x for horizontal). */
  end: number
}

export interface StudioAlignmentGuideSegments {
  vertical: StudioAlignmentGuideSegment[]
  horizontal: StudioAlignmentGuideSegment[]
}

const GUIDE_MATCH_TOLERANCE = 0.01

/** Computes LibTV-style guide segments spanning the full combined range of the moving rect and every aligned candidate (including the gap between them). */
export function buildStudioAlignmentGuideSegments(input: {
  moving: StudioAlignmentRect
  candidates: StudioAlignmentRect[]
  verticalGuides: number[]
  horizontalGuides: number[]
}): StudioAlignmentGuideSegments {
  const { moving, candidates } = input
  const vertical = uniqueGuides(input.verticalGuides).map((position) => {
    const involved = [
      moving,
      ...candidates.filter((candidate) =>
        X_ANCHORS.some(([, read]) => Math.abs(read(candidate) - position) <= GUIDE_MATCH_TOLERANCE)
      )
    ]
    return {
      position,
      start: Math.min(...involved.map((rect) => rect.y)),
      end: Math.max(...involved.map((rect) => rect.y + rect.height))
    }
  })
  const horizontal = uniqueGuides(input.horizontalGuides).map((position) => {
    const involved = [
      moving,
      ...candidates.filter((candidate) =>
        Y_ANCHORS.some(([, read]) => Math.abs(read(candidate) - position) <= GUIDE_MATCH_TOLERANCE)
      )
    ]
    return {
      position,
      start: Math.min(...involved.map((rect) => rect.x)),
      end: Math.max(...involved.map((rect) => rect.x + rect.width))
    }
  })
  return { vertical, horizontal }
}

const X_ANCHORS: ReadonlyArray<readonly [StudioAlignmentVerticalAnchor, (rect: StudioAlignmentRect) => number]> = [
  ['left', (rect) => rect.x],
  ['center', (rect) => rect.x + rect.width / 2],
  ['right', (rect) => rect.x + rect.width]
]

const Y_ANCHORS: ReadonlyArray<readonly [StudioAlignmentHorizontalAnchor, (rect: StudioAlignmentRect) => number]> = [
  ['top', (rect) => rect.y],
  ['center', (rect) => rect.y + rect.height / 2],
  ['bottom', (rect) => rect.y + rect.height]
]

interface StudioAxisMatch<Anchor extends string> {
  delta: number
  guide: number
  anchor: Anchor
  candidateAnchor: Anchor
  sameAnchor: boolean
  movingAnchorIndex: number
  candidateAnchorIndex: number
  candidateIndex: number
}

interface StudioAxisAlignment<Anchor extends string> {
  best: StudioAxisMatch<Anchor>
  guides: number[]
}

function isBetterStudioAxisMatch<Anchor extends string>(
  candidate: StudioAxisMatch<Anchor>,
  current: StudioAxisMatch<Anchor>
): boolean {
  const candidateDistance = Math.abs(candidate.delta)
  const currentDistance = Math.abs(current.delta)
  if (candidateDistance !== currentDistance) return candidateDistance < currentDistance
  if (candidate.sameAnchor !== current.sameAnchor) return candidate.sameAnchor
  if (candidate.movingAnchorIndex !== current.movingAnchorIndex) {
    return candidate.movingAnchorIndex < current.movingAnchorIndex
  }
  if (candidate.candidateAnchorIndex !== current.candidateAnchorIndex) {
    return candidate.candidateAnchorIndex < current.candidateAnchorIndex
  }
  return candidate.candidateIndex < current.candidateIndex
}

function findStudioAxisAlignment<Anchor extends string>(
  moving: StudioAlignmentRect,
  candidates: StudioAlignmentRect[],
  threshold: number,
  anchors: ReadonlyArray<readonly [Anchor, (rect: StudioAlignmentRect) => number]>
): StudioAxisAlignment<Anchor> | null {
  let best: StudioAxisMatch<Anchor> | null = null
  for (let candidateIndex = 0; candidateIndex < candidates.length; candidateIndex += 1) {
    const candidate = candidates[candidateIndex]!
    for (let movingAnchorIndex = 0; movingAnchorIndex < anchors.length; movingAnchorIndex += 1) {
      const [anchor, readMoving] = anchors[movingAnchorIndex]!
      const movingValue = readMoving(moving)
      for (let candidateAnchorIndex = 0; candidateAnchorIndex < anchors.length; candidateAnchorIndex += 1) {
        const [candidateAnchor, readCandidate] = anchors[candidateAnchorIndex]!
        const candidateValue = readCandidate(candidate)
        const delta = candidateValue - movingValue
        if (Math.abs(delta) > threshold) continue
        const match: StudioAxisMatch<Anchor> = {
          delta,
          guide: candidateValue,
          anchor,
          candidateAnchor,
          sameAnchor: anchor === candidateAnchor,
          movingAnchorIndex,
          candidateAnchorIndex,
          candidateIndex
        }
        if (!best || isBetterStudioAxisMatch(match, best)) best = match
      }
    }
  }
  if (!best) return null

  const guides: number[] = []
  for (const candidate of candidates) {
    for (const [, readMoving] of anchors) {
      const movingValue = readMoving(moving)
      for (const [, readCandidate] of anchors) {
        const candidateValue = readCandidate(candidate)
        if (Math.abs(candidateValue - movingValue - best.delta) < GUIDE_MATCH_TOLERANCE) {
          guides.push(candidateValue)
        }
      }
    }
  }
  return { best, guides: uniqueGuides(guides) }
}

/** 返回最近的同轴任意锚点组合吸附偏移，阈值使用画布世界坐标。 */
export function findStudioAlignment(
  moving: StudioAlignmentRect,
  candidates: StudioAlignmentRect[],
  threshold: number
): StudioAlignmentResult {
  const xMatch = findStudioAxisAlignment(moving, candidates, threshold, X_ANCHORS)
  const yMatch = findStudioAxisAlignment(moving, candidates, threshold, Y_ANCHORS)

  return {
    dx: xMatch?.best.delta ?? 0,
    dy: yMatch?.best.delta ?? 0,
    verticalGuide: xMatch?.best.guide,
    horizontalGuide: yMatch?.best.guide,
    verticalGuides: xMatch?.guides ?? [],
    horizontalGuides: yMatch?.guides ?? [],
    verticalAnchor: xMatch?.best.anchor,
    horizontalAnchor: yMatch?.best.anchor,
    verticalCandidateAnchor: xMatch?.best.candidateAnchor,
    horizontalCandidateAnchor: yMatch?.best.candidateAnchor
  }
}

function uniqueGuides(guides: number[]): number[] {
  return [...new Set(guides.map((guide) => Number(guide.toFixed(4))))].sort((a, b) => a - b)
}

/** 合并多选节点的世界坐标边界，供整组节点统一吸附。 */
export function boundsOfStudioRects(rects: StudioAlignmentRect[]): StudioAlignmentRect | null {
  if (!rects.length) return null
  const left = Math.min(...rects.map((rect) => rect.x))
  const top = Math.min(...rects.map((rect) => rect.y))
  const right = Math.max(...rects.map((rect) => rect.x + rect.width))
  const bottom = Math.max(...rects.map((rect) => rect.y + rect.height))
  return { id: 'selection', x: left, y: top, width: right - left, height: bottom - top }
}
