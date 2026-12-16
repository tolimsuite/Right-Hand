import {useTranslation} from '@/locales'
import {EyeOutlined} from '@ant-design/icons'

export function PublicProjectReadonlyBadge() {
    const translate = useTranslation()
    return (
        <span
            className="public-project-readonly-badge"
            aria-label={translate('components.create.project.preview.public.project.readonly.badge.b22148e9')}
        >
            <EyeOutlined />
            {translate('components.create.project.preview.public.project.readonly.badge.9e2cedad')}
        </span>
    )
}
