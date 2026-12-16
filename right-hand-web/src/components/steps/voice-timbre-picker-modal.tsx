'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {message, Select} from 'antd'
import {AudioPickerModal} from './audio-picker-modal'
import {PersonalVoiceLibrary} from './personal-voice-library'
import {HomeSegmented} from '@/components/home/theme/home-segmented'
import type {PersonalVoiceAsset} from '@/utils/business/personal-voice'
import iconStartRaw from '@/assets/img/icon/icon_start.svg'
import {assetUrl} from '@/utils/asset-url'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {userVoiceLibraryList} from '@/utils/business-api'
import './voice-timbre-picker-modal-styles'

const iconStartUrl = assetUrl(iconStartRaw)

export type VoiceTimbreItem = {
    id: string
    name: string
    gender: string
    ageLabel: string
    accent: string
    avatar: string
    previewUrl: string
    voiceLibraryId?: number
    voiceModelId?: number
    timbreCode?: string
    providerName?: string
    modelCode?: string
}

export type VoiceTimbreConfirmPayload = {
    name: string
    avatarUrl: string
    id: string
    previewUrl: string
    voiceLibraryId?: number
    personalAudioAssetId?: string
    voiceModelId?: number
    timbreCode?: string
    providerName?: string
    modelCode?: string
}

export interface VoiceTimbrePickerModalProps {
    open: boolean
    initialVoiceName?: string
    initialVoiceId?: string
    allowPersonalVoices?: boolean
    showRoleVoiceHint?: boolean
    onOpenChange: (open: boolean) => void
    onConfirm: (payload: VoiceTimbreConfirmPayload) => void
}

const GENDER_KEYS: Record<string, string> = {
    female: 'components.steps.voice.timbre.picker.modal.3c9ea1c3',
    male: 'components.steps.voice.timbre.picker.modal.b986e92a',
    neutral: 'components.steps.voice.timbre.picker.modal.a18f2e95'
}
const AGE_KEYS: Record<string, string> = {
    child: 'components.steps.voice.timbre.picker.modal.d3f38ea8',
    teen: 'components.steps.voice.timbre.picker.modal.07958701',
    young: 'components.steps.voice.timbre.picker.modal.6f970021',
    adult: 'components.steps.voice.timbre.picker.modal.d85b5693',
    middle: 'components.steps.voice.timbre.picker.modal.f863afce',
    elderly: 'components.steps.voice.timbre.picker.modal.dce0ab34'
}
const LANGUAGE_KEYS: Record<string, string> = {
    'zh-CN': 'components.steps.voice.timbre.picker.modal.afd5e5a6',
    'en-US': 'components.steps.voice.timbre.picker.modal.e4934b31',
    'ja-JP': 'components.steps.voice.timbre.picker.modal.e4c4d8e4'
}

export function VoiceTimbrePickerModal({
    open,
    initialVoiceName,
    initialVoiceId,
    allowPersonalVoices = false,
    showRoleVoiceHint = false,
    onOpenChange,
    onConfirm
}: VoiceTimbrePickerModalProps) {
    const translate = useTranslation()
    const [personalEditorTitle, setPersonalEditorTitle] = useState<string | null>(null)
    const [source, setSource] = useState<'platform' | 'personal'>('platform')
    const [allVoices, setAllVoices] = useState<VoiceTimbreItem[]>([])
    const [, setLoading] = useState(false)

    const [filterName, setFilterName] = useState<string | null>(null)
    const [filterAge, setFilterAge] = useState<string | null>(null)
    const [filterAccent, setFilterAccent] = useState<string | null>(null)
    const [filterResetKey, setFilterResetKey] = useState(0)

    const [selectedId, setSelectedId] = useState<string | null>(null)
    const [playingId, setPlayingIdState] = useState<string | null>(null)
    const playingIdRef = useRef<string | null>(null)
    const audioRef = useRef<HTMLAudioElement | null>(null)

    function setPlayingId(v: string | null) {
        playingIdRef.current = v
        setPlayingIdState(v)
    }

    async function loadVoices(): Promise<VoiceTimbreItem[]> {
        setLoading(true)
        try {
            const res = await userVoiceLibraryList({pageNum: 1, pageSize: 100})
            const voices = res.data.map((item: any) => ({
                id: String(item.id),
                name: item.voiceName || translate('components.steps.voice.timbre.picker.modal.e62776b1'),
                gender: String(item.gender || '').trim(),
                ageLabel: String(item.ageRange || '').trim(),
                accent: String(item.language || '').trim(),
                avatar: item.avatarUrl || `https://api.dicebear.com/7.x/avataaars/png?seed=${item.id}`,
                previewUrl: item.sampleUrl || '',
                voiceLibraryId: Number(item.id),
                voiceModelId: Number(item.modelId) > 0 ? Number(item.modelId) : undefined,
                timbreCode: String(item.voiceCode || '').trim() || undefined,
                providerName: String(item.providerName || item.provider || '').trim() || undefined,
                modelCode: String(item.modelCode || '').trim() || undefined
            }))
            setAllVoices(voices)
            return voices
        } catch {
            return []
        } finally {
            setLoading(false)
        }
    }

    function metadataLabel(keys: Record<string, string>, value: string, fallbackKey: string): string {
        return translate(keys[value] ?? '') || value || translate(fallbackKey)
    }

    const nameOptions = [...new Set(allVoices.map((x) => x.name))].map((n) => ({
        value: n,
        label: n
    }))
    const ageOptions = [...new Set(allVoices.map((x) => x.ageLabel))].map((a) => ({
        value: a,
        label: metadataLabel(AGE_KEYS, a, 'components.steps.voice.timbre.picker.modal.b08eac9a')
    }))
    const accentOptions = [...new Set(allVoices.map((x) => x.accent))].map((x) => ({
        value: x,
        label: metadataLabel(LANGUAGE_KEYS, x, 'components.steps.voice.timbre.picker.modal.afd5e5a6')
    }))

    const filteredVoices = allVoices.filter((v) => {
        if (filterName && v.name !== filterName) return false
        if (filterAge && v.ageLabel !== filterAge) return false
        if (filterAccent && v.accent !== filterAccent) return false
        return true
    })

    function stopAudio() {
        const a = audioRef.current
        if (a) {
            a.pause()
            a.src = ''
        }
        setPlayingId(null)
    }

    function confirmVoice(v: VoiceTimbreItem) {
        stopAudio()
        onConfirm({
            name: v.name,
            avatarUrl: v.avatar,
            id: v.id,
            previewUrl: v.previewUrl,
            voiceLibraryId: v.voiceLibraryId,
            voiceModelId: v.voiceModelId,
            timbreCode: v.timbreCode,
            providerName: v.providerName,
            modelCode: v.modelCode
        })
        onOpenChange(false)
    }

    function confirmPersonal(voice: PersonalVoiceAsset) {
        const id = String(voice.id)
        onConfirm({
            name: voice.assetTitle,
            avatarUrl: voice.avatarUrl ?? '',
            id: 'personal:' + id,
            previewUrl: voice.audioUrl,
            personalAudioAssetId: id
        })
        onOpenChange(false)
    }

    function onAvatarClick(v: VoiceTimbreItem) {
        const a = audioRef.current
        if (!a) return
        if (playingIdRef.current === v.id) {
            a.pause()
            setPlayingId(null)
            return
        }
        stopAudio()
        setPlayingId(v.id)
        a.src = v.previewUrl
        a.play().catch(() => {
            message.warning(translate('components.steps.voice.timbre.picker.modal.5adfb567'))
            setPlayingId(null)
        })
    }

    function onAudioEnded() {
        setPlayingId(null)
    }

    function onAudioPause() {
        if (audioRef.current && audioRef.current.ended) return
    }

    useEffect(() => {
        if (open) {
            setSource(allowPersonalVoices && initialVoiceId?.startsWith('personal:') ? 'personal' : 'platform')
            setFilterResetKey((k) => k + 1)
            setFilterName(null)
            setFilterAge(null)
            setFilterAccent(null)
            stopAudio()
            loadVoices().then((voices) => {
                const name = initialVoiceName?.trim()
                const found = name ? voices.find((x) => x.name === name) : null
                setSelectedId(found?.id ?? voices[0]?.id ?? null)
            })
        } else {
            setPersonalEditorTitle(null)
            stopAudio()
        }
    }, [open])

    function onCancel() {
        stopAudio()
        onOpenChange(false)
    }

    useEffect(() => {
        return () => stopAudio()
    }, [])

    return (
        <AudioPickerModal
            open={open}
            title={personalEditorTitle ?? translate('components.steps.voice.timbre.picker.modal.8878f7c7')}
            compact={Boolean(personalEditorTitle)}
            wrapClassName="voice-timbre-picker-wrap"
            className="voice-timbre-picker-modal"
            onCancel={onCancel}
        >
            {open && allowPersonalVoices && !personalEditorTitle && (
                <HomeSegmented<'platform' | 'personal'>
                    value={source}
                    options={[
                        {
                            value: 'platform',
                            label: <span>{translate('components.steps.voice.timbre.picker.modal.6fbe6353')}</span>
                        },
                        {
                            value: 'personal',
                            label: <span>{translate('components.steps.voice.timbre.picker.modal.db2a8aa5')}</span>
                        }
                    ]}
                    onChange={(value) => {
                        stopAudio()
                        setSource(value)
                    }}
                    ariaLabel={translate('components.steps.voice.timbre.picker.modal.c1199c5e')}
                    className="voice-picker-source-tabs"
                />
            )}
            {open && allowPersonalVoices && source === 'personal' ? (
                <PersonalVoiceLibrary
                    selectedId={initialVoiceId?.startsWith('personal:') ? initialVoiceId.slice(9) : undefined}
                    onEditorTitleChange={setPersonalEditorTitle}
                    onSelect={confirmPersonal}
                />
            ) : (
                <div>
                    {showRoleVoiceHint ? (
                        <p className="voice-picker-role-hint">
                            {translate('components.steps.voice.timbre.picker.modal.4536c1f7')}
                        </p>
                    ) : null}
                    <div className="voice-picker-filters">
                        <Select
                            key={`fn-${filterResetKey}`}
                            value={filterName}
                            onChange={(v) => setFilterName(v ?? null)}
                            className="voice-picker-select"
                            allowClear
                            options={nameOptions}
                            placeholder={translate('components.steps.voice.timbre.picker.modal.9a8a7ded')}
                            classNames={{popup: {root: 'voice-picker-select-popup'}}}
                        />
                        <Select
                            key={`fa-${filterResetKey}`}
                            value={filterAge}
                            onChange={(v) => setFilterAge(v ?? null)}
                            className="voice-picker-select"
                            allowClear
                            options={ageOptions}
                            placeholder={translate('components.steps.voice.timbre.picker.modal.0136cdaa')}
                            classNames={{popup: {root: 'voice-picker-select-popup'}}}
                        />
                        <Select
                            key={`fac-${filterResetKey}`}
                            value={filterAccent}
                            onChange={(v) => setFilterAccent(v ?? null)}
                            className="voice-picker-select"
                            allowClear
                            options={accentOptions}
                            placeholder={translate('components.steps.voice.timbre.picker.modal.e9157be0')}
                            classNames={{popup: {root: 'voice-picker-select-popup'}}}
                        />
                    </div>

                    <div className="voice-picker-list">
                        {filteredVoices.map((v) => (
                            <div key={v.id} className={`voice-card${selectedId === v.id ? ' is-selected' : ''}`}>
                                <div
                                    className={`voice-card-avatar-wrap${playingId === v.id ? ' is-audio-playing' : ''}`}
                                    onClick={(e) => {
                                        e.stopPropagation()
                                        onAvatarClick(v)
                                    }}
                                >
                                    <ShimmerImage
                                        src={v.avatar}
                                        alt={v.name}
                                        imgClass="voice-card-avatar"
                                        wrapperClass="voice-card-avatar-shimmer"
                                        objectFit="cover"
                                        revealDirection="fade"
                                        minShimmerMs={280}
                                    />
                                    <div className="voice-card-avatar-mask" />
                                    {playingId === v.id ? (
                                        <div className="voice-card-play-inner voice-card-pause">
                                            <span className="voice-card-eq" aria-hidden="true">
                                                <span className="eq-bar eq-bar-1" />
                                                <span className="eq-bar eq-bar-2" />
                                                <span className="eq-bar eq-bar-3" />
                                            </span>
                                        </div>
                                    ) : (
                                        <div className="voice-card-play-inner">
                                            <img
                                                className="voice-card-play-icon"
                                                src={iconStartUrl}
                                                alt={translate('components.steps.voice.timbre.picker.modal.247eebf1')}
                                                width={24}
                                                height={24}
                                            />
                                        </div>
                                    )}
                                </div>
                                <div className="voice-card-text">
                                    <div className="voice-card-name">{v.name}</div>
                                    <div className="voice-card-tags">
                                        {metadataLabel(
                                            GENDER_KEYS,
                                            v.gender,
                                            'components.steps.voice.timbre.picker.modal.b08eac9a'
                                        )}
                                        /
                                        {metadataLabel(
                                            AGE_KEYS,
                                            v.ageLabel,
                                            'components.steps.voice.timbre.picker.modal.b08eac9a'
                                        )}
                                    </div>
                                </div>
                                <button
                                    type="button"
                                    className={`voice-card-select-btn${selectedId === v.id ? ' is-active' : ''}`}
                                    onClick={(e) => {
                                        e.stopPropagation()
                                        confirmVoice(v)
                                    }}
                                >
                                    {translate('components.steps.voice.timbre.picker.modal.2f733448')}
                                </button>
                            </div>
                        ))}
                    </div>
                </div>
            )}

            <audio ref={audioRef} className="voice-picker-audio" onEnded={onAudioEnded} onPause={onAudioPause} />
        </AudioPickerModal>
    )
}

export default VoiceTimbrePickerModal
