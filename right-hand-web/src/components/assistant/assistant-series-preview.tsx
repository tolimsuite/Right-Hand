'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import type {SeriesCapabilities} from '@/types/assistant-series'

export function AssistantSeriesPreview({
    preview,
    pending,
    onConfirm,
    onRepreview
}: {
    preview: SeriesCapabilities
    pending: boolean
    onConfirm: () => Promise<void>
    onRepreview: () => void
}) {
    const translate = useTranslation()
    const [acceptedDigest, setAcceptedDigest] = useState<string | null>(null),
        [error, setError] = useState<string | null>(null)
    const active = useRef(true),
        submitting = useRef(false)
    useEffect(() => {
        active.current = true
        return () => {
            active.current = false
        }
    }, [])
    const accepted = acceptedDigest === preview.capabilityDigest
    const canCommit = preview.allowed && preview.items.length > 0 && preview.items.every((item) => item.allowed)
    const confirm = async () => {
        if (!accepted || !canCommit || pending || submitting.current) return
        submitting.current = true
        setError(null)
        try {
            await onConfirm()
        } catch (cause) {
            if (active.current)
                setError(
                    cause instanceof Error
                        ? cause.message
                        : translate('components.assistant.assistant.series.preview.91256eb1')
                )
        } finally {
            submitting.current = false
        }
    }
    return (
        <section
            aria-label={translate('components.assistant.assistant.series.preview.dbf5bb6f')}
            className="assistant-card flex flex-col gap-3"
        >
            <strong>
                {translate('components.assistant.assistant.series.preview.40f370a5', {
                    p0:
                        (preview.mode === 'APPEND_NEW'
                            ? translate('components.assistant.assistant.series.preview.4fefd0c7')
                            : translate('components.assistant.assistant.series.preview.045d41a1')) ?? '',
                    p1: preview.items.length ?? ''
                })}
            </strong>
            <p className="text-sm">{translate('components.assistant.assistant.series.preview.0b458b8c')}</p>
            <ol className="list-inside list-decimal space-y-3">
                {preview.items.map((item) => (
                    <li key={item.itemIndex}>
                        <span>
                            {item.proposedTitle
                                ? translate('components.assistant.assistant.series.preview.episodeWithTitle', {
                                      p0: item.episodeNo,
                                      p1: item.proposedTitle
                                  })
                                : translate('components.assistant.assistant.series.preview.episode', {
                                      p0: item.episodeNo
                                  })}
                        </span>
                        {item.proposedDescription ? (
                            <p className="whitespace-pre-wrap text-xs">{item.proposedDescription}</p>
                        ) : null}
                        <p className="text-xs">
                            {translate('components.assistant.assistant.series.preview.1837b6d6', {
                                p0: item.effectiveCharCount ?? '',
                                p1: item.sourceCharStart ?? '',
                                p2: item.sourceCharEnd ?? ''
                            })}
                        </p>
                        {item.currentTargetRevision ? (
                            <details>
                                <summary>{translate('components.assistant.assistant.series.preview.7dab064a')}</summary>
                                <code className="break-all text-xs">{item.currentTargetRevision}</code>
                            </details>
                        ) : (
                            <p className="text-xs">
                                {translate('components.assistant.assistant.series.preview.1f36c55a')}
                            </p>
                        )}
                        {!item.allowed ? (
                            <p role="alert">
                                {translate('components.assistant.assistant.series.preview.9161b8cb', {
                                    p0:
                                        (item.reason ||
                                            translate('components.assistant.assistant.series.preview.98099b49')) ??
                                        ''
                                })}
                            </p>
                        ) : null}
                    </li>
                ))}
            </ol>
            {!preview.allowed ? (
                <p role="alert">
                    {translate('components.assistant.assistant.series.preview.0ee3ef27', {
                        p0:
                            (preview.reason || translate('components.assistant.assistant.series.preview.98099b49')) ??
                            ''
                    })}
                </p>
            ) : null}
            <label className="flex min-h-11 items-center gap-2">
                <input
                    type="checkbox"
                    checked={accepted}
                    disabled={!canCommit || pending}
                    onChange={(event) => setAcceptedDigest(event.target.checked ? preview.capabilityDigest : null)}
                />
                {translate('components.assistant.assistant.series.preview.e9bee264', {p0: preview.items.length ?? ''})}
            </label>
            <div className="flex flex-wrap gap-2">
                <button
                    type="button"
                    className="min-h-11 rounded-lg border px-4"
                    disabled={pending}
                    onClick={onRepreview}
                >
                    {translate('components.assistant.assistant.series.preview.f7bbb6de')}
                </button>
                <button
                    type="button"
                    className="min-h-11 rounded-lg border px-4"
                    disabled={!canCommit || !accepted || pending}
                    onClick={() => void confirm()}
                >
                    {translate('components.assistant.assistant.series.preview.2e9e2c75')}
                </button>
            </div>
            {error ? <p role="alert">{error}</p> : null}
        </section>
    )
}
