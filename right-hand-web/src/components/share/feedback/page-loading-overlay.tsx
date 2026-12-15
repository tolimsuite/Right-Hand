'use client'

import {useTranslation} from '@/locales'
import {useEffect, useState} from 'react'
import {createPortal} from 'react-dom'
import {useAuthPublicConfig} from '@/hooks/use-auth-public-config'
import {getPortalRoot} from '@/utils/portal-root'
import {AppLoadingIndicator} from './app-loading-indicator'
import './page-loading-overlay-styles'

export function PageLoadingOverlay({
                                       label,
                                       detail
                                   }: {
    label?: string
    detail?: string
}) {
    const translate = useTranslation()
    const resolvedLabel =
        label ?? translate('components.share.feedback.page.loading.overlay.c0618a1b')
    const {siteName} = useAuthPublicConfig()
    const [mounted, setMounted] = useState(false)

    useEffect(() => {
        setMounted(true)
    }, [])

    if (!mounted) return null

    const portalRoot = getPortalRoot()
    if (!portalRoot) return null

    return createPortal(
        <RouteLoadingScreen label={resolvedLabel} detail={detail} brand={siteName}/>,
        portalRoot
    )
}

export function RouteLoadingScreen({
                                       label,
                                       brand,
                                       detail
                                   }: {
    label: string
    brand?: string
    detail?: string
}) {
    const translate = useTranslation()
    const accessibleLabel = detail
        ? translate('common.accessible_with_detail', {p0: label, p1: detail})
        : label
    return (
        <div
            className="route-overlay app-loading-screen"
            role="status"
            aria-live="polite"
            aria-label={accessibleLabel}
        >
            <AppLoadingIndicator
                label={label}
                brand={brand || translate('app.title')}
                detail={detail}
            />
        </div>
    )
}
