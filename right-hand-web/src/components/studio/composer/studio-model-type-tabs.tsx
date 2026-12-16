'use client'

import {useTranslation} from '@/locales'
import {StudioSegmentedTabs} from './studio-segmented-tabs'

export function StudioModelTypeTabs<T extends string>({
    options,
    value,
    onChange
}: {
    options: readonly {value: T; label: string}[]
    value: T
    onChange: (value: T) => void
}) {
    const translate = useTranslation()
    return (
        <StudioSegmentedTabs
            options={options}
            value={value}
            onChange={onChange}
            ariaLabel={translate('components.studio.composer.studio.model.type.tabs.4ff823c3')}
            className="studio-model-menu__tabs"
        />
    )
}
