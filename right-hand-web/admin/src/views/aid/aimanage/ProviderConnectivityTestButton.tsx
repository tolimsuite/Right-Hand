import React, { useState } from 'react';
import { ApiOutlined } from '@ant-design/icons';
import { Button, Tooltip, message } from 'antd';
import TestResultModal from '@/components/TestResultModal';
import type { ConfigTestResult } from '@/api/system/configTest';
import { testProviderConnectivity } from '@/api/aid/providerConnectivity';

interface Props { providerId: number; providerName?: string; }

/** Provider-level, read-only gateway connectivity check. */
export default function ProviderConnectivityTestButton({ providerId, providerName }: Props) {
  const [loading, setLoading] = useState(false);
  const [open, setOpen] = useState(false);
  const [result, setResult] = useState<ConfigTestResult | null>(null);

  const run = async () => {
    if (loading) return;
    setLoading(true);
    try {
      const response: any = await testProviderConnectivity(providerId);
      setResult(response?.data ?? response);
      setOpen(true);
    } catch (error: any) {
      message.error(error?.message || '供应商连通性测试失败');
    } finally {
      setLoading(false);
    }
  };

  return (<>
    <Tooltip title="只做网关只读探活，不发起模型生成、不消耗额度">
      <Button size="small" icon={<ApiOutlined />} loading={loading} onClick={() => void run()}>
        测试连通性
      </Button>
    </Tooltip>
    <TestResultModal open={open} result={result} onClose={() => setOpen(false)} />
  </>);
}