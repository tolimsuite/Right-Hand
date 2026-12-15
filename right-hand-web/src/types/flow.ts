import type {
  StudioFlowEntityType,
  StudioFlowStep,
  StudioNodeKind,
} from './studio';

export interface FlowStepDefinition {
  id: StudioFlowStep;
  label: string;
  description: string;
  entityType: StudioFlowEntityType;
  nodeKind: StudioNodeKind;
}
