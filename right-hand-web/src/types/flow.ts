import type {FlowEntityType as StudioFlowEntityType, FlowStep as StudioFlowStep, NodeKind as StudioNodeKind,} from './';

export interface FlowStepDefinition {
    id: StudioFlowStep;
    label: string;
    description: string;
    entityType: StudioFlowEntityType;
    nodeKind: StudioNodeKind;
}
