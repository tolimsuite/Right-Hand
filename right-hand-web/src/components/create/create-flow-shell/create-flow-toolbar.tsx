'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, lazy, type ReactNode, type RefObject, Suspense} from 'react'
import {Button, Dropdown, Input, Tooltip} from 'antd'
import {ArrowRightOutlined, LeftOutlined, SaveOutlined, SettingOutlined} from '@ant-design/icons'
import {useCreationStore} from '@/stores/canvas/creation'
import type {BillingQuoteRequest, UserTaskRow} from '@/types/business-api'
import {PublicProjectReadonlyBadge} from '../project-preview/public-project-readonly-badge'

const GlobalGenerateTaskPopover = lazy(() =>
    import('@/components/steps/global-generate-task-popover').then((m) => ({
        default: m.GlobalGenerateTaskPopover
    }))
)

export interface CreateFlowToolbarProps {
    readOnly?: boolean
    isSeriesScriptUpload: boolean
    isSeriesEpisodeList: boolean
    titleMeasureRef: RefObject<HTMLElement | null>
    titleMeasureText: string
    titleInputWrapStyle: CSSProperties
    syncTitleInputWidth: () => void
    onSeriesWorkTitleBlur: () => void
    goBack: () => void
    seriesEpisodeCountLabel: string
    seriesProjectConfigChecking: boolean
    onSeriesProjectConfigClick: () => void
    activeProjectId: number | null
    stepNavigation?: ReactNode
    onGlobalTaskStop: (task: UserTaskRow) => void
    onGlobalTaskRestart: (task: UserTaskRow) => void
    resolveGlobalTaskRestartBillingRequest: (task: UserTaskRow) => Promise<BillingQuoteRequest | null>
    onGlobalTaskResume: (task: UserTaskRow) => void
    resolveGlobalTaskResumeBillingRequest: (task: UserTaskRow) => BillingQuoteRequest | null
    openProjectGenConfig: () => void
    flowStepIndex: number
    globalSettingConfirmLoading: boolean
    onGlobalSettingSave: () => void
    toolbarPrimaryLoading: boolean
    isPreviewStep: boolean
    exportMenuOpen: boolean
    onExportMenuOpenChange: (open: boolean) => void
    previewExportBusy: boolean
    publishGuideActive: boolean
    onExportFullVideo: () => void
    onExportSegments: () => void
    publishToCasePlazaDisabled: boolean
    publishToCasePlazaTooltip: string
    getPublishTooltipPopupContainer: () => HTMLElement
    onPublishToCasePlaza: () => void
    toolbarPrimaryDisabled: boolean
    toolbarPrimaryTooltip: string
    nextStepDelayLoading: boolean
    toolbarPrimaryLabel: string
    onNextStepWithDelay: () => void
}

function WorkTitleInput(props: {
    readOnly?: boolean
    titleMeasureRef: RefObject<HTMLElement | null>
    titleMeasureText: string
    titleInputWrapStyle: CSSProperties
    syncTitleInputWidth: () => void
    onSeriesWorkTitleBlur: () => void
}) {
    const translate = useTranslation()
    const workTitle = useCreationStore((s) => s.workTitle)
    return (
        <div className="toolbar-title-block">
            <div className="toolbar-title-input-wrap" style={props.titleInputWrapStyle}>
                <span
                    ref={props.titleMeasureRef as RefObject<HTMLSpanElement>}
                    className="title-input-measure"
                    aria-hidden="true"
                >
                    {props.titleMeasureText}
                </span>
                <Input
                    value={workTitle}
                    readOnly={props.readOnly}
                    placeholder={translate('components.create.create.flow.shell.create.flow.toolbar.4335111b')}
                    className="title-input"
                    size="large"
                    variant="borderless"
                    maxLength={100}
                    onBlur={props.readOnly ? undefined : props.onSeriesWorkTitleBlur}
                    onChange={(e) => {
                        if (props.readOnly) return
                        useCreationStore.getState().setWorkTitle(e.target.value)
                        props.syncTitleInputWidth()
                    }}
                />
            </div>
        </div>
    )
}

export function CreateFlowToolbar(props: CreateFlowToolbarProps) {
    const translate = useTranslation()
    const titleInputProps = {
        readOnly: props.readOnly,
        titleMeasureRef: props.titleMeasureRef,
        titleMeasureText: props.titleMeasureText,
        titleInputWrapStyle: props.titleInputWrapStyle,
        syncTitleInputWidth: props.syncTitleInputWidth,
        onSeriesWorkTitleBlur: props.onSeriesWorkTitleBlur
    }

    if (props.isSeriesScriptUpload) {
        return (
            <div className="toolbar create-flow-toolbar toolbar--series-upload">
                <div className="toolbar-left">
                    <button type="button" className="back-btn" onClick={props.goBack}>
                        <LeftOutlined />
                    </button>
                    <WorkTitleInput {...titleInputProps} />
                </div>
            </div>
        )
    }

    if (props.isSeriesEpisodeList) {
        return (
            <div className="toolbar create-flow-toolbar toolbar--series-upload toolbar--series-episode-list">
                <div className="toolbar-left toolbar-left--wrap">
                    <button type="button" className="back-btn" onClick={props.goBack}>
                        <LeftOutlined />
                    </button>
                    <WorkTitleInput {...titleInputProps} />
                    <span className="toolbar-series-episode-count">
                        {translate('components.create.create.flow.shell.create.flow.toolbar.75fb5168', {
                            p0: props.seriesEpisodeCountLabel ?? ''
                        })}
                    </span>
                </div>
                <div className="toolbar-right">
                    {props.readOnly ? <PublicProjectReadonlyBadge /> : null}
                    <Button
                        size="large"
                        className="toolbar-btn-draft"
                        loading={props.seriesProjectConfigChecking}
                        disabled={props.readOnly || props.seriesProjectConfigChecking}
                        onClick={props.onSeriesProjectConfigClick}
                    >
                        <div className="text-gradient">
                            {translate('components.create.create.flow.shell.create.flow.toolbar.2a17fedd')}
                        </div>
                    </Button>
                </div>
            </div>
        )
    }

    return (
        <div className="toolbar create-flow-toolbar">
            <div className="toolbar-left">
                <button type="button" className="back-btn" onClick={props.goBack}>
                    <LeftOutlined />
                </button>
                <WorkTitleInput {...titleInputProps} />
            </div>
            {props.stepNavigation}
            <div className="toolbar-right">
                {props.readOnly ? <PublicProjectReadonlyBadge /> : null}
                {!props.readOnly ? (
                    <Suspense fallback={null}>
                        <GlobalGenerateTaskPopover
                            projectId={props.activeProjectId}
                            onStop={props.onGlobalTaskStop}
                            onRestart={props.onGlobalTaskRestart}
                            resolveRestartBillingRequest={props.resolveGlobalTaskRestartBillingRequest}
                            onResume={props.onGlobalTaskResume}
                            resolveResumeBillingRequest={props.resolveGlobalTaskResumeBillingRequest}
                        />
                    </Suspense>
                ) : null}
                {props.activeProjectId ? (
                    <Button
                        size="large"
                        className="toolbar-btn-draft"
                        icon={<SettingOutlined />}
                        aria-label={translate('components.create.create.flow.shell.create.flow.toolbar.7d3f99fd')}
                        disabled={props.readOnly}
                        onClick={props.openProjectGenConfig}
                    >
                        <div className="text-gradient">
                            {translate('components.create.create.flow.shell.create.flow.toolbar.7d3f99fd')}
                        </div>
                    </Button>
                ) : null}
                {props.flowStepIndex === 0 ? (
                    <Button
                        size="large"
                        className="toolbar-btn-draft"
                        icon={<SaveOutlined />}
                        aria-label={translate('components.create.create.flow.shell.create.flow.toolbar.5b4f366c')}
                        loading={props.globalSettingConfirmLoading}
                        disabled={props.readOnly}
                        onClick={props.onGlobalSettingSave}
                    >
                        <div className="text-gradient">
                            {translate('components.create.create.flow.shell.create.flow.toolbar.5b4f366c')}
                        </div>
                    </Button>
                ) : null}
                {props.isPreviewStep ? (
                    <Dropdown
                        open={props.readOnly ? false : props.exportMenuOpen}
                        disabled={props.readOnly}
                        trigger={['click']}
                        placement="bottomRight"
                        classNames={{root: 'preview-export-dropdown-overlay'}}
                        onOpenChange={props.onExportMenuOpenChange}
                        popupRender={() => (
                            <div
                                className="preview-export-menu"
                                role="menu"
                                aria-label={translate(
                                    'components.create.create.flow.shell.create.flow.toolbar.3f9b85d0'
                                )}
                            >
                                <div className="preview-export-menu__title">
                                    {translate('components.create.create.flow.shell.create.flow.toolbar.3f9b85d0')}
                                </div>
                                <button
                                    type="button"
                                    className="preview-export-menu__btn"
                                    role="menuitem"
                                    disabled={props.previewExportBusy}
                                    onClick={props.onExportFullVideo}
                                >
                                    <span className="text-gradient">
                                        {translate('components.create.create.flow.shell.create.flow.toolbar.7b72bde2')}
                                    </span>
                                </button>
                                <button
                                    type="button"
                                    className="preview-export-menu__btn"
                                    role="menuitem"
                                    disabled={props.previewExportBusy}
                                    onClick={props.onExportSegments}
                                >
                                    <span className="preview-export-menu__btn-text">
                                        {translate('components.create.create.flow.shell.create.flow.toolbar.c4b94fe5')}
                                    </span>
                                </button>
                                {props.publishToCasePlazaDisabled ? (
                                    <Tooltip
                                        title={props.publishToCasePlazaTooltip}
                                        placement="left"
                                        styles={{root: {zIndex: 11000, maxWidth: '280px'}}}
                                        getPopupContainer={props.getPublishTooltipPopupContainer}
                                    >
                                        <span className="preview-export-menu__btn-wrap">
                                            <button
                                                type="button"
                                                className="preview-export-menu__btn"
                                                role="menuitem"
                                                disabled
                                            >
                                                <span className="preview-export-menu__btn-text">
                                                    {translate(
                                                        'components.create.create.flow.shell.create.flow.toolbar.9808817b'
                                                    )}
                                                </span>
                                            </button>
                                        </span>
                                    </Tooltip>
                                ) : (
                                    <button
                                        type="button"
                                        className="preview-export-menu__btn"
                                        role="menuitem"
                                        disabled={props.previewExportBusy}
                                        onClick={props.onPublishToCasePlaza}
                                    >
                                        <span className="preview-export-menu__btn-text">
                                            {translate(
                                                'components.create.create.flow.shell.create.flow.toolbar.9808817b'
                                            )}
                                        </span>
                                    </button>
                                )}
                            </div>
                        )}
                    >
                        <Button
                            type="primary"
                            size="large"
                            className={`toolbar-btn-export${props.publishGuideActive ? ' toolbar-btn-guide-breathing' : ''}`}
                            aria-label={translate('components.create.create.flow.shell.create.flow.toolbar.7618b0e0')}
                            icon={<ArrowRightOutlined />}
                            data-onboarding="btn-export-video"
                            disabled={props.readOnly || props.previewExportBusy}
                            loading={props.previewExportBusy}
                        >
                            {translate('components.create.create.flow.shell.create.flow.toolbar.7618b0e0')}
                        </Button>
                    </Dropdown>
                ) : (
                    <Tooltip title={props.toolbarPrimaryTooltip || undefined}>
                        <span>
                            <Button
                                type="primary"
                                size="large"
                                data-onboarding="btn-next-step"
                                className="toolbar-btn-next"
                                aria-label={props.toolbarPrimaryLabel}
                                disabled={props.readOnly || props.toolbarPrimaryDisabled || props.nextStepDelayLoading}
                                loading={props.toolbarPrimaryLoading}
                                onClick={props.onNextStepWithDelay}
                            >
                                <span className="toolbar-action-label">{props.toolbarPrimaryLabel}</span>
                            </Button>
                        </span>
                    </Tooltip>
                )}
            </div>
        </div>
    )
}
