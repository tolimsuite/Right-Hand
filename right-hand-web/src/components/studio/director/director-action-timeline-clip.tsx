'use client'

import {useTranslation} from '@/locales'
import {App} from 'antd'
import type {DirectorActorActionClip, DirectorSceneData} from '@/types'
import {directorActionLabel, updateDirectorActorAction} from '@/utils/studio/director-actor-actions'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {DirectorTimelineClip} from './director-timeline-clip'

export function DirectorActionTimelineClip({
    scene,
    clip,
    pixelsPerSecond,
    onChange,
    onSelect
}: {
    scene: DirectorSceneData
    clip: DirectorActorActionClip
    pixelsPerSecond: number
    onChange: (scene: DirectorSceneData) => void
    onSelect: () => void
}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const locked = scene.objects.find((object) => object.id === clip.actorId)?.locked
    const name = clip.assetName ?? directorActionLabel(clip.action)
    const interval = translate('components.studio.director.director.action.timeline.clip.ab6b52b5', {
        p0: name,
        p1: clip.start.toFixed(2),
        p2: clip.end.toFixed(2)
    })
    const tooltip = locked
        ? translate('components.studio.director.director.action.timeline.clip.b71a6b43', {p0: interval})
        : translate('components.studio.director.director.action.timeline.clip.b5734f57', {p0: interval})
    return (
        <StudioCanvasTooltip title={tooltip}>
            <DirectorTimelineClip
                start={clip.start}
                end={clip.end}
                scale={pixelsPerSecond}
                minimumDuration={1 / 30}
                label={interval}
                locked={locked}
                action
                onSelect={onSelect}
                onRetime={(start, end) => {
                    try {
                        onChange(updateDirectorActorAction(scene, clip.id, {start, end}))
                    } catch (reason) {
                        message.warning(
                            reason instanceof Error
                                ? reason.message
                                : translate('components.studio.director.director.action.timeline.clip.407c927c')
                        )
                    }
                }}
            >
                {name}
            </DirectorTimelineClip>
        </StudioCanvasTooltip>
    )
}
