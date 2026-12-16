'use client'

import {useTranslation} from '@/locales'
import {Spin} from 'antd'
import {useEffect, useState} from 'react'
import iconStartRaw from '@/assets/img/icon/icon_start.svg'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {useReferenceAudioPreview} from '@/hooks/use-reference-audio-preview'
import {assetUrl} from '@/utils/asset-url'
import {userVoiceLibraryList} from '@/utils/business-api'
import './select-asset-voice-tab-styles'

const iconStartUrl = assetUrl(iconStartRaw)

export type OfficialVoicePick = {
    id: string
    name: string
    gender: string
    ageLabel: string
    avatar: string
    previewUrl: string
    voiceLibraryId?: number
}

export interface SelectAssetVoiceTabProps {
    open: boolean
    selectedIds: Set<string>
    onSelect: (voice: OfficialVoicePick) => void
}

const GENDER_KEYS: Record<string, string> = {
    female: 'components.steps.select.asset.voice.tab.3c9ea1c3',
    male: 'components.steps.select.asset.voice.tab.b986e92a',
    neutral: 'components.steps.select.asset.voice.tab.a18f2e95'
}
const AGE_KEYS: Record<string, string> = {
    child: 'components.steps.select.asset.voice.tab.d3f38ea8',
    teen: 'components.steps.select.asset.voice.tab.07958701',
    young: 'components.steps.select.asset.voice.tab.6f970021',
    adult: 'components.steps.select.asset.voice.tab.d85b5693',
    middle: 'components.steps.select.asset.voice.tab.f863afce',
    elderly: 'components.steps.select.asset.voice.tab.dce0ab34'
}

export function SelectAssetVoiceTab({open, selectedIds, onSelect}: SelectAssetVoiceTabProps) {
    const translate = useTranslation()
    const [voices, setVoices] = useState<OfficialVoicePick[]>([])
    const [loading, setLoading] = useState(false)
    const {playingId, play, stop} = useReferenceAudioPreview()

    async function loadVoices() {
        setLoading(true)
        try {
            const res = await userVoiceLibraryList({pageNum: 1, pageSize: 100})
            const rows = Array.isArray(res?.data) ? res.data : []
            setVoices(
                rows.map((item: any) => ({
                    id: String(item.id),
                    name: item.voiceName || translate('components.steps.select.asset.voice.tab.e62776b1'),
                    gender: String(item.gender || '').trim(),
                    ageLabel: String(item.ageRange || '').trim(),
                    avatar: item.avatarUrl || `https://api.dicebear.com/7.x/avataaars/png?seed=${item.id}`,
                    previewUrl: item.sampleUrl || '',
                    voiceLibraryId: Number(item.id) > 0 ? Number(item.id) : undefined
                }))
            )
        } catch {
            setVoices([])
        } finally {
            setLoading(false)
        }
    }

    function metadataLabel(keys: Record<string, string>, value: string): string {
        return translate(keys[value] ?? '') || value || translate('components.steps.select.asset.voice.tab.b08eac9a')
    }

    function onAvatarClick(v: OfficialVoicePick) {
        void play(v.previewUrl, v.id)
    }

    function handleSelect(v: OfficialVoicePick) {
        onSelect(v)
    }

    useEffect(() => {
        if (open) {
            stop()
            void loadVoices()
        } else {
            stop()
        }
    }, [open])

    return (
        <div className="saim-voice-tab">
            {loading ? (
                <div className="saim-voice-empty">
                    <Spin size="large" />
                    <p className="saim-voice-empty__text">
                        {translate('components.steps.select.asset.voice.tab.9817ab99')}
                    </p>
                </div>
            ) : voices.length === 0 ? (
                <div className="saim-voice-empty">
                    <p className="saim-voice-empty__text">
                        {translate('components.steps.select.asset.voice.tab.5ac299cf')}
                    </p>
                </div>
            ) : (
                <div className="saim-voice-list">
                    {voices.map((v) => (
                        <div key={v.id} className={`saim-voice-card${selectedIds.has(v.id) ? ' is-selected' : ''}`}>
                            <div
                                className={`saim-voice-card__avatar-wrap${playingId === v.id ? ' is-audio-playing' : ''}`}
                                onClick={(e) => {
                                    e.stopPropagation()
                                    onAvatarClick(v)
                                }}
                            >
                                <ShimmerImage
                                    src={v.avatar}
                                    alt={v.name}
                                    imgClass="saim-voice-card__avatar"
                                    wrapperClass="saim-voice-card__shimmer"
                                    objectFit="cover"
                                    revealDirection="fade"
                                    minShimmerMs={280}
                                />
                                <div className="saim-voice-card__avatar-mask" />
                                {playingId === v.id ? (
                                    <div className="saim-voice-card__play-inner saim-voice-card__pause">
                                        <span className="saim-voice-card__eq" aria-hidden="true">
                                            <span className="saim-eq-bar saim-eq-bar-1" />
                                            <span className="saim-eq-bar saim-eq-bar-2" />
                                            <span className="saim-eq-bar saim-eq-bar-3" />
                                        </span>
                                    </div>
                                ) : (
                                    <div className="saim-voice-card__play-inner">
                                        <img
                                            className="saim-voice-card__play-icon"
                                            src={iconStartUrl}
                                            alt={translate('components.steps.select.asset.voice.tab.247eebf1')}
                                            width={24}
                                            height={24}
                                        />
                                    </div>
                                )}
                            </div>
                            <div className="saim-voice-card__text">
                                <div className="saim-voice-card__name">{v.name}</div>
                                <div className="saim-voice-card__tags">
                                    {metadataLabel(GENDER_KEYS, v.gender)}/{metadataLabel(AGE_KEYS, v.ageLabel)}
                                </div>
                            </div>
                            <button
                                type="button"
                                className={`saim-voice-card__select-btn${selectedIds.has(v.id) ? ' is-active' : ''}`}
                                onClick={(e) => {
                                    e.stopPropagation()
                                    handleSelect(v)
                                }}
                            >
                                {selectedIds.has(v.id)
                                    ? translate('components.steps.select.asset.voice.tab.9490e432')
                                    : translate('components.steps.select.asset.voice.tab.2f733448')}
                            </button>
                        </div>
                    ))}
                </div>
            )}
        </div>
    )
}

export default SelectAssetVoiceTab
