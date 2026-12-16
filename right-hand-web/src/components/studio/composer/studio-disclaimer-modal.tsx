'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {Checkbox, Modal} from 'antd'
import './studio-library-modals-styles'
import {
    STUDIO_ASSET_LIBRARY_DISCLAIMER_BODY_KEY,
    STUDIO_ASSET_LIBRARY_DISCLAIMER_TITLE_KEY
} from '@/utils/studio/disclaimer'

export function StudioDisclaimerModal({
    open,
    onCancel,
    onAgree
}: {
    open: boolean
    onCancel: () => void
    onAgree: () => void
    variant?: 'free' | 'flow'
}) {
    const translate = useTranslation()
    const [accepted, setAccepted] = useState(false)
    return (
        <Modal
            open={open}
            title={translate(STUDIO_ASSET_LIBRARY_DISCLAIMER_TITLE_KEY)}
            okText={translate('components.studio.composer.studio.disclaimer.modal.95143c41')}
            cancelText={translate('components.studio.composer.studio.disclaimer.modal.000894d0')}
            okButtonProps={{disabled: !accepted}}
            width={760}
            centered
            className="studio-disclaimer-modal--canvas"
            onCancel={() => {
                setAccepted(false)
                onCancel()
            }}
            onOk={() => {
                if (accepted) {
                    setAccepted(false)
                    onAgree()
                }
            }}
        >
            <div className="studio-disclaimer-modal__content">
                <p>{translate(STUDIO_ASSET_LIBRARY_DISCLAIMER_BODY_KEY)}</p>
                <section>
                    <h3>{translate('components.studio.composer.studio.disclaimer.modal.92c29b87')}</h3>
                    <p>{translate('components.studio.composer.studio.disclaimer.modal.8a2b7295')}</p>
                </section>
                <section>
                    <h3>{translate('components.studio.composer.studio.disclaimer.modal.9aba527e')}</h3>
                    <p>{translate('components.studio.composer.studio.disclaimer.modal.2cf01f1d')}</p>
                </section>
                <section>
                    <h3>{translate('components.studio.composer.studio.disclaimer.modal.bcac7cf1')}</h3>
                    <p>{translate('components.studio.composer.studio.disclaimer.modal.611b25d8')}</p>
                </section>
                <section>
                    <h3>{translate('components.studio.composer.studio.disclaimer.modal.0cd671d2')}</h3>
                    <p>{translate('components.studio.composer.studio.disclaimer.modal.51631c16')}</p>
                </section>
            </div>
            <Checkbox
                className="studio-disclaimer-modal__consent"
                checked={accepted}
                onChange={(event) => setAccepted(event.target.checked)}
            >
                {translate('components.studio.composer.studio.disclaimer.modal.6ea9b206')}
            </Checkbox>
        </Modal>
    )
}
