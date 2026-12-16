'use client'

import {useTranslation} from '@/locales'
import {LoadingOutlined} from '@ant-design/icons'

export function AsyncModalLoading() {
    const translate = useTranslation()
    return (
        <div
            className="async-modal-loading fixed inset-0 z-[1100] grid place-items-center"
            role="dialog"
            aria-modal="true"
            aria-label={translate('components.share.feedback.async.modal.loading.ce93e6eb')}
        >
            <div className="async-modal-loading__backdrop absolute inset-0 bg-[var(--ant-color-bg-mask)]" />
            <div
                className="async-modal-loading__panel relative flex min-w-[184px] min-h-[88px] items-center justify-center gap-[10px] px-[24px] py-[20px] rounded-[8px] border border-solid border-[var(--ant-color-border-secondary)] bg-[var(--ant-color-bg-elevated)] text-[var(--ant-color-text)] text-[14px]"
                style={{boxShadow: 'var(--ant-box-shadow)'}}
                aria-live="polite"
                aria-busy="true"
            >
                <LoadingOutlined
                    spin
                    className="async-modal-loading__icon text-[var(--ant-color-primary)] text-[20px] flow-generation-spinner"
                />
                <span>{translate('components.share.feedback.async.modal.loading.16d790a6')}</span>
            </div>
        </div>
    )
}
