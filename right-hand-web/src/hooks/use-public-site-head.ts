'use client'

import { usePathname } from 'next/navigation'
import { useEffect } from 'react'
import { loadPublicConfig,useAuthPublicConfig } from '~/composables/use-auth-public-config'
import { setBaseSeo } from '~/utils/seo-head'
const DEFAULT_TITLE = 'Right-Hand'
const DEFAULT_DESCRIPTION = 'Right-Hand AI 视觉创作画布'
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
  const { siteName, siteDescription, siteKeywords, faviconUrl } = useAuthPublicConfig()
  const pathname = usePathname()

  useEffect(() => {
    const route = pathname.replace(/\/+$/, '') || '/'
    const pageDefaults = route === '/faq'
      ? { title: `常见问题 - ${siteName || DEFAULT_TITLE}`, description: '产品使用说明、常见问题与帮助中心' }
      : route === '/about'
        ? { title: `关于我们 - ${siteName || DEFAULT_TITLE}`, description: '了解产品、服务与创作平台' }
        : null
    const title = pageDefaults?.title || siteName || DEFAULT_TITLE
    const description = pageDefaults?.description || siteDescription || DEFAULT_DESCRIPTION
    const keywords = siteKeywords
    const iconHref = faviconUrl || DEFAULT_FAVICON
    const isSvgIcon = /\.svg(?:$|\?)/i.test(iconHref)
    const privateRoute = /^\/(?:admin|assets|billing|create|forgot-password|login|user|works|invite|mobile|index-legacy)(?:\/|$)/.test(pathname) || route === '/case' || route === '/discovery'
    const robots = privateRoute ? 'noindex,nofollow' : 'index,follow'
    setBaseSeo({ title, description, keywords, robots })
    upsertLink('icon', iconHref, isSvgIcon)
    upsertLink('apple-touch-icon', faviconUrl || DEFAULT_APPLE_TOUCH_ICON, Boolean(faviconUrl) && isSvgIcon)
  }, [siteName, siteDescription, siteKeywords, faviconUrl, pathname])

  useEffect(() => {
    void loadPublicConfig()
  }, [])
}
