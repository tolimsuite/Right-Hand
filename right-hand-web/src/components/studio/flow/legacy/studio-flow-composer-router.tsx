import { Empty } from 'antd';
import type { FlowStep as StudioFlowStep } from "@/types";
import { StudioFlowStepComposer } from './studio-flow-step-composer';
import { useStudioFlowRuntime } from './studio-flow-runtime-provider';

export interface StudioFlowComposerRouterProps {
  stepId?: StudioFlowStep;
}

export function StudioFlowComposerRouter({
  stepId,
}: StudioFlowComposerRouterProps) {
  const { activeStep } = useStudioFlowRuntime();
  const resolvedStepId = stepId ?? activeStep?.definition.id;

  if (!resolvedStepId) {
    return (
      <Empty
        image={Empty.PRESENTED_IMAGE_SIMPLE}
        description="请从流程面板选择一个步骤。"
      />
    );
  }

  return <StudioFlowStepComposer stepId={resolvedStepId} />;
}
