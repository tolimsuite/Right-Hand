import {useTranslation} from '@/locales'
import {Button, Flex, Progress, theme as antdTheme, Typography,} from 'antd';
import {ThemeProvider} from '@/styles/antd-style';
import {CheckOutlined, CloseOutlined, PlayCircleOutlined, ReloadOutlined,} from '@ant-design/icons';
import type {NodeStatus as StudioNodeStatus} from "@/types";
import {useStudioFlowRuntime} from './studio-flow-runtime-provider';

function FlowPipelinePanel() {
    const translate = useTranslation()
    const {token} = antdTheme.useToken();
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
            <Button type="primary" icon={<PlayCircleOutlined/>} onClick={openUi}>
                {translate('components.studio.flow.legacy.studio.flow.pipeline.panel.c239fa6b')}</Button>
        );
    }

    const statusStyles: Record<
        StudioNodeStatus,
        { label: string; color: string; background: string }
    > = {
        empty: {
            label: translate('components.studio.flow.legacy.studio.flow.pipeline.panel.43e7ad54'),
            color: token.colorTextSecondary,
            background: token.colorFillSecondary,
        },
        queued: {
            label: translate('components.studio.flow.legacy.studio.flow.pipeline.panel.0eddabe7'),
            color: token.colorWarningText,
            background: token.colorWarningBg,
        },
        generating: {
            label: translate('components.studio.flow.legacy.studio.flow.pipeline.panel.11f883ff'),
            color: token.colorPrimaryText,
            background: token.colorPrimaryBg,
        },
        success: {
            label: translate('components.studio.flow.legacy.studio.flow.pipeline.panel.5e7b376a'),
            color: token.colorSuccessText,
            background: token.colorSuccessBg,
        },
        failed: {
            label: translate('components.studio.flow.legacy.studio.flow.pipeline.panel.eb208cd0'),
            color: token.colorErrorText,
            background: token.colorErrorBg,
        },
    };

    return (
        <section
            aria-label={translate('components.studio.flow.legacy.studio.flow.pipeline.panel.a55aa1be')}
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
                    <Typography.Title level={4} style={{margin: 0}}>
                        {translate('components.studio.flow.legacy.studio.flow.pipeline.panel.9d5dce42')}</Typography.Title>
                    <Typography.Text type="secondary">
                        {translate('components.studio.flow.legacy.studio.flow.pipeline.panel.c2649cfe')}</Typography.Text>
                </div>
                <Flex gap={token.marginXS} wrap>
                    <Button
                        size="small"
                        icon={<ReloadOutlined/>}
                        onClick={resetUi}
                    >
                        {translate('components.studio.flow.legacy.studio.flow.pipeline.panel.58007c57')}</Button>
                    <Button
                        size="small"
                        icon={<CloseOutlined/>}
                        onClick={closeUi}
                    >
                        {translate('components.studio.flow.legacy.studio.flow.pipeline.panel.5d549bfd')}</Button>
                </Flex>
            </Flex>

            <div aria-live="polite">
                <Flex align="center" justify="space-between">
                    <Typography.Text>
                        {translate('components.studio.flow.legacy.studio.flow.pipeline.panel.4c0c8232', {
                            p0: (completedCount) ?? '',
                            p1: (steps.length) ?? ''
                        })}</Typography.Text>
                    <Typography.Text type="secondary">
                        {progressPercent}%
                    </Typography.Text>
                </Flex>
                <Progress
                    percent={progressPercent}
                    showInfo={false}
                    aria-label={translate('components.studio.flow.legacy.studio.flow.pipeline.panel.802354f8', {p0: (progressPercent) ?? ''})}
                />
            </div>

            {!hasFlowGraph ? (
                <Button type="primary" icon={<PlayCircleOutlined/>} onClick={openUi}>
                    {translate('components.studio.flow.legacy.studio.flow.pipeline.panel.6c04600b')}</Button>
            ) : null}

            <ol
                aria-label={translate('components.studio.flow.legacy.studio.flow.pipeline.panel.0f86ad37')}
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
                                    aria-label={translate('components.studio.flow.legacy.studio.flow.pipeline.panel.d350b641', {p0: (step.definition.label) ?? ''})}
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
                                            style={{fontSize: token.fontSizeSM}}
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
                  {unavailable ? translate('components.studio.flow.legacy.studio.flow.pipeline.panel.1d1974b6') : presentation.label}
                </span>

                                <Button
                                    size="small"
                                    icon={<CheckOutlined/>}
                                    disabled={unavailable || step.status === 'success'}
                                    aria-label={translate('components.studio.flow.legacy.studio.flow.pipeline.panel.59f0a141', {p0: (step.definition.label) ?? ''})}
                                    onClick={() => completeStep(step.definition.id)}
                                >
                                    {translate('components.studio.flow.legacy.studio.flow.pipeline.panel.cf3ab6ef')}</Button>
                            </Flex>
                        </li>
                    );
                })}
            </ol>
        </section>
    );
}

export function StudioFlowPipelinePanel() {
    useTranslation()
    return (
        <ThemeProvider appearance="dark">
            <FlowPipelinePanel/>
        </ThemeProvider>
    );
}
