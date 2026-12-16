'use client'

import {useLocale, useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, Modal} from 'antd'
import type {
    AssistantArtifactChunk,
    AssistantArtifactSummary,
    AssistantSourceManifest,
    AssistantSourceRevision
} from '@/types/assistant-artifact'
import type {AssistantApi} from '@/utils/business/assistant'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {mergeAssistantSourceContent} from '@/utils/assistant/assistant-artifacts'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import {AssistantArtifactReader} from './assistant-artifact-reader'
import {AssistantSourceCoverage} from './assistant-source-coverage'

const SOURCE_TITLE_KEYS: Record<string, string> = {
    SCRIPT: 'components.assistant.assistant.sources.panel.9b2f5aaa',
    DOCUMENT: 'components.assistant.assistant.sources.panel.549d47c8',
    FREE_CANVAS: 'components.assistant.assistant.sources.panel.b9d5b6d5',
    FLOW_ENTITY: 'components.assistant.assistant.sources.panel.8bc1ba7b'
}

function sourceTitle(source: AssistantSourceRevision, translate: ReturnType<typeof useTranslation>): string {
    return translate(SOURCE_TITLE_KEYS[source.sourceKind] || 'components.assistant.assistant.sources.panel.457c1c75')
}

export function AssistantSourcesPanel({
    store,
    runIds,
    eventSeq
}: {
    store: AssistantSessionStore
    runIds: string[]
    eventSeq: number
}) {
    const translate = useTranslation()
    const locale = useLocale()
    const [selected, setSelected] = useState('')
    const runId = runIds.includes(selected) ? selected : runIds[0] || ''
    const [result, setResult] = useState<{
        runId: string
        items: AssistantSourceRevision[]
        cursor: string | null
    } | null>(null)
    const [manifest, setManifest] = useState<AssistantSourceManifest | null>(null)
    const [manifestError, setManifestError] = useState<string | null>(null)
    const [opened, setOpened] = useState<{runId: string; source: AssistantSourceRevision} | null>(null)
    const [evidence, setEvidence] = useState<AssistantArtifactSummary | null>(null)
    const [error, setError] = useState<string | null>(null)
    const [busy, setBusy] = useState(false)
    const [reload, setReload] = useState(0)
    const generation = useRef(0)
    const morePending = useRef(false)
    useEffect(() => {
        const current = ++generation.current
        morePending.current = false
        if (!runId) return
        void Promise.allSettled([store.api.sourceManifest(runId), store.api.sourcePage(runId)]).then(
            ([references, sources]) => {
                if (generation.current !== current) return
                if (references.status === 'fulfilled') {
                    setManifest(references.value)
                    setManifestError(null)
                } else {
                    setManifest(null)
                    setManifestError(assistantErrorMessage(references.reason))
                }
                if (sources.status === 'fulfilled') {
                    setResult({runId, items: sources.value.items, cursor: sources.value.nextCursor})
                    setError(null)
                } else setError(assistantErrorMessage(sources.reason))
                setBusy(false)
            }
        )
        return () => {
            generation.current += 1
        }
    }, [store, runId, eventSeq, reload])
    const more = async () => {
        if (!result?.cursor || result.runId !== runId || morePending.current) return
        const current = generation.current
        morePending.current = true
        setBusy(true)
        try {
            const page = await store.api.sourcePage(runId, result.cursor)
            if (generation.current !== current) return
            if (page.nextCursor === result.cursor)
                throw new Error(translate('components.assistant.assistant.sources.panel.b4975749'))
            setResult({
                runId,
                items: [
                    ...new Map([...result.items, ...page.items].map((item) => [item.sourceRevisionId, item])).values()
                ],
                cursor: page.nextCursor
            })
            setError(null)
        } catch (cause) {
            if (generation.current === current) setError(assistantErrorMessage(cause))
        } finally {
            if (generation.current === current) {
                morePending.current = false
                setBusy(false)
            }
        }
    }
    const readEvidence = async (artifactId: string) => {
        const current = generation.current
        try {
            const artifact = await store.api.artifactDetail(artifactId)
            if (generation.current === current) setEvidence(artifact)
        } catch (cause) {
            if (generation.current === current) setError(assistantErrorMessage(cause))
        }
    }
    if (!runId) return null
    const items = result?.runId === runId ? result.items : []
    const references = manifest?.runId === runId ? manifest : null
    if (!items.length && !references?.items.length && !error && !manifestError && runIds.length < 2) return null
    return (
        <section
            aria-label={translate('components.assistant.assistant.sources.panel.457c1c75')}
            className="flex min-w-0 flex-col gap-3"
        >
            <div className="flex flex-wrap items-center gap-2">
                <strong className="text-sm">
                    {translate('components.assistant.assistant.sources.panel.457c1c75')}
                </strong>
                <Button size="small" onClick={() => setReload((value) => value + 1)}>
                    {translate('components.assistant.assistant.sources.panel.23d7c71f')}
                </Button>
            </div>
            {runIds.length > 1 ? (
                <details>
                    <summary className="cursor-pointer text-xs">
                        {translate('components.assistant.assistant.sources.panel.b6d7da7e')}
                    </summary>
                    <div className="flex flex-wrap gap-2">
                        {runIds.map((id, index) => (
                            <Button
                                key={id}
                                size="small"
                                type={id === runId ? 'primary' : 'default'}
                                onClick={() => {
                                    setSelected(id)
                                    setOpened(null)
                                    setEvidence(null)
                                }}
                            >
                                {index === 0
                                    ? translate('components.assistant.assistant.sources.panel.677b9201')
                                    : translate('components.assistant.assistant.sources.panel.historyRound', {
                                          p0: index
                                      })}
                            </Button>
                        ))}
                    </div>
                </details>
            ) : null}
            {manifestError ? (
                <p role="alert" className="text-xs">
                    {translate('components.assistant.assistant.sources.panel.4d9745ad', {p0: manifestError ?? ''})}
                </p>
            ) : null}
            {references?.items.length ? (
                <section
                    aria-label={translate('components.assistant.assistant.sources.panel.94050b2a')}
                    className="flex flex-col gap-2"
                >
                    <p className="text-xs">{translate('components.assistant.assistant.sources.panel.f84cb78f')}</p>
                    {references.items.map((item, index) => (
                        <div
                            key={(item.documentId || item.scriptId) + ':' + item.version + ':' + index}
                            className="rounded-lg border border-[var(--ant-color-border-secondary)] p-3"
                        >
                            <strong className="text-sm">
                                {translate(
                                    item.selection
                                        ? 'components.assistant.assistant.sources.panel.versionWithSelection'
                                        : 'components.assistant.assistant.sources.panel.version',
                                    {
                                        p0:
                                            item.kind === 'DOCUMENT'
                                                ? translate('components.assistant.assistant.sources.panel.549d47c8')
                                                : translate('components.assistant.assistant.sources.panel.9b2f5aaa'),
                                        p1: item.version
                                    }
                                )}
                            </strong>
                            <p role="status" className="text-xs">
                                {item.snapshotStatus === 'ACTIVE'
                                    ? translate('components.assistant.assistant.sources.panel.6e461590')
                                    : translate('components.assistant.assistant.sources.panel.3e701d07')}
                            </p>
                        </div>
                    ))}
                    {references.allowedActions.includes('REFRESH_CONTEXT') &&
                    store.getSnapshot().snapshot?.activeRun?.runId === runId ? (
                        <p className="text-xs">{translate('components.assistant.assistant.sources.panel.3ccf13cc')}</p>
                    ) : null}
                </section>
            ) : null}
            {error ? (
                <p role="alert" className="text-xs">
                    {error}
                </p>
            ) : null}
            {items.map((source) => (
                <article
                    key={source.sourceRevisionId}
                    className="assistant-card assistant-card-compact flex flex-col gap-2 rounded-xl border border-[var(--ant-color-border-secondary)]"
                >
                    <strong className="text-sm">{sourceTitle(source, translate)}</strong>
                    <p className="text-xs">
                        {translate('components.assistant.assistant.sources.panel.56ae3a9f', {
                            p0: Number.isSafeInteger(source.charCount)
                                ? translate('components.assistant.assistant.sources.panel.charCount', {
                                      p0: source.charCount.toLocaleString(locale)
                                  })
                                : translate('components.assistant.assistant.sources.panel.3dc3c026'),
                            p1: source.chunkCount
                        })}
                    </p>
                    <Button
                        size="small"
                        onClick={() =>
                            setOpened({
                                runId,
                                source
                            })
                        }
                    >
                        {translate('components.assistant.assistant.sources.panel.500bd19d')}
                    </Button>
                </article>
            ))}
            {!items.length && !references?.items.length && !error && !manifestError ? (
                <p className="text-xs">{translate('components.assistant.assistant.sources.panel.81e7856b')}</p>
            ) : null}
            {result?.runId === runId && result.cursor ? (
                <Button loading={busy} onClick={() => void more()}>
                    {translate('components.assistant.assistant.sources.panel.58f8d123')}
                </Button>
            ) : null}
            {opened ? (
                <Modal
                    open
                    title={sourceTitle(opened.source, translate)}
                    width={960}
                    footer={null}
                    onCancel={() => setOpened(null)}
                    destroyOnHidden
                    className="assistant-artifact-dialog"
                    styles={{body: {maxHeight: '78dvh', overflow: 'auto'}}}
                >
                    <SourceDocument
                        key={opened.runId + ':' + opened.source.sourceRevisionId}
                        runId={opened.runId}
                        source={opened.source}
                        api={store.api}
                        onReadEvidence={(id) => void readEvidence(id)}
                    />
                </Modal>
            ) : null}
            {evidence ? (
                <AssistantArtifactReader
                    key={evidence.artifactId}
                    artifact={evidence}
                    api={store.api}
                    store={store}
                    onClose={() => setEvidence(null)}
                />
            ) : null}
        </section>
    )
}

function SourceDocument({
    runId,
    source,
    api,
    onReadEvidence
}: {
    runId: string
    source: AssistantSourceRevision
    api: AssistantApi
    onReadEvidence: (id: string) => void
}) {
    const translate = useTranslation()
    const [content, setContent] = useState<{
        chunks: AssistantArtifactChunk[]
        nextAfterChunkIndex: number
        complete: boolean
    }>({chunks: [], nextAfterChunkIndex: -1, complete: false})
    const [busy, setBusy] = useState(true)
    const [error, setError] = useState<string | null>(null)
    const alive = useRef(true)
    const pending = useRef(false)
    useEffect(() => {
        alive.current = true
        let active = true
        void api
            .sourceContent(runId, source.sourceRevisionId)
            .then((page) => mergeAssistantSourceContent(source, [], page))
            .then((value) => {
                if (active) setContent(value)
            })
            .catch((cause) => {
                if (active) setError(assistantErrorMessage(cause))
            })
            .finally(() => {
                if (active) setBusy(false)
            })
        return () => {
            active = false
            alive.current = false
        }
    }, [api, runId, source])
    const more = async () => {
        if (busy || pending.current || content.complete) return
        pending.current = true
        setBusy(true)
        setError(null)
        try {
            const page = await api.sourceContent(runId, source.sourceRevisionId, content.nextAfterChunkIndex)
            const value = await mergeAssistantSourceContent(source, content.chunks, page)
            if (!alive.current) return
            if (!value.complete && value.nextAfterChunkIndex <= content.nextAfterChunkIndex)
                throw new Error(translate('components.assistant.assistant.sources.panel.dcfb7b6e'))
            setContent(value)
        } catch (cause) {
            if (alive.current) setError(assistantErrorMessage(cause))
        } finally {
            pending.current = false
            if (alive.current) setBusy(false)
        }
    }
    return (
        <div className="assistant-panel assistant-artifact-reader flex min-w-0 flex-col gap-3">
            <p role="status" className="text-sm">
                {content.complete
                    ? translate('components.assistant.assistant.sources.panel.8211530c')
                    : translate('components.assistant.assistant.sources.panel.readProgress', {
                          p0: content.chunks.length,
                          p1: source.chunkCount
                      })}
            </p>
            <p className="text-xs">{translate('components.assistant.assistant.sources.panel.44c3e1f0')}</p>
            {error ? (
                <p role="alert" className="text-xs">
                    {error}
                </p>
            ) : null}
            <section
                aria-label={translate('components.assistant.assistant.sources.panel.ebd14134')}
                tabIndex={0}
                className="assistant-artifact-body rounded-xl border border-[var(--ant-color-border-secondary)]"
            >
                {content.chunks.map((chunk) => (
                    <pre key={chunk.chunkIndex} className="whitespace-pre-wrap break-words font-sans text-sm leading-6">
                        {chunk.content}
                    </pre>
                ))}
            </section>
            {!content.complete ? (
                <Button loading={busy} onClick={() => void more()}>
                    {error
                        ? translate('components.assistant.assistant.sources.panel.8ca54b11')
                        : translate('components.assistant.assistant.sources.panel.0fd52d5d')}
                </Button>
            ) : null}
            <AssistantSourceCoverage source={source} runId={runId} api={api} onReadEvidence={onReadEvidence} />
        </div>
    )
}
