import {useTranslation} from '@/locales'
import {Button, ConfigProvider} from 'antd'
import {ReloadOutlined} from '@ant-design/icons'
import type {ReactNode} from 'react'

export function CollectionToolbar({
    children,
    trailing,
    active,
    onReset,
    label
}: {
    children: ReactNode
    trailing?: ReactNode
    active?: boolean
    onReset?: () => void
    label?: string
}) {
    const translate = useTranslation()
    return (
        <section
            className="collection-toolbar"
            aria-label={label ?? translate('components.layout.collection.toolbar.fdc607e4')}
        >
            <ConfigProvider select={{variant: 'filled'}}>
                <div className="collection-toolbar-controls">{children}</div>
            </ConfigProvider>
            <div className="collection-toolbar-actions">
                {active && onReset ? (
                    <Button type="text" icon={<ReloadOutlined />} onClick={onReset}>
                        {translate('components.layout.collection.toolbar.206c6a7d')}
                    </Button>
                ) : null}
                {trailing}
            </div>
        </section>
    )
}
