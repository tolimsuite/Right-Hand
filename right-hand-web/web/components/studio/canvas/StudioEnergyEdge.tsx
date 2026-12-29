'use client'

import { useEffect, useRef, useState, type CSSProperties } from 'react'
import { ScissorOutlined } from '@ant-design/icons'
import { Modal } from 'antd'
import { StudioCanvasTooltip } from './StudioCanvasTooltip'
import { useStudioEdgeAnimation } from './StudioEdgeAnimationLayer'
import {
  BaseEdge,
  EdgeLabelRenderer,
  EdgeText,
  getBezierPath,
  useStore,
  type ConnectionLineComponentProps,
  type EdgeProps
} from '@xyflow/react'
import type { StudioFlowEdge } from '@/types/studio'
import { useStudioUiStore } from '@/stores/studioUi'
import { edgeColor } from '@/utils/studio/studioGraph'
import {
  STUDIO_EDGE_WASH_LAYERS as WASH_LAYERS,
  STUDIO_EDGE_MOTES as WASH_MOTES,
  STUDIO_EDGE_MOTE_WIDTH,
  STUDIO_EDGE_WASH_SPACING as WASH_SPACING,
  STUDIO_EDGE_WASH_DURATION as WASH_DURATION,
  studioEdgeAnimationDelay
} from '@/utils/studio/studioEdgeMotion'

const CUT_HOVER_DELAY_MS = 1000
const CUT_HIDE_DELAY_MS = 180

function edgeGlowStyle(kind: string, baseColor: string, opacity = 1): CSSProperties {
  return {
    opacity,
    ...(kind === 'flow'
      ? {}
      : {
          '--edge-glow-color': `color-mix(in srgb, ${baseColor} 18%, transparent)`,
          '--edge-halo-color': `color-mix(in srgb, ${baseColor} 30%, transparent)`
        })
  } as CSSProperties
}

function washStyle(from: number, time: number, zoom: number, duration = WASH_DURATION) {
  // React Flow scales an HTML ancestor of the SVG. vector-effect alone does not
  // cancel that CSS transform: convert distances/widths, never the animation clock.
  return {
    '--wash-from': `${from / zoom}px`,
    '--wash-to': `${(from - WASH_SPACING) / zoom}px`,
    '--wash-duration': `${duration}s`,
    '--wash-delay': studioEdgeAnimationDelay(time, duration)
  } as CSSProperties
}

function StudioEnergyFlowOverlays({
  path,
  color,
  target,
  zoom = 1
}: {
  path: string
  color: string
  target?: { x: number; y: number }
  zoom?: number
}) {
  // A culled/remounted edge rejoins the same page clock rather than flashing an entrance animation.
  const [time] = useState(() => typeof performance === 'undefined' ? 0 : performance.now() / 1000)
  return (
    <g className="studio-energy-edge__stream" style={{ color, '--edge-inverse-zoom': 1 / zoom } as CSSProperties}>
      <path className="studio-energy-edge__thread" d={path} fill="none" />
      {WASH_LAYERS.map(({ name, length, width, opacity }) => (
        <path
          key={name}
          className={`studio-energy-edge__wash studio-energy-edge__wash--${name}`}
          d={path}
          fill="none"
          stroke="currentColor"
          strokeDasharray={`${length / zoom} ${(WASH_SPACING - length) / zoom}`}
          style={{ ...washStyle(length, time, zoom), strokeWidth: width / zoom, opacity }}
        />
      ))}
      {WASH_MOTES.map(({ behind, speed, glimmer }) => (
        <path key={behind} className="studio-energy-edge__mote" d={path} fill="none"
          strokeDasharray={`${.01 / zoom} ${(WASH_SPACING - .01) / zoom}`}
          style={{ ...washStyle(behind, time, zoom, WASH_DURATION / speed), strokeWidth: STUDIO_EDGE_MOTE_WIDTH / zoom,
            '--glimmer-duration': `${glimmer}s`, '--glimmer-delay': studioEdgeAnimationDelay(time, glimmer)
          } as CSSProperties} />
      ))}
      {target ? <g transform={`translate(${target.x} ${target.y}) scale(${1 / zoom})`}>
        <circle className="studio-energy-edge__ripple" r={10} fill="none"
          style={washStyle(0, time, 1)} />
      </g> : null}
    </g>
  )
}

function StudioSavedEdgeMotion({ path, color, targetX, targetY }: {
  path: string; color: string; targetX: number; targetY: number
}) {
  const track = useStudioEdgeAnimation(path, targetX, targetY, color)
  return track ? (
    <g className="studio-energy-edge__stream" style={{ color }}>
      <path ref={track} className="studio-energy-edge__thread studio-energy-edge__thread--static" d={path} fill="none" />
    </g>
  ) : (
    <StudioSavedEdgeFallback path={path} color={color} targetX={targetX} targetY={targetY} />
  )
}

function StudioSavedEdgeFallback({ path, color, targetX, targetY }: {
  path: string; color: string; targetX: number; targetY: number
}) {
  const zoom = useStore(state => state.transform[2])
  return <StudioEnergyFlowOverlays path={path} color={color} target={{ x: targetX, y: targetY }} zoom={zoom} />
}

function useStudioEdgeCutButton(enabled: boolean) {
  const [visible, setVisible] = useState(false)
  const showTimerRef = useRef<number | null>(null)
  const hideTimerRef = useRef<number | null>(null)

  const clearTimers = () => {
    if (showTimerRef.current != null) {
      window.clearTimeout(showTimerRef.current)
      showTimerRef.current = null
    }
    if (hideTimerRef.current != null) {
      window.clearTimeout(hideTimerRef.current)
      hideTimerRef.current = null
    }
  }

  useEffect(() => () => clearTimers(), [])

  useEffect(() => {
    if (enabled) return
    clearTimers()
    const resetTimer = window.setTimeout(() => setVisible(false), 0)
    return () => window.clearTimeout(resetTimer)
  }, [enabled])

  const onPointerEnter = () => {
    if (!enabled) return
    if (hideTimerRef.current != null) {
      window.clearTimeout(hideTimerRef.current)
      hideTimerRef.current = null
    }
    if (visible || showTimerRef.current != null) return
    showTimerRef.current = window.setTimeout(() => {
      showTimerRef.current = null
      setVisible(true)
    }, CUT_HOVER_DELAY_MS)
  }

  const onPointerLeave = () => {
    if (showTimerRef.current != null) {
      window.clearTimeout(showTimerRef.current)
      showTimerRef.current = null
    }
    if (!visible) return
    hideTimerRef.current = window.setTimeout(() => {
      hideTimerRef.current = null
      setVisible(false)
    }, CUT_HIDE_DELAY_MS)
  }

  return { visible, onPointerEnter, onPointerLeave }
}

export function StudioEnergyEdge({
  id,
  sourceX,
  sourceY,
  targetX,
  targetY,
  sourcePosition,
  targetPosition,
  markerEnd,
  style,
  data,
  label,
  labelStyle,
  labelBgStyle,
  labelBgPadding,
  labelBgBorderRadius,
  deletable = true
}: EdgeProps<StudioFlowEdge>) {
  const [path, labelX, labelY] = getBezierPath({
    sourceX,
    sourceY,
    targetX,
    targetY,
    sourcePosition,
    targetPosition
  })
  const studioMode = useStudioUiStore((state) => state.studioMode)
  const edgeKind = data?.kind ?? 'flow'
  const baseColor = typeof style?.stroke === 'string' ? style.stroke : edgeColor(edgeKind)
  // 线条按 kind 取主题 token；flow 流光使用 edge-pulse，其余 kind 保持各自色彩语义
  const flowColor = studioMode === 'free' && edgeKind === 'flow'
    ? 'var(--studio-edge-pulse, var(--studio-edge-flow))'
    : baseColor
  const glowStyle = edgeGlowStyle(edgeKind, baseColor, typeof style?.opacity === 'number' ? style.opacity : 1)
  // React Flow puts edge.className on the wrapper <g>, not on Edge props — use data.energy.
  const showEnergy = Boolean(data?.energy)
  const deleteEdges = useStudioUiStore((state) => state.deleteEdges)
  const canCut = studioMode === 'free'
    && deletable !== false
    && !data?.flowManaged
  const { visible, onPointerEnter, onPointerLeave } = useStudioEdgeCutButton(canCut)
  const zoom = useStore(state => visible ? state.transform[2] : 1)
  const confirmDeleteEdge = (event: React.MouseEvent) => {
    if (!canCut) return
    event.preventDefault()
    event.stopPropagation()
    Modal.confirm({
      title: '删除这条连线？',
      content: '只解除节点关系，不删除节点内容。',
      okText: '删除',
      cancelText: '取消',
      className: 'create-flow-modal',
      onOk: () => deleteEdges([id])
    })
  }

  return (
    <>
      <path
        className="studio-energy-edge__glow"
        d={path}
        fill="none"
        strokeWidth={10}
        vectorEffect="non-scaling-stroke"
        pointerEvents="none"
        aria-hidden="true"
        style={glowStyle}
      />
      <path
        className="studio-energy-edge__halo"
        d={path}
        fill="none"
        strokeWidth={4}
        vectorEffect="non-scaling-stroke"
        pointerEvents="none"
        aria-hidden="true"
        style={glowStyle}
      />
      <BaseEdge
        id={id}
        path={path}
        markerEnd={markerEnd}
        className="studio-energy-edge__base"
        interactionWidth={0}
        style={{ ...style, strokeWidth: style?.strokeWidth ?? 2, vectorEffect: 'non-scaling-stroke' }}
      />
      {label ? (
        <EdgeText
          x={labelX}
          y={labelY}
          label={label}
          labelStyle={labelStyle}
          labelBgStyle={labelBgStyle}
          labelBgPadding={labelBgPadding}
          labelBgBorderRadius={labelBgBorderRadius}
        />
      ) : null}
      {showEnergy ? (
        <StudioSavedEdgeMotion path={path} color={flowColor} targetX={targetX} targetY={targetY} />
      ) : null}
      <path
        d={path}
        fill="none"
        stroke="transparent"
        strokeWidth={22}
        vectorEffect="non-scaling-stroke"
        className={canCut ? 'studio-edge-cut-hit nodrag nopan' : 'react-flow__edge-interaction'}
        onPointerEnter={canCut ? onPointerEnter : undefined}
        onPointerLeave={canCut ? onPointerLeave : undefined}
        onContextMenu={confirmDeleteEdge}
        aria-hidden="true"
      />
      {canCut && visible ? (
        <EdgeLabelRenderer>
          <div
            className="studio-edge-cut-button-wrap nodrag nopan"
            style={{
              transform: `translate(${labelX}px, ${labelY}px) scale(${1 / zoom}) translate(-50%, -50%)`,
              transformOrigin: '0 0'
            }}
            onPointerEnter={onPointerEnter}
            onPointerLeave={onPointerLeave}
          >
            <StudioCanvasTooltip title="剪断连线">
            <button
              type="button"
              className="studio-edge-cut-button"
              aria-label="剪断连线"
              onClick={(event) => {
                event.stopPropagation()
                deleteEdges([id])
              }}
              onPointerDown={(event) => event.stopPropagation()}
            >
              <ScissorOutlined />
            </button>
            </StudioCanvasTooltip>
          </div>
        </EdgeLabelRenderer>
      ) : null}
    </>
  )
}

export function StudioEnergyConnectionLine({
  fromX,
  fromY,
  toX,
  toY,
  fromPosition,
  toPosition
}: ConnectionLineComponentProps) {
  const zoom = useStore(state => state.transform[2])
  const baseColor = edgeColor('flow')
  const flowColor = 'var(--studio-edge-pulse, var(--studio-edge-flow))'
  const [path] = getBezierPath({
    sourceX: fromX,
    sourceY: fromY,
    targetX: toX,
    targetY: toY,
    sourcePosition: fromPosition,
    targetPosition: toPosition
  })
  return (
    <g className="studio-energy-connection">
      <path
        className="studio-energy-edge__glow"
        d={path}
        fill="none"
        strokeWidth={10}
        vectorEffect="non-scaling-stroke"
        pointerEvents="none"
        aria-hidden="true"
        style={edgeGlowStyle('flow', baseColor)}
      />
      <path
        className="studio-energy-edge__halo"
        d={path}
        fill="none"
        strokeWidth={4}
        vectorEffect="non-scaling-stroke"
        pointerEvents="none"
        aria-hidden="true"
        style={edgeGlowStyle('flow', baseColor)}
      />
      <path
        className="studio-energy-edge__base"
        strokeWidth={2}
        d={path}
        fill="none"
        stroke={baseColor}
        vectorEffect="non-scaling-stroke"
      />
      <StudioEnergyFlowOverlays path={path} color={flowColor} target={{ x: toX, y: toY }} zoom={zoom} />
    </g>
  )
}
