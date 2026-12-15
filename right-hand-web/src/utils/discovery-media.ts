import type {PublicDiscoveryItem} from '@/types/business-api'

export function resolveDiscoveryCardCover(item: PublicDiscoveryItem): string {
    const coverUrl = String(item.coverUrl || '').trim()
    if (coverUrl) return coverUrl
    return item.mediaType === 'image' ? String(item.mediaUrl || '').trim() : ''
}

export function resolveDiscoveryDetailMediaUrl(item: PublicDiscoveryItem | null): string {
    return String(item?.mediaUrl || item?.coverUrl || '').trim()
}
