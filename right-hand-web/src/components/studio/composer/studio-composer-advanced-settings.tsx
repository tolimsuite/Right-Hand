'use client'

import {useTranslation} from '@/locales'
import {QuestionCircleOutlined} from '@ant-design/icons'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

export function StudioComposerAdvancedSettings({
    autoLinkEnabled,
    onAutoLinkChange
}: {
    autoLinkEnabled: boolean
    onAutoLinkChange: (next: boolean) => void
}) {
    const translate = useTranslation()
    return (
        <div className="studio-composer-advanced">
            <div className="studio-composer-advanced__title">
                {translate('components.studio.composer.studio.composer.advanced.settings.d5be3403')}
            </div>
            <div className="studio-composer-advanced__row">
                <div className="studio-composer-advanced__label">
                    <span>{translate('components.studio.composer.studio.composer.advanced.settings.04f67ed8')}</span>
                    <StudioCanvasTooltip
                        title={translate('components.studio.composer.studio.composer.advanced.settings.16f016d5')}
                    >
                        <button
                            type="button"
                            className="studio-composer-advanced__help"
                            aria-label={translate(
                                'components.studio.composer.studio.composer.advanced.settings.e809ccfc'
                            )}
                        >
                            <QuestionCircleOutlined />
                        </button>
                    </StudioCanvasTooltip>
                </div>
                <button
                    type="button"
                    role="switch"
                    aria-label={translate('components.studio.composer.studio.composer.advanced.settings.04f67ed8')}
                    aria-checked={autoLinkEnabled}
                    className={`studio-composer-advanced__switch${autoLinkEnabled ? ' is-on' : ''}`}
                    onClick={() => onAutoLinkChange(!autoLinkEnabled)}
                >
                    <i />
                </button>
            </div>
        </div>
    )
}
