import {history} from '@umijs/max'
import {type AnchorHTMLAttributes, forwardRef, type MouseEvent, type ReactNode} from 'react'

type NextHref = string | {
    pathname?: string
    query?: Record<string, string | number | boolean | undefined>
    hash?: string
}

type NextLinkProps = Omit<AnchorHTMLAttributes<HTMLAnchorElement>, 'href'> & {
    href: NextHref
    replace?: boolean
    prefetch?: boolean
    scroll?: boolean
    children?: ReactNode
}

function hrefToString(href: NextHref) {
    if (typeof href === 'string') return href
    const query = new URLSearchParams()
    for (const [key, value] of Object.entries(href.query ?? {})) {
        if (value !== undefined) query.set(key, String(value))
    }
    const search = query.toString()
    return `${href.pathname ?? ''}${search ? `?${search}` : ''}${href.hash ?? ''}`
}

const Link = forwardRef<HTMLAnchorElement, NextLinkProps>(function Link({
                                                                            href,
                                                                            replace,
                                                                            prefetch: _prefetch,
                                                                            scroll: _scroll,
                                                                            onClick,
                                                                            target,
                                                                            ...props
                                                                        }, ref) {
    const hrefValue = hrefToString(href)
    const handleClick = (event: MouseEvent<HTMLAnchorElement>) => {
        onClick?.(event)
        if (
            event.defaultPrevented ||
            event.button !== 0 ||
            event.metaKey ||
            event.altKey ||
            event.ctrlKey ||
            event.shiftKey ||
            (target && target !== '_self') ||
            /^[a-z][a-z\d+.-]*:/i.test(hrefValue) ||
            hrefValue.startsWith('#')
        ) {
            return
        }
        event.preventDefault()
        if (replace) {
            history.replace(hrefValue)
        } else {
            history.push(hrefValue)
        }
    }
    return <a {...props} ref={ref} href={hrefValue} target={target} onClick={handleClick}/>
})

export default Link

export function useLinkStatus() {
    return {pending: false}
}
