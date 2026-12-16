'use client'

import {useTranslation} from '@/locales'
import {type PointerEvent as ReactPointerEvent, useCallback, useRef, useState} from 'react'
import {message} from 'antd'
import {useUiStore} from '@/stores/canvas/ui'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {detectCanvasVideoSubject} from '@/hooks/studio/video-subject-api'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import type {TouchEditRegion} from '@/types'
import {createId} from '@/utils/studio/graph'
import {
    brushPathToRect,
    clampRectToImage,
    clientPointToNormalized,
    isBrushPathMeaningful,
    normalizeRect,
    pointToDefaultRect
} from '@/utils/studio/touch-edit-geometry'
import {pushTouchEditHistory} from '@/utils/studio/touch-edit-session-model'

function rectStyle(rect: {x: number; y: number; w: number; h: number}) {
    return {
        left: `${rect.x * 100}%`,
        top: `${rect.y * 100}%`,
        width: `${rect.w * 100}%`,
        height: `${rect.h * 100}%`
    }
}

function RegionBox({
    region,
    isDraft,
    onPointerDownMove
}: {
    region: TouchEditRegion
    isDraft?: boolean
    onPointerDownMove?: (event: ReactPointerEvent<HTMLDivElement>) => void
}) {
    useTranslation()
    return (
        <>
            {region.fromRect ? (
                <>
                    <div className="touch-edit-overlay__box is-ghost" style={rectStyle(region.fromRect)} />
                    <svg className="touch-edit-overlay__link" viewBox="0 0 1 1" preserveAspectRatio="none">
                        <line
                            x1={region.fromRect.x}
                            y1={region.fromRect.y}
                            x2={region.rect.x}
                            y2={region.rect.y}
                            stroke="var(--ant-color-white)"
                            strokeOpacity="0.75"
                            strokeWidth={0.006}
                            strokeDasharray="0.02 0.015"
                        />
                        <line
                            x1={region.fromRect.x + region.fromRect.w}
                            y1={region.fromRect.y + region.fromRect.h}
                            x2={region.rect.x + region.rect.w}
                            y2={region.rect.y + region.rect.h}
                            stroke="var(--ant-color-white)"
                            strokeOpacity="0.75"
                            strokeWidth={0.006}
                            strokeDasharray="0.02 0.015"
                        />
                    </svg>
                </>
            ) : null}
            <div
                className={`touch-edit-overlay__box${isDraft ? ' is-draft' : ''}`}
                style={rectStyle(region.rect)}
                onPointerDown={onPointerDownMove}
            >
                <span className="touch-edit-overlay__handle touch-edit-overlay__handle--tl" />
                <span className="touch-edit-overlay__handle touch-edit-overlay__handle--tr" />
                <span className="touch-edit-overlay__handle touch-edit-overlay__handle--bl" />
                <span className="touch-edit-overlay__handle touch-edit-overlay__handle--br" />
            </div>
            {region.brushPath && region.brushPath.length > 1 ? (
                <svg className="touch-edit-overlay__link" viewBox="0 0 1 1" preserveAspectRatio="none">
                    <polyline
                        className="touch-edit-overlay__brush"
                        points={region.brushPath.map((p) => `${p.x},${p.y}`).join(' ')}
                        strokeWidth={Math.max(0.008, region.brushSize ?? 0.04)}
                    />
                </svg>
            ) : null}
        </>
    )
}

export function TouchEditOverlay({nodeId, imageUrl}: {nodeId: string; imageUrl: string}) {
    const translate = useTranslation()
    const rootRef = useRef<HTMLDivElement>(null)
    const session = useUiStore((state) => state.touchEditSession)
    const runtime = useCanvasProjectRuntime()
    const patchTouchEditSession = useUiStore((state) => state.patchTouchEditSession)
    const [strokePath, setStrokePath] = useState<{x: number; y: number}[] | null>(null)
    const dragRef = useRef<{
        mode: 'marquee' | 'brush' | 'move'
        start: {x: number; y: number}
        originRect?: {x: number; y: number; w: number; h: number}
    } | null>(null)

    const toNorm = useCallback((clientX: number, clientY: number) => {
        const el = rootRef.current
        if (!el) return {x: 0, y: 0}
        return clientPointToNormalized(clientX, clientY, el.getBoundingClientRect())
    }, [])

    const finishDraft = useCallback(
        (region: TouchEditRegion) => {
            const current = useUiStore.getState().touchEditSession
            if (!current || current.nodeId !== nodeId) return
            const next = pushTouchEditHistory(current)
            patchTouchEditSession({
                ...next,
                draft: region,
                menuPhase: 'action',
                activeRegionId: region.id,
                draftInstruction: ''
            })
        },
        [nodeId, patchTouchEditSession]
    )

    const onPointerDown = async (event: ReactPointerEvent<HTMLDivElement>) => {
        if (!session || session.nodeId !== nodeId) return
        if (session.menuPhase === 'modifyInput' || session.menuPhase === 'moveConfirm') return
        if (event.button !== 0) return
        const point = toNorm(event.clientX, event.clientY)
        event.currentTarget.setPointerCapture(event.pointerId)

        if (session.draft?.kind === 'move' && session.draft.fromRect && session.menuPhase === 'action') {
            dragRef.current = {
                mode: 'move',
                start: point,
                originRect: {...session.draft.rect}
            }
            return
        }

        if (session.tool === 'point') {
            const rect = clampRectToImage(pointToDefaultRect(point.x, point.y))
            const id = createId('touch')
            const base: TouchEditRegion = {
                id,
                source: 'point',
                kind: 'modify',
                rect,
                instruction: '',
                detectLabel: translate('components.canvas.node.touch.edit.touch.edit.overlay.9efcabc6')
            }
            finishDraft(base)
            try {
                if (!runtime?.project)
                    throw new Error(translate('components.canvas.node.touch.edit.touch.edit.overlay.396c9df5'))
                const source = useUiStore.getState().nodes.find((item) => item.id === nodeId)
                if (!source || source.data.mediaUrl !== imageUrl) return
                const resource = await runtime.resolveResourceReference(nodeToComposerRef(source))
                const candidates = await detectCanvasVideoSubject(
                    String(runtime.project.workspace.workspaceId),
                    String(resource.resourceId)
                )
                const matches = candidates.filter(
                    (candidate) =>
                        point.x >= candidate.rect.x &&
                        point.x <= candidate.rect.x + candidate.rect.w &&
                        point.y >= candidate.rect.y &&
                        point.y <= candidate.rect.y + candidate.rect.h
                )
                const match = matches.sort((a, b) => a.rect.w * a.rect.h - b.rect.w * b.rect.h)[0]
                const latest = useUiStore.getState().touchEditSession
                const currentSource = useUiStore.getState().nodes.find((item) => item.id === nodeId)
                if (latest?.nodeId === nodeId && latest.draft?.id === id && currentSource?.data.mediaUrl === imageUrl) {
                    patchTouchEditSession({
                        draft: {
                            ...latest.draft,
                            ...(match ? {rect: clampRectToImage(match.rect)} : {}),
                            detectLabel:
                                match?.label ||
                                translate('components.canvas.node.touch.edit.touch.edit.overlay.dcdc60be')
                        }
                    })
                }
            } catch {
                const latest = useUiStore.getState().touchEditSession
                if (latest?.draft?.id === id) {
                    patchTouchEditSession({
                        draft: {
                            ...latest.draft,
                            detectLabel: translate('components.canvas.node.touch.edit.touch.edit.overlay.ae1dff21')
                        }
                    })
                }
            }
            return
        }

        if (session.tool === 'marquee') {
            dragRef.current = {mode: 'marquee', start: point}
            return
        }

        if (session.tool === 'brush') {
            dragRef.current = {mode: 'brush', start: point}
            setStrokePath([point])
        }
    }

    const onPointerMove = (event: ReactPointerEvent<HTMLDivElement>) => {
        const drag = dragRef.current
        if (!drag || !session) return
        const point = toNorm(event.clientX, event.clientY)
        if (drag.mode === 'marquee') {
            const rect = clampRectToImage(normalizeRect(drag.start, point))
            patchTouchEditSession({
                draft: {
                    id: session.draft?.id || createId('touch'),
                    source: 'marquee',
                    kind: 'modify',
                    rect,
                    instruction: ''
                },
                menuPhase: 'action'
            })
            return
        }
        if (drag.mode === 'brush') {
            setStrokePath((prev) => (prev ? [...prev, point] : [point]))
            return
        }
        if (drag.mode === 'move' && drag.originRect && session.draft) {
            const dx = point.x - drag.start.x
            const dy = point.y - drag.start.y
            const nextRect = clampRectToImage({
                ...drag.originRect,
                x: drag.originRect.x + dx,
                y: drag.originRect.y + dy
            })
            patchTouchEditSession({
                draft: {...session.draft, rect: nextRect, kind: 'move'}
            })
        }
    }

    const onPointerUp = async (event: ReactPointerEvent<HTMLDivElement>) => {
        const drag = dragRef.current
        dragRef.current = null
        if (!drag || !session) return
        event.currentTarget.releasePointerCapture(event.pointerId)

        if (drag.mode === 'marquee') {
            const draft = useUiStore.getState().touchEditSession?.draft
            if (!draft || draft.rect.w < 0.01 || draft.rect.h < 0.01) {
                patchTouchEditSession({draft: null})
                return
            }
            finishDraft(draft)
            return
        }

        if (drag.mode === 'brush') {
            const path = strokePath ?? []
            setStrokePath(null)
            if (!isBrushPathMeaningful(path)) {
                message.warning(translate('components.canvas.node.touch.edit.touch.edit.overlay.c4b583e9'))
                return
            }
            const rect = brushPathToRect(path, session.brushSize)
            if (!rect) {
                message.warning(translate('components.canvas.node.touch.edit.touch.edit.overlay.c4b583e9'))
                return
            }
            finishDraft({
                id: createId('touch'),
                source: 'brush',
                kind: 'modify',
                rect,
                brushPath: path,
                brushSize: session.brushSize,
                instruction: ''
            })
            return
        }

        if (drag.mode === 'move') {
            patchTouchEditSession({menuPhase: 'moveConfirm', draftInstruction: ''})
        }
    }

    if (!session || session.nodeId !== nodeId) return null

    const showHint = !session.draft && session.edits.length === 0 && !strokePath

    return (
        <div
            ref={rootRef}
            className="touch-edit-overlay nodrag nopan nowheel"
            onPointerDown={(event) => void onPointerDown(event)}
            onPointerMove={onPointerMove}
            onPointerUp={(event) => void onPointerUp(event)}
        >
            {showHint ? (
                <div className="touch-edit-overlay__hint">
                    {translate('components.canvas.node.touch.edit.touch.edit.overlay.bf90924e')}
                </div>
            ) : null}
            {session.edits.map((item) => (
                <RegionBox key={item.id} region={item} />
            ))}
            {session.draft ? (
                <RegionBox
                    region={session.draft}
                    isDraft={Boolean(session.draft.fromRect) && session.menuPhase === 'action'}
                    onPointerDownMove={
                        session.draft.fromRect && session.menuPhase === 'action'
                            ? (event) => {
                                  event.stopPropagation()
                                  const point = toNorm(event.clientX, event.clientY)
                                  event.currentTarget.setPointerCapture(event.pointerId)
                                  dragRef.current = {
                                      mode: 'move',
                                      start: point,
                                      originRect: {...session.draft!.rect}
                                  }
                              }
                            : undefined
                    }
                />
            ) : null}
            {strokePath && strokePath.length > 1 ? (
                <svg className="touch-edit-overlay__link" viewBox="0 0 1 1" preserveAspectRatio="none">
                    <polyline
                        className="touch-edit-overlay__brush"
                        points={strokePath.map((p) => `${p.x},${p.y}`).join(' ')}
                        strokeWidth={Math.max(0.008, session.brushSize)}
                    />
                </svg>
            ) : null}
        </div>
    )
}
