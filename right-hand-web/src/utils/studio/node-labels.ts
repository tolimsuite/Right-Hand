import type {NodeData} from '@/types'
import {translate as translateGlobal} from '@/locales'
import {isStudioDefaultPrompt} from './catalog'
import {resolveScriptNodeText} from '@/utils/studio/script-node'

export const LABELS = [
    {
        id: 'red',
        get name() {
            return translateGlobal('components.utils.studio.node-labels.9aadd881')
        },
        color: '#f56573'
    },
    {
        id: 'orange',
        get name() {
            return translateGlobal('components.utils.studio.node-labels.1483376f')
        },
        color: '#ffa64d'
    },
    {
        id: 'yellow',
        get name() {
            return translateGlobal('components.utils.studio.node-labels.8564a9b5')
        },
        color: '#f2cf42'
    },
    {
        id: 'green',
        get name() {
            return translateGlobal('components.utils.studio.node-labels.30928670')
        },
        color: '#4dcc82'
    },
    {
        id: 'cyan',
        get name() {
            return translateGlobal('components.utils.studio.node-labels.e859058c')
        },
        color: '#42ced4'
    },
    {
        id: 'blue',
        get name() {
            return translateGlobal('components.utils.studio.node-labels.bbdd9eb1')
        },
        color: '#49a6ff'
    },
    {
        id: 'purple',
        get name() {
            return translateGlobal('components.utils.studio.node-labels.b945427d')
        },
        color: '#ab67ed'
    },
    {
        id: 'pink',
        get name() {
            return translateGlobal('components.utils.studio.node-labels.2415ecaf')
        },
        color: '#ef8ac7'
    }
] as const
export type LabelId = (typeof LABELS)[number]['id']
export const findLabel = (id: unknown) => LABELS.find((label) => label.id === id)

export function nodeHasLabelContent(data: NodeData): boolean {
    if (data.flowBinding) return false
    if (data.mediaUrl?.trim()) return true
    if (data.gridStoryboard || data.directorSceneId) return true
    if (['image', 'video', 'voice'].includes(data.kind)) return false
    if (data.kind === 'text' || data.kind === 'storyboard_script') {
        return Boolean(resolveScriptNodeText(data))
    }
    return Boolean(data.resultSummary?.trim() || (data.prompt?.trim() && !isStudioDefaultPrompt(data)))
}
