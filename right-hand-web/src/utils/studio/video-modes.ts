import type {Mode as StudioMode, VideoGenMode as StudioVideoGenMode, VideoPurpose as StudioVideoPurpose} from '@/types'

const ALL_MODES: StudioVideoGenMode[] = ['imageToVideo', 'multiParam', 'gridVideo']

export function studioVideoModes(input: {
    studioMode: StudioMode
    creationMode?: 'i2v' | 'multi' | 'pro' | 'grid' | string
}): StudioVideoGenMode[] {
    if (input.studioMode === 'free' || !input.creationMode) return [...ALL_MODES]
    if (input.creationMode === 'i2v') return ['imageToVideo']
    if (input.creationMode === 'grid' || input.creationMode === 'auto_grid') return ['gridVideo']
    if (input.creationMode === 'multi' || input.creationMode === 'pro') return ['multiParam']
    return [...ALL_MODES]
}

export function studioVideoModeChoices(input: {
    studioMode: StudioMode
    creationMode?: 'i2v' | 'multi' | 'pro' | 'grid' | string
    videoPurpose?: StudioVideoPurpose | null
}): StudioVideoGenMode[] {
    if (input.videoPurpose) return []
    const modes = studioVideoModes(input)
    return modes.length > 1 ? modes : []
}
