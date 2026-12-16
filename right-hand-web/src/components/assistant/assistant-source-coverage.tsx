'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button} from 'antd'
import type {AssistantApi} from '@/utils/business/assistant'
import type {AssistantSourceCoverage as Coverage, AssistantSourceRef} from '@/types/assistant-artifact'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'

export function AssistantSourceCoverage({
    source,
    runId,
    api,
    onReadEvidence
}: {
    source: Pick<AssistantSourceRef, 'sourceRevisionId'> & {purpose?: string}
    runId: string
    api: AssistantApi
    onReadEvidence: (artifactId: string) => void
}) {
    const translate = useTranslation()
    const alive = useRef(true)
    const pending = useRef(false)
    useEffect(() => {
        alive.current = true
        return () => {
            alive.current = false
        }
    }, [])
    const [value, setValue] = useState<Coverage | null>(null)
    const [busy, setBusy] = useState(false)
    const [error, setError] = useState<string | null>(null)
    const read = async (more = false) => {
        if (pending.current) return
        pending.current = true
        setBusy(true)
        setError(null)
        try {
            const page = await api.artifactCoverage(
                runId,
                source.sourceRevisionId,
                more ? value?.nextCursor || undefined : undefined
            )
            if (!alive.current) return
            if (
                page.sourceRevisionId !== source.sourceRevisionId ||
                !Number.isSafeInteger(page.coveredChunks) ||
                !Number.isSafeInteger(page.totalChunks) ||
                page.coveredChunks < 0 ||
                page.totalChunks < page.coveredChunks
            )
                throw new Error(translate('components.assistant.assistant.source.coverage.3f4d5fd1'))
            if (more && page.nextCursor && page.nextCursor === value?.nextCursor)
                throw new Error(translate('components.assistant.assistant.source.coverage.f87be31c'))
            if (page.items.some((item) => item.sourceRevisionId !== source.sourceRevisionId))
                throw new Error(translate('components.assistant.assistant.source.coverage.8f8af8ac'))
            setValue({
                ...page,
                items:
                    more && value
                        ? [...new Map([...value.items, ...page.items].map((item) => [item.coverageId, item])).values()]
                        : page.items
            })
        } catch (cause) {
            if (alive.current) setError(assistantErrorMessage(cause))
        } finally {
            pending.current = false
            if (alive.current) setBusy(false)
        }
    }
    return (
        <section
            className="assistant-card assistant-card-compact flex flex-col gap-2 rounded-lg border border-[var(--ant-color-border-secondary)]"
            aria-label={translate('components.assistant.assistant.source.coverage.d2853290')}
        >
            <span className="text-xs">
                {source.purpose
                    ? translate('components.assistant.assistant.source.coverage.fixedVersionWithPurpose', {
                          p0: source.purpose
                      })
                    : translate('components.assistant.assistant.source.coverage.fixedVersion')}
            </span>
            <Button size="small" loading={busy} onClick={() => void read()}>
                {value
                    ? translate('components.assistant.assistant.source.coverage.ce9f4f0c')
                    : translate('components.assistant.assistant.source.coverage.6d71adaf')}
            </Button>
            {value ? (
                <>
                    <p role="status" className="text-xs">
                        {translate('components.assistant.assistant.source.coverage.70ed9e42', {
                            p0: value.coveredChunks ?? '',
                            p1: value.totalChunks ?? ''
                        })}
                    </p>
                    <progress
                        value={value.coveredChunks}
                        max={Math.max(1, value.totalChunks)}
                        aria-label={translate('components.assistant.assistant.source.coverage.9fd55233')}
                    />
                    {value.items.map((item) => (
                        <article key={item.coverageId} className="text-xs leading-5">
                            <p>
                                {item.notes
                                    ? translate(
                                          'components.assistant.assistant.source.coverage.coverageItemWithNotes',
                                          {
                                              p0: item.chunkIndex + 1,
                                              p1: item.purpose,
                                              p2: item.notes
                                          }
                                      )
                                    : translate('components.assistant.assistant.source.coverage.coverageItem', {
                                          p0: item.chunkIndex + 1,
                                          p1: item.purpose
                                      })}
                            </p>
                            {item.evidenceArtifactId ? (
                                <Button size="small" onClick={() => onReadEvidence(item.evidenceArtifactId!)}>
                                    {translate('components.assistant.assistant.source.coverage.c1410c5e')}
                                </Button>
                            ) : null}
                        </article>
                    ))}
                    {value.nextCursor ? (
                        <Button size="small" disabled={busy} onClick={() => void read(true)}>
                            {translate('components.assistant.assistant.source.coverage.ca44c40f')}
                        </Button>
                    ) : null}
                </>
            ) : null}
            {error ? (
                <p role="alert" className="text-xs">
                    {error}
                </p>
            ) : null}
        </section>
    )
}
