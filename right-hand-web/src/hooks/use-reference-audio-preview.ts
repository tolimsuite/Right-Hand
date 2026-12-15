'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useCallback, useEffect, useRef, useState} from 'react'

export function useReferenceAudioPreview() {
    const translate = useTranslation()
    const [playingId, setPlayingIdState] = useState<string | null>(null)
    const playingIdRef = useRef<string | null>(null)
    const audioRef = useRef<HTMLAudioElement | null>(null)

    const setPlayingId = useCallback((v: string | null) => {
        playingIdRef.current = v
        setPlayingIdState(v)
    }, [])

    const ensureAudio = useCallback((): HTMLAudioElement => {
        if (!audioRef.current && typeof window !== 'undefined') {
            const audio = new Audio()
            audio.addEventListener('ended', () => {
                setPlayingId(null)
            })
            audio.addEventListener('pause', () => {
                if (audioRef.current && !audioRef.current.ended && audioRef.current.paused) {
                }
            })
            audioRef.current = audio
        }
        if (!audioRef.current) {
            throw new Error('Audio unavailable')
        }
        return audioRef.current
    }, [setPlayingId])

    const stop = useCallback(() => {
        const audio = audioRef.current
        if (audio) {
            audio.pause()
            audio.removeAttribute('src')
            try {
                audio.load()
            } catch {
            }
        }
        setPlayingId(null)
    }, [setPlayingId])

    const play = useCallback(
        async (url: string, id: string) => {
            const src = String(url || '').trim()
            if (!src) {
                message.warning(translate('components.supporting.hooks.use.reference.audio.preview.7df0ad05'))
                return
            }
            if (playingIdRef.current === id) {
                stop()
                return
            }
            try {
                const a = ensureAudio()
                stop()
                setPlayingId(id)
                a.src = src
                await a.play()
            } catch {
                setPlayingId(null)
                message.warning(translate('components.supporting.hooks.use.reference.audio.preview.49a41dcb'))
            }
        },
        [ensureAudio, setPlayingId, stop, translate]
    )

    const isPlaying = useCallback((id: string): boolean => {
        return playingIdRef.current === id
    }, [])

    useEffect(() => {
        return () => stop()
    }, [])

    return {
        playingId,
        play,
        stop,
        isPlaying
    }
}
