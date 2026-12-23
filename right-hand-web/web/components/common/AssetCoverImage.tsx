'use client'

import { PictureOutlined } from '@ant-design/icons'
import { useState } from 'react'
import { resolveAssetCoverUrl } from '~/utils/assetCoverUrl'
import './asset-cover-image.css'

export function AssetCoverPlaceholder({ compact = false }: { compact?: boolean }) {
  return <span className={`asset-cover-placeholder${compact ? ' asset-cover-placeholder--compact' : ''}`}>
    <PictureOutlined aria-hidden="true" />
    <span>暂无预览</span>
  </span>
}

export function AssetCoverImage({
  src,
  alt = '',
  className,
  compact = false,
  loading = 'lazy'
}: {
  src?: string | null
  alt?: string
  className?: string
  compact?: boolean
  loading?: 'eager' | 'lazy'
}) {
  const resolved = resolveAssetCoverUrl(src)
  const [failedSource, setFailedSource] = useState('')
  if (!resolved || failedSource === resolved) return <AssetCoverPlaceholder compact={compact} />
  return <img
    className={className}
    src={resolved}
    alt={alt}
    loading={loading}
    decoding="async"
    onError={() => setFailedSource(resolved)}
  />
}
