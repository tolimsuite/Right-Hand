'use client'

import { useState } from 'react'
import { Empty, Input } from 'antd'
import CasePlazaMasonry from '@/components/home/case-plaza-masonry'
import { useCanvasPublicationFeed } from '@/hooks/use-canvas-publication-feed'
import './canvas-publications-styles'

export function CanvasPublicationGalleryContent({ enabled, embedded = false, searchQuery, actions }: {
  enabled: boolean | null
  embedded?: boolean
  searchQuery?: string
  actions?: React.ReactNode
}) {
  const [localQuery, setLocalQuery] = useState('')
  const query = searchQuery ?? localQuery
  const feed = useCanvasPublicationFeed(enabled === true, query)

  return <section className={`canvas-publications${embedded ? ' canvas-publications--embedded' : ''}`} aria-label="公开画布作品">
    {!embedded && <header>
      <div><h1>公开画布</h1><p>探索创作者公开的作品和制作过程</p>{actions}</div>
      <Input.Search value={query} onChange={(event) => setLocalQuery(event.target.value)}
        placeholder="搜索画布作品" aria-label="搜索画布作品" maxLength={100} allowClear />
    </header>}
    {enabled === false ? <Empty description="画布频道暂未开放" /> : <CasePlazaMasonry
      appearance={embedded ? 'home-v4' : 'default'} items={feed.items} status={feed.status} error={feed.error} hasMore={feed.hasMore}
      onLoadMore={feed.loadMore} onReload={feed.reload} />}
  </section>
}
