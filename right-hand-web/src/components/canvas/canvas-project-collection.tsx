'use client'

import {useLocale, useTranslation} from '@/locales'
import {
    ArrowRightOutlined,
    DeleteOutlined,
    EditOutlined,
    EllipsisOutlined,
    ImportOutlined,
    LoadingOutlined,
    PictureOutlined
} from '@ant-design/icons'
import {Button, Dropdown, Input, message, Modal, Pagination, Select} from 'antd'
import {type KeyboardEvent, type ReactNode, useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {useRouter} from 'next/navigation'
import {canvasPublicationStateLabel} from '@/utils/canvas/canvas-publication-state'
import type {CanvasProjectSummary} from '@/types/canvas-api'
import {canvasProjectImport, canvasProjectList, canvasProjectUpdate} from '@/utils/business/canvas'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {apiErrorMessage} from '@/utils/api-error'
import {canvasOperationId} from '@/utils/canvas/canvas-id'
import {canvasRetryLedger} from '@/utils/canvas/canvas-retry-ledger'
import {stableCanvasJson} from '@/utils/canvas/canvas-workspace-adapter'
import {
    buildLegacyCanvasImport,
    type LegacyCanvasCandidate,
    listLegacyCanvasCandidates
} from '@/utils/canvas/canvas-legacy-import'
import {HomeCanvasNodeThumb} from '@/components/home/theme/home-canvas-node-thumb'
import WorksLibraryAddCard from '@/components/home/works-library-add-card'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {emptyImageIconUrl} from '@/utils/empty-image-icon'
import {useCreateDefaultCanvasProject} from '@/hooks/use-create-default-canvas-project'
import {openCanvasProjectPage, reserveCanvasProjectPage} from '@/utils/canvas/canvas-project-navigation'
import {deleteCanvasProjectAfterCancellingQueuedTasks} from '@/utils/canvas/canvas-project-deletion'
import './canvas-project-collection-styles'

const PAGE_SIZE = 24

function publicationCaption(
    project: CanvasProjectSummary,
    translate: ReturnType<typeof useTranslation>,
    badge = false
) {
    const state = project.publicationState
    const label = canvasPublicationStateLabel(state)
    const derivativeLabel = state?.isDerivative
        ? translate('components.canvas.canvas.project.collection.9d4c67e4', {p0: label})
        : label
    const publicLink =
        state?.isPublic && state.publishedId ? (
            <a
                href={`/canvas/work?publicationId=${encodeURIComponent(state.publishedId)}`}
                target="_blank"
                rel="noopener noreferrer"
                onClick={(event) => event.stopPropagation()}
                onKeyDown={(event) => event.stopPropagation()}
            >
                {translate('components.canvas.canvas.project.collection.06f4f8c8')}
            </a>
        ) : null
    if (badge)
        return (
            <small
                className="canvas-project-card__publication"
                title={state?.isDerivative ? derivativeLabel : undefined}
            >
                {publicLink ?? label}
            </small>
        )
    return (
        <small>
            {derivativeLabel}
            {publicLink ? (
                <>
                    {translate('components.canvas.canvas.project.collection.publicLinkSeparator')}
                    {publicLink}
                </>
            ) : null}
        </small>
    )
}

function projectIdOf(project: CanvasProjectSummary): string {
    return String(project.projectId)
}

function HomeRecentPlusIcon() {
    useTranslation()
    return (
        <svg
            width="18"
            height="18"
            viewBox="0 0 18 18"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.6"
            aria-hidden="true"
        >
            <path d="M9 3.25v11.5M3.25 9h11.5" />
        </svg>
    )
}

function CanvasProjectActions({
    project,
    variant,
    busy,
    onCover,
    onRename,
    onDelete
}: {
    project: CanvasProjectSummary
    variant: 'home' | 'library'
    busy: boolean
    onCover: () => void
    onRename: () => void
    onDelete: () => void
}) {
    const translate = useTranslation()
    if (project.roleCode !== 'OWNER') return null
    const name = project.projectName || translate('components.canvas.canvas.project.collection.f54f751b')
    return (
        <div className="canvas-project-card__actions-wrap" onClick={(event) => event.stopPropagation()}>
            <Dropdown
                trigger={['click']}
                placement="bottomRight"
                rootClassName={`canvas-project-actions-menu canvas-project-actions-menu--${variant}`}
                menu={{
                    items: [
                        {
                            key: 'cover',
                            icon: <PictureOutlined />,
                            label: translate('components.canvas.canvas.project.collection.7faf6697')
                        },
                        {
                            key: 'rename',
                            icon: <EditOutlined />,
                            label: translate('components.canvas.canvas.project.collection.81f736dd')
                        },
                        {
                            key: 'delete',
                            icon: <DeleteOutlined />,
                            label: translate('components.canvas.canvas.project.collection.274c0925'),
                            danger: true
                        }
                    ],
                    onClick: ({key, domEvent}) => {
                        domEvent.stopPropagation()
                        if (key === 'cover') onCover()
                        else if (key === 'rename') onRename()
                        else if (key === 'delete') onDelete()
                    }
                }}
            >
                <button
                    type="button"
                    className="canvas-project-card__actions"
                    aria-label={translate('components.canvas.canvas.project.collection.94385d5c', {p0: name ?? ''})}
                    disabled={busy}
                    onClick={(event) => event.stopPropagation()}
                >
                    {busy ? <LoadingOutlined spin /> : <EllipsisOutlined />}
                </button>
            </Dropdown>
        </div>
    )
}

type CanvasProjectCollectionProps = {
    variant: 'home' | 'library'
    enabled?: boolean
    query?: string
    onQueryChange?: (value: string) => void
    onToolbarExtra?: (node: ReactNode | null) => void
}

function formatCanvasUpdatedAt(locale: string, value?: string | null) {
    if (!value) return '--'
    const date = new Date(value)
    if (Number.isNaN(date.getTime())) return value.slice(0, 10)
    return date.toLocaleDateString(locale, {year: 'numeric', month: '2-digit', day: '2-digit'})
}

export function CanvasProjectCollection(props: CanvasProjectCollectionProps) {
    return <CanvasProjectCollectionContent {...props} />
}

function CanvasProjectCollectionContent({
    variant,
    enabled = true,
    query: queryProp,
    onQueryChange,
    onToolbarExtra
}: CanvasProjectCollectionProps) {
    const translate = useTranslation()
    const locale = useLocale()
    const router = useRouter()
    const {createAndEnter, creating} = useCreateDefaultCanvasProject()
    const [items, setItems] = useState<CanvasProjectSummary[]>([])
    const [loading, setLoading] = useState(enabled)
    const [internalQuery, setInternalQuery] = useState('')
    const query = queryProp ?? internalQuery
    const setQuery = onQueryChange ?? setInternalQuery
    const searchOwnedByParent = queryProp !== undefined
    const [pageNum, setPageNum] = useState(1)
    const [pageQuery, setPageQuery] = useState(query)
    if (pageQuery !== query) {
        setPageQuery(query)
        setPageNum(1)
    }
    const [total, setTotal] = useState(0)
    const [legacyCandidates, setLegacyCandidates] = useState<LegacyCanvasCandidate[]>([])
    const [importCandidate, setImportCandidate] = useState<LegacyCanvasCandidate | null>(null)
    const [importing, setImporting] = useState(false)
    const [renameProject, setRenameProject] = useState<CanvasProjectSummary | null>(null)
    const [renameValue, setRenameValue] = useState('')
    const [busyProjectId, setBusyProjectId] = useState<string | null>(null)
    const [loadedCovers, setLoadedCovers] = useState<Record<string, boolean>>({})
    const coverInputRef = useRef<HTMLInputElement | null>(null)
    const coverTargetRef = useRef<CanvasProjectSummary | null>(null)
    const requestSequenceRef = useRef(0)

    const load = useCallback(
        async (search = '', pageNumber = 1) => {
            if (!enabled) {
                setItems([])
                setLoading(false)
                return
            }
            const sequence = ++requestSequenceRef.current
            setLoading(true)
            try {
                const page = await canvasProjectList({
                    projectName: search.trim() || undefined,
                    sortBy: 'UPDATED_AT',
                    sortDirection: 'DESC',
                    pageNum: variant === 'home' ? 1 : pageNumber,
                    pageSize: variant === 'home' ? 4 : PAGE_SIZE
                })
                if (sequence === requestSequenceRef.current) {
                    setItems(Array.isArray(page?.items) ? page.items : [])
                    setTotal(Number(page?.total) || 0)
                }
            } catch (error: unknown) {
                if (sequence !== requestSequenceRef.current) return
                const detail = error as {msg?: string; message?: string}
                message.error(
                    detail?.msg || detail?.message || translate('components.canvas.canvas.project.collection.0d70c2cc')
                )
                setItems([])
                setTotal(0)
            } finally {
                if (sequence === requestSequenceRef.current) setLoading(false)
            }
        },
        [enabled, variant, translate]
    )

    useEffect(() => {
        const timer = window.setTimeout(() => void load(query, pageNum), variant === 'library' ? 350 : 0)
        return () => window.clearTimeout(timer)
    }, [load, pageNum, query, variant])

    useEffect(() => {
        if (variant !== 'library' || !enabled) return
        const timer = window.setTimeout(() => {
            try {
                setLegacyCandidates(listLegacyCanvasCandidates(window.localStorage))
            } catch {
                setLegacyCandidates([])
            }
        }, 0)
        return () => window.clearTimeout(timer)
    }, [enabled, variant])

    useEffect(() => {
        if (!onToolbarExtra) return
        if (variant !== 'library' || legacyCandidates.length === 0) {
            onToolbarExtra(null)
            return
        }
        onToolbarExtra(
            <Button icon={<ImportOutlined />} onClick={() => setImportCandidate(legacyCandidates[0])}>
                {translate('components.canvas.canvas.project.collection.7f9a5547')}
            </Button>
        )
        return () => onToolbarExtra(null)
    }, [legacyCandidates, onToolbarExtra, variant])

    async function importLegacy() {
        if (!importCandidate || importing) return
        const page = reserveCanvasProjectPage()
        setImporting(true)
        try {
            const candidateRequest = buildLegacyCanvasImport(importCandidate, canvasOperationId('import'))
            const fingerprint = stableCanvasJson(
                Object.fromEntries(Object.entries(candidateRequest).filter(([key]) => key !== 'operationId'))
            )
            const retryScope = `project:import:${importCandidate.scopeKey}`
            const request = {
                ...candidateRequest,
                operationId: canvasRetryLedger.getOrCreate(retryScope, fingerprint, () => candidateRequest.operationId)
            }
            const result = await canvasProjectImport(request)
            canvasRetryLedger.clear(retryScope, fingerprint)
            if (Object.keys(result.idMap || {}).length !== request.objects.length) {
                message.warning(translate('components.canvas.canvas.project.collection.e976b191'))
            } else {
                message.success(translate('components.canvas.canvas.project.collection.d02ae13d'))
            }
            setImportCandidate(null)
            page.assign(String(result.projectId))
        } catch (error: unknown) {
            page.cancel()
            const detail = error as {msg?: string; message?: string}
            message.error(
                detail?.msg || detail?.message || translate('components.canvas.canvas.project.collection.51eff746')
            )
        } finally {
            setImporting(false)
        }
    }

    const visibleItems = useMemo(() => (variant === 'home' ? items.slice(0, 4) : items), [items, variant])

    function remove(project: CanvasProjectSummary) {
        Modal.confirm({
            title: translate('components.canvas.canvas.project.collection.0f1b2235'),
            content: translate('components.canvas.canvas.project.collection.5c49a2dc', {
                p0: (project.projectName || translate('components.canvas.canvas.project.collection.f54f751b')) ?? ''
            }),
            okText: translate('components.canvas.canvas.project.collection.274c0925'),
            cancelText: translate('components.canvas.canvas.project.collection.000894d0'),
            okType: 'danger',
            className: 'create-flow-modal',
            async onOk() {
                try {
                    const result = await deleteCanvasProjectAfterCancellingQueuedTasks(
                        projectIdOf(project),
                        String(project.workspaceId)
                    )
                    message.success(
                        result.cancelledTaskCount > 0
                            ? translate('components.canvas.canvas.project.collection.b49bacf9', {
                                  p0: result.cancelledTaskCount ?? ''
                              })
                            : translate('components.canvas.canvas.project.collection.151ee3ee')
                    )
                    await load(query, pageNum)
                } catch (error: unknown) {
                    const detail = error as {msg?: string; message?: string}
                    message.error(
                        detail?.msg ||
                            detail?.message ||
                            translate('components.canvas.canvas.project.collection.703d9ddc')
                    )
                }
            }
        })
    }

    function beginRename(project: CanvasProjectSummary) {
        setRenameValue(project.projectName || '')
        setRenameProject(project)
    }

    async function saveRename() {
        if (!renameProject || busyProjectId) return
        const name = renameValue.trim()
        if (!name) {
            message.warning(translate('components.canvas.canvas.project.collection.ff1aa9f7'))
            return
        }
        if (name === renameProject.projectName) {
            setRenameProject(null)
            return
        }
        setBusyProjectId(projectIdOf(renameProject))
        try {
            await canvasProjectUpdate({projectId: projectIdOf(renameProject), projectName: name})
            message.success(translate('components.canvas.canvas.project.collection.ee291f35'))
            setRenameProject(null)
            await load(query, pageNum)
        } catch (error: unknown) {
            message.error(apiErrorMessage(error, translate('components.canvas.canvas.project.collection.6ec8c651')))
        } finally {
            setBusyProjectId(null)
        }
    }

    async function updateCover(file: File | undefined) {
        const project = coverTargetRef.current
        coverTargetRef.current = null
        if (!project || !file) return
        if (!file.type.startsWith('image/')) {
            message.error(translate('components.canvas.canvas.project.collection.410fb997'))
            return
        }
        setBusyProjectId(projectIdOf(project))
        try {
            const coverUrl = await uploadImageToOssWithToast(file)
            if (!coverUrl) return
            if (coverUrl.length > 500)
                throw new Error(translate('components.canvas.canvas.project.collection.2e9b9448'))
            await canvasProjectUpdate({projectId: projectIdOf(project), coverUrl})
            message.success(translate('components.canvas.canvas.project.collection.45e7035e'))
            await load(query, pageNum)
        } catch (error: unknown) {
            message.error(apiErrorMessage(error, translate('components.canvas.canvas.project.collection.b5614bbe')))
        } finally {
            setBusyProjectId(null)
        }
    }

    function openProjectFromKey(event: KeyboardEvent<HTMLElement>, projectId: string) {
        if (event.target !== event.currentTarget) return
        if (event.key !== 'Enter' && event.key !== ' ') return
        event.preventDefault()
        openCanvasProjectPage(projectId)
    }

    function projectActions(project: CanvasProjectSummary) {
        return (
            <CanvasProjectActions
                project={project}
                variant={variant}
                busy={busyProjectId === projectIdOf(project)}
                onCover={() => {
                    coverTargetRef.current = project
                    coverInputRef.current?.click()
                }}
                onRename={() => beginRename(project)}
                onDelete={() => remove(project)}
            />
        )
    }

    const libraryCards = (
        <div className="works-lib-grid canvas-project-grid">
            <WorksLibraryAddCard
                label={
                    creating
                        ? translate('components.canvas.canvas.project.collection.b0d998d4')
                        : translate('components.canvas.canvas.project.collection.7dc5e055')
                }
                disabled={creating}
                icon={creating ? <LoadingOutlined spin /> : undefined}
                onClick={() => void createAndEnter()}
            />
            {loading
                ? Array.from({length: 4}, (_, index) => (
                      <article
                          key={`canvas-skeleton-${index}`}
                          className="works-lib-card canvas-project-card"
                          aria-hidden="true"
                      >
                          <div className="works-lib-card__cover works-lib-card__cover--placeholder" />
                          <div className="works-lib-card__body" />
                      </article>
                  ))
                : visibleItems.map((project) => {
                      const projectId = projectIdOf(project)
                      const projectName =
                          project.projectName || translate('components.canvas.canvas.project.collection.f54f751b')
                      const coverUrl = project.coverUrl?.trim() || ''
                      return (
                          <article
                              key={projectId}
                              className="works-lib-card canvas-project-card"
                              role="link"
                              aria-label={projectName}
                              tabIndex={0}
                              onClick={() => openCanvasProjectPage(projectId)}
                              onKeyDown={(event) => openProjectFromKey(event, projectId)}
                          >
                              <div
                                  className={`works-lib-card__cover${coverUrl ? '' : ' works-lib-card__cover--placeholder'}`}
                              >
                                  {coverUrl ? (
                                      <img
                                          className={`works-lib-card__cover-img${loadedCovers[projectId] ? ' is-loaded' : ''}`}
                                          src={coverUrl}
                                          alt=""
                                          onLoad={() =>
                                              setLoadedCovers((current) =>
                                                  current[projectId]
                                                      ? current
                                                      : {
                                                            ...current,
                                                            [projectId]: true
                                                        }
                                              )
                                          }
                                      />
                                  ) : (
                                      <img
                                          className="card-cover-placeholder-icon"
                                          src={emptyImageIconUrl}
                                          alt=""
                                          width={88}
                                          height={88}
                                          draggable={false}
                                      />
                                  )}
                                  {projectActions(project)}
                              </div>
                              <div className="works-lib-card__body">
                                  <div className="canvas-project-card__heading">
                                      <h3 className="works-lib-card__title">
                                          <StudioCanvasTooltip title={projectName}>
                                              <span>{projectName}</span>
                                          </StudioCanvasTooltip>
                                      </h3>
                                      {publicationCaption(project, translate, true)}
                                  </div>
                                  <div className="works-lib-card__row">
                                      <span className="works-lib-card__updated">
                                          {translate('components.canvas.canvas.project.collection.3ca6d258', {
                                              p0: formatCanvasUpdatedAt(locale, project.updateTime)
                                          })}
                                      </span>
                                  </div>
                              </div>
                          </article>
                      )
                  })}
        </div>
    )

    const recentCards = (
        <div className="home-recent">
            <button
                type="button"
                className="home-recent-card home-recent-card--new home-spot"
                disabled={creating}
                aria-busy={creating}
                onClick={() => void createAndEnter()}
            >
                <span className="home-recent-card__plus">
                    {creating ? <LoadingOutlined spin /> : <HomeRecentPlusIcon />}
                </span>
                <b>
                    {creating
                        ? translate('components.canvas.canvas.project.collection.b0d998d4')
                        : translate('components.canvas.canvas.project.collection.7dc5e055')}
                </b>
            </button>
            {visibleItems.map((project) => {
                const projectId = projectIdOf(project)
                const projectName =
                    project.projectName || translate('components.canvas.canvas.project.collection.f54f751b')
                return (
                    <article
                        key={projectId}
                        className="home-recent-card home-spot"
                        role="link"
                        tabIndex={0}
                        onClick={() => openCanvasProjectPage(projectId)}
                        onKeyDown={(event) => openProjectFromKey(event, projectId)}
                    >
                        <div className="home-recent-card__thumb">
                            <HomeCanvasNodeThumb seedKey={projectId} image={project.coverUrl} />
                        </div>
                        {projectActions(project)}
                        <div className="home-recent-card__meta">
                            <StudioCanvasTooltip title={projectName}>
                                <b>{projectName}</b>
                            </StudioCanvasTooltip>
                            {publicationCaption(project, translate)}
                            <small>
                                {project.updateTime
                                    ? translate('components.canvas.canvas.project.collection.0726ec75', {
                                          p0: project.updateTime.slice(0, 16) ?? ''
                                      })
                                    : translate('components.canvas.canvas.project.collection.4dbb61af')}
                            </small>
                        </div>
                    </article>
                )
            })}
        </div>
    )

    return (
        <>
            <input
                ref={coverInputRef}
                className="canvas-project-cover-input"
                type="file"
                accept="image/*"
                aria-label={translate('components.canvas.canvas.project.collection.6fe5d0b7')}
                onChange={(event) => {
                    const file = event.target.files?.[0]
                    event.target.value = ''
                    void updateCover(file)
                }}
            />
            {variant === 'home' ? (
                enabled && !loading ? (
                    <section
                        className="home-recent-section"
                        aria-label={translate('components.canvas.canvas.project.collection.61e21b8c')}
                    >
                        <div className="home-recent-section__heading">
                            <h2>{translate('components.canvas.canvas.project.collection.61e21b8c')}</h2>
                            <button
                                type="button"
                                className="home-recent-section__more"
                                onClick={() => router.push('/works?tab=canvas')}
                            >
                                {translate('components.canvas.canvas.project.collection.d80cd6c9')}
                                <ArrowRightOutlined aria-hidden="true" />
                            </button>
                        </div>
                        {recentCards}
                    </section>
                ) : null
            ) : (
                <section className="canvas-library-projects">
                    {!searchOwnedByParent ? (
                        <div className="canvas-library-projects__toolbar">
                            {!onToolbarExtra && legacyCandidates.length > 0 ? (
                                <Button
                                    icon={<ImportOutlined />}
                                    onClick={() => setImportCandidate(legacyCandidates[0])}
                                >
                                    {translate('components.canvas.canvas.project.collection.7f9a5547')}
                                </Button>
                            ) : null}
                            <Input.Search
                                allowClear
                                value={query}
                                placeholder={translate('components.canvas.canvas.project.collection.7df7a2cb')}
                                onChange={(event) => {
                                    setPageNum(1)
                                    setQuery(event.target.value)
                                }}
                            />
                        </div>
                    ) : null}
                    {libraryCards}
                    {!loading && query.trim() && visibleItems.length === 0 ? (
                        <p className="canvas-library-projects__note">
                            {translate('components.canvas.canvas.project.collection.3fac923d')}
                        </p>
                    ) : null}
                    {total > PAGE_SIZE ? (
                        <Pagination
                            className="canvas-project-pagination"
                            current={pageNum}
                            pageSize={PAGE_SIZE}
                            total={total}
                            showSizeChanger={false}
                            onChange={setPageNum}
                        />
                    ) : null}
                </section>
            )}
            <Modal
                open={Boolean(renameProject)}
                title={translate('components.canvas.canvas.project.collection.b36ec050')}
                rootClassName={`canvas-project-rename-modal canvas-project-rename-modal--${variant}`}
                className="create-flow-modal"
                okText={translate('components.canvas.canvas.project.collection.5b4f366c')}
                cancelText={translate('components.canvas.canvas.project.collection.000894d0')}
                okButtonProps={{loading: Boolean(busyProjectId), disabled: !renameValue.trim()}}
                mask={{closable: false}}
                onOk={() => void saveRename()}
                onCancel={() => {
                    if (!busyProjectId) setRenameProject(null)
                }}
            >
                <Input
                    autoFocus
                    maxLength={100}
                    showCount
                    value={renameValue}
                    aria-label={translate('components.canvas.canvas.project.collection.b56325cd')}
                    onChange={(event) => setRenameValue(event.target.value)}
                    onPressEnter={() => void saveRename()}
                />
            </Modal>
            <Modal
                open={Boolean(importCandidate)}
                title={translate('components.canvas.canvas.project.collection.2419f1eb')}
                className="create-flow-modal"
                okText={translate('components.canvas.canvas.project.collection.b8f37602')}
                okButtonProps={{loading: importing, disabled: !importCandidate}}
                cancelButtonProps={{disabled: importing}}
                closable={!importing}
                mask={{closable: false}}
                onOk={() => void importLegacy()}
                onCancel={() => setImportCandidate(null)}
            >
                <p>{translate('components.canvas.canvas.project.collection.6d4bb4e1')}</p>
                <Select
                    className="canvas-project-import-select"
                    aria-label={translate('components.canvas.canvas.project.collection.d350c561')}
                    value={importCandidate?.scopeKey || ''}
                    options={legacyCandidates.map((candidate) => ({
                        value: candidate.scopeKey,
                        label: translate('components.canvas.canvas.project.collection.930efcbd', {
                            p0: candidate.title ?? '',
                            p1: candidate.nodeCount ?? ''
                        })
                    }))}
                    getPopupContainer={(trigger) => trigger.parentElement || document.body}
                    onChange={(scopeKey) => {
                        setImportCandidate(
                            legacyCandidates.find((candidate) => candidate.scopeKey === scopeKey) || null
                        )
                    }}
                />
                {importCandidate ? (
                    <p className="canvas-project-import-note">
                        {translate('components.canvas.canvas.project.collection.a3490359', {
                            p0: importCandidate.objectCount ?? '',
                            p1:
                                (importCandidate.omittedMediaCount > 0
                                    ? translate('components.canvas.canvas.project.collection.791a7657', {
                                          p0: importCandidate.omittedMediaCount ?? ''
                                      })
                                    : translate('components.canvas.canvas.project.collection.2b103934')) ?? '',
                            p2:
                                (importCandidate.repairedEntries > 0
                                    ? translate('components.canvas.canvas.project.collection.49a154c2', {
                                          p0: importCandidate.repairedEntries ?? ''
                                      })
                                    : '') ?? ''
                        })}
                    </p>
                ) : null}
            </Modal>
        </>
    )
}
