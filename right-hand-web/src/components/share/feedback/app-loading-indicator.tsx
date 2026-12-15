import {type CSSProperties, useState} from 'react'
import RightHandMark from '@/components/atoms/right-hand-mark'
import './app-loading-indicator-styles'

interface AppLoadingIndicatorProps {
    label: string
    brand?: string
    detail?: string
    inline?: boolean
}

export function AppLoadingIndicator({
                                        label,
                                        brand,
                                        detail,
                                        inline = false
                                    }: AppLoadingIndicatorProps) {
    const [timeline] = useState(
        () => ({'--app-loader-clock': `${performance.now()}ms`}) as CSSProperties
    )
    const description = inline ? undefined : detail ?? brand

    return (
        <div
            className={`app-loading-indicator${inline ? ' app-loading-indicator--inline' : ''}`}
            style={timeline}
        >
      <span className="app-loading-indicator__mark" aria-hidden="true">
        <RightHandMark alt=""/>
      </span>
            <span className="app-loading-indicator__signal" aria-hidden="true">
        <i/>
      </span>
            <div className="app-loading-indicator__copy">
                <strong className="app-loading-indicator__label">{label}</strong>
                {description ? (
                    <span className="app-loading-indicator__detail">{description}</span>
                ) : null}
            </div>
        </div>
    )
}
