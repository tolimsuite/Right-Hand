'use client'

import {useTranslation} from '@/locales'
import {message, Modal} from 'antd'
import {useCallback, useEffect, useRef, useState} from 'react'
import {getRouteLikeSnapshot, useRouteLike} from '@/hooks/use-route-like'
import {useCreationStore} from '@/stores/canvas/creation'
import {resolveStoryScriptEditorHtmlAfterApiLoad, storyScriptOriginalTextForApi} from '@/utils/html-plain'
import {
    getStoryScriptAutoSaveCoordinator,
    type StoryScriptAutoSaveCoordinator,
    type StoryScriptFlushResult,
    type StoryScriptPersistenceState
} from '@/utils/story-script-persistence'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'

const INITIAL_STATE: StoryScriptPersistenceState = {
    status: 'saved',
    lastSavedAt: null,
    errorMessage: null,
    conflict: null
}

export function useStoryScriptAutoSave(applyEditorContent?: (html: string) => void) {
    const translate = useTranslation()
    const route = useRouteLike()
    const projectId = useCreationStore((state) => state.currentProjectId)
    const episodeId = useCreationStore((state) => state.currentEpisodeId)
    const projectType = useCreationStore((state) => state.currentProjectType)
    const [saveState, setSaveState] = useState<StoryScriptPersistenceState>(INITIAL_STATE)
    const coordinatorRef = useRef<StoryScriptAutoSaveCoordinator | null>(null)
    const pendingEdits = useRef<Promise<StoryScriptAutoSaveCoordinator | null>>(Promise.resolve(null))
    const dialogOpenRef = useRef(false)
    const applyEditorContentRef = useRef(applyEditorContent)

    useEffect(() => {
        applyEditorContentRef.current = applyEditorContent
    }, [applyEditorContent])

    useEffect(() => {
        let active = true
        let unsubscribe: (() => void) | undefined

        void resolveStoryScriptSaveContext(useCreationStore.getState(), route).then((ctx) => {
            if (!ctx || !active) return

            const coordinator = getStoryScriptAutoSaveCoordinator(ctx)
            coordinatorRef.current = coordinator
            unsubscribe = coordinator.subscribe(() => setSaveState(coordinator.getState()))
            setSaveState(coordinator.getState())
        })

        return () => {
            active = false
            unsubscribe?.()
            coordinatorRef.current = null
        }
    }, [route, projectId, episodeId, projectType])

    const queueEdit = useCallback((html: string) => {
        const scope = resolveStoryScriptSaveContext(useCreationStore.getState(), getRouteLikeSnapshot())
        const text = storyScriptOriginalTextForApi(html)
        pendingEdits.current = pendingEdits.current.then(async (previous) => {
            const ctx = await scope
            if (!ctx) return previous

            const coordinator = getStoryScriptAutoSaveCoordinator(ctx)
            if (previous && previous !== coordinator) void previous.flush()
            coordinator.updateContent(text)
            return coordinator
        })
    }, [])

    const flushAutoSave = useCallback(async (): Promise<StoryScriptFlushResult> => {
        const displayed = coordinatorRef.current
        const edited = await pendingEdits.current
        if (edited && displayed && edited !== displayed) void edited.flush()
        return (displayed ?? edited)?.flush() ?? 'clean'
    }, [])

    useEffect(() => {
        const handleVisibilityChange = () => {
            if (document.visibilityState === 'hidden') void flushAutoSave()
        }
        const handlePageHide = () => {
            void flushAutoSave()
        }
        const handleOnline = () => {
            void flushAutoSave()
        }
        document.addEventListener('visibilitychange', handleVisibilityChange)
        window.addEventListener('pagehide', handlePageHide)
        window.addEventListener('online', handleOnline)
        return () => {
            document.removeEventListener('visibilitychange', handleVisibilityChange)
            window.removeEventListener('pagehide', handlePageHide)
            window.removeEventListener('online', handleOnline)
            void flushAutoSave()
        }
    }, [flushAutoSave])

    useEffect(() => {
        const coordinator = coordinatorRef.current
        if (!saveState.conflict || !coordinator || dialogOpenRef.current) return
        dialogOpenRef.current = true
        Modal.confirm({
            title: translate('components.supporting.hooks.use.story.script.auto.save.978ffac3'),
            content: translate('components.supporting.hooks.use.story.script.auto.save.0e818d64'),
            okText: translate('components.supporting.hooks.use.story.script.auto.save.3b614400'),
            cancelText: translate('components.supporting.hooks.use.story.script.auto.save.81e1f99b'),
            closable: false,
            maskClosable: false,
            onOk: async () => {
                const result = await coordinator.keepLocalAfterConflict()
                if (result === 'error') {
                    message.error(
                        coordinator.getState().errorMessage ||
                            translate('components.supporting.hooks.use.story.script.auto.save.d31bfc4c')
                    )
                    return Promise.reject()
                }
                if (result === 'conflict') {
                    message.warning(translate('components.supporting.hooks.use.story.script.auto.save.a05762a9'))
                    return Promise.reject()
                }
            },
            onCancel: () => {
                const server = coordinator.useServerAfterConflict()
                const html = resolveStoryScriptEditorHtmlAfterApiLoad(String(server?.originalText ?? ''), '')
                applyEditorContentRef.current?.(html)
            },
            afterClose: () => {
                dialogOpenRef.current = false
            }
        })
    }, [saveState.conflict])

    return {queueEdit, flushAutoSave, saveState}
}
