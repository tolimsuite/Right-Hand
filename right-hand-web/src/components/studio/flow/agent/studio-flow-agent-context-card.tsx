'use client'

import {useTranslation} from '@/locales'
import {CloseOutlined, ThunderboltOutlined} from '@ant-design/icons'
import {STUDIO_NODE_META} from '@/utils/studio/catalog'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {
    FLOW_BATCH_INTENT_LABELS as STUDIO_FLOW_BATCH_INTENT_LABELS,
    flowBatchIntentHint as studioFlowBatchIntentHint,
    type FlowBatchSelectionResult as StudioFlowBatchSelectionResult
} from '@/utils/studio/flow-batch-selection'

export function StudioFlowAgentContextCard({
    nodes,
    batchSelection,
    batchRunning,
    onRemove,
    onFocus,
    onRunBatch
}: {
    nodes: StudioCanvasNode[]
    batchSelection: StudioFlowBatchSelectionResult | null
    batchRunning?: boolean
    onRemove: (nodeId: string) => void
    onFocus: (nodeId: string) => void
    onRunBatch?: () => void
}) {
    const translate = useTranslation()
    if (!nodes.length) return null

    const batchIntent = batchSelection?.ok ? batchSelection.intent : null

    return (
        <div
            className="studio-conversation-context"
            aria-label={translate('components.studio.flow.agent.studio.flow.agent.context.card.64d94859')}
        >
            <div className="studio-conversation-context__chips">
                {nodes.map((node) => (
                    <span key={node.id} className="studio-conversation-context__chip">
                        {node.data.mediaUrl ? (
                            <i
                                className="studio-conversation-context__thumb"
                                style={{backgroundImage: `url("${String(node.data.mediaUrl).replace(/"/g, '%22')}")`}}
                            />
                        ) : (
                            <i className="studio-conversation-context__thumb studio-conversation-context__thumb--empty" />
                        )}
                        <button type="button" onClick={() => onFocus(node.id)}>
                            {STUDIO_NODE_META[node.data.kind].label} ·{' '}
                            {node.data.title ||
                                translate('components.studio.flow.agent.studio.flow.agent.context.card.be96c6a3')}
                        </button>
                        <button
                            type="button"
                            className="studio-conversation-context__remove"
                            aria-label={translate(
                                'components.studio.flow.agent.studio.flow.agent.context.card.307d4e59',
                                {
                                    p0:
                                        (node.data.title ||
                                            translate(
                                                'components.studio.flow.agent.studio.flow.agent.context.card.89061bf1'
                                            )) ??
                                        ''
                                }
                            )}
                            onClick={() => onRemove(node.id)}
                        >
                            <CloseOutlined />
                        </button>
                    </span>
                ))}
            </div>
            {batchIntent ? (
                <p className="studio-conversation-context__hint">{studioFlowBatchIntentHint(batchIntent)}</p>
            ) : null}
            {batchSelection && !batchSelection.ok ? (
                <p className="studio-conversation-context__warn">{batchSelection.reason}</p>
            ) : null}
            {batchSelection?.ok && onRunBatch ? (
                <button
                    type="button"
                    className="studio-conversation-context__run"
                    disabled={batchRunning}
                    onClick={onRunBatch}
                >
                    <ThunderboltOutlined />
                    {translate('components.studio.flow.agent.studio.flow.agent.context.card.38d476be', {
                        p0: STUDIO_FLOW_BATCH_INTENT_LABELS[batchSelection.intent] ?? ''
                    })}
                </button>
            ) : null}
        </div>
    )
}
