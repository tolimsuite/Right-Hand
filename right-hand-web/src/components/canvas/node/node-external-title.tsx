'use client'

import type {NodeKind} from '@/types'
import {STUDIO_NODE_META} from '@/utils/studio/catalog'
import {CANVAS_NODE_NUMBERED_TITLE_PATTERN, CANVAS_NODE_TITLE_SUFFIXES} from '@/utils/canvas/canvas-node-compatibility'
import {useTranslation} from '@/locales'
import {NodeIcon} from './node-icon'
import {InlineNodeTitle} from './inline-node-title'

export function NodeExternalTitle({
                                      kind,
                                      title,
                                      editable = false,
                                      plain = false,
                                      readOnly = false,
                                      disabledReason,
                                      onTitleChange
                                  }: {
    kind: NodeKind
    title: string
    editable?: boolean
    plain?: boolean
    readOnly?: boolean
    disabledReason?: string
    onTitleChange?: (title: string) => void
}) {
    const meta = STUDIO_NODE_META[kind]
    const storedTitle = title.trim()
    const numberedDefault = storedTitle.startsWith(meta.label) && CANVAS_NODE_NUMBERED_TITLE_PATTERN.test(storedTitle.slice(meta.label.length))
    const suffixDefault = CANVAS_NODE_TITLE_SUFFIXES.some((suffix) => storedTitle === meta.label + suffix || storedTitle === `${meta.label} ${suffix}`)
    const heading = !storedTitle || !plain && (numberedDefault || suffixDefault) ? meta.label : storedTitle
    return (
        <div className={`node-external-title${editable ? ' is-editable' : ''}`}>
            {!plain ? <>
        <span className="node-external-title__chip" aria-hidden>
          <NodeIcon kind={kind} variant="chip"/>
        </span>
            </> : null}
            {readOnly ? <strong className="inline-node-title__display">{heading}</strong> : <InlineNodeTitle
                className="node-external-title__editor"
                title={heading}
                editable={editable}
                disabledReason={disabledReason}
                onCommit={onTitleChange}
            />}
        </div>
    )
}

export function ImagePendingPreview({
                                        kind = 'image',
                                        title,
                                        actionLabel,
                                        onAction
                                    }: {
    kind?: NodeKind
    title?: string
    actionLabel?: string
    onAction?: () => void
}) {
    const translate = useTranslation()
    const meta = STUDIO_NODE_META[kind]
    const heading = title ?? translate('components.canvas.node.node.external.title.7f1f7f07', {p0: (meta.label) ?? ''})
    return (
        <div className="image-pending-preview">
            <div className="node-empty-preview__stage image-pending-preview__stage">
        <span className="node-empty-preview__watermark" aria-hidden>
          <NodeIcon kind={kind} variant="watermark"/>
        </span>
                <span className="image-pending-preview__title">{heading}</span>
            </div>
            {actionLabel && onAction ? (
                <button
                    type="button"
                    className="image-pending-preview__action nodrag"
                    onClick={(event) => {
                        event.stopPropagation()
                        onAction()
                    }}
                >
                    {actionLabel}
                </button>
            ) : null}
        </div>
    )
}
