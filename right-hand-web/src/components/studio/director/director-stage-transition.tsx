'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {Component, type ErrorInfo, type ReactNode} from 'react'
import {App, Button} from 'antd'
import {CloseOutlined, ReloadOutlined} from '@ant-design/icons'
import {StudioFreeThemeScope} from '../theme/studio-free-theme-provider'

export function DirectorStageLoading() {
    const translate = useTranslation()
    return (
        <div
            className="director-stage-loading"
            role="status"
            aria-live="polite"
            aria-label={translate('components.studio.director.director.stage.transition.0896071d')}
        >
            <div className="director-stage-loading__panel">
                <div className="director-stage-loading__mark" aria-hidden="true">
                    <span>AI·D</span>
                    <i />
                </div>
                <strong>{translate('components.studio.director.director.stage.transition.0896071d')}</strong>
                <p>{translate('components.studio.director.director.stage.transition.3c0b6d46')}</p>
                <div className="director-stage-loading__track" aria-hidden="true">
                    <span />
                </div>
                <div className="director-stage-loading__steps" aria-hidden="true">
                    <span className="is-active">
                        {translate('components.studio.director.director.stage.transition.9b3f6f21')}
                    </span>
                    <span>{translate('components.studio.director.director.stage.transition.17775bee')}</span>
                    <span>{translate('components.studio.director.director.stage.transition.4845319e')}</span>
                </div>
            </div>
        </div>
    )
}

export function DirectorStageRuntimeError({
    reason,
    onRetry,
    onClose,
    title,
    retryLabel
}: {
    reason: string
    onRetry: () => void
    onClose: () => void
    title?: string
    retryLabel?: string
}) {
    const translate = useTranslation()
    const resolvedTitle = title ?? translate('components.studio.director.director.stage.transition.5da6e069')
    const resolvedRetryLabel = retryLabel ?? translate('components.studio.director.director.stage.transition.3cfb52b8')
    return (
        <div className="director-stage-loading director-stage-loading--error" role="alert">
            <div className="director-stage-loading__panel">
                <div className="director-stage-loading__mark is-error" aria-hidden="true">
                    <span>AI·D</span>
                    <i />
                </div>
                <strong>{resolvedTitle}</strong>
                <p>{reason}</p>
                <div className="director-stage-loading__actions">
                    <Button icon={<CloseOutlined />} onClick={onClose}>
                        {translate('components.studio.director.director.stage.transition.9b274b26')}
                    </Button>
                    <Button type="primary" icon={<ReloadOutlined />} onClick={onRetry}>
                        {resolvedRetryLabel}
                    </Button>
                </div>
            </div>
        </div>
    )
}

interface DirectorStageBoundaryProps {
    children: ReactNode
    onClose: () => void
}

interface DirectorStageBoundaryState {
    failed: boolean
}

export function DirectorStageBoundary(props: DirectorStageBoundaryProps) {
    useTranslation()
    return (
        <StudioFreeThemeScope themeOverride="soft-mist" className="director-theme-scope">
            <App component={false}>
                <DirectorStageErrorBoundary {...props} />
            </App>
        </StudioFreeThemeScope>
    )
}

class DirectorStageErrorBoundary extends Component<DirectorStageBoundaryProps, DirectorStageBoundaryState> {
    state: DirectorStageBoundaryState = {failed: false}

    static getDerivedStateFromError(): DirectorStageBoundaryState {
        return {failed: true}
    }

    componentDidCatch(error: Error, info: ErrorInfo) {
        console.error(
            translateGlobal('components.studio.director.director.stage.transition.4a45a93b'),
            error,
            info.componentStack
        )
    }

    render() {
        if (!this.state.failed) return this.props.children
        return (
            <div className="director-stage-loading director-stage-loading--error" role="alert">
                <div className="director-stage-loading__panel">
                    <div className="director-stage-loading__mark is-error" aria-hidden="true">
                        <span>AI·D</span>
                        <i />
                    </div>
                    <strong>{translateGlobal('components.studio.director.director.stage.transition.2c048527')}</strong>
                    <p>{translateGlobal('components.studio.director.director.stage.transition.c51f415e')}</p>
                    <div className="director-stage-loading__actions">
                        <Button icon={<CloseOutlined />} onClick={this.props.onClose}>
                            {translateGlobal('components.studio.director.director.stage.transition.9b274b26')}
                        </Button>
                        <Button type="primary" icon={<ReloadOutlined />} onClick={() => window.location.reload()}>
                            {translateGlobal('components.studio.director.director.stage.transition.ca03b1cf')}
                        </Button>
                    </div>
                </div>
            </div>
        )
    }
}
