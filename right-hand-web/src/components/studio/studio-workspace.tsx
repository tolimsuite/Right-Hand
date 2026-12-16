'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {readCanvasHomeAssistantDraft, readCanvasHomeAssistantLaunch} from '@/utils/canvas/canvas-home-assistant-draft'
import dynamic from 'next/dynamic'
import {Button, Result} from 'antd'
import {useStudioWorkspace} from '@/hooks/studio/use-workspace'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {Canvas as StudioCanvas} from '@/components/canvas/canvas'
import {StudioLeftPanel} from './shell/studio-left-panel'
import {StudioRightPanel} from './shell/studio-right-panel'
import {useCanvasModelPreload as useStudioCanvasModelPreload} from '@/hooks/studio/use-catalog'
import {StudioTopbar} from './shell/studio-topbar'
import type {Mode as StudioMode} from '@/types'
import {StudioFirstVisitGuide} from './studio-first-visit-guide'
import {DirectorStageBoundary, DirectorStageLoading} from './director/director-stage-transition'
import {usePanelPresence as useStudioPanelPresence} from '@/hooks/studio/use-panel-presence'
import {StudioSkillWorkspaceProvider} from './skills/studio-skill-workspace-provider'
import {StudioFreeThemeProvider} from './theme/studio-free-theme-provider'
import {StudioChromeProvider} from './shell/studio-chrome-slot'
import {CanvasLiquidOrb as StudioCanvasLiquidOrb} from '@/components/canvas/chrome/canvas-liquid-orb'
import {StudioCanvasEmptyOrb} from './shell/studio-canvas-empty-orb'
import {useStudioRemoteTaskRecovery} from '@/hooks/studio/use-remote-task-recovery'
import {CanvasProjectRuntimeProvider} from './free/canvas-project-runtime-context'
import {StudioReadOnlyTopbar} from './shell/studio-read-only-topbar'
import {canvasPublicationHref} from '@/utils/canvas/canvas-publication-navigation'
import type {CanvasPublicationSource} from '@/hooks/studio/use-canvas-publication-workspace'
import {AppLoadingIndicator} from '@/components/share/feedback/app-loading-indicator'
import {isStudioDefaultWorkspaceTitle} from '@/utils/studio/studio-compatibility'

const DirectorStage = dynamic(() => import('./director/director-stage'), {
    ssr: false,
    loading: DirectorStageLoading
})
const StudioSmartEditEditor = dynamic(() => import('@/components/canvas/node/smart-edit/smart-edit-editor'), {
    ssr: false
})
const WORKSPACE_LOADING_MIN_MS = 680

export function StudioWorkspace(props: Parameters<typeof StudioWorkspaceContent>[0]) {
    useTranslation()
    return (
        <StudioFreeThemeProvider enabled={props.studioMode === 'free'} syncWithSiteTheme={props.studioMode === 'free'}>
            <StudioChromeProvider>
                <StudioWorkspaceContent {...props} />
            </StudioChromeProvider>
        </StudioFreeThemeProvider>
    )
}

function StudioWorkspaceContent({
    scopeKey,
    displayTitle,
    perfNodeCount,
    studioMode,
    projectId,
    canvasProjectId,
    publication,
    readOnly = false
}: {
    scopeKey: string
    displayTitle: string
    perfNodeCount?: number
    studioMode: StudioMode
    projectId: number | null
    canvasProjectId?: string | null
    publication?: CanvasPublicationSource
    episodeId: number | null
    readOnly?: boolean
}) {
    const translate = useTranslation()
    const loading = useStudioUiStore((state) => state.loading)
    const hydrated = useStudioUiStore((state) => state.hydrated)
    const hydratedScope = useStudioUiStore((state) => state.scopeKey)
    const loadError = useStudioUiStore((state) => state.loadError)
    const title = useStudioUiStore((state) => state.title)
    const setTitle = useStudioUiStore((state) => state.setTitle)
    const directorOpenNodeId = useStudioUiStore((state) => state.directorOpenNodeId)
    const closeDirector = useStudioUiStore((state) => state.closeDirector)
    const rightCollapsed = useStudioUiStore((state) => state.rightCollapsed)
    const {saveNow, canvasRuntime, publicationLoading} = useStudioWorkspace(scopeKey, {
        perfNodeCount,
        studioMode,
        projectId,
        readOnly,
        canvasProjectId,
        publication
    })
    const effectiveReadOnly = readOnly || Boolean(publication) || Boolean(canvasRuntime && !canvasRuntime.canEdit)
    useStudioCanvasModelPreload(studioMode === 'free' && Boolean(canvasRuntime) && !effectiveReadOnly)
    useStudioRemoteTaskRecovery(!effectiveReadOnly)
    const {rendered: rightPanelRendered} = useStudioPanelPresence(!rightCollapsed)
    const loadedCanvasProjectId = canvasRuntime?.project?.projectId
    const workspaceLoading = loading || publicationLoading || hydratedScope !== scopeKey
    const [loadingElapsed, setLoadingElapsed] = useState(() => !workspaceLoading)
    const loadingStartedAtRef = useRef(performance.now())

    useEffect(() => {
        if (workspaceLoading) {
            loadingStartedAtRef.current = performance.now()
            setLoadingElapsed(false)
            return
        }

        const remaining = WORKSPACE_LOADING_MIN_MS - (performance.now() - loadingStartedAtRef.current)
        if (remaining <= 0) {
            setLoadingElapsed(true)
            return
        }

        const timer = window.setTimeout(() => setLoadingElapsed(true), remaining)
        return () => window.clearTimeout(timer)
    }, [scopeKey, workspaceLoading])

    useEffect(() => {
        if (
            studioMode === 'free' &&
            hydrated &&
            !loading &&
            hydratedScope === scopeKey &&
            canvasProjectId &&
            String(loadedCanvasProjectId) === canvasProjectId &&
            (readCanvasHomeAssistantLaunch(canvasProjectId) || readCanvasHomeAssistantDraft(canvasProjectId))
        ) {
            useStudioUiStore.getState().setRightCollapsed(false)
        }
    }, [studioMode, hydrated, loading, hydratedScope, scopeKey, canvasProjectId, loadedCanvasProjectId])

    useEffect(() => {
        if (!shouldApplyStudioWorkspaceDisplayTitle(studioMode, hydrated, title, displayTitle)) return
        setTitle(displayTitle)
    }, [displayTitle, hydrated, setTitle, studioMode, title])

    useEffect(() => {
        const preventBrowserPageZoom = (event: WheelEvent) => {
            if (event.ctrlKey || event.metaKey) event.preventDefault()
        }
        window.addEventListener('wheel', preventBrowserPageZoom, {capture: true, passive: false})
        return () => window.removeEventListener('wheel', preventBrowserPageZoom, {capture: true})
    }, [])

    if (workspaceLoading || !loadingElapsed) {
        return (
            <div
                className="app-loading-screen"
                role="status"
                aria-live="polite"
                aria-label={translate('components.studio.studio.workspace.c85f7c96')}
            >
                <AppLoadingIndicator
                    label={translate('components.studio.studio.workspace.61bdf163')}
                    detail={translate('components.studio.studio.workspace.46ab1f26')}
                />
            </div>
        )
    }

    if (loadError) {
        return (
            <div className="studio-loading-screen">
                <Result
                    status="error"
                    title={translate('components.studio.studio.workspace.a3b26bd3')}
                    subTitle={loadError}
                    extra={
                        <Button type="primary" onClick={() => window.location.reload()}>
                            {translate('components.studio.studio.workspace.ca03b1cf')}
                        </Button>
                    }
                />
            </div>
        )
    }

    const workspace = (
        <div
            className={`canvas-workspace canvas-workspace--${studioMode}${effectiveReadOnly ? ' canvas-workspace--public-readonly' : ''} h-dvh w-full max-w-full overflow-hidden`}
            data-readonly-project-preview={readOnly ? 'true' : undefined}
        >
            {effectiveReadOnly ? (
                <StudioReadOnlyTopbar
                    title={title}
                    backHref={
                        publication
                            ? canvasPublicationHref(publication.publicationId, {history: publication.history})
                            : '/canvas'
                    }
                />
            ) : (
                <StudioTopbar canvasRuntime={canvasRuntime} />
            )}
            <div className="canvas-workspace__body">
                {!effectiveReadOnly ? <StudioLeftPanel /> : null}
                <StudioCanvas onSave={saveNow} readOnly={effectiveReadOnly} />
                {!effectiveReadOnly ? <StudioRightPanel canvasProjectId={canvasProjectId} /> : null}
            </div>
            {studioMode === 'free' && !effectiveReadOnly ? (
                <StudioCanvasLiquidOrb key={scopeKey} scopeKey={scopeKey} panelPresent={rightPanelRendered} />
            ) : null}
            {studioMode === 'free' && !effectiveReadOnly ? <StudioCanvasEmptyOrb /> : null}
            {!effectiveReadOnly ? <StudioFirstVisitGuide /> : null}
            {studioMode === 'free' && !effectiveReadOnly ? <StudioSmartEditEditor scopeKey={scopeKey} /> : null}
            {!effectiveReadOnly && directorOpenNodeId ? (
                <DirectorStageBoundary key={directorOpenNodeId} onClose={closeDirector}>
                    <DirectorStage nodeId={directorOpenNodeId} />
                </DirectorStageBoundary>
            ) : null}
        </div>
    )
    const scopedWorkspace =
        studioMode === 'free' && !effectiveReadOnly ? (
            <StudioSkillWorkspaceProvider>{workspace}</StudioSkillWorkspaceProvider>
        ) : (
            workspace
        )
    return canvasRuntime ? (
        <CanvasProjectRuntimeProvider value={canvasRuntime}>{scopedWorkspace}</CanvasProjectRuntimeProvider>
    ) : (
        scopedWorkspace
    )
}

export function shouldApplyStudioWorkspaceDisplayTitle(
    studioMode: StudioMode,
    hydrated: boolean,
    title: string,
    displayTitle: string
): boolean {
    const isDefaultTitle = isStudioDefaultWorkspaceTitle(title)
    return studioMode === 'free' && hydrated && isDefaultTitle && Boolean(displayTitle)
}
