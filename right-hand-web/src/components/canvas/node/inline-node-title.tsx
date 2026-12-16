'use client'

import {useTranslation} from '@/locales'
import {FormOutlined} from '@ant-design/icons'
import {type MouseEvent, useEffect, useRef, useState} from 'react'
import {CanvasTooltip} from '../chrome/canvas-tooltip'

export function InlineNodeTitle({
    title,
    displayTitle = title,
    editable = false,
    disabledReason,
    className = '',
    onActivate,
    onCommit
}: {
    title: string
    displayTitle?: string
    editable?: boolean
    disabledReason?: string
    className?: string
    onActivate?: () => void
    onCommit?: (title: string) => void
}) {
    const translate = useTranslation()
    const inputRef = useRef<HTMLInputElement>(null)
    const [editing, setEditing] = useState(false)
    const [draft, setDraft] = useState(title)

    useEffect(() => {
        if (!editing) return
        inputRef.current?.focus()
        inputRef.current?.select()
    }, [editing])

    const startEditing = (event: MouseEvent<HTMLElement>) => {
        if (!editable) return
        event.preventDefault()
        event.stopPropagation()
        setDraft(title)
        setEditing(true)
    }

    const commit = () => {
        if (!editing) return
        const next = draft.trim().slice(0, 100)
        setEditing(false)
        setDraft(next || title)
        if (editable && next && next !== title) onCommit?.(next)
    }

    return (
        <span className={`inline-node-title${editing ? ' is-editing' : ''}${className ? ` ${className}` : ''}`}>
            {editing && editable ? (
                <input
                    ref={inputRef}
                    className="inline-node-title__input nodrag nowheel"
                    value={draft}
                    maxLength={100}
                    aria-label={translate('components.canvas.node.inline.node.title.4b3d8643')}
                    onPointerDown={(event) => event.stopPropagation()}
                    onClick={(event) => event.stopPropagation()}
                    onChange={(event) => setDraft(event.target.value)}
                    onBlur={commit}
                    onKeyDown={(event) => {
                        event.stopPropagation()
                        if (event.key === 'Enter') event.currentTarget.blur()
                        if (event.key === 'Escape') {
                            setDraft(title)
                            setEditing(false)
                        }
                    }}
                />
            ) : (
                <>
                    {displayTitle ? (
                        <CanvasTooltip
                            title={
                                disabledReason ??
                                (editable
                                    ? translate('components.canvas.node.inline.node.title.efb42eda', {p0: title ?? ''})
                                    : title)
                            }
                        >
                            <button
                                type="button"
                                className="inline-node-title__display nodrag"
                                aria-label={
                                    onActivate
                                        ? translate('components.canvas.node.inline.node.title.5df4b061', {
                                              p0: title ?? ''
                                          })
                                        : title
                                }
                                onClick={(event) => {
                                    event.stopPropagation()
                                    if (onActivate) onActivate()
                                    else if (editable) startEditing(event)
                                }}
                                onDoubleClick={startEditing}
                            >
                                <strong>{displayTitle}</strong>
                            </button>
                        </CanvasTooltip>
                    ) : null}
                    {editable ? (
                        <CanvasTooltip title={translate('components.canvas.node.inline.node.title.a686f76c')}>
                            <button
                                type="button"
                                className="inline-node-title__edit nodrag"
                                aria-label={translate('components.canvas.node.inline.node.title.536761e8', {
                                    p0: title ?? ''
                                })}
                                onClick={startEditing}
                                onPointerDown={(event) => event.stopPropagation()}
                            >
                                <FormOutlined />
                            </button>
                        </CanvasTooltip>
                    ) : null}
                </>
            )}
        </span>
    )
}
