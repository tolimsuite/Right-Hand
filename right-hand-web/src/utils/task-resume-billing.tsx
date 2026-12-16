'use client'

import {translate as translateGlobal} from '@/locales'
import {Modal} from 'antd'
import type {ReactNode} from 'react'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import type {BillingQuoteVO} from '@/types/business-api'
import {userBillingQuote} from '@/utils/business/billing'
import {buildTaskResumeBillingRequest} from '@/utils/task-partial-failed'

interface TaskResumeConfirmOptions {
    title: ReactNode
    content: ReactNode
    okText?: string
    cancelText?: string
}

function errorMessage(error: unknown): string {
    if (!error || typeof error !== 'object')
        return translateGlobal('components.supporting.utils.task.resume.billing.8a0f4a98')
    const value = error as {msg?: string; message?: string}
    return String(
        value.msg || value.message || translateGlobal('components.supporting.utils.task.resume.billing.8a0f4a98')
    )
}

function confirmContent(content: ReactNode, quote: BillingQuoteVO | null, loading: boolean, error: string) {
    return (
        <div>
            <div>{content}</div>
            <BillingQuoteHint quote={quote} loading={loading} error={error} active />
        </div>
    )
}

export function confirmTaskResumeWithBilling(taskId: unknown, options: TaskResumeConfirmOptions): Promise<boolean> {
    const request = buildTaskResumeBillingRequest(taskId)
    if (!request) return Promise.resolve(false)

    return new Promise<boolean>((resolve) => {
        const controller = new AbortController()
        let active = true
        let settled = false
        const settle = (value: boolean) => {
            active = false
            controller.abort()
            if (settled) return
            settled = true
            resolve(value)
        }
        const modal = Modal.confirm({
            title: options.title,
            content: confirmContent(options.content, null, true, ''),
            okText: options.okText ?? translateGlobal('components.supporting.utils.task.resume.billing.b089f1f0'),
            cancelText:
                options.cancelText ?? translateGlobal('components.supporting.utils.task.resume.billing.5fe2f31b'),
            okButtonProps: {loading: true},
            onOk: () => settle(true),
            onCancel: () => settle(false),
            afterClose: () => settle(false)
        })

        void userBillingQuote(request, {signal: controller.signal})
            .then((quote) => {
                if (!active) return
                modal.update({
                    content: confirmContent(options.content, quote, false, ''),
                    okButtonProps: {loading: false}
                })
            })
            .catch((error: unknown) => {
                if (!active) return
                modal.update({
                    content: confirmContent(options.content, null, false, errorMessage(error)),
                    okButtonProps: {loading: false}
                })
            })
    })
}
