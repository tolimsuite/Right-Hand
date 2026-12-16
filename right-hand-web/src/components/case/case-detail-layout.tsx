'use client'

import {useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {useRouter} from 'next/navigation'
import {HtmlShellClass} from '@/components/app/html-shell-class'
import {assetUrl} from '@/utils/asset-url'
import backIcon from '@/assets/img/icon/icon-return.svg'
import avatarIcon from '@/assets/img/home/Group-avtor.svg'
import '@/styles/case/detail-page-styles'
import {CaseMediaLoading} from './case-media-loading'

interface CaseDetailLayoutProps {
    title: string
    author?: string
    avatar?: string | null
    category?: string
    description?: string
    cover?: string
    loading?: boolean
    error?: string
    onRetry?: () => void
    backHref?: string
    media: ReactNode
    mediaFooter?: ReactNode
    information?: ReactNode
    actions?: ReactNode
    errorActions?: ReactNode
}

export function CaseDetailLayout({
    title,
    author,
    avatar,
    category,
    description,
    cover,
    loading,
    error,
    onRetry,
    backHref = '/',
    media,
    mediaFooter,
    information,
    actions,
    errorActions
}: CaseDetailLayoutProps) {
    const translate = useTranslation()
    const router = useRouter()
    const resolvedAuthor = author ?? translate('components.case.case.detail.layout.6ee9f1f7')
    const back = () => router.replace(backHref)
    const backButton = (
        <button
            type="button"
            className="case-detail-back-btn"
            aria-label={translate('components.case.case.detail.layout.750c9aa7')}
            onClick={back}
        >
            <img src={assetUrl(backIcon)} alt="" width={36} height={36} />
        </button>
    )
    return (
        <div className="case-detail-root">
            <HtmlShellClass classes="case-detail-html" />
            <div className="case-detail-bg" aria-hidden="true">
                {cover ? <img src={cover} alt="" className="case-detail-bg-img" /> : null}
                <div className="case-detail-bg-glow" />
            </div>
            {loading ? (
                <div className="case-detail-page case-detail-page--loading" aria-busy="true">
                    <section
                        className="case-detail-main"
                        aria-label={translate('components.case.case.detail.layout.ccb36216')}
                    >
                        <header className="case-detail-nav">
                            {backButton}
                            <span className="case-detail-nav-label">
                                {translate('components.case.case.detail.layout.9e7aefa6')}
                            </span>
                        </header>
                        <div className="case-detail-player-area">
                            <div className="case-detail-video-wrap">
                                <CaseMediaLoading label={translate('components.case.case.detail.layout.97cbef97')} />
                            </div>
                        </div>
                    </section>
                    <aside className="case-detail-sidebar case-detail-sidebar--skeleton" aria-hidden="true">
                        <i />
                        <b />
                        <span />
                        <span />
                    </aside>
                </div>
            ) : error ? (
                <div className="case-detail-error" role="alert">
                    <p>{error}</p>
                    {onRetry ? (
                        <button type="button" className="case-detail-retry-btn" onClick={onRetry}>
                            {translate('components.case.case.detail.layout.ca03b1cf')}
                        </button>
                    ) : null}
                    {backButton}
                    {errorActions}
                </div>
            ) : (
                <div className="case-detail-page">
                    <section
                        className="case-detail-main"
                        aria-label={translate('components.case.case.detail.layout.77ea195d')}
                    >
                        <header className="case-detail-nav">
                            {backButton}
                            <span className="case-detail-nav-label">
                                {translate('components.case.case.detail.layout.9e7aefa6')}
                            </span>
                        </header>
                        <div
                            className={
                                mediaFooter
                                    ? 'case-detail-player-area case-detail-player-area--with-footer'
                                    : 'case-detail-player-area'
                            }
                            data-onboarding="case-video-player"
                        >
                            {media}
                            {mediaFooter}
                        </div>
                    </section>
                    <aside
                        className="case-detail-sidebar"
                        aria-label={translate('components.case.case.detail.layout.8c3984e7')}
                        data-onboarding="case-info-panel"
                    >
                        <div className="case-detail-user">
                            <img
                                src={avatar || assetUrl(avatarIcon)}
                                alt=""
                                className="case-detail-user-avatar"
                                width={36}
                                height={36}
                            />
                            <span className="case-detail-user-name">{resolvedAuthor}</span>
                        </div>
                        <h1 className="case-detail-title">{title}</h1>
                        {category ? <p className="case-detail-type">{category}</p> : null}
                        <p className="case-detail-desc">
                            {description || translate('components.case.case.detail.layout.ce322029')}
                        </p>
                        {information}
                        {actions ? (
                            <div
                                className="case-detail-project-actions"
                                aria-label={translate('components.case.case.detail.layout.cf8a57f7')}
                            >
                                {actions}
                            </div>
                        ) : null}
                    </aside>
                </div>
            )}
        </div>
    )
}

export function CaseDetailLoading() {
    const translate = useTranslation()
    return <CaseDetailLayout title={translate('components.case.case.detail.layout.347997bc')} loading media={null} />
}
