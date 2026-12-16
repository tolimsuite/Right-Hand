'use client'

import {useTranslation} from '@/locales'
import {usePathname} from 'next/navigation'
import {useEffect} from 'react'
import {loadPublicConfig, useAuthPublicConfig} from '@/hooks/use-auth-public-config'
import {setBaseSeo} from '@/utils/seo-head'

const DEFAULT_TITLE = 'Right-Hand'
const DEFAULT_FAVICON = '/favicon.svg'
const DEFAULT_APPLE_TOUCH_ICON = '/apple-touch-icon.png'

function upsertLink(rel: string, href: string, isSvgIcon: boolean) {
    const links = document.head.querySelectorAll<HTMLLinkElement>(`link[rel="${rel}"]`)
    if (links.length === 0) {
        const el = document.createElement('link')
        el.setAttribute('rel', rel)
        if (isSvgIcon) el.setAttribute('type', 'image/svg+xml')
        el.setAttribute('href', href)
        document.head.appendChild(el)
        return
    }
    links.forEach((el) => {
        if (isSvgIcon) {
            el.setAttribute('type', 'image/svg+xml')
        } else {
            el.removeAttribute('type')
        }
        el.setAttribute('href', href)
    })
}

export function usePublicSiteHead() {
    const translate = useTranslation()
    const {siteName, siteDescription, siteKeywords, faviconUrl} = useAuthPublicConfig()
    const pathname = usePathname()

    useEffect(() => {
        const route = pathname.replace(/\/+$/, '') || '/'
        const pageDefaults =
            route === '/faq'
                ? {
                      title: translate('components.supporting.hooks.use.public.site.head.6f4c90d6', {
                          p0: (siteName || DEFAULT_TITLE) ?? ''
                      }),
                      description: translate('components.supporting.hooks.use.public.site.head.9aedd872')
                  }
                : route === '/about'
                  ? {
                        title: translate('components.supporting.hooks.use.public.site.head.fbcb8cc0', {
                            p0: (siteName || DEFAULT_TITLE) ?? ''
                        }),
                        description: translate('components.supporting.hooks.use.public.site.head.7d8f610a')
                    }
                  : null
        const title = pageDefaults?.title || siteName || DEFAULT_TITLE
        const description =
            pageDefaults?.description ||
            siteDescription ||
            translate('components.supporting.hooks.use.public.site.head.default_description')
        const keywords = siteKeywords
        const iconHref = faviconUrl || DEFAULT_FAVICON
        const isSvgIcon = /\.svg(?:$|\?)/i.test(iconHref)
        const privateRoute =
            /^\/(?:admin|assets|billing|create|forgot-password|login|user|works|invite|mobile|index-legacy)(?:\/|$)/.test(
                pathname
            ) ||
            route === '/case' ||
            route === '/discovery'
        const robots = privateRoute ? 'noindex,nofollow' : 'index,follow'
        setBaseSeo({title, description, keywords, robots})
        upsertLink('icon', iconHref, isSvgIcon)
        upsertLink('apple-touch-icon', faviconUrl || DEFAULT_APPLE_TOUCH_ICON, Boolean(faviconUrl) && isSvgIcon)
    }, [siteName, siteDescription, siteKeywords, faviconUrl, pathname, translate])

    useEffect(() => {
        void loadPublicConfig()
    }, [])
}
