import type {EdgeKind} from '@/types'

export function canvasEdgeColor(kind: EdgeKind): string {
    if (kind === 'reference') return 'var(--ant-purple-6)'
    if (kind === 'sequence') return 'var(--ant-gold-6)'
    return 'var(--ant-color-text-tertiary)'
}
