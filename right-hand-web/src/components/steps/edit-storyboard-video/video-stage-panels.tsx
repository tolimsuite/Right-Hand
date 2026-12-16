'use client'

import {useTranslation} from '@/locales'
import {Button} from 'antd'
import {
    AppstoreOutlined,
    CheckCircleFilled,
    CheckOutlined,
    DownloadOutlined,
    FolderOutlined,
    FullscreenOutlined,
    LoadingOutlined,
    UnorderedListOutlined,
    UploadOutlined,
    VideoCameraOutlined
} from '@ant-design/icons'
import {ShimmerVideo, type ShimmerVideoHandle} from '@/components/share/media/shimmer-video'
import {VideoPosterThumb} from '@/components/share/media/video-poster-thumb'
import {VIDEO_POSTER_PRIORITY} from '@/utils/ensure-video-poster'
import {HistoryRecordWrap} from '@/components/share/feedback/history-record-wrap'
import {EllipsisTooltip} from '@/components/share/feedback/ellipsis-tooltip'
import {assetUrl} from '@/utils/asset-url'
import deleteIconRaw from '@/assets/img/icon/del-black.svg'
import type {VideoModalCtx} from './types'

const deleteIcon = assetUrl(deleteIconRaw)

export function VideoHistoryPanel({ctx}: {ctx: VideoModalCtx}) {
    const translate = useTranslation()
    const videos = ctx.currentSceneVideos()
    const selectedVideoIdx = ctx.selectedVideoIdx.value

    return (
        <aside className="stage-history-panel">
            <h4 className="panel-title">
                {translate('components.steps.edit.storyboard.video.video.stage.panels.170e4628')}
            </h4>
            <div className="history-list">
                {videos.length === 0 ? (
                    <div className="history-empty-msg">
                        {translate('components.steps.edit.storyboard.video.video.stage.panels.97703ac3')}
                    </div>
                ) : (
                    videos.map((v: any, idx: number) => (
                        <HistoryRecordWrap
                            key={v.id || idx}
                            showSetMain={ctx.canSetMainFromHistory(idx)}
                            isMain={ctx.isHistoryVideoMain(idx)}
                            setMainLabel={translate(
                                'components.steps.edit.storyboard.video.video.stage.panels.30050b31'
                            )}
                            selectedMainLabel={translate(
                                'components.steps.edit.storyboard.video.video.stage.panels.0e0a96d5'
                            )}
                            unsetMainLabel={translate(
                                'components.steps.edit.storyboard.video.video.stage.panels.eb3e89d9'
                            )}
                            setMainLoading={ctx.isSettingFinalVideo.value}
                            onSetMain={() => void ctx.handleSetMainFromHistory(idx)}
                            onUnsetMain={() => void ctx.unsetAsStoryboardVideo(idx)}
                        >
                            <button
                                type="button"
                                className={[
                                    'history-item',
                                    'video-history-item',
                                    selectedVideoIdx === idx ? 'active' : '',
                                    ctx.isHistoryVideoMain(idx) ? 'history-item--main' : '',
                                    ctx.isHistoryVideoItemGenerating(idx) ? 'history-item--generating' : ''
                                ]
                                    .filter(Boolean)
                                    .join(' ')}
                                onClick={() => ctx.selectHistoryVideo(idx)}
                            >
                                {v.url ? (
                                    <VideoPosterThumb
                                        src={v.url}
                                        priority={
                                            selectedVideoIdx === idx
                                                ? VIDEO_POSTER_PRIORITY.selectedHistory
                                                : VIDEO_POSTER_PRIORITY.history
                                        }
                                        imgClass="history-thumb-video"
                                        videoClass="history-thumb-video"
                                        objectFit="cover"
                                        allowVideoFallback
                                        fallbackLazy={selectedVideoIdx !== idx}
                                        fallbackGated={selectedVideoIdx !== idx}
                                    />
                                ) : !ctx.isHistoryVideoItemGenerating(idx) ? (
                                    <div className="history-empty">
                                        {translate(
                                            'components.steps.edit.storyboard.video.video.stage.panels.c5713785'
                                        )}
                                    </div>
                                ) : null}
                                {ctx.isHistoryVideoItemGenerating(idx) ? (
                                    <div className="history-generating-mask" role="status" aria-live="polite">
                                        <LoadingOutlined spin className="history-generating-mask__icon" />
                                    </div>
                                ) : null}
                                {ctx.canDeleteHistoryVideo(v) ? (
                                    <div
                                        className="history-delete-icon"
                                        role="button"
                                        tabIndex={0}
                                        onClick={(e) => {
                                            e.stopPropagation()
                                            e.preventDefault()
                                            ctx.handleDeleteVideo(idx)
                                        }}
                                        onKeyDown={(e) => {
                                            if (e.key !== 'Enter') return
                                            e.stopPropagation()
                                            e.preventDefault()
                                            ctx.handleDeleteVideo(idx)
                                        }}
                                    >
                                        <img
                                            src={deleteIcon}
                                            alt={translate(
                                                'components.steps.edit.storyboard.video.video.stage.panels.274c0925'
                                            )}
                                        />
                                    </div>
                                ) : null}
                            </button>
                        </HistoryRecordWrap>
                    ))
                )}
            </div>
            <div className="history-actions">
                <Button block onClick={ctx.handleUploadLocalVideo} icon={<UploadOutlined />}>
                    <EllipsisTooltip
                        title={translate('components.steps.edit.storyboard.video.video.stage.panels.236c1b0b')}
                    />
                </Button>
                <Button block onClick={ctx.handleOpenVideoLibrary} icon={<FolderOutlined />}>
                    <EllipsisTooltip
                        title={translate('components.steps.edit.storyboard.video.video.stage.panels.9035d418')}
                    />
                </Button>
            </div>
        </aside>
    )
}

function VideoCanvasCard({ctx, v, idx, cardView}: {ctx: VideoModalCtx; v: any; idx: number; cardView: boolean}) {
    const translate = useTranslation()
    const generating = ctx.isVideoCanvasItemGenerating(idx)
    return (
        <div
            data-video-canvas-idx={idx}
            className={['video-card', cardView ? 'video-card-view' : '', generating ? 'video-card--generating' : '']
                .filter(Boolean)
                .join(' ')}
        >
            {v.importDate ? (
                <div className="video-card-header">
                    <span className="video-date">{ctx.formatDate(v.importDate)}</span>
                </div>
            ) : null}
            <div className="video-preview-wrap">
                {v.url ? (
                    <ShimmerVideo
                        key={`${idx}-${v.url}`}
                        ref={(el: ShimmerVideoHandle | null) => ctx.setVideoPreviewRef(el, idx)}
                        src={v.url}
                        videoClass="video-preview"
                        objectFit="contain"
                        revealDirection="fade"
                        lazy
                        preload="metadata"
                        onLoad={() => ctx.markVideoPreviewMediaReady(idx)}
                        onEnded={() => ctx.onVideoPreviewEnded(idx)}
                        onPause={() => ctx.onVideoPreviewPause(idx)}
                        onClick={(e) => {
                            e.stopPropagation()
                            void ctx.toggleVideoPreviewPlayback(idx)
                        }}
                    />
                ) : !generating ? (
                    <div className="video-placeholder">
                        <VideoCameraOutlined />
                        <span>{translate('components.steps.edit.storyboard.video.video.stage.panels.53819b1a')}</span>
                    </div>
                ) : (
                    <div className="video-placeholder video-placeholder--blank" />
                )}
                {generating ? (
                    <div className="video-card-generating-mask" role="status" aria-live="polite">
                        <LoadingOutlined spin className="video-card-generating-mask__icon" />
                        <span className="video-card-generating-mask__text">{ctx.videoGenerateProgressText.value}</span>
                    </div>
                ) : null}
                {v.url && ctx.playingVideoIdx.value !== idx && ctx.videoPreviewMediaReady.value[idx] ? (
                    <button
                        type="button"
                        className="dubbing-video-play-btn"
                        title={translate('components.steps.edit.storyboard.video.video.stage.panels.c5c8eda8')}
                        aria-label={translate('components.steps.edit.storyboard.video.video.stage.panels.c5c8eda8')}
                        onClick={(e) => {
                            e.stopPropagation()
                            void ctx.toggleVideoPreviewPlayback(idx)
                        }}
                    />
                ) : null}
                {v.url ? (
                    <div className="video-top-actions">
                        <Button
                            type="text"
                            size="small"
                            className="video-action-btn"
                            onClick={(e) => {
                                e.stopPropagation()
                                void ctx.handleFullscreenVideo(idx)
                            }}
                        >
                            <FullscreenOutlined />
                        </Button>
                        <Button
                            type="text"
                            size="small"
                            className="video-action-btn"
                            onClick={(e) => {
                                e.stopPropagation()
                                ctx.handleDownloadVideo(idx, v)
                            }}
                        >
                            <DownloadOutlined />
                        </Button>
                    </div>
                ) : null}
            </div>
            {!generating ? (
                <div className="video-card-actions">
                    {!v.isStoryboardVideo ? (
                        <Button
                            type="primary"
                            size="small"
                            className="btn-set-storyboard"
                            loading={ctx.isSettingFinalVideo.value}
                            disabled={ctx.isSettingFinalVideo.value}
                            onClick={() => void ctx.setAsStoryboardVideo(idx)}
                        >
                            <CheckOutlined className="mr-1" />
                            {translate('components.steps.edit.storyboard.video.video.stage.panels.a6cefc9f')}
                        </Button>
                    ) : (
                        <Button
                            size="small"
                            className="btn-set-storyboard-done"
                            loading={ctx.isSettingFinalVideo.value}
                            disabled={ctx.isSettingFinalVideo.value}
                            onClick={() => void ctx.unsetAsStoryboardVideo(idx)}
                        >
                            <CheckCircleFilled className="mr-1" />
                            {translate('components.steps.edit.storyboard.video.video.stage.panels.a56b8c56')}
                        </Button>
                    )}
                </div>
            ) : null}
        </div>
    )
}

export function VideoStageSkeleton() {
    useTranslation()
    return (
        <div className="panel-skeleton right-panel-skeleton">
            <div className="skeleton-stage-layout">
                <aside className="skeleton-history-panel">
                    <div className="skeleton-panel-title" />
                    <div className="skeleton-history-list">
                        {[1, 2, 3, 4, 5, 6].map((n) => (
                            <div key={`sk-h-${n}`} className="skeleton-history-item" />
                        ))}
                    </div>
                    <div className="skeleton-history-actions">
                        <div className="skeleton-btn" />
                        <div className="skeleton-btn" />
                    </div>
                </aside>
                <section className="skeleton-canvas-panel">
                    <div className="skeleton-canvas-toolbar">
                        {[1, 2, 3, 4, 5].map((n) => (
                            <div key={`sk-t-${n}`} className="skeleton-chip" />
                        ))}
                    </div>
                    <div className="skeleton-canvas-main" />
                </section>
                <aside className="skeleton-config-panel">
                    <div className="skeleton-config-tabs">
                        <div className="skeleton-tab" />
                        <div className="skeleton-tab" />
                        <div className="skeleton-tab" />
                    </div>
                    <div className="skeleton-file-row" />
                    <div className="skeleton-textarea" />
                    <div className="skeleton-select-row">
                        {[1, 2, 3, 4].map((n) => (
                            <div key={`sk-s-${n}`} className="skeleton-select" />
                        ))}
                    </div>
                    <div className="skeleton-primary-btn" />
                </aside>
            </div>
        </div>
    )
}

export function VideoCanvasSection({ctx}: {ctx: VideoModalCtx}) {
    const translate = useTranslation()
    const videos = ctx.currentSceneVideos()
    const viewMode = ctx.viewMode.value

    return (
        <section className="stage-canvas-panel video-stage-canvas">
            <div className="video-canvas-toolbar">
                <div className="view-switcher">
                    <button
                        className={`view-btn${viewMode === 'list' ? ' active' : ''}`}
                        onClick={() => ctx.viewMode.set('list')}
                    >
                        <UnorderedListOutlined className="view-btn-icon" />
                        {translate('components.steps.edit.storyboard.video.video.stage.panels.91b9b0ca')}
                    </button>
                    <button
                        className={`view-btn${viewMode === 'card' ? ' active' : ''}`}
                        onClick={() => ctx.viewMode.set('card')}
                    >
                        <AppstoreOutlined className="view-btn-icon" />
                        {translate('components.steps.edit.storyboard.video.video.stage.panels.7d61d724')}
                    </button>
                </div>
            </div>
            <div ref={ctx.videoCanvasBodyRef} className="video-canvas-body video-canvas-body--enhance-wrap">
                {videos.length === 0 && !ctx.isSceneVideoGenerating(ctx.currentSceneIndex.value) ? (
                    <div className="canvas-empty video-canvas-empty">
                        {translate('components.steps.edit.storyboard.video.video.stage.panels.f9d9d738')}
                    </div>
                ) : viewMode === 'list' ? (
                    <div className="videos-list videos-list--in-canvas">
                        {videos.map((v: any, idx: number) => (
                            <VideoCanvasCard key={v.id || idx} ctx={ctx} v={v} idx={idx} cardView={false} />
                        ))}
                    </div>
                ) : (
                    <div className="videos-list videos-list-card videos-list--in-canvas">
                        {videos.map((v: any, idx: number) => (
                            <VideoCanvasCard key={v.id || idx} ctx={ctx} v={v} idx={idx} cardView={true} />
                        ))}
                    </div>
                )}
            </div>
        </section>
    )
}
