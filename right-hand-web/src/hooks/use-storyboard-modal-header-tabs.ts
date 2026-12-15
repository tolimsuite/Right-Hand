'use client'

import {useEffect, useRef, useState} from 'react'
import {useCreationStore} from '@/stores/canvas/creation'
import type {StoryboardRecordListType, StoryboardRecordRow} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import {
    buildStoryboardModalHeaderTabs,
    type StoryboardModalHeaderTab,
    type StoryboardModalSceneMeta
} from '@/utils/storyboard-modal-header-tabs'
import {fetchProjectStoryboardRecords} from '@/utils/storyboard-record-batch'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'

type HeaderTabOptions = {
    resolveFallbackThumbnailUrl?: (sceneIndex: number) => string
    resolveDubbingConfigured?: (sceneIndex: number, composeRows: StoryboardRecordRow[]) => boolean
}

export function useStoryboardModalHeaderTabs(options: {
    open: boolean
    recordType: StoryboardRecordListType
    scenes: () => StoryboardModalSceneMeta[]
    route: RouteLikeLocation
    headerOptions?: HeaderTabOptions | (() => HeaderTabOptions | undefined)
    autoRefreshOnOpen?: boolean
}): {
    headerTabs: StoryboardModalHeaderTab[]
    headerLoading: boolean
    projectRecordRows: StoryboardRecordRow[]
    refreshHeaderTabs: (force?: boolean) => Promise<void>
} {
    const [headerTabs, setHeaderTabsState] = useState<StoryboardModalHeaderTab[]>([])
    const headerTabsRef = useRef<StoryboardModalHeaderTab[]>(headerTabs)
    const setHeaderTabs = (v: StoryboardModalHeaderTab[]) => {
        headerTabsRef.current = v
        setHeaderTabsState(v)
    }

    const [headerLoading, setHeaderLoading] = useState(false)
    const [projectRecordRows, setProjectRecordRowsState] = useState<StoryboardRecordRow[]>([])
    const projectRecordRowsRef = useRef<StoryboardRecordRow[]>(projectRecordRows)
    const setProjectRecordRows = (v: StoryboardRecordRow[]) => {
        projectRecordRowsRef.current = v
        setProjectRecordRowsState(v)
    }

    const autoRefreshOnOpen = options.autoRefreshOnOpen !== false
    const loadGenRef = useRef(0)

    const optionsRef = useRef(options)
    optionsRef.current = options

    async function refreshHeaderTabs(force?: boolean) {
        const gen = ++loadGenRef.current
        const sceneList = optionsRef.current.scenes()
        if (!sceneList.length) {
            setHeaderTabs([])
            setProjectRecordRows([])
            return
        }

        setHeaderLoading(true)
        try {
            const ctx = await resolveStoryScriptSaveContext(
                useCreationStore.getState(),
                optionsRef.current.route
            )
            if (!ctx || gen !== loadGenRef.current) return

            const rows = await fetchProjectStoryboardRecords(ctx, optionsRef.current.recordType, {force})
            if (gen !== loadGenRef.current) return

            setProjectRecordRows(rows)
            const headerOptions = optionsRef.current.headerOptions
            const extra = typeof headerOptions === 'function' ? headerOptions() : headerOptions
            setHeaderTabs(
                buildStoryboardModalHeaderTabs(sceneList, rows, optionsRef.current.recordType, extra)
            )
        } catch {
            if (gen !== loadGenRef.current) return
            setProjectRecordRows([])
            const headerOptions = optionsRef.current.headerOptions
            const extra = typeof headerOptions === 'function' ? headerOptions() : headerOptions
            setHeaderTabs(
                buildStoryboardModalHeaderTabs(sceneList, [], optionsRef.current.recordType, extra)
            )
        } finally {
            if (gen === loadGenRef.current) setHeaderLoading(false)
        }
    }

    const refreshRef = useRef(refreshHeaderTabs)
    refreshRef.current = refreshHeaderTabs

    useEffect(() => {
        if (options.open) {
            if (autoRefreshOnOpen) void refreshRef.current(true)
        } else {
            loadGenRef.current += 1
            setHeaderTabs([])
            setProjectRecordRows([])
            setHeaderLoading(false)
        }
    }, [options.open])

    return {
        headerTabs,
        headerLoading,
        projectRecordRows,
        refreshHeaderTabs
    }
}
