'use client'

import {Button, Empty, Tag} from 'antd'
import {useTranslation} from '@/locales'
import type {
    CanvasNode as StudioCanvasNode,
    FlowStep as StudioFlowStep,
    NodeStatus as StudioNodeStatus
} from "@/types"
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

const STATUS_LABEL_KEYS: Record<StudioNodeStatus, string> = {
    empty: 'components.studio.composer.studio.flow.node.composer.2ef3dca5',
    queued: 'components.studio.composer.studio.flow.node.composer.0eddabe7',
    generating: 'components.studio.composer.studio.flow.node.composer.11f883ff',
    success: 'components.studio.composer.studio.flow.node.composer.5e7b376a',
    failed: 'components.studio.composer.studio.flow.node.composer.eb208cd0'
}

export function selectStudioFlowStepNodes(
    nodes: readonly StudioCanvasNode[],
    step: StudioFlowStep
): StudioCanvasNode[] {
    const bound = nodes.filter((node) => node.data.flowBinding?.step === step)
    return [
        ...bound.filter((node) => node.data.flowBinding?.role === 'step'),
        ...bound.filter((node) => node.data.flowBinding?.role !== 'step')
    ]
}

export function StudioFlowStepWorkspace({step}: { step: StudioFlowStep }) {
    const translate = useTranslation()
    const nodes = useStudioUiStore((state) => state.nodes)
    const selectNodes = useStudioUiStore((state) => state.selectNodes)
    const stepNodes = selectStudioFlowStepNodes(nodes, step)

    if (!stepNodes.length) {
        return (
            <Empty
                image={Empty.PRESENTED_IMAGE_SIMPLE}
                description={translate('components.studio.flow.studio.flow.editor.workspace.empty')}
            />
        )
    }

    const focusNode = (node: StudioCanvasNode) => {
        selectNodes([node.id])
        requestNodeToolFocus(node.id)
    }

    return (
        <section
            className="studio-flow-editor__step-workspace"
            aria-label={translate('components.studio.flow.studio.flow.editor.workspace.label')}
        >
            <p className="studio-flow-editor__step-count">
                {translate('components.studio.flow.studio.flow.editor.workspace.count', {p0: stepNodes.length})}
            </p>
            <div className="studio-flow-editor__step-nodes">
                {stepNodes.map((node) => {
                    const summary = (node.data.resultSummary || node.data.prompt || '').trim()
                    return (
                        <article
                            key={node.id}
                            className="studio-flow-editor__step-node"
                            data-flow-node-id={node.id}
                            data-node-status={node.data.status}
                        >
                            <header className="studio-flow-editor__step-node-header">
                                <strong>
                                    {node.data.title || translate('components.studio.flow.studio.flow.editor.workspace.untitled')}
                                </strong>
                                <Tag>{translate(STATUS_LABEL_KEYS[node.data.status])}</Tag>
                            </header>
                            {summary ? (
                                <p className="studio-flow-editor__step-node-summary">{summary}</p>
                            ) : null}
                            <Button
                                size="small"
                                data-focus-flow-node={node.id}
                                onClick={() => focusNode(node)}
                            >
                                {translate('components.studio.flow.studio.flow.editor.workspace.focus')}
                            </Button>
                        </article>
                    )
                })}
            </div>
        </section>
    )
}
