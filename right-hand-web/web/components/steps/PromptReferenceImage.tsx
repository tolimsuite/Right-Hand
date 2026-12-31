'use client'

import { PictureOutlined } from '@ant-design/icons'
import { StudioDictionaryPreview } from '@/components/studio/composer/StudioDictionaryPreview'

// Official covers use RightHand profile paths; legacy physical asset paths are normalized by the shared preview.
export function PromptReferenceImage({ src, label }: { src: string; label: string }) {
  const fallback = <span className="setting-reference-unavailable"><PictureOutlined aria-hidden /><span>参考图暂不可用</span></span>
  return <StudioDictionaryPreview
    url={src}
    label={label}
    fallback={fallback}
    errorFallback={fallback}
    wrapperClass="setting-select-option-thumb__shimmer"
    imgClass="option-thumb-img"
    videoClass="option-thumb-img"
    minShimmerMs={120}
  />
}
