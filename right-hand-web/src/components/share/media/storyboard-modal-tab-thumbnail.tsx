'use client'

import {LoadingOutlined, VideoCameraOutlined} from '@ant-design/icons'
import {VideoPosterThumb} from '@/components/share/media/video-poster-thumb'
import {VIDEO_POSTER_PRIORITY} from '@/utils/ensure-video-poster'
import {isProbablyImageUrl} from '@/utils/media-load-gate'

export interface StoryboardModalTabThumbnailProps {
    generating?: boolean
    coverImageUrl?: string
    videoUrl?: string
    isActive?: boolean
}

export function StoryboardModalTabThumbnail({
                                                generating = false,
                                                coverImageUrl = '',
                                                videoUrl = '',
                                                isActive = false
                                            }: StoryboardModalTabThumbnailProps) {
    const cover = String(coverImageUrl || '').trim()
    const video = String(videoUrl || '').trim()

    if (generating) {
        return (
            <div className="thumbnail-loading-wrap">
                <LoadingOutlined spin className="thumbnail-loading-icon"/>
            </div>
        )
    }

    if (cover) {
        return (
            <div className="thumbnail-video-wrap">
                <img src={cover} alt="" className="thumbnail-video" draggable={false}/>
            </div>
        )
    }

    if (video) {
        return (
            <div className="thumbnail-video-wrap">
                <VideoPosterThumb
                    src={video}
                    priority={isActive ? VIDEO_POSTER_PRIORITY.activeTab : VIDEO_POSTER_PRIORITY.tab}
                    imgClass="thumbnail-video"
                    videoClass="thumbnail-video"
                    objectFit="cover"
                    allowVideoFallback
                    fallbackLazy={!isActive}
                    fallbackGated={!isActive}
                />
            </div>
        )
    }

    return (
        <div className="thumbnail-placeholder">
            <VideoCameraOutlined/>
        </div>
    )
}

export function resolveStoryboardModalTabMedia(input: {
    tabThumbnailUrl?: string
    coverImageUrl?: string
    videoUrl?: string
}): { coverImageUrl: string; videoUrl: string } {
    const tabThumb = String(input.tabThumbnailUrl || '').trim()
    const coverFromScene = String(input.coverImageUrl || '').trim()
    const videoFromScene = String(input.videoUrl || '').trim()
    const tabIsImage = isProbablyImageUrl(tabThumb)
    const coverImageUrl = coverFromScene || (tabIsImage ? tabThumb : '')
    const videoUrl = videoFromScene || (!tabIsImage ? tabThumb : '')
    return {coverImageUrl, videoUrl}
}
