'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button} from 'antd'
import type {AssistantArtifactSummary} from '@/types/assistant-artifact'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import type {
    AssistantSeriesEditorAdapter,
    PendingSeriesAdoption,
    SeriesCapabilities,
    SeriesCapabilityRequest,
    SeriesMode,
    SeriesReceipt
} from '@/types/assistant-series'
import {seriesCommitFromPreview, verifySeriesCapabilities} from '@/utils/assistant/assistant-series-adoption'
import {assistantArtifactTitle} from '@/utils/assistant/assistant-artifacts'
import {assistantCommandId, assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import {AssistantSeriesPreview} from './assistant-series-preview'

export function AssistantSeriesAdoptionPanel({
    store,
    artifacts,
    adapter
}: {
    store: AssistantSessionStore
    artifacts: AssistantArtifactSummary[]
    adapter: AssistantSeriesEditorAdapter
}) {
    const translate = useTranslation()
    const [mode, setMode] = useState<SeriesMode>('APPEND_NEW'),
        [artifactId, setArtifact] = useState(''),
        [keyword, setKeyword] = useState('')
    const [pairs, setPairs] = useState<{artifactId: string; episodeId: string}[]>([])
    const [episodes, setEpisodes] = useState<
            {
                episodeId: string
                episodeNo: number
                title: string
            }[]
        >([]),
        [nextPage, setNextPage] = useState<number | null>(1)
    const [preview, setPreview] = useState<SeriesCapabilities | null>(null),
        [busy, setBusy] = useState(false),
        [error, setError] = useState<string | null>(null)
    const [notice, setNotice] = useState<string | null>(null),
        [receipt, setReceipt] = useState<SeriesReceipt | null>(null)
    const alive = useRef(true),
        generation = useRef(0),
        readPending = useRef(false),
        preparing = useRef(false),
        confirming = useRef(false)
    const prepared = useRef<{
        request: SeriesCapabilityRequest
        assertUnchanged: () => void
        sessionId: string
    } | null>(null)
    const applied = useRef('')
    const state = store.getSnapshot(),
        snapshot = state.snapshot
    const validScope =
        store.api.transport.kind === 'MAIN' &&
        store.scope.moduleCode === 'SCREENWRITER' &&
        store.scope.episodeId === '0' &&
        store.scope.projectId === adapter.projectId &&
        snapshot?.projectId === adapter.projectId &&
        snapshot.episodeId === '0'
    const candidates = artifacts.filter((item) => item.status === 'FINALIZED' && item.artifactType === 'SCREENPLAY')
    const blocked = busy || !state.writable || state.busy || !!state.pendingCommand || !validScope
    useEffect(() => {
        alive.current = true
        const requestGeneration = generation
        return () => {
            alive.current = false
            requestGeneration.current++
            prepared.current = null
        }
    }, [store, adapter])
    useEffect(() => {
        const result = state.lastCommandResult
        if (result?.action !== 'adoptSeries' || applied.current === result.body.clientRequestId) return
        applied.current = String(result.body.clientRequestId)
        const value = result.result as SeriesReceipt
        let active = true
        void adapter
            .applied(value)
            .then((message) => {
                if (active) {
                    setReceipt(value)
                    setNotice(message || translate('components.assistant.assistant.series.adoption.panel.92dacefa'))
                    setPreview(null)
                    prepared.current = null
                }
            })
            .catch((cause) => {
                if (active) {
                    setReceipt(value)
                    setError(
                        translate('components.assistant.assistant.series.adoption.panel.savedReadError', {
                            p0: assistantErrorMessage(cause)
                        })
                    )
                }
            })
        return () => {
            active = false
        }
    }, [state.lastCommandResult, adapter])
    const invalidate = () => {
        generation.current++
        prepared.current = null
        setPreview(null)
        setError(null)
    }
    const loadEpisodes = async (reset = false) => {
        if (readPending.current || !validScope || (!reset && !nextPage)) return
        readPending.current = true
        const current = generation.current,
            sessionId = snapshot?.sessionId
        try {
            const page = await adapter.episodes(reset ? 1 : nextPage!)
            if (
                !alive.current ||
                current !== generation.current ||
                store.getSnapshot().snapshot?.sessionId !== sessionId
            )
                return
            setEpisodes((previous) => [
                ...new Map([...(reset ? [] : previous), ...page.items].map((item) => [item.episodeId, item])).values()
            ])
            setNextPage(page.nextPage)
        } catch (cause) {
            if (alive.current && current === generation.current) setError(assistantErrorMessage(cause))
        } finally {
            readPending.current = false
        }
    }
    const requestPreview = async () => {
        if (!snapshot || blocked || preparing.current) return
        preparing.current = true
        setBusy(true)
        setError(null)
        setPreview(null)
        const current = ++generation.current,
            sessionId = snapshot.sessionId
        const request: SeriesCapabilityRequest =
            mode === 'APPEND_NEW'
                ? {
                      sessionId,
                      mode,
                      artifactId,
                      episodeKeyword: keyword
                  }
                : {sessionId, mode, items: structuredClone(pairs)}
        try {
            const selected = mode === 'APPEND_NEW' ? [artifactId] : pairs.map((item) => item.artifactId)
            if (!selected.length || selected.some((id) => !candidates.some((item) => item.artifactId === id)))
                throw new Error(translate('components.assistant.assistant.series.adoption.panel.af2d450b'))
            const editor = await adapter.prepare(request)
            const value = await store.api.seriesCapabilities(request)
            editor.assertUnchanged()
            if (
                !alive.current ||
                current !== generation.current ||
                store.getSnapshot().snapshot?.sessionId !== sessionId
            )
                return
            const scope = {
                actorId: store.actorId,
                sessionId,
                projectId: adapter.projectId,
                episodeId: '0' as const,
                moduleCode: 'SCREENWRITER' as const
            }
            const checked = verifySeriesCapabilities(value, request, scope)
            if (
                checked.items.some(
                    (item) =>
                        item.episodeId &&
                        editor.targetRevisions[item.episodeId] &&
                        editor.targetRevisions[item.episodeId] !== item.currentTargetRevision
                )
            )
                throw new Error(translate('components.assistant.assistant.series.adoption.panel.3fba7b6b'))
            prepared.current = {request, assertUnchanged: editor.assertUnchanged, sessionId}
            setPreview(checked)
        } catch (cause) {
            if (alive.current && current === generation.current) setError(assistantErrorMessage(cause))
        } finally {
            preparing.current = false
            if (alive.current) setBusy(false)
        }
    }
    const confirm = async () => {
        const ready = prepared.current
        if (!preview || !ready || blocked || confirming.current) return
        confirming.current = true
        try {
            if (store.getSnapshot().snapshot?.sessionId !== ready.sessionId)
                throw new Error(translate('components.assistant.assistant.series.adoption.panel.9b9d6b86'))
            ready.assertUnchanged()
            const scope = {
                actorId: store.actorId,
                sessionId: ready.sessionId,
                projectId: adapter.projectId,
                episodeId: '0' as const,
                moduleCode: 'SCREENWRITER' as const
            }
            const operation: PendingSeriesAdoption = {
                schemaVersion: 1,
                scope,
                preview,
                preparedRequest: ready.request,
                request: seriesCommitFromPreview(scope, preview, assistantCommandId())
            }
            const accepted = await store.execute('adoptSeries', {
                sessionId: scope.sessionId,
                clientRequestId: operation.request.clientRequestId,
                seriesOperation: operation
            })
            if (!accepted)
                throw new Error(
                    store.getSnapshot().error ||
                        translate('components.assistant.assistant.series.adoption.panel.6fe7de06')
                )
        } catch (cause) {
            if (alive.current) setError(assistantErrorMessage(cause))
            throw cause
        } finally {
            confirming.current = false
            if (alive.current) {
                prepared.current = null
                setPreview(null)
            }
        }
    }
    if (!validScope) return null
    return (
        <details
            className="assistant-card flex flex-col gap-3"
            aria-label={translate('components.assistant.assistant.series.adoption.panel.d44f78a4')}
        >
            <summary className="min-h-11 cursor-pointer py-3 text-sm font-medium">
                {translate('components.assistant.assistant.series.adoption.panel.5f8000bb')}
            </summary>
            <p className="text-xs leading-5">
                {translate('components.assistant.assistant.series.adoption.panel.43999bae')}
            </p>
            <label className="my-2 flex min-h-11 flex-col gap-1 text-sm">
                {translate('components.assistant.assistant.series.adoption.panel.37afe089')}
                <select
                    className="assistant-field min-h-11 rounded border bg-transparent p-2"
                    value={mode}
                    disabled={blocked}
                    onChange={(event) => {
                        invalidate()
                        setMode(event.target.value as SeriesMode)
                    }}
                >
                    <option value="APPEND_NEW">
                        {translate('components.assistant.assistant.series.adoption.panel.5c8b3cbb')}
                    </option>
                    <option value="UPDATE_EXISTING">
                        {translate('components.assistant.assistant.series.adoption.panel.a206e1c7')}
                    </option>
                </select>
            </label>
            {!candidates.length ? (
                <p className="text-xs">{translate('components.assistant.assistant.series.adoption.panel.309f9352')}</p>
            ) : null}
            {mode === 'APPEND_NEW' ? (
                <div className="flex flex-col gap-2">
                    <label className="text-sm">
                        {translate('components.assistant.assistant.series.adoption.panel.9739e99d')}
                        <select
                            aria-label={translate('components.assistant.assistant.series.adoption.panel.119a15d8')}
                            className="assistant-field min-h-11 w-full rounded border bg-transparent p-2"
                            value={artifactId}
                            disabled={blocked}
                            onChange={(event) => {
                                invalidate()
                                setArtifact(event.target.value)
                            }}
                        >
                            <option value="">
                                {translate('components.assistant.assistant.series.adoption.panel.accee2c0')}
                            </option>
                            {candidates.map((item) => (
                                <option key={item.artifactId} value={item.artifactId}>
                                    {translate('components.assistant.assistant.series.adoption.panel.c2ff5e5f', {
                                        p0: assistantArtifactTitle(item) ?? '',
                                        p1: item.revision ?? ''
                                    })}
                                </option>
                            ))}
                        </select>
                    </label>
                    <label className="text-sm">
                        {translate('components.assistant.assistant.series.adoption.panel.fe31779c')}
                        <input
                            aria-label={translate('components.assistant.assistant.series.adoption.panel.94204c8e')}
                            maxLength={100}
                            value={keyword}
                            placeholder={translate('components.assistant.assistant.series.adoption.panel.f0e3a660')}
                            disabled={blocked}
                            onChange={(event) => {
                                invalidate()
                                setKeyword(event.target.value)
                            }}
                            className="assistant-field min-h-11 w-full rounded border bg-transparent p-2"
                        />
                    </label>
                </div>
            ) : (
                <div className="flex flex-col gap-2">
                    <Button disabled={blocked} onClick={() => void loadEpisodes(true)}>
                        {translate('components.assistant.assistant.series.adoption.panel.fc9da92c')}
                    </Button>
                    {pairs.map((pair, index) => (
                        <div key={index} className="flex flex-col gap-1 rounded border p-2">
                            <label className="text-xs">
                                {translate('components.assistant.assistant.series.adoption.panel.29d14829', {
                                    p0: index + 1
                                })}
                                <select
                                    aria-label={translate(
                                        'components.assistant.assistant.series.adoption.panel.updateArtifactLabel',
                                        {p0: index + 1}
                                    )}
                                    className="assistant-field min-h-11 w-full bg-transparent"
                                    value={pair.artifactId}
                                    disabled={blocked}
                                    onChange={(event) => {
                                        invalidate()
                                        setPairs((previous) =>
                                            previous.map((row, at) =>
                                                at === index
                                                    ? {
                                                          ...row,
                                                          artifactId: event.target.value
                                                      }
                                                    : row
                                            )
                                        )
                                    }}
                                >
                                    <option value="">
                                        {translate('components.assistant.assistant.series.adoption.panel.accee2c0')}
                                    </option>
                                    {candidates.map((item) => (
                                        <option key={item.artifactId} value={item.artifactId}>
                                            {translate(
                                                'components.assistant.assistant.series.adoption.panel.c2ff5e5f',
                                                {
                                                    p0: assistantArtifactTitle(item),
                                                    p1: item.revision
                                                }
                                            )}
                                        </option>
                                    ))}
                                </select>
                            </label>
                            <label className="text-xs">
                                {translate('components.assistant.assistant.series.adoption.panel.af49803f')}
                                <select
                                    aria-label={translate(
                                        'components.assistant.assistant.series.adoption.panel.updateTargetLabel',
                                        {p0: index + 1}
                                    )}
                                    className="assistant-field min-h-11 w-full bg-transparent"
                                    value={pair.episodeId}
                                    disabled={blocked}
                                    onChange={(event) => {
                                        invalidate()
                                        setPairs((previous) =>
                                            previous.map((row, at) =>
                                                at === index
                                                    ? {
                                                          ...row,
                                                          episodeId: event.target.value
                                                      }
                                                    : row
                                            )
                                        )
                                    }}
                                >
                                    <option value="">
                                        {translate('components.assistant.assistant.series.adoption.panel.656c2132')}
                                    </option>
                                    {episodes.map((item) => (
                                        <option key={item.episodeId} value={item.episodeId}>
                                            {translate(
                                                'components.assistant.assistant.series.adoption.panel.02cdd21d',
                                                {
                                                    p0: item.episodeNo,
                                                    p1: item.title
                                                }
                                            )}
                                        </option>
                                    ))}
                                </select>
                            </label>
                            <Button
                                disabled={blocked}
                                onClick={() => {
                                    invalidate()
                                    setPairs((previous) => previous.filter((_, at) => at !== index))
                                }}
                            >
                                {translate('components.assistant.assistant.series.adoption.panel.2178394d')}
                            </Button>
                        </div>
                    ))}
                    <Button
                        disabled={blocked || pairs.length >= 100}
                        onClick={() => {
                            invalidate()
                            setPairs((previous) => [...previous, {artifactId: '', episodeId: ''}])
                        }}
                    >
                        {translate('components.assistant.assistant.series.adoption.panel.ec907312')}
                    </Button>
                    {nextPage && episodes.length ? (
                        <Button disabled={blocked} onClick={() => void loadEpisodes()}>
                            {translate('components.assistant.assistant.series.adoption.panel.1dcd4ff5')}
                        </Button>
                    ) : null}
                </div>
            )}
            <Button
                className="my-3"
                disabled={blocked || !candidates.length}
                loading={busy}
                onClick={() => void requestPreview()}
            >
                {translate('components.assistant.assistant.series.adoption.panel.d307fe4d')}
            </Button>
            {preview ? (
                <AssistantSeriesPreview
                    preview={preview}
                    pending={blocked}
                    onConfirm={confirm}
                    onRepreview={invalidate}
                />
            ) : null}
            {notice ? (
                <p role="status" className="text-xs">
                    {notice}
                </p>
            ) : null}
            {receipt ? (
                <details>
                    <summary>
                        {translate('components.assistant.assistant.series.adoption.panel.4968e884', {
                            p0: receipt.items.length ?? ''
                        })}
                    </summary>
                    <ol>
                        {receipt.items.map((item) => (
                            <li key={item.adoptionId}>
                                {translate('components.assistant.assistant.series.adoption.panel.5816ec10', {
                                    p0: item.episodeNo ?? ''
                                })}
                            </li>
                        ))}
                    </ol>
                </details>
            ) : null}
            {state.pendingCommand?.action === 'adoptSeries' ? (
                <p role="status" className="text-xs">
                    {translate('components.assistant.assistant.series.adoption.panel.8c9200e6')}
                </p>
            ) : null}
            {error ? (
                <p role="alert" className="text-xs">
                    {error}
                </p>
            ) : null}
        </details>
    )
}
