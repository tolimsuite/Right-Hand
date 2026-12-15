import {translate as translateGlobal} from '@/locales'
import type {CanvasNode as StudioCanvasNode, FlowEdge as StudioFlowEdge,} from '@/types';
import {canConnectNodes as canConnectStudioNodes} from './library-link';

export interface ConnectionDecision {
    allowed: boolean;
    reason?: string;
}

function hasPath(
    edges: readonly StudioFlowEdge[],
    source: string,
    target: string,
): boolean {
    const pending = [source];
    const visited = new Set<string>();

    while (pending.length > 0) {
        const current = pending.pop();
        if (!current || visited.has(current)) continue;
        if (current === target) return true;
        visited.add(current);
        for (const edge of edges) {
            if (edge.source === current) pending.push(edge.target);
        }
    }

    return false;
}

export function evaluateConnection(
    nodes: readonly StudioCanvasNode[],
    edges: readonly StudioFlowEdge[],
    source: string,
    target: string,
): ConnectionDecision {
    if (source === target) {
        return {allowed: false, reason: translateGlobal('components.utils.studio.connection.policy.cd1ea47a')};
    }

    const sourceNode = nodes.find((node) => node.id === source);
    if (!sourceNode) {
        return {allowed: false, reason: translateGlobal('components.utils.studio.connection.policy.68266cf7')};
    }

    const targetNode = nodes.find((node) => node.id === target);
    if (!targetNode) {
        return {allowed: false, reason: translateGlobal('components.utils.studio.connection.policy.eec32a16')};
    }

    if (!canConnectStudioNodes(sourceNode.data.kind, targetNode.data.kind)) {
        return {allowed: false, reason: translateGlobal('components.utils.studio.connection.policy.7654a611')};
    }

    if (
        edges.some((edge) => edge.source === source && edge.target === target)
    ) {
        return {allowed: false, reason: translateGlobal('components.utils.studio.connection.policy.6a8becb7')};
    }

    if (hasPath(edges, target, source)) {
        return {allowed: false, reason: translateGlobal('components.utils.studio.connection.policy.82c9d2d1')};
    }

    return {allowed: true};
}
