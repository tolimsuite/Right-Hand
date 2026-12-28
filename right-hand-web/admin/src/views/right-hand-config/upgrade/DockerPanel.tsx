import React from 'react';
import { Alert, Button, Card, Col, Descriptions, Row, Space, Spin, Tag, Typography } from 'antd';
import { DockerOutlined, ReloadOutlined } from '@ant-design/icons';
import { DeploymentConfig, UpdaterStatus } from '@/api/right-hand-config/upgrade';

const { Paragraph, Text, Title } = Typography;

interface Props {
  config: DeploymentConfig | null;
  updater?: UpdaterStatus;
  loading: boolean;
  onRefresh: () => Promise<void>;
}

const UPDATER_TAG: Record<string, { color: string; text: string }> = {
  AVAILABLE: { color: 'green', text: '运行正常' },
  NOT_INSTALLED: { color: 'red', text: '未安装' },
  STOPPED: { color: 'orange', text: '已停止' },
  INCOMPATIBLE: { color: 'volcano', text: '版本不兼容' },
  UNKNOWN: { color: 'default', text: '状态异常' }
};

const TASK_STATE_TAG: Record<string, { color: string; text: string }> = {
  RUNNING: { color: 'processing', text: '执行中' },
  SUCCESS: { color: 'success', text: '成功' },
  FAILED: { color: 'error', text: '失败' },
  CANCELLED: { color: 'default', text: '已取消' }
};

const TASK_ACTION_TEXT: Record<string, string> = {
  UPGRADE: '系统升级',
  UPDATER_UPGRADE: '升级器升级',
  ROLLBACK: '版本回退',
  CONFIG_VALIDATE: '配置校验',
  CONFIG_TEST: '配置诊断',
  CONFIG_APPLY: '配置应用',
  CONFIG_ROLLBACK: '配置恢复',
  CERT_INSTALL: '证书安装',
  NGINX_VALIDATE: 'Nginx 配置校验',
  NGINX_APPLY: 'Nginx 配置应用',
  NGINX_ROLLBACK: 'Nginx 配置恢复'
};

const COMPOSE_PROFILE_TEXT: Record<string, string> = {
  mysql: '旧版内置数据库（兼容保留）',
  redis: '内置 Redis',
  mq: '内置 RocketMQ',
  https: 'HTTPS 入口'
};

const splitList = (value?: string): string[] =>
  (value || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);

const Unavailable = () => <Text type="secondary">不可用</Text>;

const serviceManagerTag = (value?: string): React.ReactNode => {
  if (!value) return <Unavailable />;
  if (value === 'docker') return <Tag color="blue">Docker</Tag>;
  if (value === 'systemd') return <Tag>systemd</Tag>;
  return <Tag>{value}</Tag>;
};

export default function DockerPanel({ config, updater, loading, onRefresh }: Props) {
  const deployment = config || updater?.deploymentConfig || null;
  const values = deployment?.values || {};
  const mirrors = splitList(values.DOCKER_MIRRORS);
  const profiles = splitList(values.COMPOSE_PROFILES);
  const isDocker = deployment?.mode === 'docker';
  const updaterMeta = (updater?.status && UPDATER_TAG[updater.status]) || {
    color: 'default',
    text: updater?.status || '未知状态'
  };
  const lastTask = updater?.lastTask;
  const lastTaskState = lastTask?.state ? TASK_STATE_TAG[lastTask.state] : undefined;
  const portItems = [
    { label: '用户', value: values.HTTP_PORT },
    { label: '管理', value: values.ADMIN_PORT },
    { label: '后端', value: values.BACKEND_PORT }
  ].filter((item) => Boolean(item.value));

  const refresh = () => {
    if (loading) return;
    onRefresh().catch(() => undefined);
  };

  return (
    <Space direction="vertical" size={20} style={{ width: '100%' }}>
      <div className="upgrade-page__section-toolbar">
        <Space wrap>
          <DockerOutlined />
          <Title level={4} style={{ margin: 0 }}>
            Docker 部署
          </Title>
          {deployment?.mode && (
            <Tag color={isDocker ? 'blue' : 'default'}>{isDocker ? 'Docker 模式' : deployment.mode}</Tag>
          )}
          {updater && <Tag color={updaterMeta.color}>{updaterMeta.text}</Tag>}
        </Space>
        <Button icon={<ReloadOutlined />} loading={loading} onClick={refresh}>
          重新读取
        </Button>
      </div>

      <Alert
        type="info"
        showIcon
        message="只读部署信息"
        description="当前仅展示升级器上报的部署配置与状态，不提供容器列表、容器启停、容器日志或镜像拉取操作。"
      />

      {!updater && !loading && (
        <Alert
          type="warning"
          showIcon
          message="升级器状态不可用"
          description="未获取到升级器状态，无法判断当前部署模式、镜像源、Compose profiles 与升级能力。"
        />
      )}
      {updater && !updater.ready && (
        <Alert
          type="warning"
          showIcon
          message={`升级器${updaterMeta.text}`}
          description={updater.message || '升级器当前未就绪，部署配置快照可能不可用。'}
        />
      )}
      {updater?.ready && !deployment && !loading && (
        <Alert
          type="warning"
          showIcon
          message="部署配置快照不可用"
          description="升级器已就绪，但未获取到已保存的部署配置。请点击“重新读取”重试；页面不会用默认值补齐未上报的字段。"
        />
      )}
      {deployment && !isDocker && (
        <Alert
          type="info"
          showIcon
          message="当前不是 Docker 部署"
          description={`升级器上报的部署模式为 ${deployment.mode || '未知'}，Docker 专属信息不适用；下方仍展示已上报的只读配置与升级器状态。`}
        />
      )}

      <Spin spinning={loading}>
        <Row gutter={[16, 16]}>
          <Col xs={24} xl={13}>
            <Card
              title={
                <Space>
                  <DockerOutlined />
                  <span>Docker 部署信息</span>
                </Space>
              }
              extra={<Tag>只读快照</Tag>}
            >
              <Descriptions column={1} size="small">
                <Descriptions.Item label="部署模式">
                  {deployment?.mode ? (
                    <Tag color={isDocker ? 'blue' : 'default'}>{isDocker ? 'Docker' : deployment.mode}</Tag>
                  ) : (
                    <Unavailable />
                  )}
                </Descriptions.Item>
                <Descriptions.Item label="Docker 镜像源">
                  {mirrors.length ? (
                    <Space wrap>
                      {mirrors.map((mirror) => (
                        <Tag key={mirror}>{mirror}</Tag>
                      ))}
                    </Space>
                  ) : (
                    <Text type="secondary">不可用（升级器未上报）</Text>
                  )}
                </Descriptions.Item>
                <Descriptions.Item label="Compose profiles">
                  {profiles.length ? (
                    <Space wrap>
                      {profiles.map((profile) => (
                        <Tag key={profile}>
                          {profile}
                          {COMPOSE_PROFILE_TEXT[profile] ? `（${COMPOSE_PROFILE_TEXT[profile]}）` : ''}
                        </Tag>
                      ))}
                    </Space>
                  ) : (
                    <Text type="secondary">不可用（升级器未上报）</Text>
                  )}
                </Descriptions.Item>
                <Descriptions.Item label="数据根目录">
                  {values.DATA_ROOT ? (
                    <Text code copyable>
                      {values.DATA_ROOT}
                    </Text>
                  ) : (
                    <Unavailable />
                  )}
                </Descriptions.Item>
                <Descriptions.Item label="配置真源">
                  {deployment?.configPath ? (
                    <Text code copyable>
                      {deployment.configPath}
                    </Text>
                  ) : (
                    <Unavailable />
                  )}
                </Descriptions.Item>
                <Descriptions.Item label="依赖安装方式">
                  {values.DEPENDENCY_INSTALL_MODE || <Unavailable />}
                </Descriptions.Item>
                <Descriptions.Item label="依赖区域">{values.DEPENDENCY_REGION || <Unavailable />}</Descriptions.Item>
                <Descriptions.Item label="已上报端口">
                  {portItems.length ? (
                    <Space wrap>
                      {portItems.map((item) => (
                        <Tag key={item.label}>
                          {item.label} {item.value}
                        </Tag>
                      ))}
                    </Space>
                  ) : (
                    <Unavailable />
                  )}
                </Descriptions.Item>
              </Descriptions>
              <Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0 }}>
                以上仅展示升级器健康文件与已保存部署配置中的只读快照，不使用默认值补齐缺失字段，也不包含尚未应用的运行配置编辑。
              </Paragraph>
            </Card>
          </Col>
          <Col xs={24} xl={11}>
            <Space direction="vertical" size={16} style={{ width: '100%' }}>
              <Card title="升级器状态">
                <Descriptions column={1} size="small">
                  <Descriptions.Item label="运行状态">
                    {updater ? (
                      <Space wrap>
                        <Tag color={updaterMeta.color}>{updaterMeta.text}</Tag>
                        {updater.status && <Text type="secondary">{updater.status}</Text>}
                      </Space>
                    ) : (
                      <Unavailable />
                    )}
                  </Descriptions.Item>
                  <Descriptions.Item label="升级器版本">
                    {updater?.version ? `v${updater.version}` : <Unavailable />}
                  </Descriptions.Item>
                  <Descriptions.Item label="协议版本">
                    {typeof updater?.protocolVersion === 'number' ? updater.protocolVersion : <Unavailable />}
                  </Descriptions.Item>
                  <Descriptions.Item label="服务管理器">{serviceManagerTag(updater?.serviceManager)}</Descriptions.Item>
                  <Descriptions.Item label="就绪状态">
                    {updater ? (
                      <Tag color={updater.ready ? 'green' : 'orange'}>{updater.ready ? '已就绪' : '未就绪'}</Tag>
                    ) : (
                      <Unavailable />
                    )}
                  </Descriptions.Item>
                  <Descriptions.Item label="说明">{updater?.message || <Unavailable />}</Descriptions.Item>
                </Descriptions>
              </Card>
              <Card size="small" title="最近任务">
                {lastTask ? (
                  <Descriptions column={1} size="small">
                    <Descriptions.Item label="动作">
                      {(lastTask.action && TASK_ACTION_TEXT[lastTask.action]) || lastTask.action || <Unavailable />}
                    </Descriptions.Item>
                    <Descriptions.Item label="状态">
                      {lastTask.state ? (
                        <Tag color={lastTaskState?.color}>{lastTaskState?.text || lastTask.state}</Tag>
                      ) : (
                        <Unavailable />
                      )}
                    </Descriptions.Item>
                    <Descriptions.Item label="进度">
                      {typeof lastTask.progress === 'number' ? `${lastTask.progress}%` : <Unavailable />}
                    </Descriptions.Item>
                    {lastTask.message && <Descriptions.Item label="说明">{lastTask.message}</Descriptions.Item>}
                    {lastTask.updatedAt && <Descriptions.Item label="更新时间">{lastTask.updatedAt}</Descriptions.Item>}
                  </Descriptions>
                ) : (
                  <Text type="secondary">升级器没有上报最近任务记录。</Text>
                )}
              </Card>
            </Space>
          </Col>
        </Row>
      </Spin>
    </Space>
  );
}
