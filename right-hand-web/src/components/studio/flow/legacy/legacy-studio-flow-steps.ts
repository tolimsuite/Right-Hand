import type {FlowStepDefinition} from '@/types/flow';

export type LegacyStudioFlowStepDefinition = Omit<FlowStepDefinition, 'label' | 'description'> & {
    labelKey: string;
    descriptionKey: string;
};

export const LEGACY_STUDIO_FLOW_STEPS: readonly LegacyStudioFlowStepDefinition[] = [
    {
        id: 'global-setting',
        labelKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.047e1585',
        descriptionKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.4ca565be',
        entityType: 'project',
        nodeKind: 'text',
    },
    {
        id: 'story-script',
        labelKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.b409003e',
        descriptionKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.2bb3a704',
        entityType: 'story_script',
        nodeKind: 'text',
    },
    {
        id: 'scene-character',
        labelKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.0e2bbd15',
        descriptionKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.35ba298d',
        entityType: 'rps_asset',
        nodeKind: 'image',
    },
    {
        id: 'storyboard-script',
        labelKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.e84170b9',
        descriptionKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.4b7fd2c6',
        entityType: 'storyboard',
        nodeKind: 'text',
    },
    {
        id: 'storyboard-video',
        labelKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.201273e6',
        descriptionKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.c06b191a',
        entityType: 'storyboard_video',
        nodeKind: 'video',
    },
    {
        id: 'dubbing',
        labelKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.aa6bb0fb',
        descriptionKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.36526591',
        entityType: 'dubbing',
        nodeKind: 'voice',
    },
    {
        id: 'preview',
        labelKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.64c459c4',
        descriptionKey: 'components.studio.flow.legacy.legacy.studio.flow.steps.25a51a39',
        entityType: 'preview',
        nodeKind: 'video',
    },
] as const;
