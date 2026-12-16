'use client'

import {useTranslation} from '@/locales'
import {CloseOutlined, LoadingOutlined, PlayCircleOutlined} from '@ant-design/icons'
import type {StudioFlowAutoPipelineState} from '@/hooks/studio/use-flow-auto-pipeline'
import {studioFlowAutoPipelineStageTitle} from '@/utils/studio/flow-auto-pipeline-runner'

export function StudioFlowAutoPipelineBanner({
    state,
    onCancel,
    onDismiss,
    onExpand,
    onAbandon,
    onResume,
    onStart
}: {
    state: StudioFlowAutoPipelineState
    onCancel: () => void
    onDismiss: () => void
    onExpand?: () => void
    onAbandon?: () => void
    onResume?: () => void
    onStart?: () => void
}) {
    const translate = useTranslation()
    if (!state.running && !state.awaitingConfirmation && !state.progress && !state.errorMessage && !state.canResume)
        return null

    if (state.awaitingConfirmation) {
        return (
            <article className="studio-flow-auto-pipeline is-awaiting-confirmation" role="status">
                <header>
                    <strong>
                        {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.bc410c06')}
                    </strong>
                    <button
                        type="button"
                        className="studio-flow-auto-pipeline__icon-btn"
                        aria-label={translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.9e8fb9f6')}
                        onClick={onDismiss}
                    >
                        <CloseOutlined />
                    </button>
                </header>
                <p>{translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.7cc40475')}</p>
                {onStart ? (
                    <div className="studio-flow-auto-pipeline__footer">
                        <button type="button" className="studio-flow-auto-pipeline__resume" onClick={onStart}>
                            <PlayCircleOutlined />
                            {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.c2b783c1')}
                        </button>
                    </div>
                ) : null}
            </article>
        )
    }

    const progress = state.progress
    const isDone = progress?.stage === 'done' && !state.running
    const resumeStage = state.failedStage ? studioFlowAutoPipelineStageTitle(state.failedStage) : ''
    const bodyMessage =
        progress?.message ??
        state.errorMessage ??
        (state.running ? translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.f0337c1a') : '')

    if (state.dismissed && state.canResume && !state.running) {
        return (
            <div className="studio-flow-auto-pipeline studio-flow-auto-pipeline--compact" role="status">
                <div className="studio-flow-auto-pipeline__compact-copy">
                    <strong>
                        {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.215efa17')}
                    </strong>
                    <span>
                        {resumeStage
                            ? translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.b2b1dec9', {
                                  p0: resumeStage ?? ''
                              })
                            : translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.4fdd530a')}
                    </span>
                </div>
                <div className="studio-flow-auto-pipeline__compact-actions">
                    {onExpand ? (
                        <button type="button" className="studio-flow-auto-pipeline__text-btn" onClick={onExpand}>
                            {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.886bbc49')}
                        </button>
                    ) : null}
                    {onResume ? (
                        <button
                            type="button"
                            className="studio-flow-auto-pipeline__resume studio-flow-auto-pipeline__resume--compact"
                            onClick={onResume}
                        >
                            <PlayCircleOutlined />
                            {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.372de698')}
                        </button>
                    ) : null}
                </div>
            </div>
        )
    }

    return (
        <article
            className={[
                'studio-flow-auto-pipeline',
                state.running ? 'is-running' : '',
                isDone ? 'is-done' : '',
                state.canResume && !state.running ? 'is-interrupted' : ''
            ]
                .filter(Boolean)
                .join(' ')}
        >
            <header>
                {state.running ? <LoadingOutlined spin /> : null}
                <strong>
                    {progress?.title ??
                        (state.canResume
                            ? translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.3fba53db')
                            : translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.61da35fb'))}
                </strong>
                {!state.running ? (
                    <button
                        type="button"
                        className="studio-flow-auto-pipeline__icon-btn"
                        aria-label={translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.ca6af83f')}
                        title={translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.79269d75')}
                        onClick={onDismiss}
                    >
                        <CloseOutlined />
                    </button>
                ) : (
                    <button type="button" className="studio-flow-auto-pipeline__text-btn" onClick={onCancel}>
                        {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.000894d0')}
                    </button>
                )}
            </header>
            {bodyMessage ? (
                <p
                    className={
                        state.errorMessage && !state.running && !progress?.message
                            ? 'studio-flow-auto-pipeline__error'
                            : undefined
                    }
                >
                    {bodyMessage}
                </p>
            ) : null}
            {resumeStage && state.canResume && !state.running ? (
                <p className="studio-flow-auto-pipeline__meta">
                    {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.524bea38', {
                        p0: resumeStage ?? ''
                    })}
                </p>
            ) : null}
            {typeof progress?.percent === 'number' ? (
                <div className="studio-flow-auto-pipeline__bar" aria-hidden>
                    <span style={{width: `${Math.max(0, Math.min(100, progress.percent))}%`}} />
                </div>
            ) : null}
            {state.canResume && !state.running && onResume ? (
                <div className="studio-flow-auto-pipeline__footer">
                    <button type="button" className="studio-flow-auto-pipeline__resume" onClick={onResume}>
                        <PlayCircleOutlined />
                        {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.ab864a74')}
                    </button>
                    {onAbandon ? (
                        <button type="button" className="studio-flow-auto-pipeline__text-btn" onClick={onAbandon}>
                            {translate('components.studio.flow.agent.studio.flow.auto.pipeline.banner.df50c0e8')}
                        </button>
                    ) : null}
                </div>
            ) : null}
        </article>
    )
}
