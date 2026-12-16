'use client'

import {useI18n, useTranslation} from '@/locales'
import type {MessageParams} from '@/locales/types'
import {ExclamationCircleOutlined} from '@ant-design/icons'
import {type ReactNode, useId, useState} from 'react'
import type {VideoQuoteReferenceIssue} from '@/utils/canvas/canvas-video-quote-reference-issues'

export type VideoReferenceIssueGroup = {
    resourceId: string
    index: number
    issues: VideoQuoteReferenceIssue[]
}

type Translate = (key: string, params?: MessageParams) => string

function describe(issue: VideoQuoteReferenceIssue, translate: Translate, formatNumber: (value: number) => string) {
    const value = formatNumber(issue.actual)
    if (issue.kind === 'FILE_SIZE')
        return translate('components.studio.composer.studio.video.reference.errors.32c1ebc5', {
            p0: value,
            p1: issue.maximum
        })
    const limit =
        issue.minimum != null && issue.actual < issue.minimum
            ? translate('components.studio.composer.studio.video.reference.errors.753f8e01', {p0: issue.minimum})
            : translate('components.studio.composer.studio.video.reference.errors.5ce02935', {p0: issue.maximum})
    return translate('components.studio.composer.studio.video.reference.errors.6111259e', {
        p0: value,
        p1: limit,
        p2: issue.width,
        p3: issue.height
    })
}

export function StudioVideoReferenceErrors({
    groups,
    onLocate,
    renderAction
}: {
    groups: VideoReferenceIssueGroup[]
    onLocate: (resourceId: string) => void
    renderAction: (group: VideoReferenceIssueGroup) => ReactNode
}) {
    const i18n = useI18n()
    const translate = useTranslation()
    const formatNumber = (value: number) => i18n.formatNumber(value, {maximumFractionDigits: 2})
    const [expanded, setExpanded] = useState(false)
    const listId = useId()
    const overflow = groups.length - 2
    return (
        <section
            className="studio-composer-reference-errors"
            aria-label={translate('components.studio.composer.studio.video.reference.errors.d8c934e8')}
        >
            <div className="studio-composer-reference-errors__heading" role="status">
                <ExclamationCircleOutlined aria-hidden />{' '}
                {translate('components.studio.composer.studio.video.reference.errors.86f0d040', {
                    p0: groups.length ?? ''
                })}
            </div>
            <ul id={listId}>
                {(expanded ? groups : groups.slice(0, 2)).map((group) => (
                    <li key={group.resourceId}>
                        <button
                            type="button"
                            className="studio-composer-reference-errors__locate"
                            onClick={() => onLocate(group.resourceId)}
                        >
                            {translate('components.studio.composer.studio.video.reference.errors.f6e0bcd8', {
                                p0: group.index ?? ''
                            })}
                        </button>
                        <span>
                            {group.issues
                                .map((issue) => describe(issue, translate, formatNumber))
                                .join(translate('components.shared.9b091a81'))}
                        </span>
                        {renderAction(group)}
                    </li>
                ))}
            </ul>
            {overflow > 0 && (
                <button
                    type="button"
                    aria-controls={listId}
                    aria-expanded={expanded}
                    onClick={() => setExpanded((value) => !value)}
                >
                    {expanded
                        ? translate('components.studio.composer.studio.video.reference.errors.ca6af83f')
                        : translate('components.studio.composer.studio.video.reference.errors.a773e48f', {
                              p0: groups.length ?? ''
                          })}
                </button>
            )}
        </section>
    )
}
