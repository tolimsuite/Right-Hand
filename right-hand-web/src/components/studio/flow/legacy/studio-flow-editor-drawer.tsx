import {
  Drawer,
  Flex,
  Tag,
  Typography,
  theme as antdTheme,
} from 'antd';
import { ThemeProvider } from '@/styles/antd-style';
import { StudioFlowComposerRouter } from './studio-flow-composer-router';
import { useStudioFlowRuntime } from './studio-flow-runtime-provider';

export interface StudioFlowEditorDrawerProps {
  width?: number | string;
}

function FlowEditorDrawer({ width }: Required<StudioFlowEditorDrawerProps>) {
  const { token } = antdTheme.useToken();
  const { activeStep, isEditorOpen, closeStepEditor } =
    useStudioFlowRuntime();

  return (
    <Drawer
      open={isEditorOpen}
      onClose={closeStepEditor}
      title={
        <Flex align="center" gap={token.marginXS}>
          <Typography.Text strong>步骤编辑</Typography.Text>
          <Tag variant="filled">本地</Tag>
        </Flex>
      }
      size={width}
      placement="right"
      keyboard
      maskClosable
      destroyOnHidden
      styles={{
        section: { background: token.colorBgElevated },
        header: { borderBottom: `1px solid ${token.colorBorderSecondary}` },
        body: { padding: token.padding },
      }}
    >
      {activeStep ? (
        <StudioFlowComposerRouter stepId={activeStep.definition.id} />
      ) : (
        <StudioFlowComposerRouter />
      )}
    </Drawer>
  );
}

export function StudioFlowEditorDrawer({
  width = 560,
}: StudioFlowEditorDrawerProps) {
  return (
    <ThemeProvider appearance="dark">
      <FlowEditorDrawer width={width} />
    </ThemeProvider>
  );
}
