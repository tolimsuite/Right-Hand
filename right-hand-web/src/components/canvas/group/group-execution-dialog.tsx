'use client'

import {useTranslation} from '@/locales'
import {Button, Modal, Tag} from 'antd'
import {AimOutlined} from '@ant-design/icons'
import {StudioWorkspaceModalProvider} from '@/components/studio/shell/studio-workspace-modal-provider'
import type {GroupImageExecution} from '@/hooks/studio/execute-group-images'
import './group-execution-styles'

const statusKeys = {
    pending: 'components.canvas.group.group.execution.dialog.ef06f2c2',
    running: 'components.canvas.group.group.execution.dialog.63d85513',
    completed: 'components.canvas.group.group.execution.dialog.5e7b376a',
    accepted: 'components.canvas.group.group.execution.dialog.e61a08fd',
    failed: 'components.canvas.group.group.execution.dialog.eb208cd0'
}

const statusColors = {
    pending: 'default',
    running: 'processing',
    completed: 'success',
    accepted: 'processing',
    failed: 'error'
}

export function GroupExecutionDialog({
    open,
    groupTitle,
    rows,
    running,
    onClose,
    onLocate
}: {
    open: boolean
    groupTitle: string
    rows: GroupImageExecution[]
    running: boolean
    onClose: () => void
    onLocate: (nodeId: string) => void
}) {
    const translate = useTranslation()
    const completed = rows.filter((row) => row.status === 'completed').length
    const accepted = rows.filter((row) => row.status === 'accepted').length
    const failed = rows.filter((row) => row.status === 'failed').length

    return (
        <StudioWorkspaceModalProvider>
            <Modal
                open={open}
                width={520}
                title={translate('components.canvas.group.group.execution.dialog.4826c7ea')}
                footer={null}
                onCancel={onClose}
            >
                <div className="group-execution" onPointerDown={(event) => event.stopPropagation()}>
                    <div className="group-execution__summary" role="status">
                        <strong>
                            {groupTitle || translate('components.canvas.group.group.execution.dialog.9876ac08')}
                        </strong>
                        <span>
                            {translate(
                                running
                                    ? 'components.canvas.group.group.execution.dialog.summaryRunning'
                                    : 'components.canvas.group.group.execution.dialog.summary',
                                {
                                    p0: rows.length,
                                    p1: completed,
                                    p2: accepted,
                                    p3: failed
                                }
                            )}
                        </span>
                    </div>
                    <ul
                        className="group-execution__list"
                        aria-label={translate('components.canvas.group.group.execution.dialog.93b5a9df')}
                    >
                        {rows.map((row) => (
                            <li className="group-execution__row" key={row.id}>
                                <div>
                                    <div className="group-execution__name">{row.title}</div>
                                    {row.reason ? <div className="group-execution__reason">{row.reason}</div> : null}
                                </div>
                                <Tag color={statusColors[row.status]}>{translate(statusKeys[row.status])}</Tag>
                                <Button
                                    type="text"
                                    size="small"
                                    icon={<AimOutlined />}
                                    aria-label={translate('components.canvas.group.group.execution.dialog.862084b4', {
                                        p0: row.title ?? ''
                                    })}
                                    onClick={() => onLocate(row.id)}
                                />
                            </li>
                        ))}
                    </ul>
                </div>
            </Modal>
        </StudioWorkspaceModalProvider>
    )
}
