'use client'
import {useTranslation} from '@/locales'
import Link from 'next/link'
import {usePathname} from 'next/navigation'
import {AppstoreOutlined} from '@ant-design/icons'
import {useCanvasPublicationChannel} from '@/hooks/use-canvas-publication-channel'

export function CanvasPublicationNav({
                                         className = 'home-new-nav-item',
                                     }: {
    className?: string
}) {
    const translate = useTranslation()
    const enabled = useCanvasPublicationChannel(),
        path = usePathname()
    if (!enabled) return null
    return (
        <Link
            href="/canvas"
            className={`${className}${path === '/canvas' ? ' is-active' : ''}`}
            aria-current={path === '/canvas' ? 'page' : undefined}
        >
            <AppstoreOutlined aria-hidden/>
            <span>{translate('components.canvas.canvas.publication.nav.922a34a2')}</span>
        </Link>
    )
}
