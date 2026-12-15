'use client'

import {
    cloneElement,
    type MouseEvent as ReactMouseEvent,
    type ReactElement,
    type ReactNode,
    useRef,
    useState
} from 'react'
import type {BillingQuoteRequest} from "@/types/business-api"

interface DirectActionChildProps {
    disabled?: boolean
    onClick?: (event: ReactMouseEvent<HTMLElement>) => void
    'aria-busy'?: boolean
}

interface Props {
    children: ReactElement
    resolveRequest: () => BillingQuoteRequest | null | Promise<BillingQuoteRequest | null>
    onConfirm: () => void | Promise<void>
    disabled?: boolean
    title?: ReactNode
    okText?: string
    cancelText?: string
}

export function BillingQuoteConfirm({
                                        children,
                                        onConfirm,
                                        disabled = false
                                    }: Props) {
    const runningRef = useRef(false)
    const [running, setRunning] = useState(false)
    const child = children as ReactElement<DirectActionChildProps>

    const handleClick = (event: ReactMouseEvent<HTMLElement>) => {
        child.props.onClick?.(event)
        if (event.defaultPrevented || disabled || child.props.disabled || runningRef.current) return

        runningRef.current = true
        setRunning(true)
        void Promise.resolve()
            .then(onConfirm)
            .finally(() => {
                runningRef.current = false
                setRunning(false)
            })
    }

    return cloneElement(child, {
        disabled: disabled || running || child.props.disabled,
        'aria-busy': running || child.props['aria-busy'],
        onClick: handleClick
    })
}

export default BillingQuoteConfirm
