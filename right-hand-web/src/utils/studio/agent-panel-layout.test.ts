import {describe, expect, it} from 'vitest'
import {
    readStudioAgentPanelLayout,
    STUDIO_AGENT_PANEL_STORAGE_KEY,
    studioAgentPanelViewportAboveDock,
    visibleStudioAgentPanelViewport
} from './agent-panel-layout'

const viewport = {width: 1440, height: 852}

function readStoredLayout(values: Record<string, string>) {
    return readStudioAgentPanelLayout(viewport, {
        getItem: (key) => values[key] ?? null
    })
}

describe('studio agent panel layout', () => {
    it('opens as a floating panel when no layout has been saved', () => {
        expect(readStoredLayout({}).mode).toBe('floating')
    })

    it('restores a docked panel after the user chooses that layout', () => {
        const layout = readStoredLayout({
            [STUDIO_AGENT_PANEL_STORAGE_KEY]: JSON.stringify({
                mode: 'docked',
                dockedWidth: 520
            })
        })

        expect(layout.mode).toBe('docked')
        expect(layout.dockedWidth).toBe(520)
    })

    it('ignores the previous default layout storage version', () => {
        const layout = readStoredLayout({
            'right_hand:studio_agent_panel_layout:v1': JSON.stringify({
                mode: 'docked',
                dockedWidth: 520
            })
        })

        expect(layout.mode).toBe('floating')
    })

    it('pulls a saved floating rect back inside the visible workspace', () => {
        const layout = readStoredLayout({
            [STUDIO_AGENT_PANEL_STORAGE_KEY]: JSON.stringify({
                mode: 'floating',
                floatingRect: {
                    x: 1200,
                    y: 760,
                    width: 620,
                    height: 680
                }
            })
        })

        expect(layout.floatingRect.x + layout.floatingRect.width).toBeLessThanOrEqual(viewport.width)
        expect(layout.floatingRect.y + layout.floatingRect.height).toBeLessThanOrEqual(viewport.height)
    })

    it('limits the workspace to the currently visible browser viewport', () => {
        expect(
            visibleStudioAgentPanelViewport(
                {width: 1460, height: 875, left: 0, top: 56},
                {width: 1460, height: 600, offsetLeft: 0, offsetTop: 0}
            )
        ).toEqual({width: 1460, height: 544})
    })

    it('keeps the full workspace bounds without a visual viewport', () => {
        expect(visibleStudioAgentPanelViewport({width: 1460, height: 875, left: 0, top: 56})).toEqual({
            width: 1460,
            height: 875
        })
    })

    it('keeps a saved floating panel above the canvas dock', () => {
        const canvasViewport = studioAgentPanelViewportAboveDock({width: 1460, height: 875, left: 0, top: 56}, 62)
        const layout = readStudioAgentPanelLayout(canvasViewport, {
            getItem: () =>
                JSON.stringify({
                    mode: 'floating',
                    floatingRect: {
                        x: 14,
                        y: 19,
                        width: 588,
                        height: 805
                    }
                })
        })

        expect(canvasViewport).toEqual({width: 1460, height: 813})
        expect(layout.floatingRect.height).toBe(785)
        expect(layout.floatingRect.y + layout.floatingRect.height).toBe(799)
    })
})
