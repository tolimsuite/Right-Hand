import type { RefObject } from 'react'
import type { createDebouncedTimelineSaver } from '~/hooks/use-episode-timeline'
import type { DubbingPanel,StoryboardVideoPanel } from '~/types'
import type { TimelineData } from '~/types/business-api'
import type { RouteLikeLocation } from '~/types/route-like'
import type { CreateFlowShellContext } from '~/utils/create-flow-injection'
import type {
PreviewAudioItem,
PreviewSubtitleItem,
PreviewVideoClip
} from '~/utils/episode-timeline-map'
import type { Mirrored } from './use-mirrored'
export type TrackType = 'video' | 'voice' | 'subtitle' | 'music'
export type ResizeSide = 'start' | 'end'

export type TimelineBase = {
  id: string
  start: number
  duration: number
}

export type TimelineVideoClip = PreviewVideoClip
export type TimelineAudioItem = PreviewAudioItem
export type TimelineSubtitleItem = PreviewSubtitleItem

export const SCALE_PX_PER_SEC = 90
export const MIN_DURATION = 0.1
export const EMPTY_CLIP_DURATION = 1.5
export const VIDEO_CLIP_FALLBACK_DURATION = 5
export const MIN_CLIP_WIDTH_PX = EMPTY_CLIP_DURATION * SCALE_PX_PER_SEC
export const STANDBY_PREPARE_REMAIN_SEC = 0.85
export const PLAYING_SEEK_DRIFT_SEC = 0.4

export type ClipLayoutEntry = {
  id: string
  leftPx: number
  widthPx: number
  startSec: number
  durationSec: number
}

export type ClipDisplayLayout = {
  totalWidthPx: number
  playheadScalePxPerSec: number
  entries: ClipLayoutEntry[]
}

export type RulerMarkType = 'major' | 'medium' | 'minor'

export type MusicDisplayBar = {
  key: string
  item: TimelineAudioItem
  empty: boolean
}

export type DragState =
  | {
      kind: 'move'
      track: TrackType
      id: string
      startX: number
      originStart: number
      originScrollLeft: number
      lastClientX: number
    }
  | {
      kind: 'resize'
      track: TrackType
      id: string
      side: ResizeSide
      startX: number
      originStart: number
      originDuration: number
      originScrollLeft: number
      lastClientX: number
    }
  | null

export type VolumeDragState = {
  clipId: string
  startY: number
  startVolume: number
  barHeight: number
} | null

export type SelectedClipState = { track: TrackType; id: string } | null

export type SubtitleRangeState = { active: boolean; startSec: number; endSec: number }

export type PreviewAudioEl = HTMLAudioElement & { _mediaUrl?: string; _mediaPlayFailed?: boolean }

export interface VideoPreviewProps {
  storyboardVideoPanels: StoryboardVideoPanel[]
  dubbingPanels: DubbingPanel[]
  bgm?: string
}

export interface VideoPreviewState {
  isVideoModalOpen: Mirrored<boolean>
  editingVideoClipIndex: Mirrored<number>
  isDubbingModalOpen: Mirrored<boolean>
  editingDubbingClipIndex: Mirrored<number>
  isMusicModalOpen: Mirrored<boolean>
  videoVolumePreset: Mirrored<Record<string, number>>
  volumeHoverClipId: Mirrored<string | null>
  volumeDrag: Mirrored<VolumeDragState>

  nativeActiveSlot: Mirrored<'A' | 'B'>
  nativePreviewFrameReady: Mirrored<boolean>

  playing: Mirrored<boolean>
  muted: Mirrored<boolean>
  exporting: Mirrored<boolean>
  exportProgressPercent: Mirrored<number>
  timelineLoading: Mirrored<boolean>
  segmentsDownloading: Mirrored<boolean>
  exportNeedReaudit: Mirrored<boolean>
  exportPendingVideoUrl: Mirrored<string>
  exportFinalVideoUrl: Mirrored<string>
  serverTimelineBaseline: Mirrored<TimelineData | null>
  timelineResolution: Mirrored<string>

  trackLabelWidth: Mirrored<number>
  videoClips: Mirrored<TimelineVideoClip[]>
  voiceItems: Mirrored<TimelineAudioItem[]>
  subtitleItems: Mirrored<TimelineSubtitleItem[]>
  musicItems: Mirrored<TimelineAudioItem[]>
  selectedClip: Mirrored<SelectedClipState>
  snapIndicatorPx: Mirrored<number | null>
  snapEnabled: Mirrored<boolean>
  snapSourceMode: Mirrored<'edges' | 'edges-playhead' | 'edges-grid'>
  snapDistancePx: Mirrored<number>
  swappingClipIds: Mirrored<Set<string>>
  timelineStripWidthPx: Mirrored<number>

  currentTime: Mirrored<number>
  scrubbing: Mirrored<boolean>
  scrubClientX: Mirrored<number | null>
  autoFollowEnabled: Mirrored<boolean>

  dragState: Mirrored<DragState>
  subtitleRange: Mirrored<SubtitleRangeState>

  subtitleModalOpen: Mirrored<boolean>
  subtitleDraft: Mirrored<string>
  subtitleFontSizeDraft: Mirrored<number>
  editingSubtitleId: Mirrored<string | null>
  pendingAddAudioTrack: Mirrored<'voice' | 'music' | null>
  pendingVoiceVideoClipId: Mirrored<string | null>
  replacingVoiceId: Mirrored<string | null>
}

export interface VideoPreviewRuntime {
  exportProgressScopeKey: string
  timelineSaver: ReturnType<typeof createDebouncedTimelineSaver>

  autoFollowResumeTimer: number | null
  suppressScrollFollowPause: boolean
  programmaticScrollLockUntil: number

  previewPlayRaf: number | null
  previewPlayStartedAt: number
  previewPlayStartSec: number
  previewPlayEndSec: number
  previewAudioEls: Map<string, HTMLAudioElement>
  previewVideoPreloads: Map<string, HTMLVideoElement>
  slotSrcA: string
  slotSrcB: string
  activeNativeClipId: string
  standbyPreparedClipId: string
  standbyPrepareToken: number

  avCanvas: any
  avUnsubTime: (() => void) | null
  avUnsubPlaying: (() => void) | null
  avUnsubPaused: (() => void) | null
  mediaBlobCache: Map<string, Blob>
  rebuildTimer: number | null
  currentPreviewToken: number

  exportFollowAbort: AbortController | null
  exportFollowInFlight: Promise<void> | null
  exportFollowGeneration: number

  timelineResizeObserver: ResizeObserver | null
  lastHydratedScopeKey: string

  setTimelineResizeObserver: (observer: ResizeObserver | null) => void
  setActiveNativeClipId: (clipId: string) => void
  clearNativeSlots: (resetPrepareToken?: boolean) => void
  clearExportProgressScope: () => void
  dispose: () => void
}

export interface VideoPreviewDomRefs {
  timelineWrapRef: RefObject<HTMLDivElement | null>
  subtitleStripRef: RefObject<HTMLDivElement | null>
  canvasHostRef: RefObject<HTMLDivElement | null>
  nativePreviewVideoARef: RefObject<HTMLVideoElement | null>
  nativePreviewVideoBRef: RefObject<HTMLVideoElement | null>
  audioInputRef: RefObject<HTMLInputElement | null>
}

export interface VideoPreviewCtx {
  state: VideoPreviewState
  runtime: VideoPreviewRuntime
  dom: VideoPreviewDomRefs
  getProps: () => VideoPreviewProps
  getRoute: () => RouteLikeLocation
  getShell: () => CreateFlowShellContext | null
}
