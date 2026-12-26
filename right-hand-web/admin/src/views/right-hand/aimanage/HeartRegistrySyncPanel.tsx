import React, { useCallback, useEffect, useState } from 'react';
import { Alert, Button, Card, Collapse, Empty, Popconfirm, Space, Table, Tag, Typography, message } from 'antd';
import { ReloadOutlined, SyncOutlined } from '@ant-design/icons';
import {
  confirmHeartRegistrySync,
  getHeartRegistrySync,
  type HeartRegistryChangedRoute,
  type HeartRegistryRemovedBinding,
  type HeartRegistryRouteRef,
  type HeartRegistrySyncStatus,
} from '@/api/right-hand/aimanage';

interface Props {
  onRemovedHeartRouteKeysChange?: (routeKeys: string[]) => void;
}

const STATUS_META: Record<string, { color: string; label: string }> = {
  SYNCED: { color: 'green', label: '已同步' },
  DIFF: { color: 'orange', label: '有差异' },
  NEVER_SYNCED: { color: 'default', label: '未同步' },
};

function formatDateTime(value?: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString('zh-CN', { hour12: false });
}

export default function HeartRegistrySyncPanel({ onRemovedHeartRouteKeysChange }: Props) {
  const [data, setData] = useState<HeartRegistrySyncStatus | null>(null);
  const [loading, setLoading] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState('');

  const applyStatus = useCallback((status: HeartRegistrySyncStatus) => {
    setData(status);
    const keys = Array.from(new Set(
      (status.removedBindings || [])
        .map((item) => String(item.heartRouteKey || '').trim().toLowerCase())
        .filter(Boolean)
    ));
    onRemovedHeartRouteKeysChange?.(keys);
  }, [onRemovedHeartRouteKeysChange]);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const response = await getHeartRegistrySync();
      const status = response?.data;
      if (!status) throw new Error('Heart registry 同步状态为空');
      applyStatus(status);
    } catch (cause: any) {
      setError(cause?.message || '读取 Heart registry 同步状态失败');
    } finally {
      setLoading(false);
    }
  }, [applyStatus]);

  useEffect(() => {
    void load();
  }, [load]);

  const confirmBaseline = async () => {
    setConfirming(true);
    setError('');
    try {
      const response = await confirmHeartRegistrySync();
      const status = response?.data;
      if (!status) throw new Error('Heart registry 同步状态为空');
      applyStatus(status);
      message.success('已记录当前 Heart registry 版本为同步基线（未修改 RightHand 模型）');
    } catch (cause: any) {
      setError(cause?.message || '记录 Heart registry 同步基线失败');
    } finally {
      setConfirming(false);
    }
  };

  const addedColumns: any[] = [
    { title: 'routeKey', dataIndex: 'routeKey', render: (value: string) => <Typography.Text code>{value}</Typography.Text> },
    { title: '名称', dataIndex: 'displayName', render: (value: string | null) => value || '—' },
    { title: '产品', dataIndex: 'harnessProduct', render: (value: string | null) => value || '—' },
    { title: '状态', dataIndex: 'status', render: (value: string | null) => value || '—' },
  ];
  const changedColumns: any[] = [
    { title: 'routeKey', dataIndex: 'routeKey', render: (value: string) => <Typography.Text code>{value}</Typography.Text> },
    { title: '关联 RightHand 模型', dataIndex: 'modelNames', render: (value: string[]) => (value?.length ? value.join('、') : '—') },
    { title: '当前摘要', dataIndex: 'currentDigest', width: 160, render: (value: string) => value ? value.slice(0, 12) : '—' },
  ];
  const removedColumns: any[] = [
    { title: 'routeKey', dataIndex: 'routeKey', render: (value: string) => <Typography.Text code>{value}</Typography.Text> },
    { title: '说明', render: () => '上次同步基线中存在，当前 Heart registry 已不存在' },
  ];

  const diffItems = data
    ? [
        {
          key: 'added',
          label: `新增 ${data.counts.added}`,
          children: data.diffs.added.length ? (
            <Table<HeartRegistryRouteRef> size="small" rowKey="routeKey" pagination={false} columns={addedColumns} dataSource={data.diffs.added} />
          ) : (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="无新增路由" />
          ),
        },
        {
          key: 'changed',
          label: `变更 ${data.counts.changed}`,
          children: data.diffs.changed.length ? (
            <Table<HeartRegistryChangedRoute> size="small" rowKey="routeKey" pagination={false} columns={changedColumns} dataSource={data.diffs.changed} />
          ) : (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="无变更路由" />
          ),
        },
        {
          key: 'removed',
          label: `缺失 ${data.counts.removed}`,
          children: data.diffs.removed.length ? (
            <Table<HeartRegistryRouteRef> size="small" rowKey="routeKey" pagination={false} columns={removedColumns} dataSource={data.diffs.removed} />
          ) : (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="无缺失路由" />
          ),
        },
      ]
    : [];

  const statusMeta = data ? STATUS_META[data.status] || STATUS_META.NEVER_SYNCED : STATUS_META.NEVER_SYNCED;

  return (
    <div style={{ marginBottom: 12 }}>
      <Card
        size="small"
        title={
          <Space size={8}>
            <SyncOutlined />
            <span>Heart 模型注册表同步</span>
            {data ? <Tag color={statusMeta.color}>{statusMeta.label}</Tag> : null}
            {data?.heartDegraded ? <Tag color="red">Heart registry degraded</Tag> : null}
          </Space>
        }
        extra={
          <Space>
            <Button size="small" icon={<ReloadOutlined />} loading={loading} onClick={() => void load()}>
              刷新比对
            </Button>
            <Popconfirm
              title="记录当前 Heart registry 版本为同步基线？"
              description="仅写入版本与路由摘要基线；不会修改 RightHand 模型、能力、加价或绑定，也不会导入或删除模型。"
              okText="记录基线"
              cancelText="取消"
              onConfirm={() => confirmBaseline()}
            >
              <Button size="small" type="primary" loading={confirming} disabled={loading || !data}>
                记录当前版本为已同步
              </Button>
            </Popconfirm>
          </Space>
        }
      >
        {error ? (
          <Alert
            type="error"
            showIcon
            message="Heart registry 同步状态读取失败"
            description={error}
            style={{ marginBottom: 8 }}
          />
        ) : null}
        {!data && loading ? <Typography.Text type="secondary">正在读取 Heart registry 版本…</Typography.Text> : null}
        {data ? (
          <Space direction="vertical" size={8} style={{ width: '100%' }}>
            <Space wrap size={[16, 4]}>
              <Typography.Text>
                Heart 版本：<Typography.Text code>{data.heartVersion || '—'}</Typography.Text>
              </Typography.Text>
              <Typography.Text>
                上次同步版本：<Typography.Text code>{data.lastSyncedVersion || '—'}</Typography.Text>
              </Typography.Text>
              <Typography.Text>
                Heart revision：<Typography.Text code>{data.heartRevision ?? '—'}</Typography.Text>
              </Typography.Text>
              <Typography.Text>
                上次同步 revision：<Typography.Text code>{data.lastSyncedRevision ?? '—'}</Typography.Text>
              </Typography.Text>
              <Typography.Text type="secondary">上次同步时间：{formatDateTime(data.lastSyncedAt)}</Typography.Text>
              <Typography.Text type="secondary">Heart 更新时间：{formatDateTime(data.heartUpdatedAt)}</Typography.Text>
            </Space>
            <Space wrap>
              <Tag>Heart 路由 {data.heartRouteCount}</Tag>
              <Tag>RightHand HEART 模型 {data.boundModelCount}</Tag>
              <Tag>已绑定路由 {data.boundRouteCount}</Tag>
              <Tag color={data.counts.added ? 'blue' : undefined}>新增 {data.counts.added}</Tag>
              <Tag color={data.counts.changed ? 'orange' : undefined}>变更 {data.counts.changed}</Tag>
              <Tag color={data.counts.removed ? 'red' : undefined}>缺失 {data.counts.removed}</Tag>
              <Tag>Heart 未绑定路由 {data.counts.unbound}</Tag>
              <Tag color={data.counts.removedBindings ? 'red' : undefined}>Heart 已下架引用 {data.counts.removedBindings}</Tag>
            </Space>
            {data.status === 'NEVER_SYNCED' ? (
              <Alert
                type="info"
                showIcon
                message="尚未记录 Heart registry 同步基线"
                description="点击「记录当前版本为已同步」后，后续比对会按版本与路由摘要列出新增 / 变更 / 缺失。该操作只写配置，不改模型业务字段。"
              />
            ) : null}
            {data.removedBindings.length ? (
              <Alert
                type="error"
                showIcon
                message={`Heart 已下架：${data.removedBindings.length} 个 RightHand 模型引用的路由已不在 Heart registry，提交将被禁止（历史保留）`}
                description={
                  <Space wrap>
                    {data.removedBindings.map((item: HeartRegistryRemovedBinding) => (
                      <Tag color="red" key={item.modelId}>
                        {item.modelName}（{item.heartRouteKey}）
                      </Tag>
                    ))}
                  </Space>
                }
              />
            ) : null}
            <Collapse size="small" items={diffItems} />
          </Space>
        ) : null}
      </Card>
    </div>
  );
}
