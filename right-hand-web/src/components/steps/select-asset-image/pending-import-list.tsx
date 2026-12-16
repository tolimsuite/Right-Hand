'use client'

import {useTranslation} from '@/locales'
import audioIconRaw from '@/assets/img/icon/music-nor.svg'
import {CloseOutlined} from '@ant-design/icons'
import iconStartRaw from '@/assets/img/icon/icon_start.svg'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {assetUrl} from '@/utils/asset-url'
import {emptyImageIconUrl as emptyImageIconRaw} from '@/utils/empty-image-icon'
import {isAudioPendingItem, isVideoPendingItem, rowKey} from './asset-groups'

const iconStartUrl = assetUrl(iconStartRaw)
const audioIconUrl = assetUrl(audioIconRaw)
const emptyImageIconUrl = assetUrl(emptyImageIconRaw)

export interface PendingImportListProps {
    selectedList: any[]
    isPendingAudioPlaying: (item: any) => boolean
    onPreview: (item: any) => void
    onRemove: (item: any) => void
}

export function PendingImportList({selectedList, isPendingAudioPlaying, onPreview, onRemove}: PendingImportListProps) {
    const translate = useTranslation()
    if (selectedList.length === 0) return null
    return (
        <div className="saim-pending-wrap">
            <div className="saim-pending-title">
                {translate('components.steps.select.asset.image.pending.import.list.f02d5243', {
                    p0: selectedList.length ?? ''
                })}
            </div>
            <div className="saim-pending-list">
                {selectedList.map((item, index) => (
                    <div
                        key={rowKey(item)}
                        className={`saim-pending-item${isAudioPendingItem(item) ? ' saim-pending-item--audio' : isVideoPendingItem(item) ? ' saim-pending-item--video' : ''}`}
                    >
                        <button
                            type="button"
                            className={`saim-pending-thumb${isAudioPendingItem(item) ? ' saim-pending-thumb--audio' : isVideoPendingItem(item) ? ' saim-pending-thumb--video' : ''}${isPendingAudioPlaying(item) ? ' is-playing' : ''}`}
                            title={
                                isAudioPendingItem(item)
                                    ? isPendingAudioPlaying(item)
                                        ? translate('components.steps.select.asset.image.pending.import.list.2f6b4333')
                                        : translate('components.steps.select.asset.image.pending.import.list.247eebf1')
                                    : item.title ||
                                      item.name ||
                                      translate('components.steps.select.asset.image.pending.import.list.16a0a9b0')
                            }
                            onClick={() => onPreview(item)}
                        >
                            {isAudioPendingItem(item) ? (
                                <>
                                    <img className="saim-pending-audio-icon" src={audioIconUrl} alt="" />
                                    <span className="saim-pending-audio-mask" aria-hidden="true" />
                                    <span className="saim-pending-audio-overlay" aria-hidden="true">
                                        {isPendingAudioPlaying(item) ? (
                                            <span className="saim-pending-audio-eq">
                                                <span className="saim-pending-eq-bar saim-pending-eq-bar-1" />
                                                <span className="saim-pending-eq-bar saim-pending-eq-bar-2" />
                                                <span className="saim-pending-eq-bar saim-pending-eq-bar-3" />
                                            </span>
                                        ) : (
                                            <img
                                                className="saim-pending-audio-play"
                                                src={iconStartUrl}
                                                alt=""
                                                width={16}
                                                height={16}
                                            />
                                        )}
                                    </span>
                                </>
                            ) : isVideoPendingItem(item) && (item.url || item.thumbnail) ? (
                                <video
                                    className="saim-pending-thumb__img"
                                    src={String(item.url || item.thumbnail)}
                                    muted
                                    playsInline
                                    preload="metadata"
                                />
                            ) : item.url || item.thumbnail ? (
                                <ShimmerImage
                                    src={String(item.url || item.thumbnail || '')}
                                    imgClass="saim-pending-thumb__img"
                                    wrapperClass="saim-pending-thumb__shimmer"
                                    objectFit="cover"
                                    revealDirection="fade"
                                />
                            ) : (
                                <img
                                    src={emptyImageIconUrl}
                                    alt=""
                                    className="empty-image-icon empty-image-icon--xs saim-pending-thumb__empty"
                                />
                            )}
                        </button>
                        {isAudioPendingItem(item) ? (
                            <button
                                type="button"
                                className="saim-pending-name saim-pending-name--audio"
                                title={item.title || item.name}
                                onClick={() => onPreview(item)}
                            >
                                {item.title ||
                                    item.name ||
                                    translate('components.steps.select.asset.image.pending.import.list.9499869f', {
                                        p0: index + 1
                                    })}
                            </button>
                        ) : (
                            <span className="saim-pending-name" title={item.title || item.name}>
                                {item.title ||
                                    item.name ||
                                    (isVideoPendingItem(item)
                                        ? translate(
                                              'components.steps.select.asset.image.pending.import.list.1ad08bf2',
                                              {p0: index + 1}
                                          )
                                        : translate(
                                              'components.steps.select.asset.image.pending.import.list.50be2922',
                                              {p0: index + 1}
                                          ))}
                            </span>
                        )}
                        <button
                            type="button"
                            className="saim-pending-remove"
                            aria-label={translate('components.steps.select.asset.image.pending.import.list.274c0925')}
                            onClick={() => onRemove(item)}
                        >
                            <CloseOutlined />
                        </button>
                    </div>
                ))}
            </div>
        </div>
    )
}

export default PendingImportList
