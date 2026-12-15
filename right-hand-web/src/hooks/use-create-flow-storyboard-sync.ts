'use client'

import {translate as translateGlobal} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {parseServerStoryboardId} from '@/hooks/use-storyboard-workbench-mutations'
import {useCreationStore} from '@/stores/canvas/creation'
import type {DubbingPanel, StoryboardPanel, StoryboardVideoPanel} from '@/types/creation'
import {requestStoryboardImageStepModal} from '@/utils/create-flow-step-modal-intent'
import {stripStoryboardScriptSkeletonPanels} from '@/utils/storyboard-panel-map'
import {
    extractStoryboardTitleSuffix,
    formatStoryboardDubbingTitle,
    formatStoryboardScriptTitle,
    formatStoryboardVideoTitle
} from '@/utils/storyboard-panel-title'
import {buildMainVideoItemFromFinalUrl, ensureVideosFromFinalVideoUrl} from '@/utils/storyboard-video-panel-seed'

function titleSuffixFromScriptPanel(p: StoryboardPanel): string {
    return extractStoryboardTitleSuffix(p.title)
}

export function createDefaultVideoPanel(p: StoryboardPanel, i: number): StoryboardVideoPanel {
    const suffix = titleSuffixFromScriptPanel(p)
    const finalVideoUrl = p.finalVideoUrl != null ? String(p.finalVideoUrl).trim() : ''
    const finalVideoId =
        p.finalVideoId != null && Number(p.finalVideoId) > 0 ? Number(p.finalVideoId) : null
    const seeded = buildMainVideoItemFromFinalUrl({
        finalVideoUrl,
        finalVideoId,
        storyboardId: p.id,
        title: translateGlobal('components.supporting.hooks.use.create.flow.storyboard.sync.c4a39723')
    })
    return {
        id: `video-${p.id || Date.now()}-${i}`,
        title: formatStoryboardVideoTitle(i, suffix),
        videoMode: translateGlobal('components.supporting.hooks.use.create.flow.storyboard.sync.2d7cfdac'),
        detailDescription: translateGlobal('components.supporting.hooks.use.create.flow.storyboard.sync.8080d07a'),
        finalVideoUrl: finalVideoUrl || undefined,
        videos: seeded ? [seeded] : []
    }
}

function dubbingTypeFromVoiceType(voiceType?: string | null): string {
    const t = String(voiceType || '').trim().toLowerCase()
    if (t === 'dialogue') return translateGlobal('components.supporting.hooks.use.create.flow.storyboard.sync.7af2c9c4')
    if (t === 'mixed') return translateGlobal('components.supporting.hooks.use.create.flow.storyboard.sync.63597ec9')
    return translateGlobal('components.supporting.hooks.use.create.flow.storyboard.sync.b0055a48')
}

function speakerRoleFromStoryboardPanel(p: StoryboardPanel): string {
    const roles = Array.isArray(p.speakerRoles) ? p.speakerRoles : []
    const firstRole = String(roles[0] || '').trim()
    if (firstRole) return firstRole
    const voices = Array.isArray(p.speakerVoices) ? p.speakerVoices : []
    const fromVoice = String(voices[0]?.roleName || '').trim()
    return fromVoice || translateGlobal('components.supporting.hooks.use.create.flow.storyboard.sync.3bb1c2c0')
}

function dubbingStatusFromStoryboardPanel(p: StoryboardPanel): 'pending' | 'done' {
    const audioStatus = String(p.audioStatus || '').trim().toUpperCase()
    if (audioStatus === 'SUCCEEDED') return 'done'
    const composeUrl =
        p.finalComposeVideoUrl != null ? String(p.finalComposeVideoUrl).trim() : ''
    return composeUrl ? 'done' : 'pending'
}

export function createDefaultDubbingPanel(p: StoryboardPanel, i: number): DubbingPanel {
    const suffix = titleSuffixFromScriptPanel(p)
    const dialogueRaw =
        p.dialogueText != null && String(p.dialogueText).trim() ? String(p.dialogueText).trim() : ''
    const subtitleRaw =
        p.subtitleText != null && String(p.subtitleText).trim() ? String(p.subtitleText).trim() : ''
    const composeUrl =
        p.finalComposeVideoUrl != null ? String(p.finalComposeVideoUrl).trim() : ''
    const status = dubbingStatusFromStoryboardPanel(p)
    const primaryVoice = Array.isArray(p.speakerVoices) ? p.speakerVoices[0] : null
    return {
        id: `dubbing-${p.id || Date.now()}-${i}`,
        title: formatStoryboardDubbingTitle(i, suffix),
        dialogue: dialogueRaw,
        subtitleText: subtitleRaw || undefined,
        dubbingType: dubbingTypeFromVoiceType(p.voiceType),
        speakerRole: speakerRoleFromStoryboardPanel(p),
        status,
        dubbingVoiceName: primaryVoice?.voiceName ? String(primaryVoice.voiceName) : undefined,
        ...(status === 'done' && composeUrl
            ? {
                dubbingLipSyncVideoUrl: composeUrl,
                storyboardDubbingConfirmed: true as const
            }
            : {})
    }
}

function createDefaultScriptPanel(i: number): StoryboardPanel {
    return {
        id: `${Date.now()}-${i + 1}-${Math.random().toString(36).slice(2, 9)}`,
        title: formatStoryboardScriptTitle(i)
    }
}

function findPanelIndexByScriptId<T extends { id: string }>(
    panels: T[],
    scriptId: string
): number {
    const sid = String(scriptId)
    const byEmbed = panels.findIndex((p) => p.id.includes(sid))
    if (byEmbed >= 0) return byEmbed
    return -1
}

export function buildVideoAndDubbingPanelsFromScript(
    scriptPanels: StoryboardPanel[],
    videoPanels: StoryboardVideoPanel[],
    dubbingPanels: DubbingPanel[]
): { video: StoryboardVideoPanel[]; dubbing: DubbingPanel[] } {
    const nextVideo: StoryboardVideoPanel[] = []
    const nextDubbing: DubbingPanel[] = []
    const usedVideo = new Set<number>()
    const usedDubbing = new Set<number>()

    for (let i = 0; i < scriptPanels.length; i++) {
        const p = scriptPanels[i]!
        const suffix = titleSuffixFromScriptPanel(p)
        const scriptId = String(p.id)

        let vi = findPanelIndexByScriptId(videoPanels, scriptId)
        if (vi < 0 && i < videoPanels.length && !usedVideo.has(i)) vi = i
        let di = findPanelIndexByScriptId(dubbingPanels, scriptId)
        if (di < 0 && i < dubbingPanels.length && !usedDubbing.has(i)) di = i

        const existingVideo = vi >= 0 ? videoPanels[vi] : null
        const existingDubbing = di >= 0 ? dubbingPanels[di] : null
        if (vi >= 0) usedVideo.add(vi)
        if (di >= 0) usedDubbing.add(di)

        nextVideo.push(
            existingVideo
                ? ensureVideosFromFinalVideoUrl(
                    {
                        ...existingVideo,
                        title: formatStoryboardVideoTitle(i, suffix),
                        finalVideoUrl:
                            (p.finalVideoUrl != null && String(p.finalVideoUrl).trim()) ||
                            existingVideo.finalVideoUrl ||
                            undefined
                    },
                    {
                        scriptFinalVideoUrl: p.finalVideoUrl,
                        scriptFinalVideoId:
                            p.finalVideoId != null && Number(p.finalVideoId) > 0
                                ? Number(p.finalVideoId)
                                : null,
                        title: translateGlobal('components.supporting.hooks.use.create.flow.storyboard.sync.c4a39723')
                    }
                )
                : createDefaultVideoPanel(p, i)
        )

        const fromScript = (p.dialogueText ?? '').trim()
        const fromSubtitle = (p.subtitleText ?? '').trim()
        const fromCompose =
            p.finalComposeVideoUrl != null ? String(p.finalComposeVideoUrl).trim() : ''
        const prevDialogue = (existingDubbing?.dialogue ?? '').trim()
        const prevSubtitle = (existingDubbing?.subtitleText ?? '').trim()
        const serverStatus = dubbingStatusFromStoryboardPanel(p)
        const primaryVoice = Array.isArray(p.speakerVoices) ? p.speakerVoices[0] : null
        nextDubbing.push(
            existingDubbing
                ? {
                    ...existingDubbing,
                    title: formatStoryboardDubbingTitle(i, suffix),
                    dialogue: prevDialogue || fromScript || existingDubbing.dialogue || '',
                    subtitleText: fromSubtitle || prevSubtitle || existingDubbing.subtitleText || undefined,
                    dubbingType: dubbingTypeFromVoiceType(p.voiceType) || existingDubbing.dubbingType,
                    speakerRole: speakerRoleFromStoryboardPanel(p) || existingDubbing.speakerRole,
                    dubbingVoiceName:
                        (primaryVoice?.voiceName && String(primaryVoice.voiceName)) ||
                        existingDubbing.dubbingVoiceName,
                    status: serverStatus === 'done' || existingDubbing.status === 'done' ? 'done' : 'pending',
                    ...(fromCompose
                        ? {
                            dubbingLipSyncVideoUrl: fromCompose,
                            status: 'done' as const,
                            storyboardDubbingConfirmed: true as const
                        }
                        : {})
                }
                : createDefaultDubbingPanel(p, i)
        )
    }

    return {video: nextVideo, dubbing: nextDubbing}
}

export function renumberStoryboardScriptPanelTitles(panels: StoryboardPanel[]): StoryboardPanel[] {
    return panels.map((p, i) => ({
        ...p,
        title: formatStoryboardScriptTitle(i, titleSuffixFromScriptPanel(p))
    }))
}

let storyboardPanelSyncDepth = 0

function runWithStoryboardPanelSyncLock(fn: () => void) {
    storyboardPanelSyncDepth += 1
    try {
        fn()
    } finally {
        storyboardPanelSyncDepth -= 1
    }
}

function hasPersistedStoryboardScriptPanels(panels: StoryboardPanel[]): boolean {
    return panels.some((p) => parseServerStoryboardId(p.id) != null)
}

function setStoryboardFormPanels(next: {
    script?: StoryboardPanel[]
    video?: StoryboardVideoPanel[]
    dubbing?: DubbingPanel[]
}): void {
    useCreationStore.setState((s) => ({
        formData: {
            ...s.formData,
            ...(next.script !== undefined
                ? {storyboardScript: {...s.formData.storyboardScript, panels: next.script}}
                : {}),
            ...(next.video !== undefined
                ? {storyboardVideo: {...s.formData.storyboardVideo, panels: next.video}}
                : {}),
            ...(next.dubbing !== undefined
                ? {dubbing: {...s.formData.dubbing, panels: next.dubbing}}
                : {})
        }
    }))
}

function applyVideoAndDubbingFromScriptInternal(
    creationStore: ReturnType<typeof useCreationStore>,
    scriptPanels: StoryboardPanel[]
) {
    if (!scriptPanels?.length) {
        setStoryboardFormPanels({video: [], dubbing: []})
        return
    }
    const {video, dubbing} = buildVideoAndDubbingPanelsFromScript(
        scriptPanels,
        creationStore.formData.storyboardVideo.panels as StoryboardVideoPanel[],
        creationStore.formData.dubbing.panels as DubbingPanel[]
    )
    setStoryboardFormPanels({video, dubbing})
}

export function applyStoryboardScriptPanelsFromApi(scriptPanels: StoryboardPanel[]) {
    const creationStore = useCreationStore.getState()
    const cleaned = stripStoryboardScriptSkeletonPanels(scriptPanels || [])
    runWithStoryboardPanelSyncLock(() => {
        if (!cleaned.length) {
            setStoryboardFormPanels({script: [], video: [], dubbing: []})
            return
        }
        const renumbered = renumberStoryboardScriptPanelTitles(cleaned)
        setStoryboardFormPanels({script: renumbered})
        creationStore.pruneManualStoryboardIds(
            renumbered
                .map((p) => parseServerStoryboardId(p.id))
                .filter((id): id is number => id != null)
        )
        const {video, dubbing} = buildVideoAndDubbingPanelsFromScript(renumbered, [], [])
        setStoryboardFormPanels({video, dubbing})
    })
}

export function useCreateFlowStoryboardSync() {
    const scriptPanels = useCreationStore(
        (s) => s.formData.storyboardScript.panels as StoryboardPanel[]
    )
    const videoPanels = useCreationStore(
        (s) => s.formData.storyboardVideo.panels as StoryboardVideoPanel[]
    )
    const dubbingPanels = useCreationStore((s) => s.formData.dubbing.panels as DubbingPanel[])

    const [storyboardScriptTooltipTargetIndex, setStoryboardScriptTooltipTargetIndex] = useState<
        number | null
    >(null)
    const [storyboardScriptTooltipKey, setStoryboardScriptTooltipKey] = useState(0)

    function handleJumpToStoryboardScriptFromVideo(panelIndex: number) {
        const creationMode = useCreationStore.getState().formData.globalSetting?.creationMode
        requestStoryboardImageStepModal(creationMode, panelIndex)
    }

    function clearStoryboardScriptJumpTooltip() {
        setStoryboardScriptTooltipTargetIndex(null)
    }

    function isSameStoryboardScriptStructure(
        next: StoryboardPanel[],
        prev: StoryboardPanel[]
    ): boolean {
        if (next.length !== prev.length) return false
        return next.every((p, i) => p.id === prev[i]?.id)
    }

    function syncVideoAndDubbingFromScriptPanels(scriptPanels: StoryboardPanel[]) {
        applyStoryboardScriptPanelsFromApi(scriptPanels)
    }

    function normalizeVideoAndDubbingTitlesFromScript(scriptPanels: StoryboardPanel[]) {
        if (!scriptPanels?.length) return
        runWithStoryboardPanelSyncLock(() => {
            const renumbered = renumberStoryboardScriptPanelTitles(scriptPanels)
            setStoryboardFormPanels({script: renumbered})
            applyVideoAndDubbingFromScriptInternal(useCreationStore.getState(), renumbered)
        })
    }

    const prevScriptPanelsRef = useRef(scriptPanels)
    useEffect(() => {
        const oldScriptPanels = prevScriptPanelsRef.current
        if (scriptPanels === oldScriptPanels) return
        prevScriptPanelsRef.current = scriptPanels
        if (storyboardPanelSyncDepth > 0) return
        const nextScriptPanels = (scriptPanels || []) as StoryboardPanel[]
        const oldScript = (oldScriptPanels || []) as StoryboardPanel[]

        if (nextScriptPanels.length === 0) {
            runWithStoryboardPanelSyncLock(() => {
                setStoryboardFormPanels({video: [], dubbing: []})
            })
            return
        }

        runWithStoryboardPanelSyncLock(() => {
            const renumbered = renumberStoryboardScriptPanelTitles(nextScriptPanels)
            const titlesChanged = renumbered.some((p, i) => p.title !== nextScriptPanels[i]?.title)
            const structureChanged = !isSameStoryboardScriptStructure(renumbered, oldScript)
            const lengthChanged = nextScriptPanels.length !== oldScript.length
            const shouldSyncVideoAndDubbing = structureChanged || titlesChanged || lengthChanged
            if (structureChanged || titlesChanged) {
                setStoryboardFormPanels({script: renumbered})
            }
            if (shouldSyncVideoAndDubbing) {
                applyVideoAndDubbingFromScriptInternal(useCreationStore.getState(), renumbered)
            }
        })

    }, [scriptPanels])

    const prevVideoPanelsRef = useRef(videoPanels)
    useEffect(() => {
        const oldVideoPanels = prevVideoPanelsRef.current
        if (videoPanels === oldVideoPanels) return
        prevVideoPanelsRef.current = videoPanels
        if (storyboardPanelSyncDepth > 0) return
        const nextVideoPanels = videoPanels || []
        const oldVideo = oldVideoPanels || []
        const state = useCreationStore.getState()
        const scriptPanelsNow = state.formData.storyboardScript.panels as StoryboardPanel[]
        const dubbingPanelsNow = state.formData.dubbing.panels as DubbingPanel[]

        if (nextVideoPanels.length > scriptPanelsNow.length) {
            if (hasPersistedStoryboardScriptPanels(scriptPanelsNow)) {
                runWithStoryboardPanelSyncLock(() => {
                    applyVideoAndDubbingFromScriptInternal(useCreationStore.getState(), scriptPanelsNow)
                })
                return
            }
            const toAdd = nextVideoPanels.length - scriptPanelsNow.length
            const newScripts: StoryboardPanel[] = [...scriptPanelsNow]
            const newDubbing: DubbingPanel[] = [...dubbingPanelsNow]
            for (let i = 0; i < toAdd; i++) {
                const idx = scriptPanelsNow.length + i
                newScripts.push(createDefaultScriptPanel(idx))
                const p = newScripts[newScripts.length - 1]!
                newDubbing.push(createDefaultDubbingPanel(p, idx))
            }
            runWithStoryboardPanelSyncLock(() => {
                setStoryboardFormPanels({
                    script: renumberStoryboardScriptPanelTitles(newScripts),
                    dubbing: newDubbing
                })
            })
            return
        }

        if (nextVideoPanels.length < scriptPanelsNow.length && oldVideo.length > 0) {
            const newIds = new Set((nextVideoPanels as StoryboardVideoPanel[]).map((v) => v.id))
            const removedIndices: number[] = []
            oldVideo.forEach((v, i) => {
                if (!newIds.has(v.id)) removedIndices.push(i)
            })
            if (removedIndices.length > 0) {
                const nextScript = scriptPanelsNow.filter((_, i) => !removedIndices.includes(i))
                const nextDubbing = dubbingPanelsNow.filter((_, i) => !removedIndices.includes(i))
                runWithStoryboardPanelSyncLock(() => {
                    setStoryboardFormPanels({
                        script: renumberStoryboardScriptPanelTitles(nextScript),
                        dubbing: nextDubbing.map((d, i) => ({
                            ...d,
                            title: formatStoryboardDubbingTitle(i, extractStoryboardTitleSuffix(d.title))
                        }))
                    })
                })
            }
        }

    }, [videoPanels])

    const prevDubbingPanelsRef = useRef(dubbingPanels)
    useEffect(() => {
        const oldDubbingPanels = prevDubbingPanelsRef.current
        if (dubbingPanels === oldDubbingPanels) return
        prevDubbingPanelsRef.current = dubbingPanels
        if (storyboardPanelSyncDepth > 0) return
        const nextDubbingPanels = dubbingPanels || []
        const oldDubbing = oldDubbingPanels || []
        const state = useCreationStore.getState()
        const scriptPanelsNow = state.formData.storyboardScript.panels as StoryboardPanel[]
        const videoPanelsNow = state.formData.storyboardVideo.panels as StoryboardVideoPanel[]

        if (nextDubbingPanels.length > scriptPanelsNow.length) {
            if (hasPersistedStoryboardScriptPanels(scriptPanelsNow)) {
                runWithStoryboardPanelSyncLock(() => {
                    applyVideoAndDubbingFromScriptInternal(useCreationStore.getState(), scriptPanelsNow)
                })
                return
            }
            const toAdd = nextDubbingPanels.length - scriptPanelsNow.length
            const newScripts: StoryboardPanel[] = [...scriptPanelsNow]
            const newVideo: StoryboardVideoPanel[] = [...videoPanelsNow]
            for (let i = 0; i < toAdd; i++) {
                const idx = scriptPanelsNow.length + i
                newScripts.push(createDefaultScriptPanel(idx))
                const p = newScripts[newScripts.length - 1]!
                newVideo.push(createDefaultVideoPanel(p, idx))
            }
            runWithStoryboardPanelSyncLock(() => {
                setStoryboardFormPanels({
                    script: renumberStoryboardScriptPanelTitles(newScripts),
                    video: newVideo
                })
            })
            return
        }

        if (nextDubbingPanels.length < scriptPanelsNow.length && oldDubbing.length > 0) {
            const newIds = new Set((nextDubbingPanels as DubbingPanel[]).map((d) => d.id))
            const removedIndices: number[] = []
            oldDubbing.forEach((d, i) => {
                if (!newIds.has(d.id)) removedIndices.push(i)
            })
            if (removedIndices.length > 0) {
                const nextScript = scriptPanelsNow.filter((_, i) => !removedIndices.includes(i))
                const nextVideo = videoPanelsNow.filter((_, i) => !removedIndices.includes(i))
                runWithStoryboardPanelSyncLock(() => {
                    setStoryboardFormPanels({
                        script: renumberStoryboardScriptPanelTitles(nextScript),
                        video: nextVideo.map((v, i) => ({
                            ...v,
                            title: formatStoryboardVideoTitle(i, extractStoryboardTitleSuffix(v.title))
                        }))
                    })
                })
            }
        }

    }, [dubbingPanels])

    return {
        storyboardScriptTooltipTargetIndex,
        setStoryboardScriptTooltipTargetIndex,
        storyboardScriptTooltipKey,
        setStoryboardScriptTooltipKey,
        handleJumpToStoryboardScriptFromVideo,
        clearStoryboardScriptJumpTooltip,
        syncVideoAndDubbingFromScriptPanels,
        normalizeVideoAndDubbingTitlesFromScript
    }
}
