import type {Mode} from '@/types'
import {translate as translateGlobal} from '@/locales'

export const CANVAS_PAN_KEY = 'Space'
export const CANVAS_SELECTION_KEY = 'Shift'
export const CANVAS_ZOOM_KEY = 'Control'

export type CanvasShortcutAction =
    | 'temporary-pan'
    | 'dismiss'
    | 'undo'
    | 'redo'
    | 'copy'
    | 'paste'
    | 'duplicate'
    | 'delete'
    | 'zoom-in'
    | 'zoom-out'
    | 'edge-flow'
    | 'edge-reference'
    | 'edge-sequence'

type ShortcutEvent = {
    key: string
    code: string
    ctrlKey: boolean
    metaKey: boolean
    shiftKey: boolean
}

export function resolveCanvasShortcut(event: ShortcutEvent): CanvasShortcutAction | null {
    if (event.code === CANVAS_PAN_KEY) return 'temporary-pan'
    if (event.key === 'Escape') return 'dismiss'
    const command = event.ctrlKey || event.metaKey
    const key = event.key.toLowerCase()
    if (command && (key === 'z' || key === 'y')) {
        return key === 'y' || event.shiftKey ? 'redo' : 'undo'
    }
    if (command && key === 'c') return 'copy'
    if (command && key === 'v') return 'paste'
    if (command && key === 'd') return 'duplicate'
    if (event.key === 'Delete' || event.key === 'Backspace') return 'delete'
    if (event.key === '+' || event.key === '=') return 'zoom-in'
    if (event.key === '-' || event.key === '_') return 'zoom-out'
    if (event.key === '1') return 'edge-flow'
    if (event.key === '2') return 'edge-reference'
    if (event.key === '3') return 'edge-sequence'
    return null
}

export type CanvasShortcutToken =
    | {kind: 'command'}
    | {kind: 'text'; text: string}
    | {kind: 'wheel'}
    | {kind: 'pinch'}
    | {kind: 'pointer'}
    | {kind: 'trackpad'}

export interface CanvasShortcutItem {
    id: string
    label: string
    group: 'create' | 'zoom' | 'move' | 'other'
    chords: CanvasShortcutToken[][]
    modes?: Mode[]
    hint?: string
    hintOrder?: number
}

const copy = (key: string) => translateGlobal(`components.utils.studio.canvas.shortcuts.${key}`)

function buildShortcutItems(): CanvasShortcutItem[] {
    return [
        {
            id: 'copy',
            label: copy('0430b6dd'),
            group: 'create',
            chords: [[{kind: 'command'}, {kind: 'text', text: 'C'}]]
        },
        {
            id: 'paste',
            label: copy('98713386'),
            group: 'create',
            chords: [[{kind: 'command'}, {kind: 'text', text: 'V'}]]
        },
        {
            id: 'duplicate',
            label: copy('eb62bb5a'),
            group: 'create',
            chords: [[{kind: 'command'}, {kind: 'text', text: 'D'}]]
        },
        {
            id: 'add',
            label: copy('0346fba7'),
            group: 'create',
            modes: ['free'],
            chords: [[{kind: 'text', text: copy('3037f2b2')}]]
        },
        {
            id: 'edge-flow',
            label: copy('0caabd19'),
            group: 'create',
            chords: [[{kind: 'text', text: '1'}]]
        },
        {
            id: 'edge-reference',
            label: copy('1570ef20'),
            group: 'create',
            chords: [[{kind: 'text', text: '2'}]]
        },
        {
            id: 'edge-sequence',
            label: copy('5f4ea3f8'),
            group: 'create',
            chords: [[{kind: 'text', text: '3'}]]
        },
        {
            id: 'zoom-in',
            label: copy('cba98657'),
            group: 'zoom',
            hint: copy('c672a2f5'),
            hintOrder: 6,
            chords: [[{kind: 'text', text: '+'}]]
        },
        {
            id: 'zoom-out',
            label: copy('e808632c'),
            group: 'zoom',
            chords: [[{kind: 'text', text: '−'}]]
        },
        {
            id: 'zoom-wheel',
            label: copy('f56cb5d9'),
            group: 'zoom',
            hint: copy('a32d3afd'),
            hintOrder: 5,
            chords: [[{kind: 'text', text: 'Ctrl'}, {kind: 'wheel'}]]
        },
        {
            id: 'zoom-pinch',
            label: copy('f3344508'),
            group: 'zoom',
            chords: [[{kind: 'pinch'}]]
        },
        {
            id: 'temporary-pan',
            label: copy('90f4fde5'),
            group: 'move',
            hint: copy('3fd8b276'),
            hintOrder: 2,
            chords: [[{kind: 'text', text: 'Space'}]]
        },
        {
            id: 'middle-pan',
            label: copy('9d8d1c9c'),
            group: 'move',
            chords: [[{kind: 'pointer'}]]
        },
        {
            id: 'wheel-pan',
            label: copy('aca1ce26'),
            group: 'move',
            hint: copy('aca1ce26'),
            hintOrder: 4,
            chords: [[{kind: 'wheel'}]]
        },
        {
            id: 'trackpad-pan',
            label: copy('17d01d76'),
            group: 'move',
            chords: [[{kind: 'trackpad'}]]
        },
        {
            id: 'marquee',
            label: copy('5eef35ca'),
            group: 'move',
            hint: copy('64818835'),
            hintOrder: 1,
            chords: [[{kind: 'text', text: copy('0079e754')}]]
        },
        {
            id: 'undo',
            label: copy('041da4d4'),
            group: 'other',
            chords: [[{kind: 'command'}, {kind: 'text', text: 'Z'}]]
        },
        {
            id: 'redo',
            label: copy('57d02f90'),
            group: 'other',
            chords: [
                [{kind: 'command'}, {kind: 'text', text: 'Shift'}, {kind: 'text', text: 'Z'}],
                [{kind: 'command'}, {kind: 'text', text: 'Y'}]
            ]
        },
        {
            id: 'delete',
            label: copy('274c0925'),
            group: 'other',
            chords: [[{kind: 'text', text: 'Delete'}], [{kind: 'text', text: 'Backspace'}]]
        },
        {
            id: 'append-select',
            label: copy('656a974c'),
            group: 'other',
            hint: copy('c629fcb3'),
            hintOrder: 3,
            chords: [[{kind: 'text', text: 'Shift'}]]
        },
        {
            id: 'dismiss',
            label: copy('e29f35a7'),
            group: 'other',
            chords: [[{kind: 'text', text: 'Esc'}]]
        }
    ]
}

function buildShortcutGroups() {
    return [
        {id: 'create', title: copy('5f0a8e26')},
        {id: 'zoom', title: copy('36701c52')},
        {id: 'move', title: copy('5cbece18')},
        {id: 'other', title: copy('aa90484c')}
    ] as const
}

export function canvasShortcutPlatform(): 'mac' | 'win' {
    if (typeof navigator === 'undefined') return 'win'
    return /Mac|iPhone|iPad/i.test(navigator.platform || navigator.userAgent) ? 'mac' : 'win'
}

export function canvasShortcutSections(mode: Mode) {
    const items = buildShortcutItems()
    return buildShortcutGroups()
        .map((group) => ({
            ...group,
            items: items.filter((item) => item.group === group.id && (!item.modes || item.modes.includes(mode)))
        }))
        .filter((group) => group.items.length > 0)
}

export function canvasShortcutHints(): string[] {
    return buildShortcutItems()
        .flatMap((item) => (item.hint ? [{hint: item.hint, order: item.hintOrder ?? 0}] : []))
        .sort((left, right) => left.order - right.order)
        .map((item) => item.hint)
}

export function canvasShortcutCommandLabel(platform: 'mac' | 'win'): string {
    return platform === 'mac' ? '⌘' : 'Ctrl'
}
