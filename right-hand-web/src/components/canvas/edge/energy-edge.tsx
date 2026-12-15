'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, useEffect, useRef, useState} from 'react'
import {ScissorOutlined} from '@ant-design/icons'
import {CanvasTooltip} from '../chrome/canvas-tooltip'
import {useEdgeAnimation} from './edge-animation-layer'
import {
    BaseEdge,
    type ConnectionLineComponentProps,
    EdgeLabelRenderer,
    type EdgeProps,
    getBezierPath,
    useViewportStore
} from '@xyflow/react'
import type {FlowEdge} from '@/types'
import {useUiStore} from '@/stores/canvas/ui'
import {canvasEdgeColor} from './edge-color'
import {
    EDGE_MOTE_WIDTH,
    EDGE_MOTES as WASH_MOTES,
    EDGE_WASH_DURATION as WASH_DURATION,
    EDGE_WASH_LAYERS as WASH_LAYERS,
    EDGE_WASH_SPACING as WASH_SPACING,
    edgeAnimationDelay
} from '@/utils/studio/edge-motion'

const CUT_HOVER_DELAY_MS = 1000
const CUT_HIDE_DELAY_MS = 180

function washStyle(from: number, time: number, zoom: number, duration = WASH_DURATION) {
    return {
        '--wash-from': `${from / zoom}px`,
        '--wash-to': `${(from - WASH_SPACING) / zoom}px`,
        '--wash-duration': `${duration}s`,
        '--wash-delay': edgeAnimationDelay(time, duration)
    } as CSSProperties
}

function EnergyFlowOverlays({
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
    useTranslation()
    const [time] = useState(() => typeof performance === 'undefined' ? 0 : performance.now() / 1000)
    return (
        <g className="energy-edge__stream" style={{color, '--edge-inverse-zoom': 1 / zoom} as CSSProperties}>
            <path className="energy-edge__thread" d={path} fill="none"/>
            {WASH_LAYERS.map(({name, length, width, opacity}) => (
                <path
                    key={name}
                    className={`energy-edge__wash energy-edge__wash--${name}`}
                    d={path}
                    fill="none"
                    stroke="currentColor"
                    strokeDasharray={`${length / zoom} ${(WASH_SPACING - length) / zoom}`}
                    style={{...washStyle(length, time, zoom), strokeWidth: width / zoom, opacity}}
                />
            ))}
            {WASH_MOTES.map(({behind, speed, glimmer}) => (
                <path key={behind} className="energy-edge__mote" d={path} fill="none"
                      strokeDasharray={`${.01 / zoom} ${(WASH_SPACING - .01) / zoom}`}
                      style={{
                          ...washStyle(behind, time, zoom, WASH_DURATION / speed), strokeWidth: EDGE_MOTE_WIDTH / zoom,
                          '--glimmer-duration': `${glimmer}s`, '--glimmer-delay': edgeAnimationDelay(time, glimmer)
                      } as CSSProperties}/>
            ))}
            {target ? <g transform={`translate(${target.x} ${target.y}) scale(${1 / zoom})`}>
                <circle className="energy-edge__ripple" r={10} fill="none"
                        style={washStyle(0, time, 1)}/>
            </g> : null}
        </g>
    )
}

function SavedEdgeMotion({path, color, targetX, targetY}: {
    path: string; color: string; targetX: number; targetY: number
}) {
    useTranslation()
    const track = useEdgeAnimation(path, targetX, targetY, color)
    return track ? (
        <g className="energy-edge__stream" style={{color}}>
            <path ref={track} className="energy-edge__thread energy-edge__thread--static" d={path} fill="none"/>
        </g>
    ) : (
        <SavedEdgeFallback path={path} color={color} targetX={targetX} targetY={targetY}/>
    )
}

function SavedEdgeFallback({path, color, targetX, targetY}: {
    path: string; color: string; targetX: number; targetY: number
}) {
    const zoom = useViewportStore(state => state.transform[2])
    return <EnergyFlowOverlays path={path} color={color} target={{x: targetX, y: targetY}} zoom={zoom}/>
}

function useEdgeCutButton(enabled: boolean) {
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

    return {visible, onPointerEnter, onPointerLeave}
}

export function EnergyEdge({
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
                               deletable = true
                           }: EdgeProps<FlowEdge>) {
    const translate = useTranslation()
    const [path, labelX, labelY] = getBezierPath({
        sourceX,
        sourceY,
        targetX,
        targetY,
        sourcePosition,
        targetPosition
    })
    const canvasMode = useUiStore((state) => state.canvasMode)
    const edgeKind = data?.kind ?? 'flow'
    const baseColor = typeof style?.stroke === 'string'
        ? style.stroke
        : canvasMode === 'free'
            ? 'var(--ant-color-border)'
            : canvasEdgeColor(edgeKind)
    const flowColor = canvasMode === 'free' ? 'var(--ant-color-primary)' : baseColor
    const showEnergy = Boolean(data?.energy)
    const deleteEdges = useUiStore((state) => state.deleteEdges)
    const canCut = canvasMode === 'free'
        && deletable !== false
        && !data?.flowManaged
    const {visible, onPointerEnter, onPointerLeave} = useEdgeCutButton(canCut)
    const zoom = useViewportStore(state => visible ? state.transform[2] : 1)

    return (
        <>
            <BaseEdge
                id={id}
                path={path}
                markerEnd={markerEnd}
                className="energy-edge__base"
                interactionWidth={0}
                style={{
                    ...style,
                    strokeWidth: style?.strokeWidth ?? 1.5,
                    strokeDasharray: 'none',
                    vectorEffect: 'non-scaling-stroke'
                }}
            />
            {showEnergy ? (
                <SavedEdgeMotion path={path} color={flowColor} targetX={targetX} targetY={targetY}/>
            ) : null}
            <path
                d={path}
                fill="none"
                stroke="transparent"
                strokeWidth={22}
                vectorEffect="non-scaling-stroke"
                className={canCut ? 'edge-cut-hit nodrag nopan' : 'react-flow__edge-interaction'}
                onPointerEnter={canCut ? onPointerEnter : undefined}
                onPointerLeave={canCut ? onPointerLeave : undefined}
                aria-hidden="true"
            />
            {canCut && visible ? (
                <EdgeLabelRenderer>
                    <div
                        className="edge-cut-button-wrap nodrag nopan"
                        style={{
                            transform: `translate(${labelX}px, ${labelY}px) scale(${1 / zoom}) translate(-50%, -50%)`,
                            transformOrigin: '0 0'
                        }}
                        onPointerEnter={onPointerEnter}
                        onPointerLeave={onPointerLeave}
                    >
                        <CanvasTooltip title={translate('components.canvas.edge.energy.edge.d686739d')}>
                            <button
                                type="button"
                                className="edge-cut-button"
                                aria-label={translate('components.canvas.edge.energy.edge.d686739d')}
                                onClick={(event) => {
                                    event.stopPropagation()
                                    deleteEdges([id])
                                }}
                                onPointerDown={(event) => event.stopPropagation()}
                            >
                                <ScissorOutlined/>
                            </button>
                        </CanvasTooltip>
                    </div>
                </EdgeLabelRenderer>
            ) : null}
        </>
    )
}

export function EnergyConnectionLine({
                                         fromX,
                                         fromY,
                                         toX,
                                         toY,
                                         fromPosition,
                                         toPosition
                                     }: ConnectionLineComponentProps) {
    useTranslation()
    const canvasMode = useUiStore((state) => state.canvasMode)
    const zoom = useViewportStore(state => state.transform[2])
    const baseColor = canvasMode === 'free' ? 'var(--ant-color-border)' : canvasEdgeColor('flow')
    const flowColor = canvasMode === 'free' ? 'var(--ant-color-primary)' : canvasEdgeColor('flow')
    const [path] = getBezierPath({
        sourceX: fromX,
        sourceY: fromY,
        targetX: toX,
        targetY: toY,
        sourcePosition: fromPosition,
        targetPosition: toPosition
    })
    return (
        <g className="energy-connection">
            <path
                className="energy-edge__base"
                strokeWidth={1.5 / zoom}
                d={path}
                fill="none"
                stroke={baseColor}
            />
            <EnergyFlowOverlays path={path} color={flowColor} zoom={zoom}/>
        </g>
    )
}
