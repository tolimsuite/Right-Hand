'use client'

import {useTranslation} from '@/locales'
import {type ReactNode, useId, useState} from 'react'
import {InputNumber, Slider} from 'antd'
import {
    AppstoreAddOutlined,
    CaretRightOutlined,
    DownloadOutlined,
    DownOutlined,
    KeyOutlined,
    LoadingOutlined,
    PauseOutlined,
    SlidersOutlined,
    UpOutlined,
    VideoCameraOutlined
} from '@ant-design/icons'
import {
    CANVAS_DROPDOWN_POPOVER_CLASS as STUDIO_CANVAS_DROPDOWN_POPOVER_CLASS,
    type CanvasDropdownItem as StudioCanvasDropdownItem,
    CanvasDropdownPopover as StudioCanvasDropdownPopover
} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import './director-timeline-toolbar-styles'

export type TimelineToolbarAction = StudioCanvasDropdownItem & {run: () => void}

export function DirectorTimelineToolbar({
    playing,
    playhead,
    playbackEnd,
    duration,
    zoom,
    onPlay,
    onDuration,
    onZoom,
    onClose,
    shots,
    lanes,
    keyframes,
    actorActions,
    output,
    exporting,
    captureBusy
}: {
    playing: boolean
    playhead: number
    playbackEnd: number
    duration: number
    zoom: number
    onPlay: () => void
    onDuration: (value: number | null) => void
    onZoom: (value: number) => void
    onClose: () => void
    shots: TimelineToolbarAction[]
    lanes: TimelineToolbarAction[]
    keyframes: TimelineToolbarAction[]
    actorActions?: TimelineToolbarAction[]
    output: TimelineToolbarAction[]
    exporting: boolean
    captureBusy: boolean
}) {
    const translate = useTranslation()
    const [open, setOpen] = useState<string | null>(null)
    const durationId = useId()
    const menu = (
        id: string,
        label: string,
        icon: ReactNode,
        items: TimelineToolbarAction[],
        disabledHint?: string
    ) => (
        <StudioCanvasDropdownPopover
            key={id}
            open={open === id}
            onOpenChange={(value) => setOpen(value ? id : null)}
            placement={id === 'output' ? 'topRight' : 'topLeft'}
            autoAdjustOverflow
            ariaLabel={translate('components.studio.director.director.timeline.toolbar.9ff4bc70', {p0: label ?? ''})}
            items={items}
            onSelect={(key) => items.find((item) => item.key === key)?.run()}
            trigger={
                <StudioCanvasTooltip title={disabledHint || label}>
                    <button
                        type="button"
                        className={`director-timeline-tool${id === 'output' ? ' is-primary' : ''}`}
                        aria-label={label}
                        aria-haspopup="menu"
                        aria-expanded={open === id}
                        disabled={Boolean(disabledHint)}
                    >
                        <span aria-hidden>{icon}</span>
                        <span>{label}</span>
                        <DownOutlined className="director-timeline-tool__chevron" aria-hidden />
                    </button>
                </StudioCanvasTooltip>
            }
        />
    )
    return (
        <header
            className="director-timeline-toolbar"
            aria-label={translate('components.studio.director.director.timeline.toolbar.c2b03845')}
        >
            <div
                className="director-timeline-toolbar__playback"
                role="group"
                aria-label={translate('components.studio.director.director.timeline.toolbar.672459b2')}
            >
                <StudioCanvasTooltip
                    title={
                        playing
                            ? translate('components.studio.director.director.timeline.toolbar.1e493fe1')
                            : translate('components.studio.director.director.timeline.toolbar.211e95ec')
                    }
                >
                    <button
                        type="button"
                        className="director-timeline-tool is-play"
                        aria-label={
                            playing
                                ? translate('components.studio.director.director.timeline.toolbar.706a8603')
                                : translate('components.studio.director.director.timeline.toolbar.556ae3cc')
                        }
                        data-previz-step="playback"
                        onClick={onPlay}
                    >
                        {playing ? <PauseOutlined aria-hidden /> : <CaretRightOutlined aria-hidden />}
                    </button>
                </StudioCanvasTooltip>
                <span
                    className="director-timeline-toolbar__time"
                    aria-label={translate('components.studio.director.director.timeline.toolbar.ded0583a', {
                        p0: playhead.toFixed(2) ?? '',
                        p1: playbackEnd.toFixed(2) ?? ''
                    })}
                >
                    <strong>{playhead.toFixed(2)}</strong>
                    <span>/ {playbackEnd.toFixed(2)} s</span>
                </span>
            </div>
            <div
                className="director-timeline-toolbar__editing"
                role="group"
                aria-label={translate('components.studio.director.director.timeline.toolbar.1c0b3a8d')}
            >
                {shots.length
                    ? menu(
                          'shots',
                          translate('components.studio.director.director.timeline.toolbar.47cee22c'),
                          <VideoCameraOutlined />,
                          shots
                      )
                    : null}
                {menu(
                    'lanes',
                    translate('components.studio.director.director.timeline.toolbar.c959ad10'),
                    <AppstoreAddOutlined />,
                    lanes,
                    lanes.length
                        ? undefined
                        : translate('components.studio.director.director.timeline.toolbar.44cfc960')
                )}
                {menu(
                    'keyframes',
                    translate('components.studio.director.director.timeline.toolbar.235f28ab'),
                    <KeyOutlined />,
                    keyframes
                )}
                {actorActions
                    ? menu(
                          'actor',
                          translate('components.studio.director.director.timeline.toolbar.de36e93c'),
                          <CaretRightOutlined />,
                          actorActions
                      )
                    : null}
            </div>
            <div
                className="director-timeline-toolbar__output"
                role="group"
                aria-label={translate('components.studio.director.director.timeline.toolbar.e48501bd')}
            >
                <StudioCanvasPopover
                    open={open === 'view'}
                    onOpenChange={(value) => setOpen(value ? 'view' : null)}
                    trigger="click"
                    placement="topRight"
                    arrow={false}
                    autoAdjustOverflow
                    classNames={{root: STUDIO_CANVAS_DROPDOWN_POPOVER_CLASS}}
                    content={
                        <div
                            className="director-timeline-view"
                            role="dialog"
                            aria-label={translate('components.studio.director.director.timeline.toolbar.d878fd8c')}
                        >
                            <div className="director-timeline-view__row">
                                <label htmlFor={durationId}>
                                    {translate('components.studio.director.director.timeline.toolbar.a6b4d377')}
                                </label>
                                <InputNumber
                                    id={durationId}
                                    aria-label={translate(
                                        'components.studio.director.director.timeline.toolbar.d33fcd35'
                                    )}
                                    min={0.1}
                                    step={0.5}
                                    value={duration}
                                    size="small"
                                    suffix={translate('components.studio.director.director.timeline.toolbar.5de8eb9e')}
                                    onChange={onDuration}
                                />
                            </div>
                            <div className="director-timeline-view__row">
                                <span>
                                    {translate('components.studio.director.director.timeline.toolbar.640772df')}
                                </span>
                                <Slider
                                    aria-label={translate(
                                        'components.studio.director.director.timeline.toolbar.24d911d7'
                                    )}
                                    min={24}
                                    max={240}
                                    step={4}
                                    value={zoom}
                                    onChange={onZoom}
                                    tooltip={{formatter: (value) => `${value} px/s`}}
                                />
                            </div>
                            <p>{translate('components.studio.director.director.timeline.toolbar.26b9a432')}</p>
                        </div>
                    }
                >
                    <StudioCanvasTooltip
                        title={translate('components.studio.director.director.timeline.toolbar.b903cdaf')}
                    >
                        <button
                            type="button"
                            className="director-timeline-tool"
                            aria-label={translate('components.studio.director.director.timeline.toolbar.816a3514')}
                            aria-haspopup="dialog"
                            aria-expanded={open === 'view'}
                            data-previz-step="ruler"
                        >
                            <SlidersOutlined aria-hidden />
                            <span className="director-timeline-tool__view-label">
                                {translate('components.studio.director.director.timeline.toolbar.ef87b437')}
                            </span>
                        </button>
                    </StudioCanvasTooltip>
                </StudioCanvasPopover>
                {menu(
                    'output',
                    exporting
                        ? translate('components.studio.director.director.timeline.toolbar.2b548cb9')
                        : translate('components.studio.director.director.timeline.toolbar.513ed601'),
                    exporting ? <LoadingOutlined spin /> : <DownloadOutlined />,
                    output,
                    captureBusy ? translate('components.studio.director.director.timeline.toolbar.e99836e7') : undefined
                )}
                <StudioCanvasTooltip title={translate('components.studio.director.director.timeline.toolbar.7083bec3')}>
                    <button
                        type="button"
                        className="director-timeline-tool is-icon"
                        aria-label={translate('components.studio.director.director.timeline.toolbar.7083bec3')}
                        onClick={onClose}
                    >
                        <UpOutlined aria-hidden />
                    </button>
                </StudioCanvasTooltip>
            </div>
        </header>
    )
}
