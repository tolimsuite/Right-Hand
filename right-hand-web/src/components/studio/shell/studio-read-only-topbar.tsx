import {useTranslation} from '@/locales'
import Link from 'next/link'
import {ArrowLeftOutlined, LockOutlined} from '@ant-design/icons'

export function StudioReadOnlyTopbar({title, backHref}: {title: string; backHref: string}) {
    const translate = useTranslation()
    return (
        <header className="studio-topbar studio-readonly-topbar">
            <div className="studio-topbar__left">
                <Link
                    className="studio-readonly-topbar__back"
                    href={backHref}
                    replace
                    aria-label={translate('components.studio.shell.studio.read.only.topbar.46700159')}
                >
                    <ArrowLeftOutlined />
                </Link>
                <strong title={title}>{title}</strong>
            </div>
            <span className="studio-readonly-topbar__status">
                <LockOutlined />
                {translate('components.studio.shell.studio.read.only.topbar.7765a7e7')}
            </span>
        </header>
    )
}
