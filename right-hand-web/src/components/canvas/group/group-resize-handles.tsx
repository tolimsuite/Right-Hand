'use client'

import {useTranslation} from '@/locales'
import {type KeyboardEvent, type PointerEvent as ReactPointerEvent, useCallback} from 'react'
import {useReactFlow} from '@xyflow/react'
import {useUiStore} from '@/stores/canvas/ui'
import {type GroupResizeCorner, projectGroupCornerResize} from '@/utils/studio/group'

function GroupCornerHandle({groupId, corner, label}: {groupId: string; corner: GroupResizeCorner; label: string}) {
    const translate = useTranslation()
    const {getViewport} = useReactFlow()

    const onPointerDown = useCallback(
        (event: ReactPointerEvent<HTMLButtonElement>) => {
            if (event.button !== 0) return
            event.preventDefault()
            event.stopPropagation()

            const state = useUiStore.getState()
            const group = state.groups.find((item) => item.id === groupId)
            if (!group) return

            const startClient = {x: event.clientX, y: event.clientY}
            const origin = {
                ...group,
                position: {...group.position},
                width: group.width,
                height: group.height
            }
            const zoom = Math.max(getViewport().zoom, 0.05)
            const target = event.currentTarget
            target.setPointerCapture(event.pointerId)

            window.dispatchEvent(
                new CustomEvent('canvas:group-resize', {
                    detail: {
                        active: true,
                        groupId,
                        frame: {position: origin.position, width: origin.width, height: origin.height}
                    }
                })
            )
            state.beginGraphTransaction()

            const onPointerMove = (moveEvent: PointerEvent) => {
                const delta = {
                    x: (moveEvent.clientX - startClient.x) / zoom,
                    y: (moveEvent.clientY - startClient.y) / zoom
                }
                const latest = useUiStore.getState()
                const next = projectGroupCornerResize(latest.nodes, origin, corner, delta)
                if (!next) return
                window.dispatchEvent(
                    new CustomEvent('canvas:group-resize', {
                        detail: {active: true, groupId, frame: next}
                    })
                )
            }

            const finish = (endEvent: PointerEvent) => {
                try {
                    target.releasePointerCapture(endEvent.pointerId)
                } catch {}
                window.removeEventListener('pointermove', onPointerMove)
                window.removeEventListener('pointerup', finish)
                window.removeEventListener('pointercancel', finish)

                const delta = {
                    x: (endEvent.clientX - startClient.x) / zoom,
                    y: (endEvent.clientY - startClient.y) / zoom
                }
                const latest = useUiStore.getState()
                const next = projectGroupCornerResize(latest.nodes, origin, corner, delta)

                window.dispatchEvent(
                    new CustomEvent('canvas:group-resize', {
                        detail: {active: false, groupId}
                    })
                )
                if (next) latest.resizeGroup(groupId, next)
                else latest.commitGraphTransaction()
            }

            window.addEventListener('pointermove', onPointerMove)
            window.addEventListener('pointerup', finish)
            window.addEventListener('pointercancel', finish)
        },
        [corner, getViewport, groupId]
    )

    const onKeyDown = useCallback(
        (event: KeyboardEvent<HTMLButtonElement>) => {
            const step = event.shiftKey ? 48 : 24
            let delta = {x: 0, y: 0}
            if (event.key === 'ArrowUp') delta = {x: 0, y: -step}
            else if (event.key === 'ArrowDown') delta = {x: 0, y: step}
            else if (event.key === 'ArrowLeft') delta = corner === 'top-left' ? {x: -step, y: 0} : {x: step, y: 0}
            else if (event.key === 'ArrowRight') delta = corner === 'top-left' ? {x: step, y: 0} : {x: -step, y: 0}
            else return

            event.preventDefault()
            event.stopPropagation()
            const state = useUiStore.getState()
            const group = state.groups.find((item) => item.id === groupId)
            if (!group) return
            const next = projectGroupCornerResize(state.nodes, group, corner, delta)
            if (!next) return
            state.beginGraphTransaction()
            state.resizeGroup(groupId, next)
        },
        [corner, groupId]
    )

    return (
        <button
            type="button"
            className={`group-resize-handle group-resize-handle--${corner} nodrag nopan`}
            aria-label={translate('components.canvas.group.group.resize.handles.cornerLabel', {
                p0: label,
                p1:
                    corner === 'top-left'
                        ? translate('components.canvas.group.group.resize.handles.fd952300')
                        : translate('components.canvas.group.group.resize.handles.37a0de24')
            })}
            onPointerDown={onPointerDown}
            onClick={(event) => {
                event.preventDefault()
                event.stopPropagation()
            }}
            onKeyDown={onKeyDown}
        >
            <i aria-hidden />
        </button>
    )
}

export function GroupResizeHandles({groupId, label: labelProp}: {groupId: string; label?: string}) {
    const translate = useTranslation()
    const label = labelProp ?? translate('components.canvas.group.group.resize.handles.91e8d806')
    return (
        <>
            <GroupCornerHandle groupId={groupId} corner="top-left" label={label} />
            <GroupCornerHandle groupId={groupId} corner="top-right" label={label} />
        </>
    )
}
