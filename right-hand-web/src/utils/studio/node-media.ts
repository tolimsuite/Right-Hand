import type {MediaKind, NodeKind} from '@/types'
import {translate as translateGlobal} from '@/locales'

export function resolveNodeMediaKind(
    kind: NodeKind,
    mediaKind: MediaKind | undefined
): MediaKind | undefined {
    return kind === 'video' ? 'video' : mediaKind
}

export function nodeMediaDownloadType(
    kind: NodeKind,
    mediaKind: MediaKind | undefined
): string {
    const resolved = resolveNodeMediaKind(kind, mediaKind)
    if (resolved === 'video') return translateGlobal('components.utils.studio.node-media.f0387568')
    if (resolved === 'audio') return translateGlobal('components.utils.studio.node-media.4ff8df03')
    return translateGlobal('components.utils.studio.node-media.1f7ddfb7')
}
