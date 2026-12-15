import {
  Button,
  Empty,
  Flex,
  Form,
  Input,
  Select,
  Typography,
  theme as antdTheme,
} from 'antd';
import { SaveOutlined } from '@ant-design/icons';
import { useEffect, useState } from 'react';
import { useUiStore as useStudioUiStore } from "@/stores/canvas/ui";
import type {
  FlowStep as StudioFlowStep,
  NodeStatus as StudioNodeStatus,
} from "@/types";
import { useStudioFlowRuntime } from './studio-flow-runtime-provider';

interface ComposerValues {
  prompt: string;
  documentContent: string;
  status: StudioNodeStatus;
}

const STATUS_OPTIONS: Array<{
  value: StudioNodeStatus;
  label: string;
}> = [
  { value: 'empty', label: '未开始' },
  { value: 'queued', label: '排队中' },
  { value: 'generating', label: '生成中' },
  { value: 'success', label: '已完成' },
  { value: 'failed', label: '失败' },
];

export interface StudioFlowStepComposerProps {
  stepId: StudioFlowStep;
}

export function StudioFlowStepComposer({
  stepId,
}: StudioFlowStepComposerProps) {
  const { token } = antdTheme.useToken();
  const [form] = Form.useForm<ComposerValues>();
  const [saved, setSaved] = useState(false);
  const updateNodeData = useStudioUiStore((state) => state.updateNodeData);
  const { steps, openUi } = useStudioFlowRuntime();
  const step = steps.find((item) => item.definition.id === stepId);
  const nodeId = step?.nodeId ?? null;
  const prompt = step?.prompt ?? '';
  const documentContent = step?.documentContent ?? '';
  const status = step?.status ?? 'empty';

  useEffect(() => {
    if (!nodeId) return;
    form.setFieldsValue({ prompt, documentContent, status });
  }, [documentContent, form, nodeId, prompt, status]);

  useEffect(() => {
    setSaved(false);
  }, [nodeId]);

  if (!step || !nodeId) {
    return (
      <Empty
        image={Empty.PRESENTED_IMAGE_SIMPLE}
        description="请先从流程面板打开一个可用步骤。"
      >
        <Button type="primary" onClick={openUi}>
          准备流程画布
        </Button>
      </Empty>
    );
  }

  return (
    <section
      aria-label={`编辑步骤：${step.definition.label}`}
      style={{
        display: 'flex',
        flexDirection: 'column',
        gap: token.margin,
        padding: token.padding,
        color: token.colorText,
        background: token.colorBgContainer,
        borderRadius: token.borderRadiusLG,
      }}
    >
      <div>
        <Typography.Title level={4} style={{ margin: 0 }}>
          {step.definition.label}
        </Typography.Title>
        <Typography.Text type="secondary">
          {step.definition.description}
        </Typography.Text>
      </div>

      <Form<ComposerValues>
        form={form}
        layout="vertical"
        onValuesChange={() => setSaved(false)}
        onFinish={(values) => {
          updateNodeData(nodeId, {
            prompt: values.prompt.trim(),
            documentContent: (values.documentContent ?? '').trim(),
            status: values.status,
          });
          setSaved(true);
        }}
      >
        <Form.Item
          name="prompt"
          label="提示词"
          rules={[{ required: true, message: '请输入步骤提示词。' }]}
        >
          <Input.TextArea
            rows={4}
            autoSize={{ minRows: 4, maxRows: 10 }}
            placeholder="描述这一步的目标、约束与期望结果"
          />
        </Form.Item>

        <Form.Item name="documentContent" label="文档内容">
          <Input.TextArea
            rows={8}
            autoSize={{ minRows: 8, maxRows: 18 }}
            placeholder="记录剧本、分镜、提示或步骤产物"
          />
        </Form.Item>

        <Form.Item
          name="status"
          label="状态"
          rules={[{ required: true, message: '请选择步骤状态。' }]}
        >
          <Select options={STATUS_OPTIONS} aria-label="步骤状态" />
        </Form.Item>

        <Flex align="center" justify="space-between" gap={token.marginSM}>
          <Typography.Text
            type={saved ? 'success' : 'secondary'}
            role="status"
          >
            {saved ? '已保存到本地画布。' : '修改仅保存在本地。'}
          </Typography.Text>
          <Button type="primary" htmlType="submit" icon={<SaveOutlined />}>
            保存步骤
          </Button>
        </Flex>
      </Form>
    </section>
  );
}
