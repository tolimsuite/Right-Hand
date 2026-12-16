'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {Empty, Input} from 'antd'
import CasePlazaMasonry from '@/components/home/case-plaza-masonry'
import {useCanvasPublicationFeed} from '@/hooks/use-canvas-publication-feed'
import './canvas-publications-styles'

export function CanvasPublicationGalleryContent({
    enabled,
    embedded = false,
    searchQuery,
    actions
}: {
    enabled: boolean | null
    embedded?: boolean
    searchQuery?: string
    actions?: React.ReactNode
}) {
    const translate = useTranslation()
    const [localQuery, setLocalQuery] = useState('')
    const query = searchQuery ?? localQuery
    const feed = useCanvasPublicationFeed(enabled === true, query)

    return (
        <section
            className={`canvas-publications${embedded ? ' canvas-publications--embedded' : ''}`}
            aria-label={translate('components.canvas.canvas.publication.gallery.content.395f0b66')}
        >
            {!embedded && (
                <header>
                    <div>
                        <h1>{translate('components.canvas.canvas.publication.gallery.content.66205332')}</h1>
                        <p>{translate('components.canvas.canvas.publication.gallery.content.aa5f0485')}</p>
                        {actions}
                    </div>
                    <Input.Search
                        value={query}
                        onChange={(event) => setLocalQuery(event.target.value)}
                        placeholder={translate('components.canvas.canvas.publication.gallery.content.894a7f99')}
                        aria-label={translate('components.canvas.canvas.publication.gallery.content.894a7f99')}
                        maxLength={100}
                        allowClear
                    />
                </header>
            )}
            {enabled === false ? (
                <Empty description={translate('components.canvas.canvas.publication.gallery.content.79b6eb03')} />
            ) : (
                <CasePlazaMasonry
                    appearance={embedded ? 'home-v4' : 'default'}
                    items={feed.items}
                    status={feed.status}
                    error={feed.error}
                    hasMore={feed.hasMore}
                    onLoadMore={feed.loadMore}
                    onReload={feed.reload}
                />
            )}
        </section>
    )
}
