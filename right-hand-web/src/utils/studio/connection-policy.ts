import type {
  CanvasNode as StudioCanvasNode,
  FlowEdge as StudioFlowEdge,
} from '@/types';
import { canConnectNodes as canConnectStudioNodes } from './library-link';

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
    return { allowed: false, reason: '节点不能连接到自身。' };
  }

  const sourceNode = nodes.find((node) => node.id === source);
  if (!sourceNode) {
    return { allowed: false, reason: '连线起点不存在。' };
  }

  const targetNode = nodes.find((node) => node.id === target);
  if (!targetNode) {
    return { allowed: false, reason: '连线终点不存在。' };
  }

  if (!canConnectStudioNodes(sourceNode.data.kind, targetNode.data.kind)) {
    return { allowed: false, reason: '这两个节点类型不能连接。' };
  }

  if (
    edges.some((edge) => edge.source === source && edge.target === target)
  ) {
    return { allowed: false, reason: '这条连线已经存在。' };
  }

  if (hasPath(edges, target, source)) {
    return { allowed: false, reason: '连线会形成循环。' };
  }

  return { allowed: true };
}
