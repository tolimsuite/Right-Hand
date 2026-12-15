import {
  Button,
  Flex,
  Progress,
  Typography,
  theme as antdTheme,
} from 'antd';
import { ThemeProvider } from '@/styles/antd-style';
import {
  CheckOutlined,
  CloseOutlined,
  PlayCircleOutlined,
  ReloadOutlined,
} from '@ant-design/icons';
import type { NodeStatus as StudioNodeStatus } from "@/types";
import { useStudioFlowRuntime } from './studio-flow-runtime-provider';

function FlowPipelinePanel() {
  const { token } = antdTheme.useToken();
  const {
    steps,
    activeStep,
    completedCount,
    progressPercent,
    hasFlowGraph,
    isUiOpen,
    openUi,
    closeUi,
    resetUi,
    openStep,
    completeStep,
  } = useStudioFlowRuntime();

  if (!isUiOpen) {
    return (
      <Button type="primary" icon={<PlayCircleOutlined />} onClick={openUi}>
        打开流程编排
      </Button>
    );
  }

  const statusStyles: Record<
    StudioNodeStatus,
    { label: string; color: string; background: string }
  > = {
    empty: {
      label: '未开始',
      color: token.colorTextSecondary,
      background: token.colorFillSecondary,
    },
    queued: {
      label: '排队中',
      color: token.colorWarningText,
      background: token.colorWarningBg,
    },
    generating: {
      label: '生成中',
      color: token.colorPrimaryText,
      background: token.colorPrimaryBg,
    },
    success: {
      label: '已完成',
      color: token.colorSuccessText,
      background: token.colorSuccessBg,
    },
    failed: {
      label: '失败',
      color: token.colorErrorText,
      background: token.colorErrorBg,
    },
  };

  return (
    <section
      aria-label="流程编排"
      style={{
        display: 'flex',
        flexDirection: 'column',
        gap: token.margin,
        padding: token.padding,
        color: token.colorText,
        background: token.colorBgContainer,
        border: `1px solid ${token.colorBorderSecondary}`,
        borderRadius: token.borderRadiusLG,
      }}
    >
      <Flex align="flex-start" justify="space-between" gap={token.marginSM}>
        <div>
          <Typography.Title level={4} style={{ margin: 0 }}>
            七步流程
          </Typography.Title>
          <Typography.Text type="secondary">
            从画布节点状态派生，不维护第二份流程事实
          </Typography.Text>
        </div>
        <Flex gap={token.marginXS} wrap>
          <Button
            size="small"
            icon={<ReloadOutlined />}
            onClick={resetUi}
          >
            重置视图
          </Button>
          <Button
            size="small"
            icon={<CloseOutlined />}
            onClick={closeUi}
          >
            关闭
          </Button>
        </Flex>
      </Flex>

      <div aria-live="polite">
        <Flex align="center" justify="space-between">
          <Typography.Text>
            已完成 {completedCount} / {steps.length}
          </Typography.Text>
          <Typography.Text type="secondary">
            {progressPercent}%
          </Typography.Text>
        </Flex>
        <Progress
          percent={progressPercent}
          showInfo={false}
          aria-label={`流程进度 ${progressPercent}%`}
        />
      </div>

      {!hasFlowGraph ? (
        <Button type="primary" icon={<PlayCircleOutlined />} onClick={openUi}>
          准备流程画布
        </Button>
      ) : null}

      <ol
        aria-label="流程步骤"
        style={{
          display: 'flex',
          flexDirection: 'column',
          gap: token.marginXS,
          padding: 0,
          margin: 0,
          listStyle: 'none',
        }}
      >
        {steps.map((step, index) => {
          const presentation = statusStyles[step.status];
          const unavailable = hasFlowGraph && !step.nodeId;
          const isActive = activeStep?.definition.id === step.definition.id;

          return (
            <li key={step.definition.id}>
              <Flex
                align="center"
                gap={token.marginXS}
                style={{
                  padding: token.paddingXS,
                  background: isActive
                    ? token.colorPrimaryBg
                    : token.colorFillQuaternary,
                  border: `1px solid ${
                    isActive
                      ? token.colorPrimaryBorder
                      : token.colorBorderSecondary
                  }`,
                  borderRadius: token.borderRadius,
                }}
              >
                <Button
                  type="text"
                  disabled={unavailable}
                  aria-current={isActive ? 'step' : undefined}
                  aria-label={`打开步骤：${step.definition.label}`}
                  onClick={() => openStep(step.definition.id)}
                  style={{
                    flex: 1,
                    minWidth: 0,
                    height: 'auto',
                    padding: token.paddingXXS,
                    textAlign: 'left',
                    whiteSpace: 'normal',
                  }}
                >
                  <Flex vertical gap={token.marginXXS}>
                    <Typography.Text strong>
                      {index + 1}. {step.definition.label}
                    </Typography.Text>
                    <Typography.Text
                      type="secondary"
                      style={{ fontSize: token.fontSizeSM }}
                    >
                      {step.definition.description}
                    </Typography.Text>
                  </Flex>
                </Button>

                <span
                  style={{
                    flex: '0 0 auto',
                    padding: `${token.paddingXXS}px ${token.paddingXS}px`,
                    color: presentation.color,
                    background: presentation.background,
                    borderRadius: token.borderRadiusSM,
                    fontSize: token.fontSizeSM,
                  }}
                >
                  {unavailable ? '节点缺失' : presentation.label}
                </span>

                <Button
                  size="small"
                  icon={<CheckOutlined />}
                  disabled={unavailable || step.status === 'success'}
                  aria-label={`标记${step.definition.label}为已完成`}
                  onClick={() => completeStep(step.definition.id)}
                >
                  完成
                </Button>
              </Flex>
            </li>
          );
        })}
      </ol>
    </section>
  );
}

export function StudioFlowPipelinePanel() {
  return (
    <ThemeProvider appearance="dark">
      <FlowPipelinePanel />
    </ThemeProvider>
  );
}
