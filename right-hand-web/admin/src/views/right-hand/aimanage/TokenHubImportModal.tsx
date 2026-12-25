import React, { useEffect, useMemo, useState } from 'react';
import { Alert, Button, Input, Modal, Select, Space, Table, Tag, message } from 'antd';
import type { TableProps } from 'antd';
import { ImportOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import { addModel, listHeartRoutes, type HeartRouteView } from '@/api/right-hand/aimanage';
import { wasRequestErrorReported } from '@/utils/request';
import type { Provider } from './types';
import {
  TOKENHUB_TYPE_LABELS,
  buildTokenHubModelPayload,
  tokenHubModelCode,
  tokenHubModelType,
  tokenHubRouteLabel
} from './tokenhubImport';

interface Props {
  open: boolean;
  provider: Provider | null;
  onCancel: () => void;
  onImported: (providerId: number) => void;
}

const TYPE_FILTERS = [
  { label: '全部类型', value: 'all' },
  { label: '文本', value: 'text' },
  { label: '生图', value: 'image' },
  { label: '生视频', value: 'video' },
  { label: '音频', value: 'audio' }
];

export default function TokenHubImportModal({ open, provider, onCancel, onImported }: Props) {
  const [routes, setRoutes] = useState<HeartRouteView[]>([]);
  const [loading, setLoading] = useState(false);
  const [failed, setFailed] = useState('');
  const [routingEnabled, setRoutingEnabled] = useState<boolean | null>(null);
  const [keyword, setKeyword] = useState('');
  const [typeFilter, setTypeFilter] = useState('all');
  const [selectedKey, setSelectedKey] = useState<string>();
  const [importing, setImporting] = useState(false);
  const [reloadToken, setReloadToken] = useState(0);

  useEffect(() => {
    if (!open) return;
    let alive = true;
    setKeyword('');
    setTypeFilter('all');
    setSelectedKey(undefined);
    setFailed('');
    setRoutes([]);
    setRoutingEnabled(null);
    setLoading(true);
    listHeartRoutes()
      .then((res) => {
        if (!alive) return;
        const catalog = res.data;
        setRoutes(catalog?.models || []);
        setRoutingEnabled(catalog?.routingEnabled ?? null);
      })
      .catch((cause: any) => {
        if (alive) setFailed(cause?.message || '读取 Heart 模型路由失败');
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => { alive = false; };
  }, [open, reloadToken]);

  const usableRoutes = useMemo(
    () => routes.filter((route) => route.status === 'active' && Boolean(tokenHubModelType(route))),
    [routes]
  );

  const filteredRoutes = useMemo(() => {
    const term = keyword.trim().toLowerCase();
    return usableRoutes.filter((route) => {
      const modelType = tokenHubModelType(route);
      if (typeFilter !== 'all' && modelType !== typeFilter) return false;
      if (!term) return true;
      return [route.routeKey, route.modelName, route.displayName, route.vendor]
        .some((value) => String(value || '').toLowerCase().includes(term));
    });
  }, [usableRoutes, keyword, typeFilter]);

  const selectedRoute = useMemo(
    () => usableRoutes.find((route) => route.routeKey === selectedKey),
    [usableRoutes, selectedKey]
  );

  const columns: TableProps<HeartRouteView>['columns'] = [
    {
      title: '模型',
      dataIndex: 'displayName',
      width: 230,
      render: (_: unknown, route) => (
        <div>
          <div style={{ fontWeight: 600 }}>{tokenHubRouteLabel(route)}</div>
          <div style={{ color: '#64748b', fontSize: 12 }}>
            {[route.vendor || route.provider, route.modelName].filter(Boolean).join(' · ')}
          </div>
        </div>
      )
    },
    {
      title: '路由标识',
      dataIndex: 'routeKey',
      width: 250,
      render: (value: string) => <code style={{ fontSize: 12 }}>{value}</code>
    },
    {
      title: '类型',
      dataIndex: 'harnessProduct',
      width: 90,
      render: (_: unknown, route) => {
        const modelType = tokenHubModelType(route) || '';
        return <Tag>{TOKENHUB_TYPE_LABELS[modelType] || modelType}</Tag>;
      }
    },
    {
      title: '上游模型名',
      dataIndex: 'modelName',
      ellipsis: true
    }
  ];

  const handleImport = async () => {
    if (importing) return;
    if (!provider) {
      message.warning('请先选择或新增一个供应商作为模型归属');
      return;
    }
    if (!selectedRoute) {
      message.warning('请先选择一条 TokenHub 路由');
      return;
    }
    const payload = buildTokenHubModelPayload(selectedRoute, provider.id);
    if (!payload) {
      message.warning('所选 Heart 路由暂不支持导入');
      return;
    }
    // 官方供应商要求平台模型编码与真实型号一致，不能使用通用的 tokenhub- 编码前缀。
    if (provider.providerCategory === 'OFFICIAL') {
      payload.modelCode = payload.realModelCode;
    }
    setImporting(true);
    try {
      await addModel(payload);
      message.success(`已导入 TokenHub 模型：${payload.modelName}`);
      onImported(provider.id);
      onCancel();
    } catch (cause: any) {
      if (!wasRequestErrorReported(cause)) message.error(cause?.message || 'TokenHub 模型导入失败');
    } finally {
      setImporting(false);
    }
  };

  const selectedType = selectedRoute ? tokenHubModelType(selectedRoute) : undefined;

  return (
    <Modal
      open={open}
      title="导入 TokenHub / Heart 路由"
      width={860}
      okText="导入所选路由"
      cancelText="取消"
      onOk={() => void handleImport()}
      onCancel={() => { if (!importing) onCancel(); }}
      confirmLoading={importing}
      okButtonProps={{ icon: <ImportOutlined />, disabled: !selectedRoute || loading || Boolean(failed) }}
      cancelButtonProps={{ disabled: importing }}
      maskClosable={false}
      destroyOnHidden
    >
      <Alert
        type="info"
        showIcon
        style={{ marginBottom: 12 }}
        message="选择一条 Heart 已收录的 TokenHub 路由"
        description="导入会在当前供应商下创建 HEART 模型并写入 heartRouteKey，由 RightHand → Heart → 腾讯云 TokenHub 转发。仅显示在线可用的文本、生图、生视频和音频路由；3D 与向量模型暂不支持。导入后模型默认免费启用，可在模型列表中再调整价格和状态。"
      />
      {routingEnabled === false && (
        <Alert
          type="warning"
          showIcon
          style={{ marginBottom: 12 }}
          message="Heart 尚未开启显式路由"
          description="可以先把模型配置导入，但实际调用前还需在 Heart 服务设置 MEMORY_GATEWAY_MODEL_ROUTING_ENABLED=true 并重启 Heart。"
        />
      )}
      {failed ? (
        <Alert
          type="error"
          showIcon
          message="读取 Heart 路由失败"
          description={failed}
          action={(
            <Button size="small" icon={<ReloadOutlined />} onClick={() => setReloadToken((value) => value + 1)}>
              重试
            </Button>
          )}
        />
      ) : (
        <>
          <Space style={{ marginBottom: 12 }} wrap>
            <Input
              allowClear
              prefix={<SearchOutlined />}
              placeholder="搜索路由标识、模型名或厂商"
              style={{ width: 300 }}
              value={keyword}
              onChange={(event) => setKeyword(event.target.value)}
            />
            <Select
              value={typeFilter}
              options={TYPE_FILTERS}
              style={{ width: 130 }}
              onChange={setTypeFilter}
            />
            <span style={{ color: '#64748b' }}>
              {loading ? '正在读取 Heart 路由…' : `共 ${usableRoutes.length} 条在线可用路由`}
            </span>
          </Space>
          <Table<HeartRouteView>
            size="small"
            rowKey="routeKey"
            loading={loading}
            columns={columns}
            dataSource={filteredRoutes}
            pagination={{ pageSize: 8, showSizeChanger: false, showTotal: (total) => `共 ${total} 条` }}
            rowSelection={{
              type: 'radio',
              selectedRowKeys: selectedKey ? [selectedKey] : [],
              onChange: (keys) => setSelectedKey(keys[0] == null ? undefined : String(keys[0]))
            }}
            onRow={(route) => ({
              onClick: () => setSelectedKey(route.routeKey),
              style: { cursor: 'pointer' }
            })}
          />
          {selectedRoute && (
            <div style={{ marginTop: 10, color: '#475569' }}>
              将创建 <code>{tokenHubModelCode(selectedRoute.routeKey)}</code>（{TOKENHUB_TYPE_LABELS[selectedType || ''] || selectedType}，路由 <code>{selectedRoute.routeKey}</code>）
            </div>
          )}
        </>
      )}
    </Modal>
  );
}
