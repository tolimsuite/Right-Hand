import {localeMessageValues} from '@/locales/locale-values'

export const CANVAS_NODE_BACKGROUND_LOCKED_MARKERS = localeMessageValues('components.canvas.node.node.card.71719987')
export const CANVAS_NODE_BACKGROUND_LOCKED_MARKER = CANVAS_NODE_BACKGROUND_LOCKED_MARKERS[0]!
export const CANVAS_NODE_TITLE_SUFFIXES = localeMessageValues('components.canvas.node.node.external.title.89061bf1')
export const CANVAS_NODE_TITLE_SUFFIX = CANVAS_NODE_TITLE_SUFFIXES[0]!
const suffixPattern = CANVAS_NODE_TITLE_SUFFIXES.map((value) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|')
export const CANVAS_NODE_NUMBERED_TITLE_PATTERN = new RegExp(`^(?:(?:${suffixPattern})\\s*)?\\d+$`)
export const CANVAS_NODE_SERVER_GENERIC_STAGES = [
    ...localeMessageValues('components.canvas.node.node.generating.preview.11f883ff'),
    ...localeMessageValues('components.canvas.node.node.generating.preview.98626550'),
    ...localeMessageValues('components.canvas.node.node.generating.preview.cd6b7c3b')
]
