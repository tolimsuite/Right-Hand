'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button} from 'antd'
import {PaperClipOutlined} from '@ant-design/icons'
import type {AssistantContextRef} from '@/types/assistant-api'
import type {AssistantArtifactChunk, AssistantSourceRevision} from '@/types/assistant-artifact'
import type {
    AssistantSourceAdvanceRequest,
    AssistantSourceImportCommand,
    AssistantSourceImportDetail,
    AssistantSourceImportSummary,
    AssistantSourcePending
} from '@/types/assistant-source-import'
import {sourceDocumentContext} from '@/types/assistant-source-import'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {
    assistantCommandId,
    assistantCommandWasRejected,
    assistantErrorMessage
} from '@/utils/assistant/assistant-request-coordinator'
import {sourceImportRevisionForReading} from '@/utils/assistant/assistant-source-imports'
import {mergeAssistantSourceContent} from '@/utils/assistant/assistant-artifacts'
import {assistantSha256} from '@/utils/assistant/assistant-sha256'

const STATUS_KEYS: Record<string, string> = {
    UPLOADED: 'components.assistant.assistant.source.import.panel.e61915cb',
    DISCOVERING: 'components.assistant.assistant.source.import.panel.80e5ce6c',
    PARTIAL: 'components.assistant.assistant.source.import.panel.55d858f1',
    PARSING: 'components.assistant.assistant.source.import.panel.21918a9b',
    FINALIZING: 'components.assistant.assistant.source.import.panel.23116e2c',
    FINALIZED: 'components.assistant.assistant.source.import.panel.07807943',
    FAILED: 'components.assistant.assistant.source.import.panel.8d7ab6d6',
    CANCELLED: 'components.assistant.assistant.source.import.panel.ca00b50c'
}
const ERROR_KEYS: Record<string, string> = {
    SOURCE_PDF_OCR_REQUIRED: 'components.assistant.assistant.source.import.panel.34c893b9',
    SOURCE_PDF_ENCRYPTED: 'components.assistant.assistant.source.import.panel.138b761d',
    SOURCE_PARSE_TIMEOUT: 'components.assistant.assistant.source.import.panel.3f0c8087',
    SOURCE_PARSER_BUSY: 'components.assistant.assistant.source.import.panel.18f4f269'
}
const SCREENPLAY_ERROR_KEYS: Record<string, string> = {
    FLOW_SCRIPT_MULTIPLE_EPISODES: 'components.assistant.assistant.source.import.panel.b866727e',
    FLOW_SCRIPT_EPISODE_TOO_LONG: 'components.assistant.assistant.source.import.panel.4555d935',
    FLOW_SCRIPT_SOURCE_TOO_LARGE: 'components.assistant.assistant.source.import.panel.82d24970',
    FLOW_SCRIPT_SOURCE_EMPTY: 'components.assistant.assistant.source.import.panel.93c590ed'
}
type Props = {store: AssistantSessionStore; sessionId: string; actorId: string; disabled: boolean} & (
    | {direct: true; onAttach: (ref: AssistantContextRef) => void; onBusyChange: (busy: boolean) => void}
    | {
          direct?: false
          active?: boolean
          selectionActivation?: number
          onSelection: (refs: AssistantContextRef[]) => void
      }
)
type Journal = {
    version: 1
    pending: AssistantSourcePending | null
    cancellation?: AssistantSourceAdvanceRequest | null
    selected: string[]
}

function validPending(value: unknown, sessionId: string): value is AssistantSourcePending {
    if (!value || typeof value !== 'object') return false
    const item = value as AssistantSourcePending
    if (item.kind === 'UPLOAD')
        return (
            item.sessionId === sessionId &&
            typeof item.clientRequestId === 'string' &&
            typeof item.mediaType === 'string' &&
            item.mediaType.length <= 100 &&
            typeof item.fileName === 'string' &&
            /^[a-f0-9]{64}$/.test(item.fileHash) &&
            Number.isSafeInteger(item.byteCount) &&
            item.byteCount > 0 &&
            item.byteCount <= 10 * 1024 * 1024
        )
    return (
        ['ADVANCE', 'CANCEL'].includes(item.kind) &&
        item.body?.sessionId === sessionId &&
        /^[1-9][0-9]*$/.test(item.body.documentId) &&
        typeof item.body.clientRequestId === 'string' &&
        Number.isSafeInteger(item.body.expectedStateRevision) &&
        item.body.expectedStateRevision >= 0
    )
}

function mergeSourceRows(
    previous: AssistantSourceImportSummary[],
    incoming: AssistantSourceImportSummary[],
    append = false
) {
    const known = new Map(previous.map((item) => [item.documentId, item]))
    const result = new Map((append ? previous : []).map((item) => [item.documentId, item]))
    for (const item of incoming) {
        const current = known.get(item.documentId)
        result.set(item.documentId, current && current.stateRevision > item.stateRevision ? current : item)
    }
    return [...result.values()]
}

export function AssistantSourceImportPanel(props: Props) {
    const translate = useTranslation()
    const statusLabel = (status: string) => (STATUS_KEYS[status] ? translate(STATUS_KEYS[status]) : status)
    const knownErrorLabel = (code: string) => {
        const key = SCREENPLAY_ERROR_KEYS[code] || ERROR_KEYS[code]
        return key ? translate(key) : undefined
    }
    const {store, sessionId, actorId, disabled, direct} = props
    const {active = true, selectionActivation, onSelection} = props.direct ? {} : props
    const api = store.api
    const namespace = api.transport.storageNamespace?.() || api.transport.kind
    const journalKey = `right_hand:assistant_source:v1:${namespace}:${actorId}:${sessionId}`
    const [items, setItems] = useState<AssistantSourceImportSummary[]>([])
    const [cursor, setCursor] = useState<string | null>(null)
    const [selected, setSelected] = useState<string[]>([])
    const [pending, setPending] = useState<AssistantSourcePending | null>(null)
    const [cancellation, setCancellation] = useState<AssistantSourceAdvanceRequest | null>(null)
    const [cancelling, setCancelling] = useState(false)
    const [journalBroken, setJournalBroken] = useState(false)
    const [file, setFile] = useState<File | null>(null)
    const [detail, setDetail] = useState<AssistantSourceImportDetail | null>(null)
    const [chunks, setChunks] = useState<AssistantArtifactChunk[]>([])
    const [reader, setReader] = useState<AssistantSourceRevision | null>(null)
    const [readingComplete, setReadingComplete] = useState(false)
    const [busy, setBusy] = useState(false)
    const [error, setError] = useState<string | null>(null)
    const [notice, setNotice] = useState<string | null>(null)
    const [directDocument, setDirectDocument] = useState<AssistantSourceImportSummary | null>(null)
    const fileInput = useRef<HTMLInputElement>(null)
    const live = useRef(true),
        inFlight = useRef(false),
        pendingRef = useRef<AssistantSourcePending | null>(null),
        selectedRef = useRef<string[]>([])
    const cancellationRef = useRef<AssistantSourceAdvanceRequest | null>(null),
        cancelFlight = useRef(false)
    const selectionCallback = useRef(onSelection)
    const onAttach = props.direct ? props.onAttach : undefined
    const onBusyChange = props.direct ? props.onBusyChange : undefined
    const attachCallback = useRef(onAttach)
    useEffect(() => {
        selectionCallback.current = onSelection
        attachCallback.current = onAttach
    }, [onSelection, onAttach])
    const save = (next: AssistantSourcePending | null, selection = selectedRef.current) => {
        localStorage.setItem(
            journalKey,
            JSON.stringify({
                version: 1,
                pending: next,
                cancellation: cancellationRef.current,
                selected: selection
            } satisfies Journal)
        )
        pendingRef.current = next
        setPending(next)
        selectedRef.current = selection
        setSelected(selection)
    }
    const saveCancellation = (next: AssistantSourceAdvanceRequest | null) => {
        localStorage.setItem(
            journalKey,
            JSON.stringify({
                version: 1,
                pending: pendingRef.current,
                cancellation: next,
                selected: selectedRef.current
            } satisfies Journal)
        )
        cancellationRef.current = next
        setCancellation(next)
    }
    const load = async (append = false) => {
        const page = await api.sourceImportPage(sessionId, append ? cursor || undefined : undefined)
        const visible = new Set(page.items.map((item) => item.documentId))
        const restored = append
            ? []
            : await Promise.all(
                  selectedRef.current
                      .filter((id) => !visible.has(id))
                      .map((id) => api.sourceImportDetail(sessionId, id))
              )
        if (!live.current) return
        setItems((previous) => mergeSourceRows(previous, [...page.items, ...restored], append))
        setCursor(page.nextAfterDocumentId)
    }
    const operate = async (action: () => Promise<unknown>) => {
        if (inFlight.current || disabled) return
        inFlight.current = true
        setBusy(true)
        setError(null)
        onBusyChange?.(true)
        try {
            await action()
        } catch (cause) {
            if (live.current) setError(assistantErrorMessage(cause))
        } finally {
            inFlight.current = false
            if (live.current) {
                setBusy(false)
                onBusyChange?.(false)
            }
        }
    }
    useEffect(() => {
        live.current = true
        try {
            const raw = localStorage.getItem(journalKey),
                saved: Journal | null = raw ? JSON.parse(raw) : null
            if (
                saved &&
                (saved.version !== 1 ||
                    !Array.isArray(saved.selected) ||
                    saved.selected.length > 20 ||
                    saved.selected.some((id) => typeof id !== 'string' || !/^[1-9][0-9]*$/.test(id)) ||
                    (saved.pending !== null && !validPending(saved.pending, sessionId)) ||
                    (saved.cancellation != null &&
                        !validPending(
                            {
                                kind: 'CANCEL',
                                body: saved.cancellation
                            },
                            sessionId
                        )))
            )
                throw new Error(translate('components.assistant.assistant.source.import.panel.f3d0c709'))
            const next = saved?.pending || null
            pendingRef.current = next
            setPending(next)
            selectedRef.current = saved?.selected || []
            setSelected(selectedRef.current)
            cancellationRef.current = saved?.cancellation || null
            setCancellation(cancellationRef.current)
            if (!direct)
                void load().catch((cause) => {
                    if (live.current) setError(assistantErrorMessage(cause))
                })
        } catch (cause) {
            setJournalBroken(true)
            setError(assistantErrorMessage(cause))
        }
        return () => {
            live.current = false
            if (inFlight.current) onBusyChange?.(false)
        }
    }, [journalKey, direct])
    useEffect(() => {
        selectionCallback.current?.(
            items
                .filter((item) => selected.includes(item.documentId) && item.status === 'FINALIZED')
                .map(sourceDocumentContext)
        )
    }, [items, selected, active, selectionActivation])
    const apply = async (result: AssistantSourceImportCommand, cancellationResult = false) => {
        if (!live.current) return
        const row = result.document
        if (direct) {
            setDirectDocument(['FINALIZED', 'CANCELLED'].includes(row.status) ? null : row)
            if (!cancellationResult && result.status === 'COMPLETED' && row.status === 'FINALIZED')
                attachCallback.current?.(sourceDocumentContext(row))
        } else {
            setItems((previous) => mergeSourceRows(previous, [row], true))
            setDetail((previous) =>
                previous?.documentId === row.documentId && previous.stateRevision > row.stateRevision ? previous : row
            )
        }
        if (result.status !== 'PROCESSING') {
            if (cancellationResult) saveCancellation(null)
            else save(null)
        }
        if (result.status === 'FAILED') {
            const code = result.errorCode || row.errorCode || ''
            setError(knownErrorLabel(code) || translate('components.assistant.assistant.source.import.panel.e4f58c62'))
        } else
            setNotice(
                result.status === 'PROCESSING'
                    ? translate('components.assistant.assistant.source.import.panel.1ad55b6e')
                    : statusLabel(row.status)
            )
    }
    useEffect(() => {
        if (pending?.kind !== 'ADVANCE') return
        let active = true,
            timer: ReturnType<typeof setTimeout> | undefined
        const pump = async () => {
            try {
                const value = await api.sourceImportDetail(sessionId, pending.body.documentId)
                if (!active || !live.current) return
                if (!direct) setItems((previous) => mergeSourceRows(previous, [value], true))
                if (!['DISCOVERING', 'PARSING', 'FINALIZING'].includes(value.status)) {
                    const lookup = await api.sourceImportLookup(sessionId, pending.body.clientRequestId)
                    if (active && lookup.command && lookup.command.status !== 'PROCESSING') await apply(lookup.command)
                }
            } catch {}
            if (active) timer = setTimeout(() => void pump(), 3000)
        }
        void pump()
        return () => {
            active = false
            if (timer) clearTimeout(timer)
        }
    }, [pending, api, sessionId, direct])
    const executePending = async (value: AssistantSourcePending, sourceFile = file, knownHash?: string) => {
        try {
            let result: AssistantSourceImportCommand
            if (value.kind === 'UPLOAD') {
                if (!sourceFile || sourceFile.name !== value.fileName || sourceFile.size !== value.byteCount)
                    throw new Error(translate('components.assistant.assistant.source.import.panel.c69424d9'))
                const hash = knownHash ?? (await hashFile(sourceFile))
                if (hash !== value.fileHash)
                    throw new Error(translate('components.assistant.assistant.source.import.panel.244a4566'))
                const original = new File([sourceFile], value.fileName, {type: value.mediaType})
                result = await api.sourceImportUpload(sessionId, value.clientRequestId, original, hash)
            } else
                result = await (value.kind === 'ADVANCE'
                    ? api.sourceImportAdvance(value.body)
                    : api.sourceImportCancel(value.body))
            await apply(result)
            return result
        } catch (cause) {
            if (assistantCommandWasRejected(cause)) save(null)
            throw cause
        }
    }
    const recover = async (sourceFile = file) => {
        const value = pendingRef.current
        if (!value) return
        const key = value.kind === 'UPLOAD' ? value.clientRequestId : value.body.clientRequestId
        const observed = await api.sourceImportLookup(sessionId, key)
        if (observed.command) {
            await apply(observed.command)
            return observed.command
        }
        return executePending(value, sourceFile)
    }
    const upload = async (sourceFile = file) => {
        if (!sourceFile || pendingRef.current) return
        if (!/\.(txt|md|docx|pdf)$/i.test(sourceFile.name) || sourceFile.size < 1 || sourceFile.size > 10 * 1024 * 1024)
            throw new Error(translate('components.assistant.assistant.source.import.panel.248368ab'))
        const hash = await hashFile(sourceFile)
        if (!live.current) return
        const value: AssistantSourcePending = {
            kind: 'UPLOAD',
            sessionId,
            clientRequestId: assistantCommandId(),
            fileName: sourceFile.name,
            mediaType: sourceFile.type || 'application/octet-stream',
            fileHash: hash,
            byteCount: sourceFile.size
        }
        save(value)
        return executePending(value, sourceFile, hash)
    }
    const advance = async (row: AssistantSourceImportSummary, cancel = false) => {
        if (pendingRef.current) return
        const current = await api.sourceImportDetail(sessionId, row.documentId)
        if (!live.current) return
        const value: AssistantSourcePending = {
            kind: cancel ? 'CANCEL' : 'ADVANCE',
            body: {
                sessionId,
                documentId: current.documentId,
                expectedStateRevision: current.stateRevision,
                clientRequestId: assistantCommandId(),
                ...(cancel ? {} : {maxParts: 20})
            }
        }
        save(value)
        return executePending(value)
    }
    const finishDirectImport = async (result?: AssistantSourceImportCommand) => {
        for (
            let batch = 0;
            batch < 4 &&
            live.current &&
            result?.status === 'COMPLETED' &&
            result.document.allowedActions.includes('ADVANCE');
            batch += 1
        ) {
            result = await advance(result.document)
        }
    }
    const cancelDocument = async (row?: AssistantSourceImportSummary) => {
        if (cancelFlight.current || disabled || journalBroken) return
        cancelFlight.current = true
        setCancelling(true)
        setError(null)
        try {
            let body = cancellationRef.current
            if (body) {
                const lookup = await api.sourceImportLookup(sessionId, body.clientRequestId)
                if (lookup.command) {
                    await apply(lookup.command, true)
                    return
                }
            } else {
                if (!row) return
                const current = await api.sourceImportDetail(sessionId, row.documentId)
                body = {
                    sessionId,
                    documentId: row.documentId,
                    expectedStateRevision: current.stateRevision,
                    clientRequestId: assistantCommandId()
                }
                saveCancellation(body)
            }
            try {
                await apply(await api.sourceImportCancel(body), true)
            } catch (cause) {
                if (assistantCommandWasRejected(cause)) saveCancellation(null)
                throw cause
            }
        } catch (cause) {
            if (live.current) setError(assistantErrorMessage(cause))
        } finally {
            cancelFlight.current = false
            if (live.current) setCancelling(false)
        }
    }
    const inspect = async (row: AssistantSourceImportSummary, after = -1) => {
        let value = await api.sourceImportDetail(sessionId, row.documentId, after)
        if (after >= 0 && value.stateRevision !== row.stateRevision) {
            value = await api.sourceImportDetail(sessionId, row.documentId)
        }
        if (live.current)
            setDetail((previous) =>
                previous?.documentId === value.documentId && previous.stateRevision > value.stateRevision
                    ? previous
                    : after >= 0 &&
                        previous?.documentId === value.documentId &&
                        previous.stateRevision === value.stateRevision
                      ? {
                            ...value,
                            parts: [...previous.parts, ...value.parts]
                        }
                      : value
            )
    }
    const read = async (row: AssistantSourceImportSummary, more = false) => {
        const source = more ? reader : null,
            previous = more ? chunks : []
        const page = await api.sourceImportContent(sessionId, row.documentId, previous.at(-1)?.chunkIndex ?? -1)
        const pinned =
            source || sourceImportRevisionForReading(row, await api.sourceImportDetail(sessionId, row.documentId))
        const bound: AssistantSourceRevision = source || {...pinned, chunkCount: page.chunkCount}
        if (page.sourceRevisionId !== row.sourceRevisionId)
            throw new Error(translate('components.assistant.assistant.source.import.panel.2efd21dc'))
        const merged = await mergeAssistantSourceContent(bound, previous, page)
        if (live.current) {
            setReader(bound)
            setChunks(merged.chunks)
            setReadingComplete(merged.complete)
        }
    }
    if (direct)
        return (
            <>
                <input
                    ref={fileInput}
                    hidden
                    type="file"
                    aria-label={translate('components.assistant.assistant.source.import.panel.e73fa02e')}
                    accept=".txt,.md,.docx,.pdf"
                    onChange={(event) => {
                        const sourceFile = event.currentTarget.files?.[0]
                        event.currentTarget.value = ''
                        if (!sourceFile) return
                        void operate(async () =>
                            finishDirectImport(
                                await (pendingRef.current?.kind === 'UPLOAD' ? recover(sourceFile) : upload(sourceFile))
                            )
                        )
                    }}
                />
                {busy || error || pending || cancellation || directDocument ? (
                    <div className="assistant-source-import-status">
                        {busy ? (
                            <span role="status">
                                {translate('components.assistant.assistant.source.import.panel.db363275')}
                            </span>
                        ) : error ? (
                            <span role="alert">{error}</span>
                        ) : null}
                        {!busy && pending && pending.kind !== 'UPLOAD' ? (
                            <button
                                type="button"
                                disabled={disabled}
                                onClick={() => void operate(async () => finishDirectImport(await recover()))}
                            >
                                {translate('components.assistant.assistant.source.import.panel.de256835')}
                            </button>
                        ) : null}
                        {!busy && pending?.kind === 'UPLOAD' ? (
                            <span role="status">
                                {translate('components.assistant.assistant.source.import.panel.74cf82c4')}
                            </span>
                        ) : null}
                        {!busy && cancellation ? (
                            <button
                                type="button"
                                disabled={disabled || cancelling}
                                onClick={() => void cancelDocument()}
                            >
                                {translate('components.assistant.assistant.source.import.panel.7eb13b0f')}
                            </button>
                        ) : null}
                        {!busy && !pending && !cancellation && directDocument ? (
                            <>
                                {directDocument.allowedActions.some(
                                    (action) => action === 'ADVANCE' || action === 'RETRY'
                                ) ? (
                                    <button
                                        type="button"
                                        disabled={disabled}
                                        onClick={() =>
                                            void operate(async () => finishDirectImport(await advance(directDocument)))
                                        }
                                    >
                                        {directDocument.status === 'FAILED'
                                            ? translate('components.assistant.assistant.source.import.panel.06b05c4f')
                                            : translate('components.assistant.assistant.source.import.panel.21ee8aac')}
                                    </button>
                                ) : null}
                                {directDocument.allowedActions.includes('CANCEL') ? (
                                    <button
                                        type="button"
                                        disabled={disabled || cancelling}
                                        onClick={() => void cancelDocument(directDocument)}
                                    >
                                        {translate('components.assistant.assistant.source.import.panel.de886345')}
                                    </button>
                                ) : null}
                            </>
                        ) : null}
                    </div>
                ) : null}
                <button
                    type="button"
                    className="assistant-source-import-trigger"
                    aria-label={translate('components.assistant.assistant.source.import.panel.9fe19171')}
                    disabled={
                        busy || disabled || journalBroken || !!cancellation || (!!pending && pending.kind !== 'UPLOAD')
                    }
                    onClick={() => fileInput.current?.click()}
                >
                    <PaperClipOutlined aria-hidden />
                </button>
            </>
        )
    return (
        <section
            className="assistant-source-import rounded-xl border border-[var(--ant-color-border-secondary)] p-3 [&_.ant-btn]:min-h-11"
            aria-label={translate('components.assistant.assistant.source.import.panel.fa6f127d')}
        >
            <h3 className="m-0 text-sm font-medium">
                {translate('components.assistant.assistant.source.import.panel.fa6f127d')}
            </h3>
            <p className="my-2 text-xs leading-5">
                {translate('components.assistant.assistant.source.import.panel.48e102fa')}
            </p>
            <label className="block text-xs">
                {translate('components.assistant.assistant.source.import.panel.1d10fa39')}
                <input
                    aria-label={translate('components.assistant.assistant.source.import.panel.e73fa02e')}
                    type="file"
                    accept=".txt,.md,.docx,.pdf"
                    disabled={busy || disabled}
                    onChange={(event) => setFile(event.target.files?.[0] || null)}
                    className="mt-1 block min-h-11 w-full max-w-full"
                />
            </label>
            <div className="flex flex-wrap gap-2">
                <Button
                    disabled={busy || disabled || journalBroken || !file || !!pending || !!cancellation}
                    onClick={() => void operate(() => upload())}
                >
                    {translate('components.assistant.assistant.source.import.panel.1b20846f')}
                </Button>
                <Button disabled={busy || disabled} onClick={() => void operate(() => load())}>
                    {translate('components.assistant.assistant.source.import.panel.30e04fd3')}
                </Button>
            </div>
            {pending ? (
                <div className="my-2 text-xs leading-5">
                    <p>{translate('components.assistant.assistant.source.import.panel.f802f731')}</p>
                    <Button disabled={busy || disabled} onClick={() => void operate(() => recover())}>
                        {translate('components.assistant.assistant.source.import.panel.c5f7f533')}
                    </Button>
                </div>
            ) : null}
            {cancellation ? (
                <div className="my-2 text-xs leading-5">
                    <p>{translate('components.assistant.assistant.source.import.panel.6f483585')}</p>
                    <Button disabled={cancelling || disabled} onClick={() => void cancelDocument()}>
                        {translate('components.assistant.assistant.source.import.panel.177536c7')}
                    </Button>
                </div>
            ) : null}
            {error ? (
                <p role="alert" className="text-xs leading-5 text-[var(--ant-color-error)]">
                    {error}
                </p>
            ) : null}
            {notice ? (
                <p role="status" aria-live="polite" className="text-xs">
                    {notice}
                </p>
            ) : null}
            {items.map((row) => (
                <article
                    key={row.documentId}
                    className="my-3 min-w-0 border-t border-[var(--ant-color-border-secondary)] pt-2 text-xs"
                >
                    <p className="m-0 break-words">
                        {row.failedPartCount
                            ? translate('components.assistant.assistant.source.import.panel.cc12ce0eFailed', {
                                  p0: row.originalName,
                                  p1: statusLabel(row.status),
                                  p2: row.readyPartCount,
                                  p3: row.partCount,
                                  p4: row.failedPartCount
                              })
                            : translate('components.assistant.assistant.source.import.panel.cc12ce0e', {
                                  p0: row.originalName,
                                  p1: statusLabel(row.status),
                                  p2: row.readyPartCount,
                                  p3: row.partCount
                              })}
                    </p>
                    <progress
                        aria-label={translate('components.assistant.assistant.source.import.panel.daba852b', {
                            p0: row.originalName ?? ''
                        })}
                        max={Math.max(1, row.partCount)}
                        value={row.readyPartCount}
                        className="my-2 w-full"
                    />
                    {row.errorCode ? (
                        <p role="status">
                            {knownErrorLabel(row.errorCode) ||
                                translate('components.assistant.assistant.source.import.panel.8052c112')}
                        </p>
                    ) : null}
                    <div className="flex flex-wrap items-center gap-2">
                        {row.status === 'FINALIZED' ? (
                            <label className="flex min-h-11 items-center gap-2">
                                <input
                                    type="checkbox"
                                    disabled={
                                        busy ||
                                        disabled ||
                                        journalBroken ||
                                        (selected.length >= 20 && !selected.includes(row.documentId))
                                    }
                                    checked={selected.includes(row.documentId)}
                                    onChange={(event) => {
                                        try {
                                            save(
                                                pendingRef.current,
                                                event.target.checked
                                                    ? [...selected, row.documentId]
                                                    : selected.filter((id) => id !== row.documentId)
                                            )
                                        } catch (cause) {
                                            setError(assistantErrorMessage(cause))
                                        }
                                    }}
                                />
                                {translate('components.assistant.assistant.source.import.panel.392bf2d7')}
                            </label>
                        ) : null}
                        {row.allowedActions.some((action) => ['ADVANCE', 'RETRY'].includes(action)) ? (
                            <Button
                                disabled={busy || disabled || journalBroken || !!pending || !!cancellation}
                                onClick={() => void operate(() => advance(row))}
                            >
                                {row.status === 'FAILED'
                                    ? translate('components.assistant.assistant.source.import.panel.86adbbdb')
                                    : translate('components.assistant.assistant.source.import.panel.21ee8aac')}
                            </Button>
                        ) : null}
                        {row.allowedActions.includes('CANCEL') ? (
                            <Button
                                disabled={
                                    cancelling ||
                                    disabled ||
                                    journalBroken ||
                                    !!cancellation ||
                                    (!!pending &&
                                        (pending.kind !== 'ADVANCE' || pending.body.documentId !== row.documentId))
                                }
                                onClick={() => void cancelDocument(row)}
                            >
                                {translate('components.assistant.assistant.source.import.panel.9c933e76')}
                            </Button>
                        ) : null}
                        <Button disabled={busy || disabled} onClick={() => void operate(() => inspect(row))}>
                            {translate('components.assistant.assistant.source.import.panel.21bdcac3')}
                        </Button>
                        {row.status === 'FINALIZED' ? (
                            <Button disabled={busy || disabled} onClick={() => void operate(() => read(row))}>
                                {translate('components.assistant.assistant.source.import.panel.ebde8a2d')}
                            </Button>
                        ) : null}
                    </div>
                </article>
            ))}
            {cursor ? (
                <Button disabled={busy || disabled} onClick={() => void operate(() => load(true))}>
                    {translate('components.assistant.assistant.source.import.panel.77564339')}
                </Button>
            ) : null}
            {detail ? (
                <div
                    className="max-h-64 overflow-y-auto text-xs"
                    aria-label={translate('components.assistant.assistant.source.import.panel.461cc6d6')}
                >
                    <p>
                        {translate('components.assistant.assistant.source.import.panel.ee262887', {
                            p0: detail.originalName
                        })}
                    </p>
                    {detail.parts.map((part) => {
                        const partStatus =
                            part.status === 'READY'
                                ? translate('components.assistant.assistant.source.import.panel.1ab471b4')
                                : part.status === 'FAILED'
                                  ? translate('components.assistant.assistant.source.import.panel.eb208cd0')
                                  : part.status === 'CANCELLED'
                                    ? translate('components.assistant.assistant.source.import.panel.212e800b')
                                    : translate('components.assistant.assistant.source.import.panel.629d16a5')
                        const errorLabel = part.errorCode
                            ? knownErrorLabel(part.errorCode) ||
                              translate('components.assistant.assistant.source.import.panel.8d7ab6d6')
                            : undefined
                        return (
                            <p key={part.partIndex}>
                                {errorLabel
                                    ? translate('components.assistant.assistant.source.import.panel.partWithError', {
                                          p0: part.partIndex + 1,
                                          p1: partStatus,
                                          p2: part.attemptCount,
                                          p3: errorLabel
                                      })
                                    : translate('components.assistant.assistant.source.import.panel.2a6ab7d7', {
                                          p0: part.partIndex + 1,
                                          p1: partStatus,
                                          p2: part.attemptCount
                                      })}
                            </p>
                        )
                    })}
                    {!detail.partsComplete && detail.nextAfterPartIndex !== null ? (
                        <Button
                            disabled={busy || disabled}
                            onClick={() => void operate(() => inspect(detail, detail.nextAfterPartIndex!))}
                        >
                            {translate('components.assistant.assistant.source.import.panel.455b1fa9')}
                        </Button>
                    ) : null}
                </div>
            ) : null}
            {reader ? (
                <div
                    aria-label={translate('components.assistant.assistant.source.import.panel.68ae4ced')}
                    className="mt-3 text-xs"
                >
                    <p>
                        {readingComplete
                            ? translate('components.assistant.assistant.source.import.panel.412c0487')
                            : translate('components.assistant.assistant.source.import.panel.8a73c1b8')}
                    </p>
                    <pre className="max-h-80 overflow-y-auto whitespace-pre-wrap break-words font-inherit">
                        {chunks.map((chunk) => chunk.content).join('')}
                    </pre>
                    {!readingComplete ? (
                        <Button
                            disabled={busy || disabled}
                            onClick={() =>
                                void operate(async () => {
                                    const row =
                                        items.find((item) => item.documentId === reader.sourceObjectId) ||
                                        (await api.sourceImportDetail(sessionId, reader.sourceObjectId))
                                    await read(row, true)
                                })
                            }
                        >
                            {translate('components.assistant.assistant.source.import.panel.6a9b09a1')}
                        </Button>
                    ) : null}
                </div>
            ) : null}
        </section>
    )
}

async function hashFile(file: File) {
    return assistantSha256(new Uint8Array(await file.arrayBuffer()))
}
