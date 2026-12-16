'use client'

import {useTranslation} from '@/locales'
import {type PointerEvent, useRef, useState} from 'react'
import {EyeInvisibleOutlined, EyeOutlined} from '@ant-design/icons'
import type {SmartEditCommand, SmartEditState, SmartEditTrack, SmartEditVideoClip} from '@/types'
import {useSmartEdit} from '@/stores/canvas/smart-edit'
import {clipEndSeconds, sequenceMainVideo} from '@/utils/studio/smart-edit'
import {SMART_EDIT_PIXELS_PER_SECOND, smartEditClock, snapSmartEditTime} from '@/utils/studio/smart-edit-playback'
import type {SmartEditItem} from '@/utils/studio/smart-edit-commands'

const LANE_DEFINITIONS = [
    {
        key: 'texts',
        id: 'text',
        labelKey: 'components.canvas.node.smart.edit.smart.edit.tracks.c5e3f60c'
    },
    {key: 'subtitles', id: 'subtitle', labelKey: 'components.canvas.node.smart.edit.smart.edit.tracks.c75d1872'},
    {
        key: 'overlayClips',
        id: 'overlay',
        labelKey: 'components.canvas.node.smart.edit.smart.edit.tracks.499ab733'
    },
    {
        key: 'videoClips',
        id: 'video',
        labelKey: 'components.canvas.node.smart.edit.smart.edit.tracks.b906a8f1'
    },
    {key: 'audioClips', id: 'audio', labelKey: 'components.canvas.node.smart.edit.smart.edit.tracks.4ff8df03'}
] as const
type Draft = {id: string; start: number; end: number; mode?: 'move' | 'in' | 'out'}

function videoDropIndex(clips: SmartEditVideoClip[], id: string, start: number, end: number) {
    const others = sequenceMainVideo(clips.filter((clip) => clip.id !== id))
    const index = others.filter(
        (clip) => (clip.timelineStartSeconds + clipEndSeconds(clip)) / 2 < (start + end) / 2
    ).length
    return {
        index,
        at:
            index < others.length
                ? others[index].timelineStartSeconds
                : others.length
                  ? clipEndSeconds(others[others.length - 1])
                  : 0
    }
}

export function SmartEditTracks({
    edit,
    disabled,
    titles,
    command
}: {
    edit: SmartEditState
    disabled: boolean
    titles: Record<string, string>
    command: (command: SmartEditCommand) => void
}) {
    const translate = useTranslation()
    const lanes = LANE_DEFINITIONS.map((lane) => ({...lane, label: translate(lane.labelKey)}))
    const selected = useSmartEdit((state) => state.selectedClipId)
    const time = useSmartEdit((state) => state.playheadSeconds)
    const drag = useRef<{
        id: string
        x: number
        mode: 'move' | 'in' | 'out'
        original: SmartEditItem
        draft?: Draft
    } | null>(null)
    const [draft, setDraftState] = useState<Draft | null>(null)
    const setDraft = (next: Draft) => {
        if (drag.current) drag.current.draft = next = {...next, mode: drag.current.mode}
        setDraftState(next)
    }
    const drop =
        draft?.mode === 'move' && edit.timeline.videoClips.some((clip) => clip.id === draft.id)
            ? videoDropIndex(edit.timeline.videoClips, draft.id, draft.start, draft.end)
            : null
    const pps = SMART_EDIT_PIXELS_PER_SECOND * edit.timelineZoom
    const duration = Math.max(10, edit.timeline.durationSeconds + 2)
    const width = Math.max(600, duration * pps)
    const baseStep = edit.timelineZoom < 0.6 ? 5 : edit.timelineZoom > 2 ? 0.5 : 1
    const step = baseStep * Math.max(1, Math.ceil(duration / baseStep / 400))
    const begin = (event: PointerEvent, item: SmartEditItem, mode: 'move' | 'in' | 'out') => {
        event.stopPropagation()
        useSmartEdit.setState({selectedClipId: item.id, playing: false})
        if (disabled) return
        event.currentTarget.setPointerCapture(event.pointerId)
        drag.current = {id: item.id, x: event.clientX, mode, original: item}
    }
    const move = (event: PointerEvent) => {
        const current = drag.current
        if (!current) return
        const item = current.original
        const start = item.timelineStartSeconds,
            end = clipEndSeconds(item)
        const delta = (event.clientX - current.x) / pps
        const snap = (value: number) =>
            snapSmartEditTime(value, edit.timeline, item.id, time, edit.timelineZoom, edit.snapping)
        if (current.mode === 'move') {
            let next = snap(start + delta)
            const endSnap = snap(next + end - start)
            if (next === Math.max(0, start + delta) && endSnap !== next + end - start)
                next = Math.max(0, endSnap - (end - start))
            setDraft({id: item.id, start: next, end: next + end - start})
        } else if (current.mode === 'in')
            setDraft({
                id: item.id,
                start: Math.min(
                    end - 0.04,
                    Math.max('range' in item ? start - item.range.startSeconds : 0, snap(start + delta))
                ),
                end
            })
        else
            setDraft({
                id: item.id,
                start,
                end: Math.max(
                    start + 0.04,
                    Math.min(
                        'range' in item ? end + item.sourceDurationSeconds - item.range.endSeconds : Infinity,
                        snap(end + delta)
                    )
                )
            })
    }
    const finish = (cancel = false) => {
        const current = drag.current,
            draft = current?.draft
        if (!cancel && current && draft && !disabled) {
            const item = current.original
            if (current.mode === 'move' && 'track' in item && item.track === 'video')
                command({
                    type: 'reorderVideoClip',
                    clipId: item.id,
                    toIndex: videoDropIndex(edit.timeline.videoClips, item.id, draft.start, draft.end).index
                })
            else if (current.mode === 'move')
                command({
                    type: 'moveClip',
                    clipId: item.id,
                    timelineStartSeconds: draft.start
                })
            else if ('range' in item) {
                command({
                    type: 'trimClip',
                    clipId: item.id,
                    timelineStartSeconds: draft.start,
                    range: {
                        startSeconds: item.range.startSeconds + draft.start - item.timelineStartSeconds,
                        endSeconds: item.range.endSeconds + draft.end - clipEndSeconds(item)
                    }
                })
            } else
                command({
                    type: 'trimClip',
                    clipId: item.id,
                    range: {startSeconds: draft.start, endSeconds: draft.end}
                })
        }
        drag.current = null
        setDraftState(null)
    }
    const seek = (event: PointerEvent<HTMLDivElement>) => {
        const rect = event.currentTarget.getBoundingClientRect()
        useSmartEdit.setState({
            playing: false,
            playheadSeconds: Math.max(0, Math.min(edit.timeline.durationSeconds, (event.clientX - rect.left) / pps))
        })
    }
    return (
        <div className="smart-edit-tracks" data-smart-edit-track-viewport>
            <div className="smart-edit-tracks__labels">
                <div className="smart-edit-tracks__ruler-label">
                    {translate('components.canvas.node.smart.edit.smart.edit.tracks.2ed0c61a')}
                </div>
                {lanes.map((lane) => {
                    const hidden = edit.hiddenTracks?.includes(lane.id)
                    return (
                        <div key={lane.id}>
                            <button
                                type="button"
                                disabled={disabled}
                                aria-label={translate(
                                    hidden
                                        ? 'components.canvas.node.smart.edit.smart.edit.tracks.toggleTrackShow'
                                        : 'components.canvas.node.smart.edit.smart.edit.tracks.toggleTrackHide',
                                    {p0: lane.label}
                                )}
                                onClick={() => command({type: 'setTrackHidden', track: lane.id, hidden: !hidden})}
                            >
                                {hidden ? <EyeInvisibleOutlined /> : <EyeOutlined />}
                            </button>
                            {lane.label}
                        </div>
                    )
                })}
            </div>
            <div className="smart-edit-tracks__scroll">
                <div className="smart-edit-tracks__content" style={{width}}>
                    <div
                        className="smart-edit-tracks__ruler"
                        role="slider"
                        tabIndex={0}
                        aria-label={translate('components.canvas.node.smart.edit.smart.edit.tracks.82be1eca')}
                        aria-valuemin={0}
                        aria-valuemax={edit.timeline.durationSeconds}
                        aria-valuenow={time}
                        onPointerDown={(event) => {
                            event.currentTarget.setPointerCapture(event.pointerId)
                            seek(event)
                        }}
                        onPointerMove={(event) => {
                            if (event.currentTarget.hasPointerCapture(event.pointerId)) seek(event)
                        }}
                        onKeyDown={(event) => {
                            if (['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) {
                                event.preventDefault()
                                useSmartEdit.setState({
                                    playing: false,
                                    playheadSeconds:
                                        event.key === 'Home'
                                            ? 0
                                            : event.key === 'End'
                                              ? edit.timeline.durationSeconds
                                              : Math.min(
                                                    edit.timeline.durationSeconds,
                                                    Math.max(0, time + (event.key === 'ArrowLeft' ? -1 : 1) / 30)
                                                )
                                })
                            }
                        }}
                    >
                        {Array.from({length: Math.ceil(duration / step) + 1}, (_, index) => (
                            <span key={index} style={{left: index * step * pps}}>
                                {smartEditClock(index * step)}
                            </span>
                        ))}
                    </div>
                    {lanes.map((lane) => (
                        <div
                            key={lane.id}
                            className={`smart-edit-tracks__lane is-${lane.id}${edit.hiddenTracks?.includes(lane.id as SmartEditTrack) ? ' is-hidden' : ''}`}
                            onPointerDown={() => useSmartEdit.setState({selectedClipId: null})}
                        >
                            {(edit.timeline[lane.key] as SmartEditItem[]).map((item, index) => {
                                const start = draft?.id === item.id ? draft.start : item.timelineStartSeconds
                                const end = draft?.id === item.id ? draft.end : clipEndSeconds(item)
                                const sourceTitle = 'sourceNodeId' in item ? titles[item.sourceNodeId] : undefined
                                const label =
                                    'text' in item
                                        ? item.text ||
                                          translate('components.canvas.node.smart.edit.smart.edit.tracks.fe5bd1f8')
                                        : 'sourceNodeId' in item
                                          ? sourceTitle ||
                                            translate('components.canvas.node.smart.edit.smart.edit.tracks.04e35e03')
                                          : `${lane.label} ${index + 1}`
                                const invalid = 'invalid' in item && item.invalid
                                const ariaLabel = sourceTitle
                                    ? translate(
                                          invalid
                                              ? 'components.canvas.node.smart.edit.smart.edit.tracks.clipAriaInvalidSource'
                                              : 'components.canvas.node.smart.edit.smart.edit.tracks.clipAriaWithSource',
                                          {
                                              p0: lane.label,
                                              p1: index + 1,
                                              p2: sourceTitle
                                          }
                                      )
                                    : translate(
                                          invalid
                                              ? 'components.canvas.node.smart.edit.smart.edit.tracks.clipAriaInvalid'
                                              : 'components.canvas.node.smart.edit.smart.edit.tracks.clipAria',
                                          {
                                              p0: lane.label,
                                              p1: index + 1
                                          }
                                      )
                                return (
                                    <div
                                        key={item.id}
                                        role="button"
                                        tabIndex={0}
                                        aria-label={ariaLabel}
                                        aria-pressed={selected === item.id}
                                        className={`smart-edit-tracks__clip${selected === item.id ? ' is-selected' : ''}${invalid ? ' is-invalid' : ''}`}
                                        style={{left: start * pps, width: Math.max(6, (end - start) * pps)}}
                                        onPointerDown={(event) => begin(event, item, 'move')}
                                        onPointerMove={move}
                                        onPointerUp={() => finish()}
                                        onPointerCancel={() => finish(true)}
                                        onKeyDown={(event) => {
                                            if (event.key === 'Enter' || event.key === ' ') {
                                                event.preventDefault()
                                                useSmartEdit.setState({selectedClipId: item.id})
                                            }
                                        }}
                                    >
                                        <span
                                            className="smart-edit-tracks__handle"
                                            aria-hidden="true"
                                            onPointerDown={(event) => begin(event, item, 'in')}
                                        />
                                        <span title={label}>{label}</span>
                                        <span
                                            className="smart-edit-tracks__handle"
                                            aria-hidden="true"
                                            onPointerDown={(event) => begin(event, item, 'out')}
                                        />
                                    </div>
                                )
                            })}
                            {lane.id === 'video' && drop ? (
                                <span
                                    className="smart-edit-tracks__drop"
                                    aria-hidden="true"
                                    style={{left: drop.at * pps}}
                                />
                            ) : null}
                        </div>
                    ))}
                    <div className="smart-edit-tracks__playhead" style={{left: time * pps}} />
                </div>
            </div>
        </div>
    )
}
