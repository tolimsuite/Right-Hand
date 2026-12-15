'use client'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

import type {ModalFuncProps} from 'antd'
import {Modal} from 'antd'
import AppConfirmIcon, {type AppConfirmIconVariant} from '@/components/atoms/app-confirm-icon'

export type AppConfirmOptions = ModalFuncProps & {
    confirmVariant?: AppConfirmIconVariant
}

function mergeWrapClassName(wrapClassName?: string): string {
    const base = 'app-confirm-wrap'
    if (!wrapClassName) return base
    return wrapClassName.includes(base) ? wrapClassName : `${wrapClassName} ${base}`
}

export function inferAppConfirmVariant(config: ModalFuncProps): AppConfirmIconVariant {
    if (config.okType === 'danger') return 'danger'
    const title = String(config.title ?? '')
    if (matchesLocalizedPattern(title, 'components.utils.match.app_confirm.danger', 'i')) return 'danger'
    if (matchesLocalizedPattern(title, 'components.utils.match.app_confirm.warning', 'i')) return 'warning'
    return 'info'
}

export function createAppConfirmIcon(variant?: AppConfirmIconVariant) {
    return <AppConfirmIcon variant={variant ?? 'info'}/>
}

export function withAppConfirmDefaults(config: AppConfirmOptions): ModalFuncProps {
    const variant = config.confirmVariant ?? inferAppConfirmVariant(config)
    const icon = config.icon !== undefined ? config.icon : createAppConfirmIcon(variant)
    return {
        centered: config.centered ?? true,
        ...config,
        icon,
        wrapClassName: mergeWrapClassName(String(config.wrapClassName || '')),
        className: config.className ? `${config.className} app-confirm-modal` : 'app-confirm-modal'
    }
}

export function appConfirm(config: AppConfirmOptions) {
    return Modal.confirm(withAppConfirmDefaults(config))
}

export function appInfo(config: AppConfirmOptions) {
    return Modal.info(
        withAppConfirmDefaults({...config, confirmVariant: config.confirmVariant ?? 'info'})
    )
}

export function appWarning(config: AppConfirmOptions) {
    return Modal.warning(
        withAppConfirmDefaults({...config, confirmVariant: config.confirmVariant ?? 'warning'})
    )
}

export function appError(config: AppConfirmOptions) {
    return Modal.error(
        withAppConfirmDefaults({...config, confirmVariant: config.confirmVariant ?? 'danger'})
    )
}

let modalPatchInstalled = false

export function installAppConfirmModalPatch(): void {
    if (modalPatchInstalled) return
    modalPatchInstalled = true

    const originalConfirm = Modal.confirm
    const originalInfo = Modal.info
    const originalWarning = Modal.warning
    const originalError = Modal.error

    Object.assign(Modal, {
        confirm: (config: ModalFuncProps) =>
            originalConfirm(withAppConfirmDefaults(config as AppConfirmOptions)),
        info: (config: ModalFuncProps) =>
            originalInfo(withAppConfirmDefaults({...config, confirmVariant: 'info'} as AppConfirmOptions)),
        warning: (config: ModalFuncProps) =>
            originalWarning(
                withAppConfirmDefaults({...config, confirmVariant: 'warning'} as AppConfirmOptions)
            ),
        error: (config: ModalFuncProps) =>
            originalError(
                withAppConfirmDefaults({...config, confirmVariant: 'danger'} as AppConfirmOptions)
            )
    })
}
