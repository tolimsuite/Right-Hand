'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover} from './canvas-popover'
import {memo, useCallback, useState} from 'react'
import {Button} from 'antd'
import {
    AimOutlined,
    ApartmentOutlined,
    AppstoreOutlined,
    CompressOutlined,
    LayoutOutlined,
    MinusOutlined,
    MoonOutlined,
    NodeIndexOutlined,
    PlusOutlined,
    SunOutlined,
    ZoomInOutlined,
    ZoomOutOutlined
} from '@ant-design/icons'
import {useReactFlow, useViewportStore} from '@xyflow/react'
import {useUiStore} from '@/stores/canvas/ui'
import {filterFlowCanvasVisibleNodes} from '@/utils/studio/flow-canvas-projection'
import {nodeDimensions} from '@/utils/studio/node-lod'
import {CanvasTooltip} from './canvas-tooltip'
import {useTheme} from '@/styles/antd-style'

const ZOOM_PRESETS = [0.25, 0.5, 0.75, 1, 1.25, 1.5, 2] as const

function CanvasControlsComponent({readOnly = false}: {readOnly?: boolean}) {
    const translate = useTranslation()
    const {themeMode, setThemeMode, isDarkMode} = useTheme()
    const themeModeLabel =
        themeMode === 'auto'
            ? translate('components.canvas.chrome.canvas.controls.34c3352a')
            : themeMode === 'light'
              ? translate('components.canvas.chrome.canvas.controls.aaaa3236')
              : translate('components.canvas.chrome.canvas.controls.3165884f')
    const nextThemeMode = themeMode === 'auto' ? 'light' : themeMode === 'light' ? 'dark' : 'auto'
    const nextThemeModeLabel =
        nextThemeMode === 'auto'
            ? translate('components.canvas.chrome.canvas.controls.34c3352a')
            : nextThemeMode === 'light'
              ? translate('components.canvas.chrome.canvas.controls.aaaa3236')
              : translate('components.canvas.chrome.canvas.controls.3165884f')
    const currentDisplayThemeLabel = isDarkMode
        ? translate('components.canvas.chrome.canvas.controls.3165884f')
        : translate('components.canvas.chrome.canvas.controls.aaaa3236')
    const currentThemeLabel =
        themeMode === 'auto'
            ? translate('components.canvas.chrome.canvas.controls.themeCurrentAuto', {p0: currentDisplayThemeLabel})
            : translate('components.canvas.chrome.canvas.controls.themeCurrentFixed', {p0: themeModeLabel})
    const themeSwitchHint = translate('components.canvas.chrome.canvas.controls.themeSwitchHint', {
        p0: currentThemeLabel,
        p1: nextThemeModeLabel
    })
    const canvasMode = useUiStore((state) => state.canvasMode)
    const leftCollapsed = useUiStore((state) => state.leftCollapsed)
    const setLeftCollapsed = useUiStore((state) => state.setLeftCollapsed)
    const hideEdges = useUiStore((state) => state.hideEdges)
    const setHideEdges = useUiStore((state) => state.setHideEdges)
    const gridSnapEnabled = useUiStore((state) => state.gridSnapEnabled)
    const setGridSnapEnabled = useUiStore((state) => state.setGridSnapEnabled)
    const miniMapOpen = useUiStore((state) => state.miniMapOpen)
    const setMiniMapOpen = useUiStore((state) => state.setMiniMapOpen)
    const tidyCanvas = useUiStore((state) => state.tidyCanvas)
    const nodes = useUiStore((state) => state.nodes)
    const expandZoomLocked = useUiStore(
        (state) => state.imageEditSession?.mode === 'expand' || Boolean(state.touchEditSession)
    )
    const {zoomIn, zoomOut, zoomTo, fitView, fitBounds} = useReactFlow()
    const zoom = useViewportStore((state) => state.transform[2])
    const [zoomOpen, setZoomOpen] = useState(false)
    const miniMapDisabled = nodes.length > 500
    const tidyTargetCount = canvasMode === 'flow' ? filterFlowCanvasVisibleNodes(nodes).length : nodes.length

    const fitNodes = useCallback(
        (targetNodes: typeof nodes) => {
            if (expandZoomLocked) return
            if (!targetNodes.length) {
                void fitView({padding: 0.14, duration: 220})
                return
            }
            const left = Math.min(...targetNodes.map((node) => node.position.x))
            const top = Math.min(...targetNodes.map((node) => node.position.y))
            const right = Math.max(...targetNodes.map((node) => node.position.x + nodeDimensions(node).width))
            const bottom = Math.max(...targetNodes.map((node) => node.position.y + nodeDimensions(node).height))
            void fitBounds({x: left, y: top, width: right - left, height: bottom - top}, {padding: 0.14, duration: 220})
        },
        [expandZoomLocked, fitBounds, fitView]
    )

    const fitAll = useCallback(() => {
        const state = useUiStore.getState()
        const targetNodes = state.canvasMode === 'flow' ? filterFlowCanvasVisibleNodes(state.nodes) : state.nodes
        fitNodes(targetNodes)
    }, [fitNodes])

    const tidyCanvasAndFit = useCallback(() => {
        tidyCanvas()
        const state = useUiStore.getState()
        const targetNodes =
            state.canvasMode === 'flow'
                ? filterFlowCanvasVisibleNodes(state.nodes)
                : state.nodes.filter((node) => !node.data.flowBinding)
        fitNodes(targetNodes.length ? targetNodes : state.nodes)
    }, [fitNodes, tidyCanvas])

    const zoomPanel = (
        <div
            className="canvas-controls__zoom-panel"
            role="menu"
            aria-label={translate('components.canvas.chrome.canvas.controls.c21c671f')}
        >
            <button
                type="button"
                className="canvas-controls__zoom-action"
                disabled={expandZoomLocked}
                onClick={() => {
                    void zoomIn({duration: 160})
                    if (canvasMode !== 'free') setZoomOpen(false)
                }}
            >
                <ZoomInOutlined aria-hidden />
                <span>{translate('components.canvas.chrome.canvas.controls.cba98657')}</span>
            </button>
            <button
                type="button"
                className="canvas-controls__zoom-action"
                disabled={expandZoomLocked}
                onClick={() => {
                    void zoomOut({duration: 160})
                    if (canvasMode !== 'free') setZoomOpen(false)
                }}
            >
                <ZoomOutOutlined aria-hidden />
                <span>{translate('components.canvas.chrome.canvas.controls.e808632c')}</span>
            </button>
            <button
                type="button"
                className="canvas-controls__zoom-action"
                disabled={expandZoomLocked}
                onClick={() => {
                    fitAll()
                    setZoomOpen(false)
                }}
            >
                <CompressOutlined aria-hidden />
                <span>{translate('components.canvas.chrome.canvas.controls.a362306a')}</span>
            </button>
            <span className="canvas-controls__zoom-divider" />
            {ZOOM_PRESETS.map((preset) => {
                const active = Math.abs(zoom - preset) < 0.02
                return (
                    <button
                        key={preset}
                        type="button"
                        role="menuitemradio"
                        aria-checked={active}
                        disabled={expandZoomLocked}
                        className={`canvas-controls__zoom-preset${active ? ' is-active' : ''}`}
                        onClick={() => {
                            void zoomTo(preset, {duration: 160})
                            setZoomOpen(false)
                        }}
                    >
                        {Math.round(preset * 100)}%
                    </button>
                )
            })}
        </div>
    )

    return (
        <div className="canvas-controls" aria-label={translate('components.canvas.chrome.canvas.controls.797bc950')}>
            <div className="canvas-controls__bar">
                {canvasMode === 'free' && !readOnly ? (
                    <>
                        <CanvasTooltip title={translate('components.canvas.chrome.canvas.controls.dcec1851')}>
                            <Button
                                className={`canvas-tool${!leftCollapsed ? ' is-active' : ''}`}
                                type="text"
                                icon={<ApartmentOutlined />}
                                aria-label={translate('components.canvas.chrome.canvas.controls.f66704af')}
                                aria-pressed={!leftCollapsed}
                                data-guide="planning"
                                onClick={() => setLeftCollapsed(!leftCollapsed)}
                            />
                        </CanvasTooltip>
                        <CanvasTooltip
                            title={
                                hideEdges
                                    ? translate('components.canvas.chrome.canvas.controls.04afd50d')
                                    : translate('components.canvas.chrome.canvas.controls.2fd058a2')
                            }
                        >
                            <Button
                                className={`canvas-tool${hideEdges ? ' is-active' : ''}`}
                                type="text"
                                icon={<NodeIndexOutlined />}
                                aria-label={
                                    hideEdges
                                        ? translate('components.canvas.chrome.canvas.controls.04afd50d')
                                        : translate('components.canvas.chrome.canvas.controls.2fd058a2')
                                }
                                aria-pressed={hideEdges}
                                onClick={() => setHideEdges(!hideEdges)}
                            />
                        </CanvasTooltip>
                        <CanvasTooltip
                            title={
                                gridSnapEnabled
                                    ? translate('components.canvas.chrome.canvas.controls.d727a928')
                                    : translate('components.canvas.chrome.canvas.controls.853fe654')
                            }
                        >
                            <Button
                                className={`canvas-tool${gridSnapEnabled ? ' is-active' : ''}`}
                                type="text"
                                icon={<AppstoreOutlined />}
                                aria-label={
                                    gridSnapEnabled
                                        ? translate('components.canvas.chrome.canvas.controls.d727a928')
                                        : translate('components.canvas.chrome.canvas.controls.853fe654')
                                }
                                aria-pressed={gridSnapEnabled}
                                onClick={() => setGridSnapEnabled(!gridSnapEnabled)}
                            />
                        </CanvasTooltip>
                        <CanvasTooltip title={translate('components.canvas.chrome.canvas.controls.d958813c')}>
                            <Button
                                className="canvas-tool"
                                type="text"
                                icon={<LayoutOutlined />}
                                aria-label={translate('components.canvas.chrome.canvas.controls.0e4a54d3')}
                                disabled={!tidyTargetCount}
                                onClick={tidyCanvasAndFit}
                            />
                        </CanvasTooltip>
                        <CanvasTooltip
                            title={
                                miniMapDisabled
                                    ? translate('components.canvas.chrome.canvas.controls.d9f0f1be')
                                    : miniMapOpen
                                      ? translate('components.canvas.chrome.canvas.controls.8f540c3c')
                                      : translate('components.canvas.chrome.canvas.controls.8c85a9e0')
                            }
                        >
                            <Button
                                className={`canvas-tool${miniMapOpen ? ' is-active' : ''}`}
                                type="text"
                                icon={<AimOutlined />}
                                aria-label={
                                    miniMapDisabled
                                        ? translate('components.canvas.chrome.canvas.controls.1c3435d8')
                                        : miniMapOpen
                                          ? translate('components.canvas.chrome.canvas.controls.8f540c3c')
                                          : translate('components.canvas.chrome.canvas.controls.8c85a9e0')
                                }
                                aria-pressed={miniMapOpen}
                                disabled={miniMapDisabled}
                                onClick={() => setMiniMapOpen(!miniMapOpen)}
                            />
                        </CanvasTooltip>
                        <span className="canvas-controls__divider" />
                        <CanvasTooltip title={themeSwitchHint}>
                            <Button
                                className="canvas-tool canvas-theme-toggle"
                                type="text"
                                icon={
                                    <span className="relative inline-flex items-center justify-center" aria-hidden>
                                        {isDarkMode ? <MoonOutlined /> : <SunOutlined />}
                                        {themeMode === 'auto' ? (
                                            <span className="absolute -right-1.5 -top-1 rounded-full bg-[var(--ant-color-primary)] px-0.5 text-[7px] font-bold leading-3 text-[var(--ant-color-text-light-solid)]">
                                                {translate('components.canvas.chrome.canvas.controls.autoThemeBadge')}
                                            </span>
                                        ) : null}
                                    </span>
                                }
                                aria-label={themeSwitchHint}
                                onClick={() => setThemeMode(nextThemeMode)}
                            />
                        </CanvasTooltip>
                        <span className="canvas-controls__divider" />
                    </>
                ) : null}
                <CanvasPopover
                    trigger="click"
                    placement="top"
                    open={zoomOpen}
                    onOpenChange={setZoomOpen}
                    arrow={false}
                    classNames={{root: 'canvas-controls__zoom-popover'}}
                    content={zoomPanel}
                >
                    <CanvasTooltip
                        title={translate('components.canvas.chrome.canvas.controls.c21c671f')}
                        open={zoomOpen ? false : undefined}
                    >
                        <button
                            type="button"
                            className={`canvas-controls__zoom${zoomOpen ? ' is-active' : ''}`}
                            aria-label={translate('components.canvas.chrome.canvas.controls.e3882e9b', {
                                p0: Math.round(zoom * 100) ?? ''
                            })}
                            aria-expanded={zoomOpen}
                        >
                            <MinusOutlined className="canvas-controls__zoom-glyph" aria-hidden />
                            <span>{Math.round(zoom * 100)}%</span>
                            <PlusOutlined className="canvas-controls__zoom-glyph" aria-hidden />
                        </button>
                    </CanvasTooltip>
                </CanvasPopover>
            </div>
        </div>
    )
}

export const CanvasControls = memo(CanvasControlsComponent)
