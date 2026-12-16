'use client'

import {Activity, useEffect, useLayoutEffect, useRef, useState} from 'react'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {usePanelPresence as useStudioPanelPresence} from '@/hooks/studio/use-panel-presence'
import {StudioFreeAgentPanel} from './studio-free-agent-panel'
import {StudioCanvasAssistantPanel} from './studio-canvas-assistant-panel'
import {StudioLocalAssistantPanel} from './studio-local-assistant-panel'
import {OverlayActiveContext as StudioOverlayActiveContext} from '@/hooks/studio/use-escape-layer'

export function StudioRightPanel({
    readOnly = false,
    canvasProjectId
}: {
    readOnly?: boolean
    canvasProjectId?: string | null
}) {
    const collapsed = useStudioUiStore((state) => state.rightCollapsed)
    const setCollapsed = useStudioUiStore((state) => state.setRightCollapsed)
    const {rendered, exiting} = useStudioPanelPresence(!collapsed)
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    const [openedScope, setOpenedScope] = useState<string>()
    const restoreOrbFocus = useRef(false)

    useEffect(() => {
        if (!collapsed) setOpenedScope(scopeKey)
    }, [collapsed, scopeKey])

    useLayoutEffect(() => {
        if (rendered || !restoreOrbFocus.current) return
        restoreOrbFocus.current = false
        const frame = requestAnimationFrame(() => {
            if (document.activeElement === document.body) {
                document
                    .querySelector<HTMLButtonElement>('[data-guide="liquid-orb"]:not([hidden])')
                    ?.focus({preventScroll: true})
            }
        })
        return () => cancelAnimationFrame(frame)
    }, [rendered])

    if (readOnly || (!rendered && openedScope !== scopeKey)) return null

    return (
        <StudioOverlayActiveContext.Provider value={!collapsed}>
            <Activity key={scopeKey} mode={rendered ? 'visible' : 'hidden'}>
                <StudioFreeAgentPanel exiting={exiting}>
                    {(panelProps) =>
                        canvasProjectId ? (
                            <StudioCanvasAssistantPanel
                                {...panelProps}
                                key={canvasProjectId}
                                canvasProjectId={canvasProjectId}
                                onClose={() => {
                                    restoreOrbFocus.current = true
                                    setCollapsed(true)
                                }}
                            />
                        ) : (
                            <StudioLocalAssistantPanel
                                {...panelProps}
                                onClose={() => {
                                    restoreOrbFocus.current = true
                                    setCollapsed(true)
                                }}
                            />
                        )
                    }
                </StudioFreeAgentPanel>
            </Activity>
        </StudioOverlayActiveContext.Provider>
    )
}
