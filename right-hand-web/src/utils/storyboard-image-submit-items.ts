import {translate as translateGlobal} from '@/locales'
import type {StoryboardImageGenerateItemResult} from '@/types/business-api'

export function formatStoryboardImageSubmitRejections(
    items?: StoryboardImageGenerateItemResult[] | null
): string | null {
    if (!items?.length) return null
    const rejected = items.filter((item) => item && item.accepted === false)
    if (!rejected.length) return null
    const reasons = rejected
        .map((item) => {
            const sid = Number(item.storyboardId)
            const reason = String(item.reason || '').trim()
            if (!Number.isFinite(sid) || sid <= 0) return reason
            return reason
                ? translateGlobal('components.supporting.utils.storyboard.image.submit.items.8e93f51f', {
                      p0: sid ?? '',
                      p1: reason ?? ''
                  })
                : translateGlobal('components.supporting.utils.storyboard.image.submit.items.87e98894', {p0: sid ?? ''})
        })
        .filter(Boolean)
    return reasons.length ? reasons.join(translateGlobal('components.shared.9b091a81')) : null
}
