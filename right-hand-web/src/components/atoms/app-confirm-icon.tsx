'use client'

import deleteIconRaw from '@/assets/img/icon/Delelte.svg'
import informationIconRaw from '@/assets/img/icon/information.svg'
import {assetUrl} from '@/utils/asset-url'
import './app-confirm-icon-styles'

export type AppConfirmIconVariant = 'info' | 'warning' | 'danger'

const informationIcon = assetUrl(informationIconRaw)
const deleteIcon = assetUrl(deleteIconRaw)

export function AppConfirmIcon({variant = 'info'}: {variant?: AppConfirmIconVariant}) {
    const iconSrc = variant === 'danger' ? deleteIcon : informationIcon
    return (
        <span className={`app-confirm-icon app-confirm-icon--${variant}`} aria-hidden="true">
            <img className="app-confirm-icon__img" src={iconSrc} alt="" />
        </span>
    )
}

export default AppConfirmIcon
