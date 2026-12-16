'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {InputNumber} from 'antd'
import {CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import type {SmartEditCommand, SmartEditRect, SmartEditTextAnim, SmartEditTransitionType} from '@/types'
import type {SmartEditItem} from '@/utils/studio/smart-edit-commands'
import {SMART_EDIT_OVERLAY_RECT} from '@/utils/studio/smart-edit'

export function SmartEditInspector({
    item,
    disabled,
    command,
    videoIndex,
    videoCount
}: {
    item?: SmartEditItem
    disabled: boolean
    command: (command: SmartEditCommand) => void
    videoIndex: number | null
    videoCount: number
}) {
    const translate = useTranslation()
    if (!item)
        return (
            <aside className="smart-edit-inspector">
                <strong>{translate('components.canvas.node.smart.edit.smart.edit.inspector.03eddd19')}</strong>
                <p>{translate('components.canvas.node.smart.edit.smart.edit.inspector.04e552a4')}</p>
            </aside>
        )
    const rect =
        'rect' in item ? item.rect : 'overlayRect' in item ? (item.overlayRect ?? SMART_EDIT_OVERLAY_RECT) : undefined
    const setRect = (key: keyof SmartEditRect, value: number) => {
        if (!rect) return
        const next = {...rect, [key]: value}
        next.x = Math.min(next.x, 1 - next.w)
        next.y = Math.min(next.y, 1 - next.h)
        command(
            'text' in item
                ? {type: 'updateText', clipId: item.id, patch: {rect: next}}
                : {
                      type: 'setOverlayRect',
                      clipId: item.id,
                      rect: next
                  }
        )
    }
    const number = (
        label: string,
        value: number,
        onChange: (value: number) => void,
        min = 0,
        max = 86400,
        step = 0.1,
        precision = 3
    ) => (
        <label>
            {label}
            <InputNumber
                aria-label={label}
                size="small"
                value={value}
                min={min}
                max={max}
                step={step}
                precision={precision}
                disabled={disabled}
                onChange={(next) => {
                    if (next != null && Number.isFinite(next)) onChange(next)
                }}
            />
        </label>
    )
    return (
        <aside className="smart-edit-inspector">
            <strong>{translate('components.canvas.node.smart.edit.smart.edit.inspector.03eddd19')}</strong>
            {'invalid' in item && item.invalid ? (
                <p role="alert">{translate('components.canvas.node.smart.edit.smart.edit.inspector.aea91d30')}</p>
            ) : null}
            {videoIndex != null
                ? number(
                      translate('components.canvas.node.smart.edit.smart.edit.inspector.221b028f'),
                      videoIndex + 1,
                      (index) =>
                          command({
                              type: 'reorderVideoClip',
                              clipId: item.id,
                              toIndex: Math.round(index) - 1
                          }),
                      1,
                      videoCount,
                      1,
                      0
                  )
                : number(
                      translate('components.canvas.node.smart.edit.smart.edit.inspector.fccf6a4c'),
                      item.timelineStartSeconds,
                      (time) =>
                          command({
                              type: 'moveClip',
                              clipId: item.id,
                              timelineStartSeconds: time
                          })
                  )}
            {'range' in item ? (
                <>
                    {number(
                        translate('components.canvas.node.smart.edit.smart.edit.inspector.3cdac389'),
                        item.range.startSeconds,
                        (start) =>
                            command({
                                type: 'trimClip',
                                clipId: item.id,
                                range: {...item.range, startSeconds: start}
                            }),
                        0,
                        item.range.endSeconds - 0.001
                    )}
                    {number(
                        translate('components.canvas.node.smart.edit.smart.edit.inspector.0a514dc1'),
                        item.range.endSeconds,
                        (end) =>
                            command({
                                type: 'trimClip',
                                clipId: item.id,
                                range: {...item.range, endSeconds: end}
                            }),
                        item.range.startSeconds + 0.001,
                        item.sourceDurationSeconds
                    )}
                    {number(
                        translate('components.canvas.node.smart.edit.smart.edit.inspector.0318c7ef'),
                        item.volume,
                        (volume) =>
                            command({
                                type: 'setVolume',
                                clipId: item.id,
                                volume
                            }),
                        0,
                        1,
                        0.05
                    )}
                </>
            ) : (
                <>
                    {number(
                        translate('components.canvas.node.smart.edit.smart.edit.inspector.935cd5d0'),
                        item.durationSeconds,
                        (durationSeconds) =>
                            command({
                                type: 'updateText',
                                clipId: item.id,
                                patch: {durationSeconds}
                            }),
                        0.04
                    )}
                    <label>
                        {translate('components.canvas.node.smart.edit.smart.edit.inspector.6e9eec49')}
                        <textarea
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.inspector.5138fe66')}
                            disabled={disabled}
                            value={item.text}
                            maxLength={2000}
                            onChange={(event) =>
                                command({
                                    type: 'updateText',
                                    clipId: item.id,
                                    patch: {text: event.target.value}
                                })
                            }
                        />
                    </label>
                </>
            )}
            {'track' in item && item.track === 'video' ? (
                <>
                    <SmartEditSelect
                        ariaLabel={translate('components.canvas.node.smart.edit.smart.edit.inspector.c3691e64')}
                        value={item.transitionOut?.type || 'cut'}
                        disabled={disabled}
                        options={[
                            ['cut', translate('components.canvas.node.smart.edit.smart.edit.inspector.9aef2918')],
                            ['fade', translate('components.canvas.node.smart.edit.smart.edit.inspector.a3769f2e')],
                            ['dissolve', translate('components.canvas.node.smart.edit.smart.edit.inspector.03ce90fc')],
                            ['wipe', translate('components.canvas.node.smart.edit.smart.edit.inspector.60688bfb')]
                        ]}
                        onChange={(value) =>
                            command({
                                type: 'setTransition',
                                clipId: item.id,
                                transitionOut: {
                                    type: value as SmartEditTransitionType,
                                    durationSeconds: value === 'cut' ? 0 : 0.5
                                }
                            })
                        }
                    />
                    {item.transitionOut?.type !== 'cut' && item.transitionOut
                        ? number(
                              translate('components.canvas.node.smart.edit.smart.edit.inspector.15dc5743'),
                              item.transitionOut.durationSeconds,
                              (durationSeconds) =>
                                  command({
                                      type: 'setTransition',
                                      clipId: item.id,
                                      transitionOut: {type: item.transitionOut!.type, durationSeconds}
                                  }),
                              0,
                              item.range.endSeconds - item.range.startSeconds
                          )
                        : null}
                </>
            ) : null}
            {rect ? (
                <div className="smart-edit-inspector__rect">
                    {(['x', 'y', 'w', 'h'] as const).map((key) => (
                        <div key={key}>
                            {number(
                                translate('components.canvas.node.smart.edit.smart.edit.inspector.78bfe54b', {
                                    p0: key ?? ''
                                }),
                                rect[key],
                                (value) => setRect(key, value),
                                key === 'w' || key === 'h' ? 0.02 : 0,
                                1,
                                0.02
                            )}
                        </div>
                    ))}
                </div>
            ) : null}
            {'fontSize' in item ? (
                <>
                    {number(
                        translate('components.canvas.node.smart.edit.smart.edit.inspector.f8541e94'),
                        item.fontSize,
                        (fontSize) =>
                            command({
                                type: 'updateText',
                                clipId: item.id,
                                patch: {fontSize}
                            }),
                        8,
                        200,
                        1
                    )}
                    <label>
                        {translate('components.canvas.node.smart.edit.smart.edit.inspector.e12d969e')}
                        <input
                            type="color"
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.inspector.e12d969e')}
                            value={item.color}
                            disabled={disabled}
                            onChange={(event) =>
                                command({
                                    type: 'updateText',
                                    clipId: item.id,
                                    patch: {color: event.target.value}
                                })
                            }
                        />
                    </label>
                    <SmartEditSelect
                        ariaLabel={translate('components.canvas.node.smart.edit.smart.edit.inspector.4b015160')}
                        value={item.animation}
                        disabled={disabled}
                        options={[
                            ['none', translate('components.canvas.node.smart.edit.smart.edit.inspector.084ac42a')],
                            ['fade', translate('components.canvas.node.smart.edit.smart.edit.inspector.a3769f2e')],
                            ['slide', translate('components.canvas.node.smart.edit.smart.edit.inspector.52fe0de8')]
                        ]}
                        onChange={(value) =>
                            command({
                                type: 'updateText',
                                clipId: item.id,
                                patch: {animation: value as SmartEditTextAnim}
                            })
                        }
                    />
                </>
            ) : null}
            <button
                type="button"
                disabled={disabled}
                className="smart-edit-inspector__delete"
                onClick={() =>
                    command({
                        type: 'removeClip',
                        clipId: item.id
                    })
                }
            >
                {translate('components.canvas.node.smart.edit.smart.edit.inspector.ebfb3707')}
            </button>
        </aside>
    )
}

function SmartEditSelect({
    ariaLabel,
    value,
    options,
    disabled,
    onChange
}: {
    ariaLabel: string
    value: string
    options: string[][]
    disabled: boolean
    onChange: (value: string) => void
}) {
    useTranslation()
    const [open, setOpen] = useState(false)
    const selected = options.find(([key]) => key === value)
    return (
        <label className="smart-edit-inspector__select-label">
            {ariaLabel}
            <CanvasDropdownPopover
                open={open}
                onOpenChange={setOpen}
                placement="top"
                ariaLabel={ariaLabel}
                activeKey={value}
                items={options.map(([key, label]) => ({key, label}))}
                onSelect={onChange}
                trigger={
                    <button type="button" className="smart-edit-inspector__select" disabled={disabled}>
                        {selected?.[1] || value}
                        <span aria-hidden>{'\u2304'}</span>
                    </button>
                }
            />
        </label>
    )
}
