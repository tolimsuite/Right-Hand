'use client'

import {useTranslation} from '@/locales'
import {MoonOutlined, SunOutlined} from '@ant-design/icons'
import {Segmented} from 'antd'
import {usePathname} from 'next/navigation'
import {supportsV10Theme} from '@/utils/v10-surface'
import {setV10Theme, useV10Theme} from '@/utils/v10-theme-preference'

export function ThemePreference() {
    const translate = useTranslation()
    const current = useV10Theme()
    const pathname = usePathname() ?? '/'
    const options = [
        {
            label: translate('components.layout.theme.preference.aaaa3236'),
            value: 'paper',
            icon: <SunOutlined aria-hidden />
        },
        {
            label: translate('components.layout.theme.preference.3165884f'),
            value: 'graphite',
            icon: <MoonOutlined aria-hidden />
        }
    ]
    if (!supportsV10Theme(pathname)) return null

    return (
        <div
            className="user-menu-dropdown__item"
            role="group"
            aria-label={translate('components.layout.theme.preference.1edbccf8')}
        >
            <span>{translate('components.layout.theme.preference.d886262b')}</span>
            <Segmented
                size="small"
                value={current}
                options={options}
                aria-label={translate('components.layout.theme.preference.1edbccf8')}
                onChange={(value) => setV10Theme(value === 'paper' ? 'paper' : 'graphite')}
            />
        </div>
    )
}
