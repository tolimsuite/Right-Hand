import React, { useState } from 'react';
import { Alert, Button, Modal, message } from 'antd';
import { ApiOutlined } from '@ant-design/icons';
import { listHeartRoutes } from '@/api/right-hand/aimanage';
import { wasRequestErrorReported } from '@/utils/request';
import { tokenHubModelType } from './tokenhubImport';

interface ConnectivityResult {
  success: boolean;
  title: string;
  lines: string[];
}

/** 只检查 Heart 网关与 TokenHub 路由目录，不发起付费模型调用。 */
export default function TokenHubConnectivityButton() {
  const [checking, setChecking] = useState(false);
  const [result, setResult] = useState<ConnectivityResult>();

  const run = async () => {
    if (checking) return;
    setChecking(true);
    try {
      const response = await listHeartRoutes();
      const catalog = response.data;
      const routes = catalog?.models || [];
      const active = routes.filter((route) => route.status === 'active');
      const usable = active.filter((route) => Boolean(tokenHubModelType(route)));
      const routingEnabled = catalog?.routingEnabled === true;
      const degraded = catalog?.degraded === true;
      const success = routingEnabled && !degraded && usable.length > 0;
      const lines = [
        'Heart 网关：已成功读取 TokenHub 模型注册表',
        `路由目录：共 ${routes.length} 条；在线 ${active.length} 条；可导入的文本/生图/生视频/音频路由 ${usable.length} 条`,
        `显式路由开关（routing_enabled）：${routingEnabled ? '已开启' : '未开启，RightHand 带 route_key 的调用会被 Heart 拒绝'}`
      ];
      if (degraded) {
        lines.push(`Heart 注册表处于降级状态${catalog?.degradationReason ? `：${catalog.degradationReason}` : ''}`);
      }
      setResult({
        success,
        title: success ? 'Heart / TokenHub 路由连通正常' : 'Heart 已返回，但当前 TokenHub 路由配置还不完整',
        lines
      });
    } catch (cause: any) {
      if (!wasRequestErrorReported(cause)) message.error(cause?.message || 'Heart 连通性测试失败');
      setResult({
        success: false,
        title: 'Heart 网关连通失败',
        lines: [cause?.message || '请检查 RightHand 的 Heart 网关配置（right-hand.heart）以及 Heart 服务是否已启动']
      });
    } finally {
      setChecking(false);
    }
  };

  return (
    <>
      <Button icon={<ApiOutlined />} loading={checking} onClick={() => void run()}>
        测试 TokenHub 连通性
      </Button>
      <Modal
        open={Boolean(result)}
        title="TokenHub 连通性测试结果"
        width={600}
        onCancel={() => setResult(undefined)}
        footer={<Button type="primary" onClick={() => setResult(undefined)}>知道了</Button>}
      >
        {result && (
          <Alert
            type={result.success ? 'success' : 'warning'}
            showIcon
            message={result.title}
            description={<ul style={{ margin: 0, paddingLeft: 18 }}>{result.lines.map((line) => <li key={line}>{line}</li>)}</ul>}
          />
        )}
        <div style={{ marginTop: 14, color: '#64748b', lineHeight: 1.8 }}>
          此测试只验证 Heart 网关可访问、TokenHub 路由目录可读取且显式路由开关已开启，不会发起付费模型调用。
          实际 TokenHub Key 与额度需在导入模型后点击模型行的「测试」验证（会真实生成并消耗少量供应商额度）。
        </div>
      </Modal>
    </>
  );
}
