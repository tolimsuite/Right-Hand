import type { VideoAudioOperation } from '@/types/business-api'
import type { VideoAudioTool, VideoPurpose } from '@/types'

export interface VideoAudioToolDefinition {
  label: string
  videoTitleSuffix: string
  audioTitleSuffix: string
  videoPurpose: Extract<VideoPurpose, 'audio_separation' | 'vocal_extraction' | 'background_audio_extraction'>
  businessOperation: VideoAudioOperation
}

export const VIDEO_AUDIO_TOOLS: Record<VideoAudioTool, VideoAudioToolDefinition> = {
  separate: {
    label: '音视频分离',
    videoTitleSuffix: '无声视频',
    audioTitleSuffix: '音轨',
    videoPurpose: 'audio_separation',
    businessOperation: 'SEPARATE_AUDIO_VIDEO'
  },
  extract_vocals: {
    label: '人声提取',
    videoTitleSuffix: '人声分离视频',
    audioTitleSuffix: '人声',
    videoPurpose: 'vocal_extraction',
    businessOperation: 'EXTRACT_VOCALS'
  },
  extract_background_audio: {
    label: '背景音提取',
    videoTitleSuffix: '背景音分离视频',
    audioTitleSuffix: '背景音',
    videoPurpose: 'background_audio_extraction',
    businessOperation: 'EXTRACT_BACKGROUND_AUDIO'
  }
}

export function videoAudioToolDefinition(operation: VideoAudioTool): VideoAudioToolDefinition {
  return VIDEO_AUDIO_TOOLS[operation]
}
