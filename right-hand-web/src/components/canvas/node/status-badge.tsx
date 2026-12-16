import {useTranslation} from '@/locales'
import type {NodeStatus} from '@/types'

const STATUS_KEY: Record<NodeStatus, string> = {
    empty: 'components.canvas.node.status.badge.a1dd2846',
    queued: 'components.canvas.node.status.badge.0eddabe7',
    generating: 'components.canvas.node.status.badge.11f883ff',
    success: 'components.canvas.node.status.badge.5e7b376a',
    failed: 'components.canvas.node.status.badge.a4ee646a'
}

export function StatusBadge({status, progress}: {status: NodeStatus; progress?: number | null}) {
    const translate = useTranslation()
    const percentage =
        (status === 'generating' || status === 'queued') && typeof progress === 'number' && Number.isFinite(progress)
            ? Math.max(0, Math.min(95, Math.round(progress)))
            : null
    return (
        <span className={`status status--${status}`} role="status">
            <span className="status__dot" aria-hidden="true" />
            {translate(STATUS_KEY[status])}
            {percentage !== null ? <span className="tabular-nums">{percentage}%</span> : null}
        </span>
    )
}
