import {translate as translateGlobal} from '@/locales'
import type {CanvasNode, Group} from '@/types'
import {createId} from './graph'
import {nodeDimensions} from './node-lod'

const GROUP_SIDE_PADDING = 28
const GROUP_HEADER_CLEARANCE = 56
const GROUP_BOTTOM_PADDING = 28
const GROUP_MIN_WIDTH = 120
const GROUP_MIN_HEIGHT = 120

export interface GroupFrame {
    position: {x: number; y: number}
    width: number
    height: number
}

function groupFrameFromBounds(bounds: ReturnType<typeof boundsForNodes>) {
    return {
        position: {
            x: bounds.left - GROUP_SIDE_PADDING,
            y: bounds.top - GROUP_HEADER_CLEARANCE
        },
        width: bounds.right - bounds.left + GROUP_SIDE_PADDING * 2,
        height: bounds.bottom - bounds.top + GROUP_HEADER_CLEARANCE + GROUP_BOTTOM_PADDING
    }
}

function frameUnion(left: GroupFrame, right: GroupFrame): GroupFrame {
    const x = Math.min(left.position.x, right.position.x)
    const y = Math.min(left.position.y, right.position.y)
    const farRight = Math.max(left.position.x + left.width, right.position.x + right.width)
    const bottom = Math.max(left.position.y + left.height, right.position.y + right.height)
    return {position: {x, y}, width: farRight - x, height: bottom - y}
}

function normalizedGroupFrame(frame: GroupFrame, fallback: Group): GroupFrame {
    const x = Number.isFinite(frame.position.x) ? frame.position.x : fallback.position.x
    const y = Number.isFinite(frame.position.y) ? frame.position.y : fallback.position.y
    const width = Number.isFinite(frame.width) ? Math.max(GROUP_MIN_WIDTH, frame.width) : fallback.width
    const height = Number.isFinite(frame.height) ? Math.max(GROUP_MIN_HEIGHT, frame.height) : fallback.height
    return {position: {x, y}, width, height}
}

export function requiredGroupFrame(nodes: CanvasNode[], group: Group): GroupFrame | null {
    const children = nodes.filter((node) => group.childIds.includes(node.id))
    return children.length >= 2 ? groupFrameFromBounds(boundsForNodes(children)) : null
}

export function canResizeGroup(nodes: CanvasNode[], group: Group, frame: GroupFrame): boolean {
    const required = requiredGroupFrame(nodes, group)
    if (!required) return false
    const normalized = normalizedGroupFrame(frame, group)
    return (
        normalized.position.x <= required.position.x &&
        normalized.position.y <= required.position.y &&
        normalized.position.x + normalized.width >= required.position.x + required.width &&
        normalized.position.y + normalized.height >= required.position.y + required.height
    )
}

export type GroupResizeCorner = 'top-left' | 'top-right'

export function projectGroupCornerResize(
    nodes: CanvasNode[],
    group: Group,
    corner: GroupResizeCorner,
    delta: {x: number; y: number}
): GroupFrame | null {
    const required = requiredGroupFrame(nodes, group)
    if (!required) return null
    const proposed: GroupFrame =
        corner === 'top-left'
            ? {
                  position: {
                      x: group.position.x + delta.x,
                      y: group.position.y + delta.y
                  },
                  width: group.width - delta.x,
                  height: group.height - delta.y
              }
            : {
                  position: {
                      x: group.position.x,
                      y: group.position.y + delta.y
                  },
                  width: group.width + delta.x,
                  height: group.height - delta.y
              }
    return frameUnion(normalizedGroupFrame(proposed, group), required)
}

export const GROUP_COLOR_PRESETS: ReadonlyArray<{id: string; color: string | null; label: string}> = [
    {
        id: 'none',
        color: null,
        get label() {
            return translateGlobal('components.utils.studio.group.a278df09')
        }
    },
    {
        id: 'red',
        color: '#f5222d',
        get label() {
            return translateGlobal('components.utils.studio.group.c602841f')
        }
    },
    {
        id: 'orange',
        color: '#fa8c16',
        get label() {
            return translateGlobal('components.utils.studio.group.7b419210')
        }
    },
    {
        id: 'yellow',
        color: '#fadb14',
        get label() {
            return translateGlobal('components.utils.studio.group.438a5c6a')
        }
    },
    {
        id: 'green',
        color: '#52c41a',
        get label() {
            return translateGlobal('components.utils.studio.group.7e0dfda7')
        }
    },
    {
        id: 'cyan',
        color: '#13c2c2',
        get label() {
            return translateGlobal('components.utils.studio.group.e220c6df')
        }
    },
    {
        id: 'blue',
        color: '#1677ff',
        get label() {
            return translateGlobal('components.utils.studio.group.4becbb52')
        }
    },
    {
        id: 'purple',
        color: '#722ed1',
        get label() {
            return translateGlobal('components.utils.studio.group.37aea664')
        }
    },
    {
        id: 'pink',
        color: '#eb2f96',
        get label() {
            return translateGlobal('components.utils.studio.group.be5dd30a')
        }
    },
    {
        id: 'gray',
        color: '#8c8c8c',
        get label() {
            return translateGlobal('components.utils.studio.group.5cc07c87')
        }
    }
]

export function formatGroupTitle(childCount: number): string {
    return translateGlobal('components.utils.studio.group.b3380db8', {p0: childCount})
}

export function setGroupColor(groups: Group[], groupId: string, colorTag: string | null): Group[] {
    return groups.map((group) => (group.id === groupId ? {...group, colorTag} : group))
}

export function groupNodes(
    nodes: CanvasNode[],
    groups: Group[],
    selectedIds: string[]
): {nodes: CanvasNode[]; groups: Group[]; groupId: string | null} {
    const selected = new Set(selectedIds)
    const children = nodes.filter((node) => selected.has(node.id))
    if (children.length < 2) return {nodes, groups, groupId: null}
    const bounds = boundsForNodes(children)
    const frame = groupFrameFromBounds(bounds)
    const groupId = createId('group')
    const group: Group = {
        id: groupId,
        title: formatGroupTitle(children.length),
        ...frame,
        childIds: children.map((node) => node.id)
    }
    return {
        nodes: nodes.map((node) => (selected.has(node.id) ? {...node, data: {...node.data, groupId}} : node)),
        groups: [...groups, group],
        groupId
    }
}

export function ungroupNodes(
    nodes: CanvasNode[],
    groups: Group[],
    selectedIds: string[]
): {nodes: CanvasNode[]; groups: Group[]; removedGroupIds: string[]} {
    const selected = new Set(selectedIds)
    const removing = new Set<string>()
    for (const group of groups) {
        if (selected.has(group.id) || group.childIds.some((id) => selected.has(id))) removing.add(group.id)
    }
    if (!removing.size) return {nodes, groups, removedGroupIds: []}
    return {
        nodes: nodes.map((node) =>
            node.data.groupId && removing.has(node.data.groupId)
                ? {...node, data: {...node.data, groupId: undefined}}
                : node
        ),
        groups: groups.filter((group) => !removing.has(group.id)),
        removedGroupIds: [...removing]
    }
}

export function moveGroup(
    nodes: CanvasNode[],
    groups: Group[],
    groupId: string,
    position: {x: number; y: number}
): {nodes: CanvasNode[]; groups: Group[]} {
    const group = groups.find((item) => item.id === groupId)
    if (!group) return {nodes, groups}
    const dx = position.x - group.position.x
    const dy = position.y - group.position.y
    if (!dx && !dy) return {nodes, groups}
    const children = new Set(group.childIds)
    return {
        nodes: nodes.map((node) =>
            children.has(node.id) ? {...node, position: {x: node.position.x + dx, y: node.position.y + dy}} : node
        ),
        groups: groups.map((item) => (item.id === groupId ? {...item, position} : item))
    }
}

export function resizeGroup(nodes: CanvasNode[], groups: Group[], groupId: string, frame: GroupFrame): Group[] {
    const group = groups.find((item) => item.id === groupId)
    if (!group) return groups
    const required = requiredGroupFrame(nodes, group)
    if (!required) return groups
    const resized = frameUnion(normalizedGroupFrame(frame, group), required)
    if (
        resized.position.x === group.position.x &&
        resized.position.y === group.position.y &&
        resized.width === group.width &&
        resized.height === group.height
    )
        return groups
    return groups.map((item) => (item.id === groupId ? {...item, ...resized, layoutMode: 'manual'} : item))
}

export function recalculateGroups(nodes: CanvasNode[], groups: Group[]): Group[] {
    const byId = new Map(nodes.map((node) => [node.id, node]))
    return groups.flatMap((group) => {
        const children = group.childIds.flatMap((id) => {
            const child = byId.get(id)
            return child ? [child] : []
        })
        if (children.length < 2) return []
        const required = groupFrameFromBounds(boundsForNodes(children))
        const frame = group.layoutMode === 'manual' ? frameUnion(group, required) : required
        return [
            {
                ...group,
                ...frame,
                childIds: children.map((node) => node.id)
            }
        ]
    })
}

export function reconcileGroupsForNodes(nodes: CanvasNode[], groups: Group[]): {nodes: CanvasNode[]; groups: Group[]} {
    const survivingIds = new Set(nodes.map((node) => node.id))
    const candidates = groups.map((group) => ({
        ...group,
        childIds: group.childIds.filter((id) => survivingIds.has(id))
    }))
    const validGroups = candidates.filter((group) => group.childIds.length >= 2)
    const validGroupIds = new Set(validGroups.map((group) => group.id))
    const membersByGroup = new Map(validGroups.map((group) => [group.id, new Set(group.childIds)]))
    const normalizedNodes = nodes.map((node) => {
        const groupId = node.data.groupId
        if (!groupId) return node
        const members = membersByGroup.get(groupId)
        if (validGroupIds.has(groupId) && members?.has(node.id)) return node
        return {...node, data: {...node.data, groupId: undefined}}
    })
    return {
        nodes: normalizedNodes,
        groups: recalculateGroups(normalizedNodes, validGroups)
    }
}

function boundsForNodes(nodes: CanvasNode[]) {
    return {
        left: Math.min(...nodes.map((node) => node.position.x)),
        top: Math.min(...nodes.map((node) => node.position.y)),
        right: Math.max(...nodes.map((node) => node.position.x + nodeDimensions(node).width)),
        bottom: Math.max(...nodes.map((node) => node.position.y + nodeDimensions(node).height))
    }
}
