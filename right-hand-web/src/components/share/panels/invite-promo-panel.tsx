'use client'

import {useTranslation} from '@/locales'
import {ArrowRightOutlined, CloseOutlined, GiftOutlined} from '@ant-design/icons'
import {createPortal} from 'react-dom'
import {getPortalRoot} from '@/utils/portal-root'
import './invite-promo-panel-styles'

interface InvitePromoPanelProps {
    rebateRatioText: string
    onClose: () => void
    onInvite: () => void
}

export default function InvitePromoPanel({rebateRatioText, onClose, onInvite}: InvitePromoPanelProps) {
    const translate = useTranslation()
    const portalRoot = getPortalRoot()
    if (!portalRoot) return null

    return createPortal(
        <aside
            className="invite-promo-panel"
            aria-label={translate('components.share.panels.invite.promo.panel.840da0d4')}
        >
            <button
                type="button"
                className="invite-promo-panel__close"
                aria-label={translate('components.share.panels.invite.promo.panel.9e417e42')}
                onClick={onClose}
            >
                <CloseOutlined aria-hidden />
            </button>
            <span className="invite-promo-panel__icon">
                <GiftOutlined aria-hidden />
            </span>
            <h3>{translate('components.share.panels.invite.promo.panel.4c8a9032')}</h3>
            <p>
                {translate('components.share.panels.invite.promo.panel.38e8786a')}
                <strong>{rebateRatioText}%</strong> {translate('components.share.panels.invite.promo.panel.a66da079')}
            </p>
            <button type="button" className="invite-promo-panel__cta" onClick={onInvite}>
                {translate('components.share.panels.invite.promo.panel.015fe26a')}
                <ArrowRightOutlined aria-hidden />
            </button>
        </aside>,
        portalRoot
    )
}
