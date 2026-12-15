import {useTranslation} from '@/locales'
import {Drawer, Flex, Tag, theme as antdTheme, Typography,} from 'antd';
import {ThemeProvider} from '@/styles/antd-style';
import {StudioFlowComposerRouter} from './studio-flow-composer-router';
import {useStudioFlowRuntime} from './studio-flow-runtime-provider';

export interface StudioFlowEditorDrawerProps {
    width?: number | string;
}

function FlowEditorDrawer({width}: Required<StudioFlowEditorDrawerProps>) {
    const translate = useTranslation()
    const {token} = antdTheme.useToken();
    const {activeStep, isEditorOpen, closeStepEditor} =
        useStudioFlowRuntime();

    return (
        <Drawer
            open={isEditorOpen}
            onClose={closeStepEditor}
            title={
                <Flex align="center" gap={token.marginXS}>
                    <Typography.Text
                        strong>{translate('components.studio.flow.legacy.studio.flow.editor.drawer.c7df3013')}</Typography.Text>
                    <Tag
                        variant="filled">{translate('components.studio.flow.legacy.studio.flow.editor.drawer.85f74785')}</Tag>
                </Flex>
            }
            size={width}
            placement="right"
            keyboard
            maskClosable
            destroyOnHidden
            styles={{
                section: {background: token.colorBgElevated},
                header: {borderBottom: `1px solid ${token.colorBorderSecondary}`},
                body: {padding: token.padding},
            }}
        >
            {activeStep ? (
                <StudioFlowComposerRouter stepId={activeStep.definition.id}/>
            ) : (
                <StudioFlowComposerRouter/>
            )}
        </Drawer>
    );
}

export function StudioFlowEditorDrawer({
                                           width = 560,
                                       }: StudioFlowEditorDrawerProps) {
    useTranslation()
    return (
        <ThemeProvider appearance="dark">
            <FlowEditorDrawer width={width}/>
        </ThemeProvider>
    );
}
