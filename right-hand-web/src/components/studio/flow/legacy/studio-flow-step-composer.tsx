import {useTranslation} from '@/locales'
import {Button, Empty, Flex, Form, Input, Select, theme as antdTheme, Typography,} from 'antd';
import {SaveOutlined} from '@ant-design/icons';
import {useEffect, useState} from 'react';
import {useUiStore as useStudioUiStore} from "@/stores/canvas/ui";
import type {FlowStep as StudioFlowStep, NodeStatus as StudioNodeStatus,} from "@/types";
import {useStudioFlowRuntime} from './studio-flow-runtime-provider';

interface ComposerValues {
    prompt: string;
    documentContent: string;
    status: StudioNodeStatus;
}

const STATUS_OPTION_KEYS: Array<{
    value: StudioNodeStatus;
    labelKey: string;
}> = [
    {value: 'empty', labelKey: 'components.studio.flow.legacy.studio.flow.step.composer.43e7ad54'},
    {value: 'queued', labelKey: 'components.studio.flow.legacy.studio.flow.step.composer.0eddabe7'},
    {value: 'generating', labelKey: 'components.studio.flow.legacy.studio.flow.step.composer.11f883ff'},
    {value: 'success', labelKey: 'components.studio.flow.legacy.studio.flow.step.composer.5e7b376a'},
    {value: 'failed', labelKey: 'components.studio.flow.legacy.studio.flow.step.composer.eb208cd0'},
];

export interface StudioFlowStepComposerProps {
    stepId: StudioFlowStep;
}

export function StudioFlowStepComposer({
                                           stepId,
                                       }: StudioFlowStepComposerProps) {
    const translate = useTranslation()
    const {token} = antdTheme.useToken();
    const [form] = Form.useForm<ComposerValues>();
    const [saved, setSaved] = useState(false);
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData);
    const {steps, openUi} = useStudioFlowRuntime();
    const statusOptions = STATUS_OPTION_KEYS.map((option) => ({
        value: option.value,
        label: translate(option.labelKey),
    }));
    const step = steps.find((item) => item.definition.id === stepId);
    const nodeId = step?.nodeId ?? null;
    const prompt = step?.prompt ?? '';
    const documentContent = step?.documentContent ?? '';
    const status = step?.status ?? 'empty';

    useEffect(() => {
        if (!nodeId) return;
        form.setFieldsValue({prompt, documentContent, status});
    }, [documentContent, form, nodeId, prompt, status]);

    useEffect(() => {
        setSaved(false);
    }, [nodeId]);

    if (!step || !nodeId) {
        return (
            <Empty
                image={Empty.PRESENTED_IMAGE_SIMPLE}
                description={translate('components.studio.flow.legacy.studio.flow.step.composer.b58e33dd')}
            >
                <Button type="primary" onClick={openUi}>
                    {translate('components.studio.flow.legacy.studio.flow.step.composer.6c04600b')}</Button>
            </Empty>
        );
    }

    return (
        <section
            aria-label={translate('components.studio.flow.legacy.studio.flow.step.composer.9dbabf43', {p0: (step.definition.label) ?? ''})}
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
                <Typography.Title level={4} style={{margin: 0}}>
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
                    label={translate('components.studio.flow.legacy.studio.flow.step.composer.cf98209c')}
                    rules={[{
                        required: true,
                        message: translate('components.studio.flow.legacy.studio.flow.step.composer.91299064')
                    }]}
                >
                    <Input.TextArea
                        rows={4}
                        autoSize={{minRows: 4, maxRows: 10}}
                        placeholder={translate('components.studio.flow.legacy.studio.flow.step.composer.f19e035c')}
                    />
                </Form.Item>

                <Form.Item name="documentContent"
                           label={translate('components.studio.flow.legacy.studio.flow.step.composer.78a7c0d7')}>
                    <Input.TextArea
                        rows={8}
                        autoSize={{minRows: 8, maxRows: 18}}
                        placeholder={translate('components.studio.flow.legacy.studio.flow.step.composer.f1a5ce2c')}
                    />
                </Form.Item>

                <Form.Item
                    name="status"
                    label={translate('components.studio.flow.legacy.studio.flow.step.composer.eded7668')}
                    rules={[{
                        required: true,
                        message: translate('components.studio.flow.legacy.studio.flow.step.composer.80dbf526')
                    }]}
                >
                    <Select options={statusOptions}
                            aria-label={translate('components.studio.flow.legacy.studio.flow.step.composer.859569d8')}/>
                </Form.Item>

                <Flex align="center" justify="space-between" gap={token.marginSM}>
                    <Typography.Text
                        type={saved ? 'success' : 'secondary'}
                        role="status"
                    >
                        {saved ? translate('components.studio.flow.legacy.studio.flow.step.composer.7b474b5f') : translate('components.studio.flow.legacy.studio.flow.step.composer.a8718438')}
                    </Typography.Text>
                    <Button type="primary" htmlType="submit" icon={<SaveOutlined/>}>
                        {translate('components.studio.flow.legacy.studio.flow.step.composer.7767166f')}</Button>
                </Flex>
            </Form>
        </section>
    );
}
