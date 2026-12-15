export const EPISODE_TIMELINE_REBUILD_EVENT = 'create-flow-episode-timeline-rebuild'

export function notifyEpisodeTimelineRebuildRequested(): void {
    if (typeof window === 'undefined') return
    window.dispatchEvent(new CustomEvent(EPISODE_TIMELINE_REBUILD_EVENT))
}
