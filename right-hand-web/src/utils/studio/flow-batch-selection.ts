import {translate as translateGlobal} from '@/locales'
import type {CanvasNode} from '@/types'

export type FlowBatchIntent =
    | 'batch-rps-image'
    | 'batch-storyboard-image'
    | 'batch-storyboard-video'
    | 'batch-delete-storyboard'
    | 'batch-dubbing'

export const FLOW_BATCH_INTENT_LABELS: Record<FlowBatchIntent, string> = {
    get 'batch-rps-image'() {
        return translateGlobal('components.utils.studio.flow.batch.selection.66f00be4')
    },
    get 'batch-storyboard-image'() {
        return translateGlobal('components.utils.studio.flow.batch.selection.c32e3a40')
    },
    get 'batch-storyboard-video'() {
        return translateGlobal('components.utils.studio.flow.batch.selection.265c0021')
    },
    get 'batch-delete-storyboard'() {
        return translateGlobal('components.utils.studio.flow.batch.selection.68376a7b')
    },
    get 'batch-dubbing'() {
        return translateGlobal('components.utils.studio.flow.batch.selection.609de123')
    }
}

const BATCH_INTENT_ORDER: FlowBatchIntent[] = [
    'batch-rps-image',
    'batch-storyboard-image',
    'batch-storyboard-video',
    'batch-delete-storyboard',
    'batch-dubbing'
]

function isFlowItemNode(node: CanvasNode): boolean {
    return node.data.flowBinding?.role === 'item'
}

function nodeMatchesBatchIntent(node: CanvasNode, intent: FlowBatchIntent): boolean {
    const binding = node.data.flowBinding
    if (!binding || binding.role !== 'item') return false
    switch (intent) {
        case 'batch-rps-image':
            return binding.entityType === 'rps_asset' && binding.step === 'scene-character'
        case 'batch-storyboard-image':
            return (
                binding.entityType === 'storyboard' &&
                (node.data.kind === 'image' || String(binding.bindingKey).startsWith('flow:storyboard-image:'))
            )
        case 'batch-delete-storyboard':
            return binding.entityType === 'storyboard' && node.data.kind === 'storyboard_script'
        case 'batch-storyboard-video':
            return binding.entityType === 'storyboard_video' && binding.step === 'storyboard-video'
        case 'batch-dubbing':
            return binding.entityType === 'dubbing' && binding.step === 'dubbing'
        default:
            return false
    }
}

export type FlowBatchSelectionResult =
    {ok: true; nodes: CanvasNode[]; intent: FlowBatchIntent} | {ok: false; reason: string; invalidIds: string[]}

export function validateFlowBatchSelection(nodes: CanvasNode[], intent: FlowBatchIntent): FlowBatchSelectionResult {
    if (nodes.length < 2) {
        return {
            ok: false,
            reason: translateGlobal('components.utils.studio.flow.batch.selection.51a212f9'),
            invalidIds: []
        }
    }
    const invalidIds = nodes.filter((node) => !nodeMatchesBatchIntent(node, intent)).map((node) => node.id)
    if (invalidIds.length) {
        return {
            ok: false,
            reason: translateGlobal('components.utils.studio.flow.batch.selection.a35d4afa', {
                p0: FLOW_BATCH_INTENT_LABELS[intent] ?? ''
            }),
            invalidIds
        }
    }
    return {ok: true, nodes, intent}
}

export function inferFlowBatchIntent(nodes: CanvasNode[]): FlowBatchIntent | null {
    if (nodes.length < 2) return null
    for (const intent of BATCH_INTENT_ORDER) {
        const result = validateFlowBatchSelection(nodes, intent)
        if (result.ok) return intent
    }
    return null
}

export function resolveFlowBatchSelection(nodes: CanvasNode[]): FlowBatchSelectionResult | null {
    const intent = inferFlowBatchIntent(nodes)
    if (!intent) {
        if (nodes.length < 2) return null
        return {
            ok: false,
            reason: translateGlobal('components.utils.studio.flow.batch.selection.dd266350'),
            invalidIds: nodes.filter((node) => !isFlowItemNode(node)).map((node) => node.id)
        }
    }
    return validateFlowBatchSelection(nodes, intent)
}

export function flowBatchIntentHint(intent: FlowBatchIntent): string {
    switch (intent) {
        case 'batch-rps-image':
            return translateGlobal('components.utils.studio.flow.batch.selection.68a0c302')
        case 'batch-storyboard-image':
            return translateGlobal('components.utils.studio.flow.batch.selection.e7cc8468')
        case 'batch-storyboard-video':
            return translateGlobal('components.utils.studio.flow.batch.selection.d91dd72a')
        case 'batch-delete-storyboard':
            return translateGlobal('components.utils.studio.flow.batch.selection.ff7d7770')
        case 'batch-dubbing':
            return translateGlobal('components.utils.studio.flow.batch.selection.c038f817')
        default:
            return ''
    }
}
