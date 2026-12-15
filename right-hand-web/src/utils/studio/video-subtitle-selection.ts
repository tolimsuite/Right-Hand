import type {LayerSplitRect, VideoEditSession, VideoSubtitleMode, VideoSubtitleRegion} from '@/types'
import {clampLayerSplitRect, isLayerSplitRectMeaningful, normalizeLayerSplitRect} from '@/utils/studio/layer-split'

function cloneRegions(regions: VideoSubtitleRegion[]): VideoSubtitleRegion[] {
    return regions.map((region) => ({...region, rect: {...region.rect}}))
}

export function createVideoEditSession(
    nodeId: string,
    mode: VideoSubtitleMode
): VideoEditSession {
    return {nodeId, mode, regions: [], historyPast: [], historyFuture: []}
}

export function normalizeVideoSubtitleRect(
    start: { x: number; y: number },
    end: { x: number; y: number }
): LayerSplitRect {
    return clampLayerSplitRect(normalizeLayerSplitRect(start, end))
}

export function isVideoSubtitleRectMeaningful(rect: LayerSplitRect): boolean {
    return isLayerSplitRectMeaningful(rect)
}

export function addVideoSubtitleRegion(
    session: VideoEditSession,
    region: VideoSubtitleRegion
): VideoEditSession {
    if (!isVideoSubtitleRectMeaningful(region.rect)) return session
    return {
        ...session,
        regions: [...cloneRegions(session.regions), {...region, rect: {...region.rect}}],
        historyPast: [...session.historyPast, cloneRegions(session.regions)],
        historyFuture: []
    }
}

export function undoVideoSubtitleSelection(
    session: VideoEditSession
): VideoEditSession {
    const previous = session.historyPast.at(-1)
    if (!previous) return session
    return {
        ...session,
        regions: cloneRegions(previous),
        historyPast: session.historyPast.slice(0, -1),
        historyFuture: [cloneRegions(session.regions), ...session.historyFuture]
    }
}

export function redoVideoSubtitleSelection(
    session: VideoEditSession
): VideoEditSession {
    const next = session.historyFuture[0]
    if (!next) return session
    return {
        ...session,
        regions: cloneRegions(next),
        historyPast: [...session.historyPast, cloneRegions(session.regions)],
        historyFuture: session.historyFuture.slice(1)
    }
}

export function resetVideoSubtitleSelection(
    session: VideoEditSession
): VideoEditSession {
    if (!session.regions.length) return session
    return {
        ...session,
        regions: [],
        historyPast: [...session.historyPast, cloneRegions(session.regions)],
        historyFuture: []
    }
}

export function videoSubtitleRequestRegions(regions: VideoSubtitleRegion[]) {
    return regions.map(({rect}) => ({
        x: rect.x,
        y: rect.y,
        width: rect.w,
        height: rect.h
    }))
}
