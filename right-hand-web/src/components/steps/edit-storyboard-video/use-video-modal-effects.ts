'use client'

import {useEffect, useRef} from 'react'
import {useCreateFlowScopeChangedResume} from '@/hooks/use-create-flow-live-gen-resume'
import {activeStoryboardVideoModalOwnedFollowIds} from '@/hooks/use-storyboard-video-batch-generate'
import {useVideoPlaybackSpaceShortcut} from '@/hooks/use-video-playback-space-shortcut'
import type {StoryboardPanel} from '@/types/creation'
import {storyboardPromptHtmlToPlain} from '@/utils/storyboard-prompt-asset-ref'
import {plainHasVideoLabeledParamFields} from '@/utils/storyboard-prompt-param-ref'
import type {VideoModalCtx} from './types'
import {removeVideoModalGlobalListeners, syncVideoModalOpenLifecycle} from './video-modal-lifecycle'

interface EffectDeps {
    open: boolean
    sceneIndex: number
    scenesLength: number
    scriptPanelsValue: StoryboardPanel[]
    creationModeValue: string
    currentVideosValue: any[] | undefined
    currentStoryboardIdValue: number | null
    activeVideoModelValue: string
    showAudioValue: boolean
    i2vOptionsValue: unknown
    multiOptionsValue: unknown
    edgeOptionsValue: unknown
    gridOptionsValue: unknown
    multiParamGroupsValue: unknown
    videoGroupsValue: unknown
    syncLeftActiveTabForCreationMode: (preferPrimary?: boolean) => void
}

export function useVideoModalEffects(ctx: VideoModalCtx, deps: EffectDeps): void {
    const firstRunGate = useRef<Record<string, boolean>>({})

    function skipFirst(key: string): boolean {
        if (!firstRunGate.current[key]) {
            firstRunGate.current[key] = true
            return true
        }
        return false
    }

    useEffect(() => {
        if (skipFirst('selectReferenceModalOpen')) return
        if (ctx.selectReferenceModalOpen.get()) void ctx.refreshStepPanelImagesForReference()
    }, [ctx.selectReferenceModalOpen.value])

    useEffect(() => {
        if (skipFirst('currentSceneIndex')) return
        ctx.pauseAllVideoPreviews()
        ctx.playingVideoIdx.set(-1)
        ctx.clearVideoPreviewRefs()
        ctx.videoPreviewMediaReady.set({})
        if (ctx.selectReferenceModalOpen.get()) void ctx.refreshStepPanelImagesForReference()
        if (ctx.selectEdgeFrameModalOpen.get()) void ctx.refreshStepPanelImagesForReference()
    }, [ctx.currentSceneIndex.value])

    useEffect(() => {
        if (skipFirst('scriptPanelsImages')) return
        ctx.stepPanelImagesCache.set({})
        if (ctx.selectReferenceModalOpen.get()) {
            void ctx.refreshStepPanelImagesForReference()
        }
    }, [deps.scriptPanelsValue])

    useEffect(() => {
        if (skipFirst('selectEdgeFrameModalOpen')) return
        if (ctx.selectEdgeFrameModalOpen.get()) void ctx.refreshStepPanelImagesForReference()
    }, [ctx.selectEdgeFrameModalOpen.value])

    useEffect(() => {
        if (skipFirst('edgeVideoPrompt')) return
        ctx.saveEdgeVideoPromptToCache(ctx.currentStoryboardId())
    }, [ctx.edgeVideoPrompt.value])

    useEffect(() => {
        if (skipFirst('activeVideoModel')) return
        ctx.syncVideoSettingsToModel()
        ctx.applyRecommendedVideoDuration()
    }, [deps.activeVideoModelValue])

    useEffect(() => {
        if (skipFirst('videoConfigShowAudio')) return
        if (!deps.showAudioValue) {
            ctx.videoAudio.set('silent')
            return
        }
        const saved = ctx.store().storyboardVideoGenerateSettings.soundEffects
        if (saved === 'with-sound') ctx.videoAudio.set('with_audio')
        else if (saved === 'none') ctx.videoAudio.set('silent')
        else ctx.videoAudio.set('with_audio')
    }, [deps.showAudioValue])

    useEffect(() => {
        if (skipFirst('i2vOptions')) return
        ctx.reapplyVideoModelDefaultIfEmpty()
    }, [deps.i2vOptionsValue])
    useEffect(() => {
        if (skipFirst('multiOptions')) return
        ctx.reapplyVideoModelDefaultIfEmpty()
    }, [deps.multiOptionsValue])
    useEffect(() => {
        if (skipFirst('edgeOptions')) return
        ctx.reapplyVideoModelDefaultIfEmpty()
    }, [deps.edgeOptionsValue])
    useEffect(() => {
        if (skipFirst('gridOptions')) return
        ctx.reapplyVideoModelDefaultIfEmpty()
    }, [deps.gridOptionsValue])

    useEffect(() => {
        if (skipFirst('leftActiveTab')) return
        ctx.syncVideoSettingsToModel()
        ctx.applyRecommendedVideoDuration()
    }, [ctx.leftActiveTab.value])

    useEffect(() => {
        if (skipFirst('projectCreationMode')) return
        deps.syncLeftActiveTabForCreationMode()
    }, [deps.creationModeValue])

    const prevOpenSmallRef = useRef<boolean | undefined>(undefined)
    useEffect(() => {
        const wasOpen = prevOpenSmallRef.current
        prevOpenSmallRef.current = deps.open
        if (deps.open) {
            deps.syncLeftActiveTabForCreationMode(true)
            return
        }
        if (!wasOpen) return
        const sid = Number(ctx.props().scenes[ctx.currentSceneIndex.get()]?.storyboardId)
        if (Number.isFinite(sid) && sid > 0) {
            activeStoryboardVideoModalOwnedFollowIds.delete(sid)
        }
    }, [deps.open])

    useEffect(() => {
        if (skipFirst('propsSceneIndex')) return
        ctx.currentSceneIndex.set(deps.sceneIndex)
    }, [deps.sceneIndex])

    const onGlobalTasksUpdatedRef = useRef(() => ctx.handleGlobalTasksUpdatedForVideoModal())
    const onVideoGenSettledRef = useRef((e: Event) => ctx.handleStoryboardVideoGenSettledEvent(e))

    useEffect(() => {
        const onTasks = onGlobalTasksUpdatedRef.current
        const onSettled = onVideoGenSettledRef.current
        const refreshTimer = syncVideoModalOpenLifecycle(ctx, {
            open: deps.open,
            sceneIndex: deps.sceneIndex,
            onGlobalTasksUpdated: onTasks,
            onVideoGenSettled: onSettled
        })
        return () => {
            if (refreshTimer != null) window.clearTimeout(refreshTimer)
        }
    }, [deps.open])

    useEffect(() => {
        const onTasks = onGlobalTasksUpdatedRef.current
        const onSettled = onVideoGenSettledRef.current
        return () => {
            if (typeof window === 'undefined') return
            removeVideoModalGlobalListeners(onTasks, onSettled)
        }
    }, [])

    useEffect(() => {
        if (skipFirst('scenesLength')) return
        if (!ctx.props().open) return
        const timer = setTimeout(() => ctx.sceneTabBarRef.current?.refresh(), 0)
        return () => clearTimeout(timer)
    }, [deps.scenesLength])

    const prevStoryboardTupleRef = useRef<[number | null, number] | undefined>(undefined)
    useEffect(() => {
        const prev = prevStoryboardTupleRef.current
        prevStoryboardTupleRef.current = [deps.currentStoryboardIdValue, ctx.currentSceneIndex.get()]
        if (prev === undefined) return
        if (!ctx.props().open) return
        const prevStoryboardId = prev[0]
        if (deps.currentStoryboardIdValue === prevStoryboardId) return
        if (prevStoryboardId) {
            ctx.saveEdgeVideoPromptToCache(prevStoryboardId)
            ctx.edgeFrameImagesByStoryboardId.set({
                ...ctx.edgeFrameImagesByStoryboardId.get(),
                [String(prevStoryboardId)]: {
                    first: ctx.firstFrameImage.get(),
                    last: ctx.lastFrameImage.get()
                }
            })
        }
        if (deps.currentStoryboardIdValue !== prevStoryboardId && prevStoryboardId !== undefined) {
            ctx.resetStoryboardReferenceState()
            if (deps.currentStoryboardIdValue) {
                const cached = ctx.edgeFrameImagesByStoryboardId.get()[String(deps.currentStoryboardIdValue)]
                ctx.firstFrameImage.set(cached?.first ?? null)
                ctx.lastFrameImage.set(cached?.last ?? null)
            } else {
                ctx.firstFrameImage.set(null)
                ctx.lastFrameImage.set(null)
            }
            ctx.applyDefaultStoryboardReferenceImages(ctx.currentSceneIndex.get())
        }
    }, [deps.currentStoryboardIdValue, ctx.currentSceneIndex.value])

    useEffect(() => {
        if (skipFirst('videoPromptParamGroups')) return
        const timer = setTimeout(() => {
            if (ctx.videoPromptProgrammaticSyncDepth.get() > 0) return
            if (!ctx.imageToVideoPrompt.get()) return
            const plain = storyboardPromptHtmlToPlain(ctx.imageToVideoPrompt.get())
            if (!plainHasVideoLabeledParamFields(plain)) return
            ctx.applyVideoParamSelectionsFromPlain(plain)
        }, 0)
        return () => clearTimeout(timer)
    }, [deps.videoGroupsValue])

    useEffect(() => {
        const list = deps.currentVideosValue || []
        if (!list.length) {
            ctx.selectedVideoIdx.set(0)
            return
        }
        if (ctx.selectedVideoIdx.get() >= list.length) {
            ctx.selectedVideoIdx.set(list.length - 1)
        }
    }, [deps.currentVideosValue])

    const canToggleVideoPreviewWithSpace =
        deps.open && ctx.currentSceneVideos().some((video: any) => Boolean(video?.url))
    useVideoPlaybackSpaceShortcut(canToggleVideoPreviewWithSpace, () =>
        ctx.toggleSelectedVideoPreviewPlayback()
    )

    useCreateFlowScopeChangedResume(() => {
        if (!ctx.props().open) return
        const si = ctx.currentSceneIndex.get()
        void (async () => {
            await ctx.ensureModalVideoLoadingRestored(si)
            void ctx.restoreStoryboardVideoPromptGenerateIfNeeded(si)
            void ctx.restoreStoryboardVideoGenerateIfNeeded(si)
        })()
    })
}
