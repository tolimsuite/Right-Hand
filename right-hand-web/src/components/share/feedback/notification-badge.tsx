import {useTranslation} from '@/locales'

export function NotificationBadge({count, dot = false}: {count: number; dot?: boolean}) {
    const translate = useTranslation()
    if (count <= 0) return null
    if (dot) return <span className="app-notification-dot" aria-hidden="true" />
    return (
        <span
            className="app-notification-badge"
            role="img"
            aria-label={translate('components.share.feedback.notification.badge.7683bc83', {p0: count ?? ''})}
        >
            {count > 9 ? '•••' : count}
        </span>
    )
}
