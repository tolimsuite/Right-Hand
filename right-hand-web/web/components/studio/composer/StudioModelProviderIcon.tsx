'use client'

/* eslint-disable @next/next/no-img-element -- 模型 LOGO 来自模型列表接口 URL 或内置品牌资产。 */
import { useState } from 'react'

/** Neutral monogram shown when the model has no brand asset (never another brand's logo). */
export function StudioModelNeutralLogo({ name }: { name?: string | null }) {
  const label = String(name || '').trim()
  const mark = (label ? Array.from(label)[0] : 'M').toUpperCase()
  return <span className="studio-model-neutral-logo" aria-hidden="true">{mark}</span>
}

export function StudioModelProviderIcon({
  logo,
  name
}: {
  logo?: string | null
  name?: string | null
}) {
  const src = String(logo || '').trim()
  const [failedSrc, setFailedSrc] = useState('')
  if (!src || failedSrc === src) return <StudioModelNeutralLogo name={name} />
  return <img src={src} alt="" aria-hidden="true" title={name || undefined} onError={() => setFailedSrc(src)} />
}
