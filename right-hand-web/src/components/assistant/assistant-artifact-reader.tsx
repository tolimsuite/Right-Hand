'use client'

import {useLocale, useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, Modal} from 'antd'
import type {AssistantApi} from '@/utils/business/assistant'
import type {
    AssistantAdoptionAdapter,
    AssistantArtifactChunk,
    AssistantArtifactDetail,
    AssistantArtifactMedia,
    AssistantArtifactReview,
    AssistantArtifactSummary
} from '@/types/assistant-artifact'
import type {AssistantSessionStore} from '@/utils/assistant/assistant-session-store'
import {AssistantArtifactAdoption} from './assistant-artifact-adoption'
import {AssistantSourceCoverage} from './assistant-source-coverage'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import {
    assistantArtifactLabel,
    assistantArtifactTitle,
    isAssistantMediaArtifact,
    mergeAssistantArtifactContent,
    verifyAssistantArtifactMedia
} from '@/utils/assistant/assistant-artifacts'

export function AssistantArtifactReader({
    artifact,
    api,
    store,
    adoptionAdapter,
    onClose
}: {
    artifact: AssistantArtifactSummary
    api: AssistantApi
    store: AssistantSessionStore
    adoptionAdapter?: AssistantAdoptionAdapter
    onClose: () => void
}) {
    const translate = useTranslation()
    const [selectedId, setSelectedId] = useState(artifact.artifactId)
    return (
        <Modal
            open
            onCancel={onClose}
            title={translate('components.assistant.assistant.artifact.reader.124570d7')}
            width={960}
            footer={null}
            destroyOnHidden
            className="assistant-artifact-dialog"
            styles={{body: {maxHeight: '78dvh', overflow: 'auto'}}}
        >
            {selectedId !== artifact.artifactId ? (
                <Button onClick={() => setSelectedId(artifact.artifactId)}>
                    {translate('components.assistant.assistant.artifact.reader.58c692cb')}
                </Button>
            ) : null}
            <ArtifactDocument
                key={selectedId}
                artifactId={selectedId}
                api={api}
                store={store}
                adoptionAdapter={adoptionAdapter}
                onPick={setSelectedId}
            />
        </Modal>
    )
}

function ArtifactDocument({
    artifactId,
    api,
    store,
    adoptionAdapter,
    onPick
}: {
    artifactId: string
    api: AssistantApi
    store: AssistantSessionStore
    adoptionAdapter?: AssistantAdoptionAdapter
    onPick: (id: string) => void
}) {
    const translate = useTranslation()
    const locale = useLocale()
    const [detail, setDetail] = useState<AssistantArtifactDetail | null>(null)
    const [media, setMedia] = useState<AssistantArtifactMedia | null>(null)
    const [playbackError, setPlaybackError] = useState(false)
    const [chunks, setChunks] = useState<AssistantArtifactChunk[]>([])
    const [complete, setComplete] = useState(false)
    const [nextAfter, setNextAfter] = useState(-1)
    const [reviews, setReviews] = useState<AssistantArtifactReview[]>([])
    const [reviewCursor, setReviewCursor] = useState<string | null>(null)
    const [versions, setVersions] = useState<AssistantArtifactSummary[]>([])
    const [versionCursor, setVersionCursor] = useState<string | null>(null)
    const [loading, setLoading] = useState(true)
    const [busy, setBusy] = useState(false)
    const [error, setError] = useState<string | null>(null)
    const [reload, setReload] = useState(0)
    const alive = useRef(true)
    const action = useRef(false)
    useEffect(() => {
        alive.current = true
        let active = true
        void (async () => {
            try {
                const doc = await api.artifactDetail(artifactId)
                if (doc.artifactId !== artifactId)
                    throw new Error(translate('components.assistant.assistant.artifact.reader.ca8e0df9'))
                const [body, reviewPage, versionPage] = await Promise.all([
                    isAssistantMediaArtifact(doc)
                        ? api.artifactMedia(artifactId).then((value) => ({
                              media: verifyAssistantArtifactMedia(doc, value),
                              content: null
                          }))
                        : api.artifactContent(artifactId).then(async (page) => ({
                              media: null,
                              content: await mergeAssistantArtifactContent(doc, [], page)
                          })),
                    api.artifactReviews(artifactId),
                    api.artifactPage({logicalArtifactId: doc.logicalArtifactId})
                ])
                const content = body.content
                if (!active) return
                setDetail(doc)
                setMedia(body.media)
                setPlaybackError(false)
                setChunks(content?.chunks || [])
                setComplete(content?.complete || false)
                setNextAfter(content?.nextAfterChunkIndex ?? -1)
                setReviews(reviewPage.items)
                setReviewCursor(reviewPage.nextCursor)
                setVersions(versionPage.items)
                setVersionCursor(versionPage.nextCursor)
                setError(null)
            } catch (cause) {
                if (active) setError(assistantErrorMessage(cause))
            } finally {
                if (active) setLoading(false)
            }
        })()
        return () => {
            active = false
            alive.current = false
        }
    }, [api, artifactId, reload])

    const more = async (kind: 'content' | 'reviews' | 'versions') => {
        if (!detail || action.current) return
        action.current = true
        setBusy(true)
        setError(null)
        try {
            if (kind === 'content' && !isAssistantMediaArtifact(detail)) {
                const value = await api.artifactContent(artifactId, nextAfter)
                const merged = await mergeAssistantArtifactContent(detail, chunks, value)
                if (!alive.current) return
                if (!merged.complete && merged.nextAfterChunkIndex <= nextAfter)
                    throw new Error(translate('components.assistant.assistant.artifact.reader.a5cf9a13'))
                setChunks(merged.chunks)
                setComplete(merged.complete)
                setNextAfter(merged.nextAfterChunkIndex)
            } else if (kind === 'reviews' && reviewCursor) {
                const page = await api.artifactReviews(artifactId, reviewCursor)
                if (!alive.current) return
                if (page.nextCursor === reviewCursor)
                    throw new Error(translate('components.assistant.assistant.artifact.reader.41abdd39'))
                setReviews((items) => [
                    ...new Map([...items, ...page.items].map((item) => [item.reviewId, item])).values()
                ])
                setReviewCursor(page.nextCursor)
            } else if (kind === 'versions' && versionCursor) {
                const page = await api.artifactPage({
                    logicalArtifactId: detail.logicalArtifactId,
                    cursor: versionCursor
                })
                if (!alive.current) return
                if (page.nextCursor === versionCursor)
                    throw new Error(translate('components.assistant.assistant.artifact.reader.addd148e'))
                setVersions((items) => [
                    ...new Map([...items, ...page.items].map((item) => [item.artifactId, item])).values()
                ])
                setVersionCursor(page.nextCursor)
            }
        } catch (cause) {
            if (alive.current) setError(assistantErrorMessage(cause))
        } finally {
            action.current = false
            if (alive.current) setBusy(false)
        }
    }
    const mediaMetadata = media
        ? [
              media.mimeType || translate('components.assistant.assistant.artifact.reader.5f6bc0d7'),
              media.fileSize == null
                  ? null
                  : translate('components.assistant.assistant.artifact.reader.fileSize', {
                        p0: media.fileSize.toLocaleString(locale)
                    }),
              media.durationSeconds == null
                  ? null
                  : translate('components.assistant.assistant.artifact.reader.duration', {
                        p0: media.durationSeconds.toLocaleString(locale)
                    })
          ].filter((value): value is string => value !== null)
        : []
    const mediaMetadataText =
        mediaMetadata.length === 3
            ? translate('components.assistant.assistant.artifact.reader.metadataTriple', {
                  p0: mediaMetadata[0],
                  p1: mediaMetadata[1],
                  p2: mediaMetadata[2]
              })
            : mediaMetadata.length === 2
              ? translate('components.assistant.assistant.artifact.reader.metadataPair', {
                    p0: mediaMetadata[0],
                    p1: mediaMetadata[1]
                })
              : (mediaMetadata[0] ?? '')
    return (
        <div className="assistant-panel assistant-artifact-reader flex min-w-0 flex-col gap-4">
            {loading ? (
                <p role="status">{translate('components.assistant.assistant.artifact.reader.8ce60f99')}</p>
            ) : null}
            {error ? (
                <div role="alert" className="flex flex-wrap items-center gap-2 text-sm">
                    <span>{error}</span>
                    <Button
                        disabled={busy || loading}
                        onClick={() => {
                            setLoading(true)
                            setReload((value) => value + 1)
                        }}
                    >
                        {translate('components.assistant.assistant.artifact.reader.8099c41f')}
                    </Button>
                </div>
            ) : null}
            {detail ? (
                <>
                    <header className="flex flex-col gap-2">
                        <h2 className="text-base font-medium">{assistantArtifactTitle(detail)}</h2>
                        <p className="text-xs">
                            {translate('components.assistant.assistant.artifact.reader.f02ef919', {
                                p0: assistantArtifactLabel(detail.artifactType) ?? '',
                                p1: detail.revision ?? '',
                                p2: assistantArtifactLabel(detail.status) ?? '',
                                p3: assistantArtifactLabel(detail.reviewStatus) ?? ''
                            })}
                        </p>
                        {!media ? (
                            <>
                                <p className="text-xs">
                                    {translate('components.assistant.assistant.artifact.reader.4c7dc7bf', {
                                        p0: chunks.length,
                                        p1: detail.chunkCount,
                                        p2:
                                            detail.charCount == null
                                                ? translate('components.assistant.assistant.artifact.reader.3dc3c026')
                                                : translate(
                                                      'components.assistant.assistant.artifact.reader.charCount',
                                                      {p0: detail.charCount.toLocaleString(locale)}
                                                  )
                                    })}
                                </p>
                                <p role="status" className="text-sm">
                                    {complete
                                        ? translate('components.assistant.assistant.artifact.reader.9f00e6de')
                                        : translate('components.assistant.assistant.artifact.reader.b64f6a51')}
                                </p>
                            </>
                        ) : (
                            <p role="status" className="text-sm">
                                {translate('components.assistant.assistant.artifact.reader.f5a32020')}
                            </p>
                        )}
                    </header>
                    <section
                        className="flex flex-col gap-2"
                        aria-label={translate('components.assistant.assistant.artifact.reader.10bc8069')}
                    >
                        <h3 className="text-sm font-medium">
                            {translate('components.assistant.assistant.artifact.reader.11463c0d')}
                        </h3>
                        <div className="flex flex-wrap gap-2">
                            {versions.map((version) => (
                                <Button
                                    key={version.artifactId}
                                    size="small"
                                    type={version.artifactId === artifactId ? 'primary' : 'default'}
                                    onClick={() => onPick(version.artifactId)}
                                >
                                    {translate('components.assistant.assistant.artifact.reader.2d4da84d', {
                                        p0: version.revision ?? '',
                                        p1: assistantArtifactLabel(version.reviewStatus) ?? ''
                                    })}
                                </Button>
                            ))}
                        </div>
                        {versionCursor ? (
                            <Button disabled={busy} onClick={() => void more('versions')}>
                                {translate('components.assistant.assistant.artifact.reader.61ae8d54')}
                            </Button>
                        ) : null}
                    </section>
                    {media ? (
                        <section
                            aria-label={translate('components.assistant.assistant.artifact.reader.29a8ee06')}
                            className="flex min-w-0 flex-col gap-3"
                        >
                            {media.artifactType === 'IMAGE' ? (
                                <img
                                    src={media.resourceUrl}
                                    alt={assistantArtifactTitle(detail)}
                                    referrerPolicy="no-referrer"
                                    className="max-h-[52dvh] w-full rounded-lg object-contain"
                                    onError={() => setPlaybackError(true)}
                                />
                            ) : media.artifactType === 'VIDEO' ? (
                                <video
                                    src={media.resourceUrl}
                                    controls
                                    playsInline
                                    preload="metadata"
                                    aria-label={assistantArtifactTitle(detail)}
                                    className="max-h-[52dvh] w-full rounded-lg"
                                    onError={() => setPlaybackError(true)}
                                />
                            ) : (
                                <audio
                                    src={media.resourceUrl}
                                    controls
                                    preload="metadata"
                                    aria-label={assistantArtifactTitle(detail)}
                                    className="w-full"
                                    onError={() => setPlaybackError(true)}
                                />
                            )}
                            {playbackError ? (
                                <p role="alert" className="text-sm">
                                    {translate('components.assistant.assistant.artifact.reader.5dfe5e4d')}
                                </p>
                            ) : null}
                            <a
                                href={media.resourceUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                referrerPolicy="no-referrer"
                                className="inline-flex min-h-11 items-center underline"
                            >
                                {translate('components.assistant.assistant.artifact.reader.fb6f930f')}
                            </a>
                            <p className="text-xs">{mediaMetadataText}</p>
                            {playbackError ? (
                                <Button
                                    disabled={loading || busy}
                                    onClick={() => {
                                        setLoading(true)
                                        setReload((value) => value + 1)
                                    }}
                                >
                                    {translate('components.assistant.assistant.artifact.reader.4673a7ad')}
                                </Button>
                            ) : null}
                        </section>
                    ) : (
                        <>
                            <section
                                className="assistant-artifact-body rounded-xl border border-[var(--ant-color-border-secondary)]"
                                aria-label={translate('components.assistant.assistant.artifact.reader.61dde428')}
                                tabIndex={0}
                            >
                                {chunks.map((chunk) => (
                                    <pre
                                        key={chunk.chunkIndex}
                                        className="whitespace-pre-wrap break-words font-sans text-sm leading-6"
                                    >
                                        {chunk.content}
                                    </pre>
                                ))}
                                {!chunks.length ? (
                                    <p className="text-sm">
                                        {translate('components.assistant.assistant.artifact.reader.78e2e686')}
                                    </p>
                                ) : null}
                            </section>
                            {!complete ? (
                                <Button loading={busy} onClick={() => void more('content')}>
                                    {translate('components.assistant.assistant.artifact.reader.6673e5e5')}
                                </Button>
                            ) : null}
                        </>
                    )}
                    {!media && adoptionAdapter ? (
                        <AssistantArtifactAdoption
                            key={detail.artifactId}
                            artifact={detail}
                            store={store}
                            adapter={adoptionAdapter}
                            complete={complete}
                        />
                    ) : null}
                    {Array.isArray(detail.sourceContextRefs)
                        ? detail.sourceContextRefs
                              .filter(
                                  (source) =>
                                      source.ref === 'source:' + source.sourceRevisionId &&
                                      /^[1-9]\d*$/.test(source.sourceRevisionId)
                              )
                              .map((source) => (
                                  <AssistantSourceCoverage
                                      key={source.ref + ':' + source.purpose}
                                      source={source}
                                      runId={detail.producerRunId}
                                      api={api}
                                      onReadEvidence={onPick}
                                  />
                              ))
                        : null}
                    <section
                        className="flex flex-col gap-2"
                        aria-label={translate('components.assistant.assistant.artifact.reader.af38901b')}
                    >
                        <h3 className="text-sm font-medium">
                            {translate('components.assistant.assistant.artifact.reader.21c224ef')}
                        </h3>
                        {!reviews.length ? (
                            <p className="text-xs">
                                {translate('components.assistant.assistant.artifact.reader.bb55ec48')}
                            </p>
                        ) : (
                            reviews.map((review) => (
                                <article
                                    key={review.reviewId}
                                    className="assistant-card assistant-card-compact rounded-lg border border-[var(--ant-color-border-secondary)]"
                                >
                                    <p className="text-sm">{assistantArtifactLabel(review.verdict)}</p>
                                    <p className="text-xs">
                                        {Object.entries(review.severityCounts || {})
                                            .map(([name, count]) =>
                                                translate(
                                                    'components.assistant.assistant.artifact.reader.severityCount',
                                                    {
                                                        p0: assistantArtifactLabel(name),
                                                        p1: count
                                                    }
                                                )
                                            )
                                            .join(
                                                translate(
                                                    'components.assistant.assistant.artifact.reader.severitySeparator'
                                                )
                                            )}
                                    </p>
                                    <Button size="small" onClick={() => onPick(review.reviewArtifactId)}>
                                        {translate('components.assistant.assistant.artifact.reader.04550195')}
                                    </Button>
                                </article>
                            ))
                        )}
                        {reviewCursor ? (
                            <Button disabled={busy} onClick={() => void more('reviews')}>
                                {translate('components.assistant.assistant.artifact.reader.6f84a927')}
                            </Button>
                        ) : null}
                    </section>
                </>
            ) : null}
        </div>
    )
}
