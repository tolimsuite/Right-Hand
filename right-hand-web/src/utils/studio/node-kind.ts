import type {NodeKind} from '@/types'
import {translate as translateGlobal} from '@/locales'

export type MaterialNodeKind = 'official_asset' | 'style_library'

export function isMaterialNodeKind(kind: NodeKind): kind is MaterialNodeKind {
    return kind === 'official_asset' || kind === 'style_library'
}

export interface AddMenuItem {
    kind: NodeKind
    labelKey: string
    label: string
}

export interface AddMenuGroup {
    id: 'library'
    labelKey: string
    descriptionKey: string
    label: string
    description: string
    children: AddMenuItem[]
}

export type AddMenuEntry = AddMenuItem | AddMenuGroup

function addMenuItem(kind: NodeKind, labelKey: string): AddMenuItem {
    return {
        kind,
        labelKey,
        get label() {
            return translateGlobal(labelKey)
        }
    }
}

function addMenuGroup(
    labelKey: string,
    descriptionKey: string,
    children: AddMenuItem[]
): AddMenuGroup {
    return {
        id: 'library',
        labelKey,
        descriptionKey,
        children,
        get label() {
            return translateGlobal(labelKey)
        },
        get description() {
            return translateGlobal(descriptionKey)
        }
    }
}

export const ADD_MENU: AddMenuEntry[] = [
    addMenuItem('image', 'components.utils.studio.catalog.1f7ddfb7'),
    addMenuItem('video', 'components.utils.studio.catalog.f0387568'),
    addMenuItem('frame_breakdown', 'components.utils.studio.catalog.dbe2873e'),
    addMenuItem('smart_edit', 'components.utils.studio.catalog.61bbce2a'),
    addMenuItem('text', 'components.utils.studio.catalog.2a405997'),
    addMenuItem('storyboard_script', 'components.utils.studio.catalog.e84170b9'),
    addMenuItem('director', 'components.utils.studio.catalog.2c6bdb8a'),
    addMenuGroup(
        'components.utils.studio.node.kind.ae26058f',
        'components.utils.studio.node.kind.f08876fc',
        [
            addMenuItem('style_library', 'components.utils.studio.catalog.5b74deba'),
            addMenuItem('official_asset', 'components.utils.studio.catalog.dd1b191c')
        ]
    ),
    addMenuItem('voice', 'components.utils.studio.catalog.4ff8df03'),
    addMenuItem('note', 'components.utils.studio.catalog.593cfdc4')
]

export function isAddMenuGroup(entry: AddMenuEntry): entry is AddMenuGroup {
    return 'children' in entry
}

export const NODE_KIND_ORDER = ADD_MENU.flatMap((entry) =>
    isAddMenuGroup(entry) ? entry.children.map(({kind}) => kind) : [entry.kind]
)

export function shortcutLabel(action: 'paste' | 'undo', platform: 'mac' | 'win'): string {
    const key = action === 'paste' ? 'V' : 'Z'
    return platform === 'mac' ? `⌘${key}` : `Ctrl+${key}`
}

export function defaultZoneByKind(kind: NodeKind): string {
    const zones: Record<NodeKind, string> = {
        image: 'scene-character',
        video: 'storyboard-video',
        frame_breakdown: 'storyboard-video',
        smart_edit: 'storyboard-video',
        text: 'story-script',
        storyboard_script: 'storyboard-script',
        director: 'storyboard-script',
        style_library: 'scene-character',
        official_asset: 'scene-character',
        voice: 'dubbing',
        note: 'global-setting'
    }
    return zones[kind]
}
