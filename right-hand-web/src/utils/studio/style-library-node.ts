import {translate as translateGlobal} from '@/locales'
import type {GlobalSettingData} from '@/types/creation'
import type {NodeData} from '@/types'

export type StyleSelection = NonNullable<GlobalSettingData['selectedStyle']>

export function styleSelectionToNodeData(style: StyleSelection): Partial<NodeData> {
    return {
        title: style.name,
        status: 'success',
        mediaKind: 'image',
        mediaUrl: style.thumbnail,
        composerHidden: true,
        resultSummary: translateGlobal('components.utils.studio.style-library-node.0b68a977', {p0: style.name}),
        generationOptions: {
            styleId: style.id,
            styleName: style.name,
            stylePreviewUrl: style.thumbnail,
            stylePrompt: style.promptText?.trim() || undefined
        }
    }
}

export function isStyleLibraryImageNode(data: NodeData): boolean {
    return (
        data.kind === 'style_library' &&
        data.mediaKind === 'image' &&
        Boolean(data.mediaUrl && data.generationOptions?.styleId)
    )
}
