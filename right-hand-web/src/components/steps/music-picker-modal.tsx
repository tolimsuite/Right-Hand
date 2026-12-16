'use client'

import {useTranslation} from '@/locales'
import type {ChangeEvent} from 'react'
import {useEffect, useRef, useState} from 'react'
import {message, Slider} from 'antd'
import {AudioPickerModal} from './audio-picker-modal'
import {AudioMutedOutlined, CloudUploadOutlined} from '@ant-design/icons'
import iconStartRaw from '@/assets/img/icon/icon_start.svg'
import musicIconRaw from '@/assets/img/icon/music-nor.svg'
import {assetUrl} from '@/utils/asset-url'
import {userAssetOfficialQuery} from '@/utils/business-api'
import {uploadAudioToOssWithToast} from '@/utils/oss-upload'
import type {UserAssetOfficialRow} from '@/types/business-api'
import {isLegacyNoMusicName} from '@/utils/steps/legacy-zh'
import './music-picker-modal-styles'

const iconStartUrl = assetUrl(iconStartRaw)
const musicIconUrl = assetUrl(musicIconRaw)

export type MusicLibraryItem = {
    id: string
    name: string
    audioUrl: string
    coverUrl?: string
}

export type MusicPickerConfirmPayload =
    | {type: 'none'; volume: number}
    | {type: 'library'; id: string; name: string; url: string; volume: number}
    | {type: 'local'; name: string; url: string; volume: number}

const NO_MUSIC_ID = '__none__'

export interface MusicPickerModalProps {
    open: boolean
    initialMusicName?: string
    initialVolume?: number
    onOpenChange: (open: boolean) => void
    onConfirm: (payload: MusicPickerConfirmPayload) => void
}

function volumeToPercent(volume: number) {
    return Math.max(0, Math.min(100, Math.round((volume / 2) * 100)))
}

function percentToVolume(percent: number) {
    return Math.max(0, Math.min(2, Number(((percent / 100) * 2).toFixed(2))))
}

function resolveBgmAudioUrl(row: UserAssetOfficialRow): string {
    const prompt = String(row.promptText || '').trim()
    const image = String(row.imageUrl || '').trim()
    if (/^https?:\/\//i.test(prompt) && /\.(mp3|wav|m4a|aac|ogg|flac)(\?|$)/i.test(prompt)) return prompt
    if (/^https?:\/\//i.test(prompt) && !/\.(png|jpe?g|webp|gif|svg)(\?|$)/i.test(prompt)) return prompt
    if (/^https?:\/\//i.test(image) && /\.(mp3|wav|m4a|aac|ogg|flac)(\?|$)/i.test(image)) return image
    if (/^https?:\/\//i.test(image) && !/\.(png|jpe?g|webp|gif|svg)(\?|$)/i.test(image)) return image
    return prompt || image
}

function resolveBgmCoverUrl(row: UserAssetOfficialRow, audioUrl: string): string | undefined {
    const image = String(row.imageUrl || '').trim()
    if (!image || image === audioUrl) return undefined
    if (/\.(png|jpe?g|webp|gif|svg)(\?|$)/i.test(image)) return image
    return undefined
}

export function MusicPickerModal({
    open,
    initialMusicName,
    initialVolume,
    onOpenChange,
    onConfirm
}: MusicPickerModalProps) {
    const translate = useTranslation()
    const [musicLibrary, setMusicLibrary] = useState<MusicLibraryItem[]>([])
    const [, setLoading] = useState(false)
    const [uploading, setUploading] = useState(false)
    const uploadingRef = useRef(false)
    const [selectedId, setSelectedId] = useState<string>(NO_MUSIC_ID)
    const [playingId, setPlayingIdState] = useState<string | null>(null)
    const playingIdRef = useRef<string | null>(null)
    const audioRef = useRef<HTMLAudioElement | null>(null)
    const fileInputRef = useRef<HTMLInputElement | null>(null)
    const [volumePercent, setVolumePercent] = useState(13)
    const volumePercentRef = useRef(volumePercent)
    volumePercentRef.current = volumePercent

    function setPlayingId(v: string | null) {
        playingIdRef.current = v
        setPlayingIdState(v)
    }

    async function loadMusicLibrary(): Promise<MusicLibraryItem[]> {
        setLoading(true)
        try {
            const rows = await userAssetOfficialQuery({assetType: 'bgm'})
            const list = rows
                .map((row) => {
                    const audioUrl = resolveBgmAudioUrl(row)
                    if (!audioUrl) return null
                    return {
                        id: String(row.id),
                        name: row.assetName || translate('components.steps.music.picker.modal.836cb638'),
                        audioUrl,
                        coverUrl: resolveBgmCoverUrl(row, audioUrl)
                    } satisfies MusicLibraryItem
                })
                .filter(Boolean) as MusicLibraryItem[]
            setMusicLibrary(list)
            return list
        } catch {
            setMusicLibrary([])
            return []
        } finally {
            setLoading(false)
        }
    }

    function stopAudio() {
        const a = audioRef.current
        if (a) {
            a.pause()
            a.src = ''
        }
        setPlayingId(null)
    }

    function emitConfirm(payload: MusicPickerConfirmPayload) {
        stopAudio()
        onConfirm(payload)
        onOpenChange(false)
    }

    function confirmNoMusic() {
        setSelectedId(NO_MUSIC_ID)
        emitConfirm({type: 'none', volume: percentToVolume(volumePercentRef.current)})
    }

    function confirmMusic(item: MusicLibraryItem) {
        setSelectedId(item.id)
        emitConfirm({
            type: 'library',
            id: item.id,
            name: item.name,
            url: item.audioUrl,
            volume: percentToVolume(volumePercentRef.current)
        })
    }

    function onPreviewClick(item: MusicLibraryItem) {
        const a = audioRef.current
        if (!a) return
        if (playingIdRef.current === item.id) {
            a.pause()
            setPlayingId(null)
            return
        }
        stopAudio()
        setPlayingId(item.id)
        a.src = item.audioUrl
        a.volume = Math.max(0, Math.min(1, volumePercentRef.current / 100))
        a.play().catch(() => {
            message.warning(translate('components.steps.music.picker.modal.98d0a64c'))
            setPlayingId(null)
        })
    }

    function onAudioEnded() {
        setPlayingId(null)
    }

    function triggerUpload() {
        if (uploadingRef.current) return
        fileInputRef.current?.click()
    }

    async function onFileSelected(e: ChangeEvent<HTMLInputElement>) {
        const input = e.target
        const file = input.files?.[0]
        input.value = ''
        if (!file) return
        if (!file.type.startsWith('audio/') && !/\.(mp3|wav|m4a|aac|ogg|flac)$/i.test(file.name)) {
            message.warning(translate('components.steps.music.picker.modal.eae622d4'))
            return
        }
        uploadingRef.current = true
        setUploading(true)
        try {
            const url = await uploadAudioToOssWithToast(file)
            if (!url) return
            setSelectedId(`local-${Date.now()}`)
            emitConfirm({
                type: 'local',
                name: file.name,
                url,
                volume: percentToVolume(volumePercentRef.current)
            })
        } finally {
            uploadingRef.current = false
            setUploading(false)
        }
    }

    useEffect(() => {
        if (open) {
            stopAudio()
            setVolumePercent(volumeToPercent(typeof initialVolume === 'number' ? initialVolume : 0.25))
            loadMusicLibrary().then((list) => {
                const name = initialMusicName?.trim()
                if (!name || isLegacyNoMusicName(name)) {
                    setSelectedId(NO_MUSIC_ID)
                    return
                }
                const found = list.find((x) => x.name === name)
                setSelectedId(found?.id ?? NO_MUSIC_ID)
            })
        } else {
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
            title={translate('components.steps.music.picker.modal.2c10be9d')}
            wrapClassName="music-picker-wrap"
            className="music-picker-modal"
            onCancel={onCancel}
        >
            <div className="music-picker-shell">
                <div className="music-picker-list">
                    <div className={`music-card music-card-none${selectedId === NO_MUSIC_ID ? ' is-selected' : ''}`}>
                        <div className="music-card-icon-wrap music-card-icon-wrap-none">
                            <AudioMutedOutlined className="music-card-none-icon" />
                        </div>
                        <div className="music-card-text">
                            <div className="music-card-name">
                                {translate('components.steps.music.picker.modal.932e720b')}
                            </div>
                            <div className="music-card-tags">
                                {translate('components.steps.music.picker.modal.0266d1fa')}
                            </div>
                        </div>
                        <button
                            type="button"
                            className={`music-card-select-btn${selectedId === NO_MUSIC_ID ? ' is-active' : ''}`}
                            onClick={(e) => {
                                e.stopPropagation()
                                confirmNoMusic()
                            }}
                        >
                            {translate('components.steps.music.picker.modal.fa28141c')}
                        </button>
                    </div>

                    {musicLibrary.map((item) => (
                        <div key={item.id} className={`music-card${selectedId === item.id ? ' is-selected' : ''}`}>
                            <div
                                className={`music-card-icon-wrap${playingId === item.id ? ' is-audio-playing' : ''}`}
                                onClick={(e) => {
                                    e.stopPropagation()
                                    onPreviewClick(item)
                                }}
                            >
                                {item.coverUrl ? (
                                    <img className="music-card-cover" src={item.coverUrl} alt={item.name} />
                                ) : (
                                    <img
                                        className="music-card-cover music-card-cover-fallback"
                                        src={musicIconUrl}
                                        alt=""
                                    />
                                )}
                                <div className="music-card-icon-mask" />
                                {playingId === item.id ? (
                                    <div className="music-card-play-inner music-card-pause">
                                        <span className="pause-bars" />
                                    </div>
                                ) : (
                                    <div className="music-card-play-inner">
                                        <img
                                            className="music-card-play-icon"
                                            src={iconStartUrl}
                                            alt={translate('components.steps.music.picker.modal.247eebf1')}
                                            width={24}
                                            height={24}
                                        />
                                    </div>
                                )}
                            </div>
                            <div className="music-card-text">
                                <div className="music-card-name">{item.name}</div>
                                <div className="music-card-tags">
                                    {translate('components.steps.music.picker.modal.65df5d23')}
                                </div>
                            </div>
                            <button
                                type="button"
                                className={`music-card-select-btn${selectedId === item.id ? ' is-active' : ''}`}
                                onClick={(e) => {
                                    e.stopPropagation()
                                    confirmMusic(item)
                                }}
                            >
                                {translate('components.steps.music.picker.modal.fa28141c')}
                            </button>
                        </div>
                    ))}
                </div>

                <div className="music-picker-footer">
                    <div className="music-picker-volume-row">
                        <span className="music-picker-volume-label">
                            {translate('components.steps.music.picker.modal.0318c7ef')}
                        </span>
                        <Slider
                            value={volumePercent}
                            onChange={(v: number) => setVolumePercent(v)}
                            min={0}
                            max={100}
                            step={1}
                            className="music-picker-volume-slider"
                            ariaLabelForHandle={translate('components.steps.music.picker.modal.2487fa16')}
                            tooltip={{formatter: (value) => `${value}%`}}
                        />
                        <span className="music-picker-volume-value">{volumePercent}%</span>
                    </div>
                    <button type="button" className="music-picker-upload" disabled={uploading} onClick={triggerUpload}>
                        <CloudUploadOutlined className="music-picker-upload-icon" />
                        <span className="music-picker-upload-text">
                            {uploading
                                ? translate('components.steps.music.picker.modal.76759768')
                                : translate('components.steps.music.picker.modal.1bb2c711')}
                        </span>
                    </button>
                    <input
                        ref={fileInputRef}
                        className="music-picker-file-input"
                        type="file"
                        accept="audio/*,.mp3,.wav,.m4a,.aac,.ogg,.flac"
                        disabled={uploading}
                        onChange={onFileSelected}
                    />
                </div>
            </div>

            <audio ref={audioRef} className="music-picker-audio" onEnded={onAudioEnded} />
        </AudioPickerModal>
    )
}

export default MusicPickerModal
