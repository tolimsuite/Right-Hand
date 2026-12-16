'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {message} from 'antd'
import {useEffect, useRef} from 'react'
import {userVoicePreview} from '@/utils/business-api'
import {htmlToPlainText} from '@/utils/html-plain'
import {resolveVoicePreviewPlayUrl} from '@/utils/voice-preview-play-url'
import {resolveDubbingPanelKey} from './derived'
import {buildTtsPreviewSignature, loadAudioDurationSec} from './helpers'
import type {DubbingModalCtx} from './types'
import {useMirrored} from './use-mirrored'

type TtsPreviewCacheEntry = {
    signature: string
    playUrl: string
    durationSec: number
}

async function resolveVoiceModelForPreview(
    voiceLibraryId: number,
    voiceModelId: number,
    timbreCode: string
): Promise<{modelId: number; timbreCode?: string}> {
    let modelId = voiceModelId > 0 ? voiceModelId : 0
    let resolvedTimbreCode = timbreCode.trim() || undefined
    if (modelId <= 0 && voiceLibraryId > 0) {
        const {userVoiceLibraryList} = await import('@/utils/business-api')
        const res = await userVoiceLibraryList({pageNum: 1, pageSize: 200})
        const hit = res.data.find((row: {id?: number}) => Number(row?.id) === voiceLibraryId)
        modelId = Number((hit as {modelId?: number} | undefined)?.modelId)
        resolvedTimbreCode =
            String((hit as {voiceCode?: string} | undefined)?.voiceCode || '').trim() || resolvedTimbreCode
    }
    if (!Number.isFinite(modelId) || modelId <= 0) {
        throw new Error(translateGlobal('components.steps.edit.storyboard.dubbing.use.dubbing.tts.preview.381a22f9'))
    }
    return {modelId, timbreCode: resolvedTimbreCode}
}

export function useDubbingTtsPreview(ctx: DubbingModalCtx, options: {voicePreviewEstimatedMaxChars: number}) {
    const translate = useTranslation()
    const loadingByPanelKey = useMirrored<Record<string, boolean>>({})
    const playingByPanelKey = useMirrored<Record<string, boolean>>({})
    const durationByPanelKey = useMirrored<Record<string, number | null>>({})
    const cacheByPanelKeyRef = useRef<Record<string, TtsPreviewCacheEntry>>({})
    const audioRef = useRef<HTMLAudioElement | null>(null)
    const audioPanelKeyRef = useRef<string | null>(null)

    const optionsRef = useRef(options)
    optionsRef.current = options

    function stopTtsPreviewPlayback() {
        if (audioRef.current) {
            audioRef.current.pause()
            audioRef.current.onended = null
            audioRef.current.onerror = null
            audioRef.current.removeAttribute('src')
            audioRef.current.load()
            audioRef.current = null
        }
        if (audioPanelKeyRef.current) {
            const next = {...playingByPanelKey.get()}
            delete next[audioPanelKeyRef.current]
            playingByPanelKey.set(next)
            audioPanelKeyRef.current = null
        }
    }

    async function playTtsPreviewUrl(panelKey: string, playUrl: string, durationSec: number) {
        stopTtsPreviewPlayback()
        playingByPanelKey.set({...playingByPanelKey.get(), [panelKey]: true})
        audioPanelKeyRef.current = panelKey
        durationByPanelKey.set({...durationByPanelKey.get(), [panelKey]: durationSec})
        const play = new Audio(playUrl)
        audioRef.current = play
        play.onended = () => stopTtsPreviewPlayback()
        play.onerror = () => {
            stopTtsPreviewPlayback()
            message.warning(translate('components.steps.edit.storyboard.dubbing.use.dubbing.tts.preview.dba3c2d1'))
        }
        try {
            await play.play()
        } catch {
            stopTtsPreviewPlayback()
            message.warning(translate('components.steps.edit.storyboard.dubbing.use.dubbing.tts.preview.827aab03'))
        }
    }

    async function onPreviewListen() {
        const S = ctx.state
        const panelKey = resolveDubbingPanelKey(ctx, S.currentSceneIndex.get())
        if (loadingByPanelKey.get()[panelKey]) return
        const plain = htmlToPlainText(S.draftDialogue.get()).trim()
        if (!plain) {
            message.warning(translate('components.steps.edit.storyboard.dubbing.use.dubbing.tts.preview.33a8c177'))
            return
        }
        const previewMaxChars = optionsRef.current.voicePreviewEstimatedMaxChars
        if (plain.length > previewMaxChars) {
            message.warning(
                translate('components.steps.edit.storyboard.dubbing.use.dubbing.tts.preview.1ceb0130', {
                    p0: previewMaxChars ?? ''
                })
            )
            return
        }
        const lid = S.draftVoiceLibraryId.get()
        const voiceModelId = S.draftVoiceModelId.get()
        if ((!lid || lid <= 0) && (!voiceModelId || voiceModelId <= 0)) {
            message.warning(translate('components.steps.edit.storyboard.dubbing.use.dubbing.tts.preview.5c899183'))
            return
        }
        const previewText = plain
        const timbreCode = S.draftTimbreCode.get().trim()
        const signature = buildTtsPreviewSignature(previewText, lid, voiceModelId, timbreCode)
        const cached = cacheByPanelKeyRef.current[panelKey]
        if (cached?.signature === signature && cached.playUrl) {
            await playTtsPreviewUrl(panelKey, cached.playUrl, cached.durationSec)
            return
        }

        loadingByPanelKey.set({...loadingByPanelKey.get(), [panelKey]: true})
        durationByPanelKey.set({...durationByPanelKey.get(), [panelKey]: null})
        try {
            const {modelId, timbreCode: resolvedTimbreCode} = await resolveVoiceModelForPreview(
                lid,
                voiceModelId,
                timbreCode
            )

            const preview = await userVoicePreview({
                text: previewText,
                voiceModelId: modelId,
                timbreCode: resolvedTimbreCode
            })
            const playUrl = resolveVoicePreviewPlayUrl(preview)
            if (!playUrl)
                throw new Error(translate('components.steps.edit.storyboard.dubbing.use.dubbing.tts.preview.bc2bfa4e'))

            let sec: number
            const durationMs = Number(preview.durationMs)
            if (Number.isFinite(durationMs) && durationMs > 0) {
                sec = durationMs / 1000
            } else {
                sec = await loadAudioDurationSec(playUrl)
            }

            cacheByPanelKeyRef.current = {
                ...cacheByPanelKeyRef.current,
                [panelKey]: {signature, playUrl, durationSec: sec}
            }
            await playTtsPreviewUrl(panelKey, playUrl, sec)
        } catch (e: unknown) {
            const err = e as {message?: string; msg?: string}
            message.error(
                err?.message ||
                    err?.msg ||
                    translate('components.steps.edit.storyboard.dubbing.use.dubbing.tts.preview.abb43c17')
            )
        } finally {
            const next = {...loadingByPanelKey.get()}
            delete next[panelKey]
            loadingByPanelKey.set(next)
        }
    }

    function resetTtsPreviewState() {
        loadingByPanelKey.set({})
        playingByPanelKey.set({})
        durationByPanelKey.set({})
        cacheByPanelKeyRef.current = {}
    }

    useEffect(() => {
        return () => {
            stopTtsPreviewPlayback()
        }
    }, [])

    const currentPanelKey = resolveDubbingPanelKey(ctx, ctx.state.currentSceneIndex.get())
    const ttsPreviewLoading = !!loadingByPanelKey.value[currentPanelKey]
    const ttsPreviewPlaying = !!playingByPanelKey.value[currentPanelKey]
    const ttsPreviewDurationSec = durationByPanelKey.value[currentPanelKey] ?? null

    return {
        ttsPreviewLoading,
        ttsPreviewPlaying,
        ttsPreviewDurationSec,
        onPreviewListen,
        stopTtsPreviewPlayback,
        resetTtsPreviewState
    }
}
