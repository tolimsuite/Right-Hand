import {useTranslation} from '@/locales'
import {Empty} from 'antd';
import type {FlowStep as StudioFlowStep} from "@/types";
import {StudioFlowStepComposer} from './studio-flow-step-composer';
import {useStudioFlowRuntime} from './studio-flow-runtime-provider';

export interface StudioFlowComposerRouterProps {
    stepId?: StudioFlowStep;
}

export function StudioFlowComposerRouter({
                                             stepId,
                                         }: StudioFlowComposerRouterProps) {
    const translate = useTranslation()
    const {activeStep} = useStudioFlowRuntime();
    const resolvedStepId = stepId ?? activeStep?.definition.id;

    if (!resolvedStepId) {
        return (
            <Empty
                image={Empty.PRESENTED_IMAGE_SIMPLE}
                description={translate('components.studio.flow.legacy.studio.flow.composer.router.3e521e6d')}
            />
        );
    }

    return <StudioFlowStepComposer stepId={resolvedStepId}/>;
}
