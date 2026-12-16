import {useTranslation} from '@/locales'
import './model-free-badge-styles'

export function ModelFreeBadge() {
    const translate = useTranslation()
    return (
        <span
            className="model-free-badge"
            aria-label={translate('components.share.billing.model.free.badge.fc4c7f1c')}
            title={translate('components.share.billing.model.free.badge.fc4c7f1c')}
        >
            {translate('components.share.billing.model.free.badge.1cbbbe94')}
        </span>
    )
}
