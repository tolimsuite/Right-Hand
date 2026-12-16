import {translate as translateGlobal} from '@/locales'
import type {HomeBannerVO} from '@/types/business-api'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

export interface HomeAnnouncementItem {
    id: string
    title: string
    summary: string
    media: {type: 'image' | 'gif' | 'video'; url: string; cover: string} | null
    link: {href: string; external: boolean} | null
}

export function isHomeCanvasLaunchAnnouncement(item: Pick<HomeAnnouncementItem, 'title'>): boolean {
    return (
        matchesLocalizedPattern(item.title, 'components.utils.match.home_announcement.canvas_launch', 'i') &&
        matchesLocalizedPattern(item.title, 'components.utils.match.home_announcement.launch_words', 'i')
    )
}

function webUrl(value?: string | null, allowRelative = false) {
    const url = value?.trim() ?? ''
    try {
        const base = 'https://right-hand.invalid'
        if (allowRelative && url.startsWith('/') && !url.startsWith('//')) {
            const parsed = new URL(url, base)
            if (parsed.origin !== base || parsed.pathname.startsWith('//')) return ''
            return parsed.pathname + parsed.search + parsed.hash
        }
        const parsed = new URL(url)
        return parsed.protocol === 'https:' || parsed.protocol === 'http:' ? parsed.href : ''
    } catch {
        return ''
    }
}

export function mapHomeBannersToAnnouncements(banners: readonly HomeBannerVO[]): HomeAnnouncementItem[] {
    const items = new Map<string, HomeAnnouncementItem>()
    for (const banner of banners) {
        const id = String(banner.id)
        const title = banner.title?.trim()
        const summary = banner.summary?.trim() ?? ''
        const {bannerType: type, linkType} = banner
        const url = webUrl(banner.resourceUrl, true)
        const cover = webUrl(banner.coverUrl, true)
        const media =
            url && (type === 'image' || type === 'gif' || type === 'video')
                ? ({type, url, cover} as const)
                : cover
                  ? ({type: 'image', url: cover, cover: ''} as const)
                  : null
        const external = linkType === 'external'
        const href = external ? webUrl(banner.linkUrl) : linkType === 'internal' ? webUrl(banner.linkUrl, true) : ''
        const link = href && (external || href.startsWith('/')) ? {href, external} : null
        if (!/^\d+$/.test(id) || items.has(id) || (!title && !summary && !media)) continue
        items.set(id, {
            id,
            title: title || translateGlobal('components.supporting.utils.home.announcement.banners.4dccfc08'),
            summary,
            media,
            link
        })
    }
    return Array.from(items.values())
}

export function findLatestHomeAnnouncement(items: readonly HomeAnnouncementItem[]) {
    return items.reduce<HomeAnnouncementItem | null>(
        (latest, item) => (!latest || BigInt(item.id) > BigInt(latest.id) ? item : latest),
        null
    )
}
