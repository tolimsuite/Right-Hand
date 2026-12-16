'use client'
import {useLocale, useTranslation} from '@/locales'
import {createRandomUuid} from '@/utils/client-id'
import {useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {Modal} from 'antd'
import {
    ArrowUpOutlined,
    DeleteOutlined,
    FolderOpenOutlined,
    PlusOutlined,
    ReloadOutlined,
    SearchOutlined,
    UploadOutlined
} from '@ant-design/icons'
import {BoxMark, Choice, Tool} from './previz-controls'
import {PrevizProjectDialog} from './previz-project-dialog'
import {createPrevizWorkspaceApi} from '@/utils/previz/remote-workspace'
import {readServerProject} from '@/utils/previz/create-server-project'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import {usePrevizAssistantIdentity} from './use-previz-assistant-identity'
import type {PrevizProject} from '@/types/previz'
import {InfiniteScrollLoadFooter} from '@/components/share/feedback/infinite-scroll-load-footer'
import {waitInfiniteScrollAppendDelay} from '@/utils/infinite-scroll-delay'

type Api = ReturnType<typeof createPrevizWorkspaceApi>

export function PrevizServerProjects({
    onOpen,
    embedded = false,
    workingCopies = [],
    onCreate,
    onImport,
    creating = false
}: {
    onOpen: (project: PrevizProject) => Promise<void>
    embedded?: boolean
    workingCopies?: PrevizProject[]
    onCreate?: () => void
    onImport?: () => void
    creating?: boolean
}) {
    const translate = useTranslation()
    const locale = useLocale()
    const identity = usePrevizAssistantIdentity(),
        api = useMemo(() => createPrevizWorkspaceApi(), [identity.identity])
    const [open, setOpen] = useState(false),
        [busy, setBusy] = useState(false),
        [message, setMessage] = useState(''),
        [error, setError] = useState('')
    const [trash, setTrash] = useState(false),
        [modal, modalContext] = Modal.useModal()
    const [search, setSearch] = useState(''),
        [sort, setSort] = useState('recent')
    const [loadingMore, setLoadingMore] = useState(false),
        [appendFrom, setAppendFrom] = useState<number | null>(null)
    const sentinel = useRef<HTMLDivElement>(null),
        pageGeneration = useRef(0),
        appendFlight = useRef<symbol | null>(null)
    const pendingLifecycle = useRef(new Map<string, string>())
    const [items, setItems] = useState<Awaited<ReturnType<Api['projectPage']>>['items']>([]),
        [cursor, setCursor] = useState<string>()
    const lock = useRef<{identity: string; token: symbol} | null>(null),
        alive = useRef(true),
        account = useRef(identity.identity)
    account.current = identity.identity
    useEffect(() => {
        alive.current = true
        return () => {
            alive.current = false
        }
    }, [])
    const action = useCallback(
        async (work: (guard: () => void) => Promise<void>) => {
            if (lock.current?.identity === identity.identity) return
            const scope = identity.identity,
                token = Symbol()
            lock.current = {identity: scope, token}
            setBusy(true)
            setError('')
            const guard = () => {
                if (!alive.current || account.current !== scope)
                    throw new Error(translate('components.previz.previz.server.projects.7b439bdd'))
            }
            try {
                await work(guard)
            } catch (e) {
                if (alive.current && account.current === scope) setError(assistantErrorMessage(e))
            } finally {
                if (lock.current?.token === token) {
                    lock.current = null
                    if (alive.current && account.current === scope) setBusy(false)
                }
            }
        },
        [identity.identity, translate]
    )
    const list = useCallback(
        () =>
            action(async (guard) => {
                ++pageGeneration.current
                setAppendFrom(null)
                const page = await (trash ? api.projectTrashPage() : api.projectPage())
                guard()
                setItems(page.items)
                setCursor(page.nextCursor)
                setMessage('')
            }),
        [action, api, trash]
    )
    const append = useCallback(async () => {
        if (!cursor || appendFlight.current || lock.current || error) return
        const token = Symbol(),
            scope = identity.identity,
            generation = pageGeneration.current,
            started = Date.now()
        appendFlight.current = token
        setLoadingMore(true)
        const valid = () => alive.current && account.current === scope && pageGeneration.current === generation
        try {
            const before = cursor
            const page = await (trash ? api.projectTrashPage(before) : api.projectPage(before))
            await waitInfiniteScrollAppendDelay(started)
            if (!valid()) return
            if (page.nextCursor === before)
                throw new Error(translate('components.previz.previz.server.projects.0d911bec'))
            setAppendFrom(items.length)
            setItems((old) => [...new Map([...old, ...page.items].map((item) => [item.id, item])).values()])
            setCursor(page.nextCursor)
        } catch (cause) {
            if (valid()) setError(assistantErrorMessage(cause))
        } finally {
            if (appendFlight.current === token) {
                appendFlight.current = null
                if (alive.current) setLoadingMore(false)
            }
        }
    }, [api, cursor, error, identity.identity, items.length, trash, translate])
    useEffect(() => {
        ++pageGeneration.current
        appendFlight.current = null
        setItems([])
        setCursor(undefined)
        setError('')
        setBusy(false)
        setLoadingMore(false)
        pendingLifecycle.current.clear()
    }, [identity.identity])
    useEffect(() => {
        if ((embedded || open) && identity.actorId) void list()
    }, [embedded, open, identity.actorId, list])
    useEffect(() => {
        const target = sentinel.current
        if (!target || !cursor || busy || loadingMore || error || !identity.actorId || (!embedded && !open)) return
        const observer = new IntersectionObserver(
            (entries) => {
                if (entries.some((entry) => entry.isIntersecting)) void append()
            },
            {rootMargin: '120px 0px'}
        )
        observer.observe(target)
        return () => observer.disconnect()
    }, [append, busy, cursor, embedded, error, identity.actorId, loadingMore, open])
    const load = (id: string) =>
        action(async (guard) => {
            const project = await readServerProject(id, guard)
            guard()
            await onOpen(project)
            guard()
            setOpen(false)
        })
    const change = (item: (typeof items)[number], operation: 'DELETE' | 'RESTORE') =>
        action(async (guard) => {
            ++pageGeneration.current
            const key = [item.id, operation, item.revision].join(':')
            let request = pendingLifecycle.current.get(key)
            if (!request) {
                request = createRandomUuid()
                pendingLifecycle.current.set(key, request)
            }
            const result = await api.projectLifecycle(item.id, operation, String(item.revision), request)
            guard()
            pendingLifecycle.current.delete(key)
            const page = await (trash ? api.projectTrashPage() : api.projectPage())
            guard()
            setItems(page.items)
            setCursor(page.nextCursor)
            setMessage(
                result.deleted
                    ? translate('components.previz.previz.server.projects.eff9b82c')
                    : translate('components.previz.previz.server.projects.f58e9cdf')
            )
        })
    const remove = (item: (typeof items)[number]) =>
        modal.confirm({
            title: translate('components.previz.previz.server.projects.8311f0f0', {p0: item.title ?? ''}),
            content: translate('components.previz.previz.server.projects.0340b27a'),
            okText: translate('components.previz.previz.server.projects.41896719'),
            cancelText: translate('components.previz.previz.server.projects.000894d0'),
            onOk: () => change(item, 'DELETE')
        })
    const visible = items.filter((item) => item.title.toLocaleLowerCase().includes(search.trim().toLocaleLowerCase()))
    if (sort === 'name') visible.sort((a, b) => a.title.localeCompare(b.title, locale))
    const copies = new Map(
        workingCopies
            .slice()
            .sort((a, b) => a.updatedAt.localeCompare(b.updatedAt))
            .map((project) => [project.remoteWorkspaceId, project])
    )
    const appendedIds = new Set(appendFrom === null ? [] : items.slice(appendFrom).map((item) => item.id))
    const content = (
        <>
            {modalContext}
            <header className="pv-project-library__header">
                <div>
                    <h2>
                        {trash
                            ? translate('components.previz.previz.server.projects.2558a241')
                            : embedded
                              ? translate('components.previz.previz.server.projects.4c31fd82')
                              : translate('components.previz.previz.server.projects.285d192d')}
                    </h2>
                    <p>
                        {trash
                            ? translate('components.previz.previz.server.projects.4e032d9c')
                            : embedded
                              ? translate('components.previz.previz.server.projects.d6af70ef')
                              : translate('components.previz.previz.server.projects.63d3c1d3')}
                    </p>
                </div>
                <div className="pv-project-library-tools">
                    {onImport && !trash ? (
                        <button type="button" className="pv-secondary" disabled={busy || creating} onClick={onImport}>
                            <UploadOutlined /> {translate('components.previz.previz.server.projects.0594752a')}
                        </button>
                    ) : null}
                    <button
                        type="button"
                        className="pv-secondary"
                        disabled={busy || loadingMore || !identity.actorId}
                        onClick={() => {
                            ++pageGeneration.current
                            setTrash((value) => !value)
                            setItems([])
                            setSearch('')
                            setCursor(undefined)
                            setMessage('')
                        }}
                    >
                        {trash
                            ? translate('components.previz.previz.server.projects.e9f7dd13')
                            : translate('components.previz.previz.server.projects.09aca074')}
                    </button>
                    <Tool
                        label={translate('components.previz.previz.server.projects.3211cad4')}
                        disabled={busy || !identity.actorId}
                        onClick={() => void list()}
                        icon={<ReloadOutlined spin={busy} />}
                    />
                </div>
            </header>
            {items.length ? (
                <div className="pv-project-filter">
                    <label className="pv-project-search">
                        <SearchOutlined />
                        <input
                            aria-label={translate('components.previz.previz.server.projects.b6e33fcc')}
                            placeholder={translate('components.previz.previz.server.projects.0c34dd57')}
                            value={search}
                            onChange={(event) => setSearch(event.target.value)}
                        />
                    </label>
                    <Choice
                        label={translate('components.previz.previz.server.projects.4c511a4b')}
                        value={sort}
                        onChange={setSort}
                        items={[
                            {
                                key: 'recent',
                                label: translate('components.previz.previz.server.projects.e5e7d5f1')
                            },
                            {key: 'name', label: translate('components.previz.previz.server.projects.f15a3cfb')}
                        ]}
                    />
                </div>
            ) : null}
            {!identity.actorId ? (
                <div className="pv-empty">
                    <FolderOpenOutlined />
                    <h3>
                        {identity.connected
                            ? translate('components.previz.previz.server.projects.13b6fe65')
                            : translate('components.previz.previz.server.projects.ac48950c')}
                    </h3>
                    <p>{identity.error || translate('components.previz.previz.server.projects.9400aa6d')}</p>
                    {identity.connected && identity.error ? (
                        <button className="pv-secondary" onClick={identity.retry}>
                            {translate('components.previz.previz.server.projects.b4c11009')}
                        </button>
                    ) : null}
                </div>
            ) : null}
            {error ? (
                <p className="pv-inline-error" role="alert">
                    {error}
                </p>
            ) : null}
            {message ? <p role="status">{message}</p> : null}
            {identity.actorId && !items.length && !error ? (
                <div className="pv-library-notice" role="status">
                    {busy
                        ? translate('components.previz.previz.server.projects.b25ed6e7')
                        : trash
                          ? translate('components.previz.previz.server.projects.6aad3d8b')
                          : translate('components.previz.previz.server.projects.7c098d2e')}
                </div>
            ) : null}
            {search && !visible.length ? (
                <p className="pv-library-notice" role="status">
                    {cursor
                        ? translate('components.previz.previz.server.projects.no-search-results-more')
                        : translate('components.previz.previz.server.projects.no-search-results')}
                </p>
            ) : null}
            <div className="pv-project-grid">
                {!trash && onCreate ? (
                    <button
                        type="button"
                        className="pv-create-project"
                        disabled={busy || creating || !identity.actorId}
                        onClick={onCreate}
                    >
                        <span className="pv-create-project__art">
                            <PlusOutlined />
                        </span>
                        <strong>{translate('components.previz.previz.server.projects.00c215d9')}</strong>
                        <span>
                            {translate('components.previz.previz.server.projects.30a09a65')}
                            <ArrowUpOutlined />
                        </span>
                    </button>
                ) : null}
                {visible.map((item) => {
                    const copy = copies.get(item.id),
                        thumbnail = copy?.remoteDocumentVersion === item.documentVersion ? copy?.thumbnail : undefined
                    return (
                        <article
                            className={`pv-server-project-card-wrap${appendedIds.has(item.id) ? ' is-appended' : ''}`}
                            key={item.id}
                        >
                            <button
                                className="pv-server-project-card"
                                type="button"
                                aria-label={translate('components.previz.previz.server.projects.6c9349cd', {
                                    p0: item.title ?? ''
                                })}
                                disabled={busy || trash}
                                onClick={() => void load(item.id)}
                            >
                                <span className="pv-project-cover">
                                    {thumbnail ? (
                                        <img src={thumbnail} alt="" loading="lazy" />
                                    ) : (
                                        <span className="pv-project-cover__empty">
                                            <BoxMark />
                                            <span>
                                                {item.documentVersion
                                                    ? translate('components.previz.previz.server.projects.2a11bec6')
                                                    : translate('components.previz.previz.server.projects.6762cd0c')}
                                            </span>
                                        </span>
                                    )}
                                    <span className="pv-project-open">
                                        <ArrowUpOutlined />
                                    </span>
                                </span>
                                <span className="pv-project-card-copy">
                                    <strong>{item.title}</strong>
                                    <span>
                                        {trash
                                            ? translate('components.previz.previz.server.projects.4fd0c365')
                                            : item.documentVersion
                                              ? translate('components.previz.previz.server.projects.b99e4ca4')
                                              : translate('components.previz.previz.server.projects.b6358156')}
                                        <span>
                                            {item.role === 'OWNER'
                                                ? translate('components.previz.previz.server.projects.d809c342')
                                                : item.role === 'EDITOR'
                                                  ? translate('components.previz.previz.server.projects.1e55c9e7')
                                                  : translate('components.previz.previz.server.projects.35060137')}
                                        </span>
                                    </span>
                                </span>
                            </button>
                            {item.role === 'OWNER' ? (
                                <div className="pv-server-project-actions">
                                    <Tool
                                        label={
                                            trash
                                                ? translate('components.previz.previz.server.projects.7388c4a4', {
                                                      p0: item.title
                                                  })
                                                : translate(
                                                      'components.previz.previz.server.projects.delete-project-tooltip',
                                                      {p0: item.title}
                                                  )
                                        }
                                        disabled={busy}
                                        onClick={() => (trash ? void change(item, 'RESTORE') : remove(item))}
                                        icon={trash ? <ReloadOutlined /> : <DeleteOutlined />}
                                    />
                                </div>
                            ) : null}
                        </article>
                    )
                })}
            </div>
            <div ref={sentinel} className="pv-project-load-sentinel" aria-hidden="true" />
            <InfiniteScrollLoadFooter
                loading={loadingMore}
                hasMore={Boolean(cursor)}
                hasItems={items.length > 0}
                endText={translate('components.previz.previz.server.projects.cb177d85')}
            />
        </>
    )
    const library = (
        <section
            className="pv-project-library"
            aria-label={translate('components.previz.previz.server.projects.f7d9ce74')}
        >
            {content}
        </section>
    )
    if (embedded) return library
    return (
        <>
            <button
                type="button"
                className="pv-secondary"
                onClick={() => {
                    setOpen(true)
                }}
            >
                {translate('components.previz.previz.server.projects.f7d9ce74')}
            </button>
            <PrevizProjectDialog
                title={translate('components.previz.previz.server.projects.f7d9ce74')}
                open={open}
                onCancel={() => {
                    if (!busy) setOpen(false)
                }}
                closable={!busy}
                mask={{closable: !busy}}
                keyboard={!busy}
            >
                {library}
            </PrevizProjectDialog>
        </>
    )
}
