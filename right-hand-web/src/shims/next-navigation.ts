import {history, useLocation, useParams as useUmiParams} from '@umijs/max'
import {useMemo} from 'react'

type NavigationHref =
    | string
    | {
          pathname?: string
          query?: Record<string, string | number | boolean | null | undefined | Array<string | number | boolean>>
          hash?: string
      }

type NavigationOptions = {
    scroll?: boolean
}

function hrefToString(href: NavigationHref) {
    if (typeof href === 'string') return href
    const query = new URLSearchParams()
    for (const [key, value] of Object.entries(href.query ?? {})) {
        if (value == null) continue
        if (Array.isArray(value)) {
            for (const item of value) query.append(key, String(item))
        } else {
            query.set(key, String(value))
        }
    }
    const search = query.toString()
    return `${href.pathname ?? ''}${search ? `?${search}` : ''}${href.hash ?? ''}`
}

export function useRouter() {
    return useMemo(
        () => ({
            push: (href: NavigationHref, _options?: NavigationOptions) => history.push(hrefToString(href)),
            replace: (href: NavigationHref, _options?: NavigationOptions) => history.replace(hrefToString(href)),
            back: () => history.back(),
            forward: () => history.forward(),
            refresh: () => history.go(0),
            prefetch: (_href: NavigationHref) => undefined
        }),
        []
    )
}

export function usePathname() {
    return useLocation().pathname
}

export function useSearchParams() {
    const {search} = useLocation()
    return useMemo(() => new URLSearchParams(search), [search])
}

export function useParams<
    T extends Record<string, string | string[] | undefined> = Record<string, string | string[] | undefined>
>() {
    return useUmiParams() as T
}
