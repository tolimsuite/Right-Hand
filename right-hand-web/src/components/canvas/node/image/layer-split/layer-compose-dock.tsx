'use client'

import { CloseOutlined } from '@ant-design/icons'
import { useLayerSplitActions } from '@/hooks/studio/use-layer-split-actions'
import type { CanvasNode } from '@/types'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export function LayerComposeDock({
  node,
  sourceNode
}: {
  node: CanvasNode
  sourceNode: CanvasNode
}) {
  const { mergeLayers } = useLayerSplitActions(sourceNode)
  const layers = node.data.layerSeparation?.layers ?? []
  const canMerge = layers.length > 0

  return (
    <div className="layer-compose-panel" role="toolbar" aria-label="图层合并">
      <CloseOutlined aria-hidden className="opacity-50" />
      <p className="layer-compose-panel__copy m-0">
        调整图层位置或尺寸，合并生成新图片（不消耗积分）
      </p>
      <button
        type="button"
        disabled={!canMerge}
        className="layer-split-panel__btn layer-split-panel__btn--primary"
        onClick={() => { void mergeLayers(node) }}
      >
        合并
      </button>
    </div>
  )
}
