'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {Button} from 'antd'
import {PublicationBadge} from './publication-status'

export interface PublicationHistoryVersion {
    publicationId: string
    projectName: string
    reviewStatus: string
    reviewReason?: string
    isPublic: boolean
    visibility?: string
}

export function PublicationHistory({
    versions,
    loading,
    error,
    onRetry,
    versionHref
}: {
    versions: PublicationHistoryVersion[] | null
    loading: boolean
    error: string
    onRetry: () => void
    versionHref: (id: string) => string
}) {
    const translate = useTranslation()
    const [limit, setLimit] = useState(20)
    return (
        <section
            className="publication-history"
            aria-label={translate('components.share.publication.publication.history.307eab65')}
            aria-busy={loading}
        >
            <p className="publication__hint">
                {translate('components.share.publication.publication.history.4f425344')}
            </p>
            {error ? (
                <div role="alert" className="publication__error">
                    {error}
                    <Button onClick={onRetry}>
                        {translate('components.share.publication.publication.history.ca03b1cf')}
                    </Button>
                </div>
            ) : null}
            {loading && !versions ? (
                <p role="status">{translate('components.share.publication.publication.history.3a081435')}</p>
            ) : null}
            {!loading && versions?.length === 0 ? (
                <div className="publication-history__empty">
                    {translate('components.share.publication.publication.history.39236c7e')}
                </div>
            ) : null}
            {versions?.slice(0, limit).map((version) => {
                const href = versionHref(version.publicationId)
                const internalHref = href.startsWith('/') && !href.startsWith('//') ? href : undefined
                return (
                    <article className="publication-history__item" key={version.publicationId}>
                        <div className="publication-history__heading">
                            <strong>{version.projectName}</strong>
                            <PublicationBadge
                                status={version.reviewStatus}
                                label={
                                    (
                                        {
                                            PENDING: translate(
                                                'components.share.publication.publication.history.c782b45c'
                                            ),
                                            APPROVED: translate(
                                                'components.share.publication.publication.history.8069fc42'
                                            ),
                                            REJECTED: translate(
                                                'components.share.publication.publication.history.58cffa0f'
                                            ),
                                            CANCELLED: translate(
                                                'components.share.publication.publication.history.212e800b'
                                            )
                                        } as Record<string, string>
                                    )[version.reviewStatus] ||
                                    translate('components.share.publication.publication.history.e849b2a2')
                                }
                            />
                        </div>
                        <div className="publication-history__meta">
                            <span>
                                {translate('components.share.publication.publication.history.9c54b4a5', {
                                    p0: version.publicationId ?? ''
                                })}
                            </span>
                            <span>
                                {version.isPublic
                                    ? translate('components.share.publication.publication.history.3f3530cd')
                                    : version.visibility === 'ADMIN_OFFLINE'
                                      ? translate('components.share.publication.publication.history.e34f7ff5')
                                      : version.reviewStatus === 'APPROVED'
                                        ? translate('components.share.publication.publication.history.e3a01c1e')
                                        : translate('components.share.publication.publication.history.df609344')}
                            </span>
                        </div>
                        {version.reviewReason ? (
                            <details
                                className={`publication-history__reason is-${version.reviewStatus === 'REJECTED' ? 'danger' : 'neutral'}`}
                                open={version.reviewStatus === 'REJECTED'}
                            >
                                <summary>
                                    {translate('components.share.publication.publication.history.00d8669c')}
                                </summary>
                                <p>{version.reviewReason}</p>
                            </details>
                        ) : null}
                        {internalHref ? (
                            <a
                                className="publication-history__link"
                                href={internalHref}
                                target="_blank"
                                rel="noopener noreferrer"
                            >
                                {translate('components.share.publication.publication.history.640ec90f')}
                            </a>
                        ) : null}
                    </article>
                )
            })}
            {versions && versions.length > limit ? (
                <Button block onClick={() => setLimit((value) => value + 20)}>
                    {translate('components.share.publication.publication.history.2e5b28e2')}
                </Button>
            ) : null}
        </section>
    )
}
