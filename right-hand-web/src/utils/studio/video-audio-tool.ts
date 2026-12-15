import {translate as translateGlobal} from '@/locales'
import type {VideoAudioOperation} from '@/types/business-api'
import type {VideoAudioTool, VideoPurpose} from '@/types'

export interface VideoAudioToolDefinition {
    label: string
    videoTitleSuffix: string
    audioTitleSuffix: string
    videoPurpose: Extract<VideoPurpose, 'audio_separation' | 'vocal_extraction' | 'background_audio_extraction'>
    businessOperation: VideoAudioOperation
}

export const VIDEO_AUDIO_TOOLS: Record<VideoAudioTool, VideoAudioToolDefinition> = {
    separate: {
        get label() {
            return translateGlobal('components.utils.studio.video.audio.tool.d9486f8a')
        },
        get videoTitleSuffix() {
            return translateGlobal('components.utils.studio.video.audio.tool.b3edf192')
        },
        get audioTitleSuffix() {
            return translateGlobal('components.utils.studio.video.audio.tool.a9f638e8')
        },
        videoPurpose: 'audio_separation',
        businessOperation: 'SEPARATE_AUDIO_VIDEO'
    },
    extract_vocals: {
        get label() {
            return translateGlobal('components.utils.studio.video.audio.tool.58105263')
        },
        get videoTitleSuffix() {
            return translateGlobal('components.utils.studio.video.audio.tool.d1c02e3b')
        },
        get audioTitleSuffix() {
            return translateGlobal('components.utils.studio.video.audio.tool.89e2af4b')
        },
        videoPurpose: 'vocal_extraction',
        businessOperation: 'EXTRACT_VOCALS'
    },
    extract_background_audio: {
        get label() {
            return translateGlobal('components.utils.studio.video.audio.tool.1040e91c')
        },
        get videoTitleSuffix() {
            return translateGlobal('components.utils.studio.video.audio.tool.9e6da2bf')
        },
        get audioTitleSuffix() {
            return translateGlobal('components.utils.studio.video.audio.tool.85b7c65b')
        },
        videoPurpose: 'background_audio_extraction',
        businessOperation: 'EXTRACT_BACKGROUND_AUDIO'
    }
}

export function videoAudioToolDefinition(operation: VideoAudioTool): VideoAudioToolDefinition {
    return VIDEO_AUDIO_TOOLS[operation]
}
