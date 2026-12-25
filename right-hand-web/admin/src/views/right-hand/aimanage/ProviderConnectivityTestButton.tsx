import React, { useState } from 'react';
import { ApiOutlined } from '@ant-design/icons';
import { Alert, Button, List, Modal, Spin, Tag, Tooltip, message } from 'antd';
import type { ProviderModelVerification, ProviderModelVerificationItem } from '@/api/right-hand/providerConnectivity';
import { verifyProviderModels } from '@/api/right-hand/providerConnectivity';

interface Props { providerId: number; providerName?: string; }

const STATE_TEXT: Record<string, { color: string; label: string }> = {
  VERIFIED: { color: 'success', label: '已验证' },
  FAILED: { color: 'error', label: '失败' },
  CONFIRMATION_REQUIRED: { color: 'warning', label: '待单项确认（未验证）' },
};

function stateDisplay(item: ProviderModelVerificationItem) {
  return STATE_TEXT[item.state] ?? { color: 'default', label: item.state || '未知' };
}

/** Provider-level real upstream model verification. */
export default function ProviderConnectivityTestButton({ providerId, providerName }: Props) {
  const [loading, setLoading] = useState(false);
  const [open, setOpen] = useState(false);
  const [result, setResult] = useState<ProviderModelVerification | null>(null);
  const [error, setError] = useState('');

  const run = () => {
    if (loading) return;
    Modal.confirm({
      title: '验证上游模型',
      content: <div>将使用该供应商保存的凭据，对其下已启用的文本、图片、视频、音频模型逐个检查：文本模型发送一次最小真实请求，可能消耗供应商额度；HEART 图片、视频、音频模型会产生实际用量，本操作不会批量执行，它们会标记为「待单项验证」，请到模型列表逐个点击「测试」。非 HEART 媒体模型仍按原流程仅校验或报价。是否继续？</div>,
      okText: '开始验证',
      cancelText: '取消',
      onOk: async () => {
        setLoading(true);
        setResult(null);
        setError('');
        setOpen(true);
        try {
          const response: any = await verifyProviderModels(providerId);
          setResult(response?.data ?? response);
        } catch (cause: any) {
          setError(cause?.message || '验证上游模型失败');
        } finally {
          setLoading(false);
        }
      },
    });
  };

  const allVerified = Boolean(result && result.total > 0 && result.verified === result.total
    && result.failed === 0 && result.confirmationRequired === 0);

  return (<>
    <Tooltip title="真实调用或校验该供应商下已启用模型，可能消耗供应商额度">
      <Button size="small" icon={<ApiOutlined />} loading={loading} onClick={() => void run()}>
        验证上游模型
      </Button>
    </Tooltip>
    <Modal open={open} title={`上游模型验证${providerName ? ' · ' + providerName : ''}`} footer={null}
      width={760} destroyOnHidden onCancel={() => { if (!loading) setOpen(false); }} maskClosable={!loading}>
      {loading && <div style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '24px 0' }}>
        <Spin /> 正在向上游验证已启用模型，请稍候…</div>}
      {!loading && error && <Alert type="error" showIcon message="验证未完成" description={error} />}
      {!loading && !error && result && <>
        <Alert type={allVerified ? 'success' : 'warning'} showIcon
          message={allVerified ? '全部已启用模型验证通过' : '验证完成，但并非所有模型已验证通过'}
          description={`可验证模型 ${result.total} 个：已验证 ${result.verified}，失败 ${result.failed}，待单项确认 ${result.confirmationRequired}。耗时 ${result.elapsedMs ?? 0} ms。`} />
        <List style={{ marginTop: 16 }} dataSource={result.models || []}
          renderItem={(item) => {
            const display = stateDisplay(item);
            return <List.Item>
              <div style={{ width: '100%' }}>
                <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 8 }}>
                  <strong>{item.modelName || item.modelCode || item.modelId}</strong>
                  {item.modelType && <Tag>{item.modelType}</Tag>}
                  {item.modelCode && item.modelCode !== item.modelName && <span style={{ color: '#64748b' }}>{item.modelCode}</span>}
                  <Tag color={display.color}>{display.label}</Tag>
                  {item.elapsedMs != null && <span style={{ color: '#64748b', fontSize: 12 }}>{item.elapsedMs} ms</span>}
                </div>
                {item.message && <div style={{ marginTop: 4, whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{item.message}</div>}
                {item.state === 'CONFIRMATION_REQUIRED' && <div style={{ marginTop: 4, color: '#64748b' }}>未执行生成；请到模型列表对该模型点击「测试」逐项验证，按实际提示确认可能产生的供应商额度消耗。</div>}
              </div>
            </List.Item>;
          }} />
      </>}
    </Modal>
  </>);
}
