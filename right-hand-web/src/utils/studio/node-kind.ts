import type { NodeKind } from '@/types'

export type MaterialNodeKind = 'official_asset' | 'style_library'

export function isMaterialNodeKind(kind: NodeKind): kind is MaterialNodeKind {
  return kind === 'official_asset' || kind === 'style_library'
}

export interface AddMenuItem {
  kind: NodeKind
  label: string
}

export interface AddMenuGroup {
  id: 'library'
  label: '素材库'
  description: string
  children: AddMenuItem[]
}

export type AddMenuEntry = AddMenuItem | AddMenuGroup

export const ADD_MENU: AddMenuEntry[] = [
  { kind: 'image', label: '图片' },
  { kind: 'video', label: '视频' },
  { kind: 'frame_breakdown', label: '逐帧拉片' },
  { kind: 'smart_edit', label: '剪辑成片' },
  { kind: 'text', label: '文本' },
  { kind: 'storyboard_script', label: '分镜脚本' },
  { kind: 'director', label: '3D预演' },
  {
    id: 'library',
    label: '素材库',
    description: '风格与官方创作素材',
    children: [
      { kind: 'style_library', label: '风格库' },
      { kind: 'official_asset', label: '官方素材' }
    ]
  },
  { kind: 'voice', label: '音频' },
  { kind: 'note', label: '备注' }
]

export function isAddMenuGroup(entry: AddMenuEntry): entry is AddMenuGroup {
  return 'children' in entry
}

export const NODE_KIND_ORDER = ADD_MENU.flatMap((entry) =>
  isAddMenuGroup(entry) ? entry.children.map(({ kind }) => kind) : [entry.kind]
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
