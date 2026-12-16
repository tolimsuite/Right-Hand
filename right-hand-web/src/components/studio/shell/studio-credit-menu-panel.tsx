import {useI18n, useTranslation} from '@/locales'
import {StarFilled} from '@ant-design/icons'

export const LOCAL_STUDIO_CREDITS = 120

export function StudioCreditMenuPanel({balance}: {balance: number}) {
    const i18n = useI18n()
    const translate = useTranslation()
    return (
        <section
            className="studio-credit-menu"
            aria-label={translate('components.studio.shell.studio.credit.menu.panel.26750350')}
        >
            <header className="studio-credit-menu__header">
                <span>{translate('components.studio.shell.studio.credit.menu.panel.0fd50ea6')}</span>
                <small>{translate('components.studio.shell.studio.credit.menu.panel.e7d6017f')}</small>
            </header>
            <div className="studio-credit-menu__balance">
                <span className="studio-credit-menu__coin" aria-hidden>
                    <StarFilled />
                </span>
                <strong>{i18n.formatNumber(balance)}</strong>
                <small>{translate('components.studio.shell.studio.credit.menu.panel.0021e8a5')}</small>
            </div>
            <p className="studio-credit-menu__note">
                {translate('components.studio.shell.studio.credit.menu.panel.ef820454')}
            </p>
        </section>
    )
}
