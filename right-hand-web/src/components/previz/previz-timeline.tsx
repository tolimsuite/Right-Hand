'use client'

import {useTranslation} from '@/locales'
import type {PrevizScene, PrevizTrack} from '@/types/previz'
import {useRef, useState} from 'react'
import {CanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {frameProgress} from '@/utils/previz/interaction'
import {glbObjectsForNode} from '@/utils/previz/glb-objects'
import {PrevizShotClip} from './previz-shot-clip'
import type {PrevizShotEdge} from '@/utils/previz/shot-editing'

const channelNameKeys = {
    position: 'components.previz.previz.timeline.5df35eaf',
    rotation: 'components.previz.previz.timeline.574513bc',
    scale: 'components.previz.previz.timeline.36701c52',
    target: 'components.previz.previz.timeline.45a7aaaf'
}

function Keyframe({
    track,
    keyFrame,
    frameCount,
    scaleFrames,
    locked,
    onFrame,
    onMove
}: {
    track: PrevizTrack
    keyFrame: number
    frameCount: number
    scaleFrames: number
    locked: boolean
    onFrame: (frame: number) => void
    onMove: (to: number) => void
}) {
    const translate = useTranslation()
    const [preview, setPreview] = useState<number | null>(null)
    const channelNameKey = channelNameKeys[track.channel as keyof typeof channelNameKeys]
    const channelName = channelNameKey ? translate(channelNameKey) : track.channel
    const suppressClick = useRef(false)
    const drag = useRef<{
        pointer: number
        left: number
        width: number
        startX: number
        moved: boolean
        to: number
        commit: (to: number) => void
    } | null>(null)
    const cancel = () => {
        drag.current = null
        setPreview(null)
    }
    return (
        <CanvasTooltip
            title={translate('components.previz.previz.timeline.58055a84', {
                p0: channelName,
                p1: preview ?? keyFrame,
                p2: locked
                    ? translate('components.previz.previz.timeline.5e4c3c32')
                    : translate('components.previz.previz.timeline.257f2e00')
            })}
        >
            <span
                className="pv-keyframe-anchor"
                style={{
                    left: `${frameProgress(preview ?? keyFrame, scaleFrames) * 100}%`
                }}
            >
                <button
                    className={`pv-keyframe${preview !== null ? ' is-dragging' : ''}`}
                    aria-label={translate('components.previz.previz.timeline.87d6bba8', {
                        p0: track.channel ?? '',
                        p1: keyFrame ?? ''
                    })}
                    data-frame={keyFrame}
                    aria-disabled={locked || undefined}
                    onPointerDown={(e) => {
                        if (e.button !== 0 || locked) return
                        const rect = e.currentTarget.closest('.pv-keyframes')!.getBoundingClientRect()
                        suppressClick.current = false
                        drag.current = {
                            pointer: e.pointerId,
                            left: rect.left,
                            width: rect.width,
                            startX: e.clientX,
                            moved: false,
                            to: keyFrame,
                            commit: onMove
                        }
                        e.currentTarget.setPointerCapture(e.pointerId)
                        onFrame(keyFrame)
                    }}
                    onPointerMove={(e) => {
                        const d = drag.current
                        if (!d || d.pointer !== e.pointerId || (!d.moved && Math.abs(e.clientX - d.startX) < 3)) return
                        d.moved = true
                        d.to = Math.max(
                            0,
                            Math.min(frameCount - 1, Math.round(((e.clientX - d.left) / d.width) * (scaleFrames - 1)))
                        )
                        setPreview(d.to)
                        onFrame(d.to)
                    }}
                    onPointerUp={(e) => {
                        const d = drag.current
                        if (!d || d.pointer !== e.pointerId) return
                        suppressClick.current = d.to !== keyFrame
                        cancel()
                        if (e.currentTarget.hasPointerCapture(e.pointerId))
                            e.currentTarget.releasePointerCapture(e.pointerId)
                        if (d.to !== keyFrame) d.commit(d.to)
                    }}
                    onPointerCancel={cancel}
                    onLostPointerCapture={cancel}
                    onClick={() => {
                        if (suppressClick.current) suppressClick.current = false
                        else onFrame(keyFrame)
                    }}
                    onKeyDown={(e) => {
                        if (e.key === 'Escape') {
                            cancel()
                            return
                        }
                        if (!locked && ['ArrowLeft', 'ArrowRight'].includes(e.key)) {
                            e.preventDefault()
                            const target = Math.max(
                                0,
                                Math.min(
                                    frameCount - 1,
                                    keyFrame + (e.key === 'ArrowLeft' ? -1 : 1) * (e.shiftKey ? 10 : 1)
                                )
                            )
                            const lane = e.currentTarget.closest('.pv-keyframes')
                            onMove(target)
                            requestAnimationFrame(() =>
                                lane?.querySelector<HTMLButtonElement>(`button[data-frame="${target}"]`)?.focus()
                            )
                        }
                    }}
                />
            </span>
        </CanvasTooltip>
    )
}

export function PrevizTimelineRows({
    scene,
    frameCount,
    selectedShot,
    onFrame,
    onShot,
    onMoveKey,
    onResizeShot,
    onInteractionStart
}: {
    scene: PrevizScene
    frameCount: number
    selectedShot: string
    onFrame: (frame: number) => void
    onShot: (id: string) => void
    onMoveKey: (trackId: string, from: number, to: number, source: PrevizScene) => void
    onResizeShot: (shotId: string, edge: PrevizShotEdge, frame: number, source: PrevizScene) => void
    onInteractionStart?: () => void
}) {
    const translate = useTranslation()
    const scaleFrames = Math.max(frameCount, scene.timeline.frameCount)
    return (
        <>
            <div className="director-timeline__row">
                <div className="director-timeline__label">
                    {translate('components.previz.previz.timeline.945b441d')}
                </div>
                <div className="director-timeline__lane pv-shot-lane">
                    {scene.shots.map((shot, index) => (
                        <PrevizShotClip
                            key={shot.id}
                            scene={scene}
                            shot={shot}
                            index={index}
                            scaleFrames={scaleFrames}
                            selected={selectedShot === shot.id}
                            onSelect={() => {
                                onShot(shot.id)
                                onFrame(shot.startFrame)
                            }}
                            onResize={onResizeShot}
                            onInteractionStart={onInteractionStart}
                        />
                    ))}
                </div>
            </div>
            {scene.timeline.tracks.map((track) => {
                const node = scene.nodes.find((item) => item.id === track.nodeId)
                const channelNameKey = channelNameKeys[track.channel as keyof typeof channelNameKeys]
                const channelName = channelNameKey ? translate(channelNameKey) : track.channel
                let name = node?.name ?? translate('components.previz.previz.timeline.048bb0ea')
                if (node && track.objectId) {
                    try {
                        name =
                            glbObjectsForNode(
                                node,
                                scene.assets.find((asset) => asset.id === node.assetId)
                            ).find((part) => part.id === track.objectId)?.name ?? name
                    } catch {}
                }
                return (
                    <div className="director-timeline__row" key={track.id}>
                        <div className="director-timeline__label">
                            <span className="director-timeline__lane-name">
                                {name} · {channelName}
                            </span>
                        </div>
                        <div className="director-timeline__lane pv-keyframes">
                            {track.keys.map((key) => (
                                <Keyframe
                                    key={key.frame}
                                    track={track}
                                    keyFrame={key.frame}
                                    frameCount={scene.timeline.frameCount}
                                    scaleFrames={scaleFrames}
                                    locked={!!node?.locked}
                                    onFrame={onFrame}
                                    onMove={(to) => onMoveKey(track.id, key.frame, to, scene)}
                                />
                            ))}
                        </div>
                    </div>
                )
            })}
        </>
    )
}
