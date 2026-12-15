'use client'

import { CanvasPopover } from './canvas-popover'
import { memo, useCallback, useState } from 'react'
import { Button } from 'antd'
import {
  ApartmentOutlined,
  AimOutlined,
  AppstoreOutlined,
  CompressOutlined,
  LayoutOutlined,
  MinusOutlined,
  NodeIndexOutlined,
  PlusOutlined,
  MoonOutlined,
  SunOutlined,
  ZoomInOutlined,
  ZoomOutOutlined
} from '@ant-design/icons'
import { useReactFlow, useViewportStore } from '@xyflow/react'
import { useUiStore } from '@/stores/canvas/ui'
import { filterFlowCanvasVisibleNodes } from '@/utils/studio/flow-canvas-projection'
import { nodeDimensions } from '@/utils/studio/node-lod'
import { CanvasTooltip } from './canvas-tooltip'
import { useTheme } from '@/styles/antd-style'

const ZOOM_PRESETS = [0.25, 0.5, 0.75, 1, 1.25, 1.5, 2] as const

function CanvasControlsComponent({ readOnly = false }: { readOnly?: boolean }) {
  const { themeMode, setThemeMode, isDarkMode } = useTheme()
  const themeModeLabel = themeMode === 'auto' ? '自动' : themeMode === 'light' ? '浅色' : '深色'
  const nextThemeMode = themeMode === 'auto' ? 'light' : themeMode === 'light' ? 'dark' : 'auto'
  const nextThemeModeLabel = nextThemeMode === 'auto' ? '自动' : nextThemeMode === 'light' ? '浅色' : '深色'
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
  const expandZoomLocked = useUiStore((state) => (
    state.imageEditSession?.mode === 'expand' || Boolean(state.touchEditSession)
  ))
  const { zoomIn, zoomOut, zoomTo, fitView, fitBounds } = useReactFlow()
  const zoom = useViewportStore(state => state.transform[2])
  const [zoomOpen, setZoomOpen] = useState(false)
  const miniMapDisabled = nodes.length > 500
  const tidyTargetCount = canvasMode === 'flow'
    ? filterFlowCanvasVisibleNodes(nodes).length
    : nodes.length

  const fitNodes = useCallback((targetNodes: typeof nodes) => {
    if (expandZoomLocked) return
    if (!targetNodes.length) {
      void fitView({ padding: 0.14, duration: 220 })
      return
    }
    const left = Math.min(...targetNodes.map((node) => node.position.x))
    const top = Math.min(...targetNodes.map((node) => node.position.y))
    const right = Math.max(...targetNodes.map((node) => node.position.x + nodeDimensions(node).width))
    const bottom = Math.max(...targetNodes.map((node) => node.position.y + nodeDimensions(node).height))
    void fitBounds(
      { x: left, y: top, width: right - left, height: bottom - top },
      { padding: 0.14, duration: 220 }
    )
  }, [expandZoomLocked, fitBounds, fitView])

  const fitAll = useCallback(() => {
    const state = useUiStore.getState()
    const targetNodes = state.canvasMode === 'flow'
      ? filterFlowCanvasVisibleNodes(state.nodes)
      : state.nodes
    fitNodes(targetNodes)
  }, [fitNodes])

  const tidyCanvasAndFit = useCallback(() => {
    tidyCanvas()
    const state = useUiStore.getState()
    const targetNodes = state.canvasMode === 'flow'
      ? filterFlowCanvasVisibleNodes(state.nodes)
      : state.nodes.filter((node) => !node.data.flowBinding)
    fitNodes(targetNodes.length ? targetNodes : state.nodes)
  }, [fitNodes, tidyCanvas])

  const zoomPanel = (
    <div className="canvas-controls__zoom-panel" role="menu" aria-label="缩放选项">
      <button
        type="button"
        className="canvas-controls__zoom-action"
        disabled={expandZoomLocked}
        onClick={() => { void zoomIn({ duration: 160 }); if (canvasMode !== 'free') setZoomOpen(false) }}
      >
        <ZoomInOutlined aria-hidden />
        <span>放大</span>
      </button>
      <button
        type="button"
        className="canvas-controls__zoom-action"
        disabled={expandZoomLocked}
        onClick={() => { void zoomOut({ duration: 160 }); if (canvasMode !== 'free') setZoomOpen(false) }}
      >
        <ZoomOutOutlined aria-hidden />
        <span>缩小</span>
      </button>
      <button
        type="button"
        className="canvas-controls__zoom-action"
        disabled={expandZoomLocked}
        onClick={() => { fitAll(); setZoomOpen(false) }}
      >
        <CompressOutlined aria-hidden />
        <span>适应画布</span>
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
              void zoomTo(preset, { duration: 160 })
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
    <div className="canvas-controls" aria-label="画布视图控件">
      <div className="canvas-controls__bar">
        {canvasMode === 'free' && !readOnly ? (
          <>
            <CanvasTooltip title="画布面板">
              <Button
                className={`canvas-tool${!leftCollapsed ? ' is-active' : ''}`}
                type="text"
                icon={<ApartmentOutlined />}
                aria-label="打开画布面板"
                aria-pressed={!leftCollapsed}
                data-guide="planning"
                onClick={() => setLeftCollapsed(!leftCollapsed)}
              />
            </CanvasTooltip>
            <CanvasTooltip title={hideEdges ? '显示节点连线' : '隐藏节点连线'}>
              <Button
                className={`canvas-tool${hideEdges ? ' is-active' : ''}`}
                type="text"
                icon={<NodeIndexOutlined />}
                aria-label={hideEdges ? '显示节点连线' : '隐藏节点连线'}
                aria-pressed={hideEdges}
                onClick={() => setHideEdges(!hideEdges)}
              />
            </CanvasTooltip>
            <CanvasTooltip title={gridSnapEnabled ? '关闭网格吸附' : '开启网格吸附'}>
              <Button
                className={`canvas-tool${gridSnapEnabled ? ' is-active' : ''}`}
                type="text"
                icon={<AppstoreOutlined />}
                aria-label={gridSnapEnabled ? '关闭网格吸附' : '开启网格吸附'}
                aria-pressed={gridSnapEnabled}
                onClick={() => setGridSnapEnabled(!gridSnapEnabled)}
              />
            </CanvasTooltip>
            <CanvasTooltip title="按连线方向整理画布">
              <Button
                className="canvas-tool"
                type="text"
                icon={<LayoutOutlined />}
                aria-label="整理画布"
                disabled={!tidyTargetCount}
                onClick={tidyCanvasAndFit}
              />
            </CanvasTooltip>
            <CanvasTooltip title={miniMapDisabled ? '节点过多，已停用小地图' : miniMapOpen ? '关闭小地图' : '打开小地图'}>
              <Button
                className={`canvas-tool${miniMapOpen ? ' is-active' : ''}`}
                type="text"
                icon={<AimOutlined />}
                aria-label={miniMapDisabled ? '小地图已停用' : miniMapOpen ? '关闭小地图' : '打开小地图'}
                aria-pressed={miniMapOpen}
                disabled={miniMapDisabled}
                onClick={() => setMiniMapOpen(!miniMapOpen)}
              />
            </CanvasTooltip>
            <span className="canvas-controls__divider" />
            <CanvasTooltip
              title={`当前${themeModeLabel}${themeMode === 'auto' ? `（跟随系统，当前${isDarkMode ? '深色' : '浅色'}）` : ''}，点击切换${nextThemeModeLabel}`}
            >
              <Button
                className="canvas-tool canvas-theme-toggle"
                type="text"
                icon={(
                  <span className="relative inline-flex items-center justify-center" aria-hidden>
                    {isDarkMode ? <MoonOutlined /> : <SunOutlined />}
                    {themeMode === 'auto' ? (
                      <span className="absolute -right-1.5 -top-1 rounded-full bg-[var(--ant-color-primary)] px-0.5 text-[7px] font-bold leading-3 text-[var(--ant-color-text-light-solid)]">
                        A
                      </span>
                    ) : null}
                  </span>
                )}
                aria-label={`主题模式：${themeModeLabel}${themeMode === 'auto' ? `，当前显示${isDarkMode ? '深色' : '浅色'}` : ''}；切换到${nextThemeModeLabel}`}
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
          classNames={{ root: 'canvas-controls__zoom-popover' }}
          content={zoomPanel}
        >
          <CanvasTooltip title="缩放选项" open={zoomOpen ? false : undefined}>
            <button
              type="button"
              className={`canvas-controls__zoom${zoomOpen ? ' is-active' : ''}`}
              aria-label={`当前缩放 ${Math.round(zoom * 100)}%，打开缩放选项`}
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
