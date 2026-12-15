import type { NodeStatus } from '@/types'

const STATUS_LABEL: Record<NodeStatus, string> = {
  empty: '待完善',
  queued: '排队中',
  generating: '生成中',
  success: '已完成',
  failed: '需处理'
}

export function StatusBadge({ status, progress }: { status: NodeStatus; progress?: number | null }) {
  const percentage = (status === 'generating' || status === 'queued') && typeof progress === 'number' && Number.isFinite(progress)
    ? Math.max(0, Math.min(95, Math.round(progress))) : null
  return (
    <span className={`status status--${status}`} role="status">
      <span className="status__dot" aria-hidden="true" />
      {STATUS_LABEL[status]}
      {percentage !== null ? <span className="tabular-nums">{percentage}%</span> : null}
    </span>
  )
}
