'use client'

import { useLayerSplitActions } from '@/hooks/studio/use-layer-split-actions'
import { useUiStore } from '@/stores/canvas/ui'
import type { CanvasNode } from '@/types'
import {
  LAYER_SPLIT_CREDIT_DISPLAY,
  patchActiveLayerSplitPrompt
} from '@/utils/studio/layer-split'
import { regionThumbStyle } from '@/utils/studio/region-thumb-style'
import '@/components/studio/composer/studio-image-ai-tools-styles'
import { StudioCreditAmount } from '@/components/studio/composer/studio-credit-send-button'

export function LayerSplitDock({ node }: { node: CanvasNode }) {
  const session = useUiStore((state) => state.layerSplitSession)
  const patchLayerSplitSession = useUiStore((state) => state.patchLayerSplitSession)
  const closeLayerSplitSession = useUiStore((state) => state.closeLayerSplitSession)
  const { startSplit } = useLayerSplitActions(node)

  if (!session || session.nodeId !== node.id) return null

  const active = session.regions.find((item) => item.id === session.activeRegionId)
  const promptValue = active ? active.prompt : session.draftPrompt

  return (
    <div className="layer-split-panel" role="dialog" aria-label="图层分离面板">
      <h3 className="layer-split-panel__title">图层分离</h3>
      {session.regions.length > 0 ? (
        <ul className="layer-split-panel__regions">
          {session.regions.map((region, index) => (
            <li key={region.id}>
              <button
                type="button"
                className={`layer-split-panel__region${region.id === session.activeRegionId ? ' is-active' : ''}`}
                onClick={() => patchLayerSplitSession({ activeRegionId: region.id, draftPrompt: region.prompt })}
              >
                {node.data.mediaUrl ? (
                  <span
                    className="layer-split-panel__thumb"
                    style={regionThumbStyle(node.data.mediaUrl, region.rect, 28)}
                  />
                ) : (
                  <span className="layer-split-panel__thumb-fallback">区</span>
                )}
                <span>选区 {index + 1}</span>
              </button>
            </li>
          ))}
        </ul>
      ) : null}
      <textarea
        className="layer-split-panel__prompt"
        value={promptValue}
        rows={3}
        placeholder="描述或框选希望拆分的图层，留空将自动识别并拆分"
        onChange={(event) => {
          patchLayerSplitSession(patchActiveLayerSplitPrompt(session, event.target.value))
        }}
      />
      <div className="layer-split-panel__actions">
        <button
          type="button"
          className="layer-split-panel__btn layer-split-panel__btn--ghost"
          onClick={() => closeLayerSplitSession()}
        >
          取消
        </button>
        <button
          type="button"
          className="layer-split-panel__btn layer-split-panel__btn--primary"
          onClick={() => { void startSplit() }}
        >
          <StudioCreditAmount credits={LAYER_SPLIT_CREDIT_DISPLAY} />
          拆分
        </button>
      </div>
    </div>
  )
}
