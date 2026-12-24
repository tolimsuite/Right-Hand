'use client'

import { PictureOutlined } from '@ant-design/icons'
import { ShimmerImage } from '~/components/common/ShimmerImage'
import { resolvePromptMediaUrl } from '~/utils/promptMedia'

// Official covers use RightHand profile paths; legacy physical asset paths are normalized here.
export function PromptReferenceImage({ src, label }: { src: string; label: string }) {
  const image = resolvePromptMediaUrl(src)
  const fallback = <span className="setting-reference-unavailable"><PictureOutlined aria-hidden /><span>参考图暂不可用</span></span>
  if (!image) return fallback
  return <ShimmerImage key={image} src={image} alt={label}
    wrapperClass="setting-select-option-thumb__shimmer" imgClass="option-thumb-img" objectFit="contain"
    revealDirection="fade" minShimmerMs={120} errorSlot={fallback} />
}
