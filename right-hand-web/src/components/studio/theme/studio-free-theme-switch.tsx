'use client'

import {useTranslation} from '@/locales'
import {MoonOutlined, SunOutlined} from '@ant-design/icons'
import {Button, Tooltip} from 'antd'
import {useStudioFreeTheme} from './studio-free-theme-provider'

export function StudioFreeThemeSwitch({className = ''}: {className?: string}) {
    const translate = useTranslation()
    const {theme, isAutomatic, siteSynced, toggleTheme} = useStudioFreeTheme()
    const currentName =
        theme === 'opal'
            ? translate('components.studio.theme.studio.free.theme.switch.80ee4e8a')
            : translate('components.studio.theme.studio.free.theme.switch.1733960d')
    const modeName = isAutomatic
        ? translate('components.studio.theme.studio.free.theme.switch.f4633f6f', {p0: currentName ?? ''})
        : currentName
    const nextName = siteSynced
        ? theme === 'opal'
            ? translate('components.studio.theme.studio.free.theme.switch.1733960d')
            : translate('components.studio.theme.studio.free.theme.switch.80ee4e8a')
        : isAutomatic
          ? translate('components.studio.theme.studio.free.theme.switch.80ee4e8a')
          : theme === 'opal'
            ? translate('components.studio.theme.studio.free.theme.switch.1733960d')
            : translate('components.studio.theme.studio.free.theme.switch.34c3352a')

    return (
        <Tooltip
            title={translate('components.studio.theme.studio.free.theme.switch.eba906f0', {
                p0: modeName ?? '',
                p1: nextName ?? ''
            })}
        >
            <Button
                type="text"
                shape="circle"
                className={`studio-free-theme-switch${className ? ` ${className}` : ''}`}
                icon={
                    <span className="studio-free-theme-switch__icon" aria-hidden>
                        {theme === 'opal' ? <SunOutlined /> : <MoonOutlined />}
                        {isAutomatic ? <small>{'A'}</small> : null}
                    </span>
                }
                aria-label={translate('components.studio.theme.studio.free.theme.switch.14d3ea2e', {
                    p0: modeName ?? '',
                    p1: nextName ?? ''
                })}
                onClick={toggleTheme}
            />
        </Tooltip>
    )
}
