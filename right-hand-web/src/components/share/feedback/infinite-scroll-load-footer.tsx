import {useTranslation} from '@/locales'
import './infinite-scroll-load-footer-styles'

export interface InfiniteScrollLoadFooterProps {
    loading?: boolean
    hasMore?: boolean
    hasItems?: boolean
    loadingText?: string
    endText?: string
}

export function InfiniteScrollLoadFooter({
                                             loading = false,
                                             hasMore = true,
                                             hasItems = false,
                                             loadingText,
                                             endText
                                         }: InfiniteScrollLoadFooterProps) {
    const translate = useTranslation()
    const resolvedLoadingText =
        loadingText ??
        translate('components.share.feedback.infinite.scroll.load.footer.f54539fd')
    const resolvedEndText =
        endText ??
        translate('components.share.feedback.infinite.scroll.load.footer.3f79c315')
    if (loading) {
        return (
            <div
                className="infinite-scroll-load-footer flex items-center justify-center gap-[8px] pt-[14px] pb-[18px]"
                aria-live="polite"
            >
        <span
            className="infinite-scroll-load-footer__dots inline-flex items-center gap-[6px]"
            aria-hidden="true"
        >
          <span className="infinite-scroll-load-footer__dot"/>
          <span className="infinite-scroll-load-footer__dot"/>
          <span className="infinite-scroll-load-footer__dot"/>
        </span>
                <span className="infinite-scroll-load-footer__text text-[12px] text-[var(--ant-color-text-secondary)]">
          {resolvedLoadingText}
        </span>
            </div>
        )
    }

    if (!hasMore && hasItems) {
        return (
            <div
                className="infinite-scroll-load-footer infinite-scroll-load-footer--end flex items-center justify-center pt-[14px] pb-[18px] text-[12px] text-[var(--ant-color-text-secondary)]">
                {resolvedEndText}
            </div>
        )
    }

    return null
}
