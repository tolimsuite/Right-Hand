'use client'

import {translate as translateGlobal} from '@/locales'
import {create} from 'zustand'
import {message} from 'antd'
import type {Node, NodeChange} from '@xyflow/react'
import type {SmartEditCommand, SmartEditTimeline} from '@/types'
import {useUiStore} from './ui'
import {
    applySmartEditCommand,
    pushSmartEditHistory,
    redoSmartEdit,
    type SmartEditHistory,
    undoSmartEdit
} from '@/utils/studio/smart-edit-commands'
import {
    defaultSmartEditState,
    SMART_EDIT_SOURCE_LIMIT,
    smartEditDistinctSourceCount,
    smartEditMediaClips
} from '@/utils/studio/smart-edit'

interface EditorState {
    scopeKey: string
    nodeId: string | null
    selectedClipId: string | null
    playheadSeconds: number
    playing: boolean
    chrome: 'expanded' | 'docked'
    closing: boolean
    session: number
    previewTimeline: SmartEditTimeline | null
    buffering: boolean
    dockHeight: number
    notice: {type: 'info' | 'success' | 'warning' | 'error'; text: string} | null
    histories: Record<string, SmartEditHistory>
    exportProgress: Record<string, number>
    composeProgress: Record<string, number>
}

const initial: EditorState = {
    scopeKey: '',
    nodeId: null,
    selectedClipId: null,
    playheadSeconds: 0,
    playing: false,
    chrome: 'expanded',
    closing: false,
    session: 0,
    previewTimeline: null,
    buffering: false,
    dockHeight: 0,
    notice: null,
    histories: {},
    exportProgress: {},
    composeProgress: {}
}
export const useSmartEdit = create<EditorState>(() => initial)

export function filterSmartEditPersistentChanges<T extends Node>(
    changes: NodeChange<T>[],
    scopeKey: string
): NodeChange<T>[] {
    const editor = useSmartEdit.getState()
    if (editor.scopeKey !== scopeKey || !editor.nodeId || editor.chrome !== 'docked') return changes
    return changes.filter((change) => change.type !== 'dimensions' || change.id !== editor.nodeId)
}

export function openSmartEditEditor(nodeId: string) {
    const workspace = useUiStore.getState()
    const node = workspace.nodes.find((candidate) => candidate.id === nodeId)
    if (node?.data.kind !== 'smart_edit') return
    const current = useSmartEdit.getState()
    if (current.nodeId === nodeId && current.scopeKey === workspace.scopeKey && !current.closing) {
        useSmartEdit.setState({chrome: 'expanded'})
        return
    }
    useSmartEdit.setState({
        ...(current.scopeKey === workspace.scopeKey ? {} : initial),
        scopeKey: workspace.scopeKey,
        nodeId,
        selectedClipId: null,
        playheadSeconds: 0,
        playing: false,
        chrome: 'expanded',
        closing: false,
        session: current.session + 1,
        previewTimeline: null,
        notice: null,
        buffering: false
    })
    workspace.selectNodes([nodeId])
}

export function closeSmartEditEditor() {
    useSmartEdit.setState({nodeId: null, playing: false, selectedClipId: null, closing: false, previewTimeline: null})
}

export function requestCloseSmartEditEditor() {
    useSmartEdit.setState({closing: true, playing: false})
}

export function notifySmartEdit(
    nodeId: string,
    type: 'info' | 'success' | 'warning' | 'error',
    text: string,
    scopeKey = useUiStore.getState().scopeKey
) {
    if (useUiStore.getState().scopeKey !== scopeKey) return
    const editor = useSmartEdit.getState()
    if (editor.scopeKey === scopeKey && editor.nodeId === nodeId) useSmartEdit.setState({notice: {type, text}})
    else void message[type](text)
}

export function dispatchSmartEdit(nodeId: string, command: SmartEditCommand, recordHistory = true): boolean {
    const workspace = useUiStore.getState()
    const node = workspace.nodes.find((candidate) => candidate.id === nodeId)
    if (node?.data.kind !== 'smart_edit') return false
    if (command.type === 'setChrome') {
        const editor = useSmartEdit.getState()
        if (editor.scopeKey !== workspace.scopeKey || editor.nodeId !== nodeId) return false
        useSmartEdit.setState({chrome: command.chrome})
        return true
    }
    const previous = node.data.smartEdit ?? defaultSmartEditState()
    const next = applySmartEditCommand(previous, command)
    if (next === previous) return false
    if (smartEditDistinctSourceCount(next.timeline) > SMART_EDIT_SOURCE_LIMIT) {
        notifySmartEdit(nodeId, 'warning', translateGlobal('components.supporting.stores.canvas.smart.edit.129f9cce'))
        return false
    }
    if (
        Object.values(next.timeline)
            .filter(Array.isArray)
            .reduce((count, items) => count + items.length, 0) > 200 ||
        new TextEncoder().encode(
            JSON.stringify(next.timeline, (key, value) => (key === 'sourceUrl' ? undefined : value))
        ).length > 110000
    ) {
        notifySmartEdit(nodeId, 'warning', translateGlobal('components.supporting.stores.canvas.smart.edit.1324c904'))
        return false
    }
    const editor = useSmartEdit.getState()
    const histories = editor.scopeKey === workspace.scopeKey ? editor.histories : {}
    const history = histories[nodeId] || {past: [], future: []}
    if (recordHistory)
        useSmartEdit.setState({
            scopeKey: workspace.scopeKey,
            histories: {...histories, [nodeId]: pushSmartEditHistory(history, previous, next, command)}
        })
    workspace.updateNodeData(nodeId, {smartEdit: next})
    return true
}

export function travelSmartEditHistory(nodeId: string, direction: 'undo' | 'redo') {
    const workspace = useUiStore.getState()
    const node = workspace.nodes.find((candidate) => candidate.id === nodeId)
    const editor = useSmartEdit.getState()
    if (!node?.data.smartEdit || editor.scopeKey !== workspace.scopeKey) return
    const history = editor.histories[nodeId] || {past: [], future: []}
    const restored = (direction === 'undo' ? undoSmartEdit : redoSmartEdit)(node.data.smartEdit, history)
    let next = restored.state
    for (const clip of smartEditMediaClips(next.timeline)) {
        if (!workspace.nodes.some((source) => source.id === clip.sourceNodeId))
            next = applySmartEditCommand(next, {
                type: 'markInvalid',
                clipId: clip.id,
                invalid: true
            })
    }
    useSmartEdit.setState({histories: {...editor.histories, [nodeId]: restored.history}, playing: false})
    workspace.updateNodeData(nodeId, {smartEdit: next})
}
