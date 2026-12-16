'use client'

import {useTranslation} from '@/locales'
import {useHorizontalScrollTabs} from '@/hooks/use-horizontal-scroll-tabs'
import {LeftOutlined, RightOutlined} from '@ant-design/icons'
import {forwardRef, type ReactNode, useImperativeHandle} from 'react'
import './horizontal-scroll-tab-bar-styles'

export interface HorizontalScrollTabBarProps {
    rootClass?: string
    trackClass?: string
    children?: ReactNode
    suffix?: ReactNode
}

export interface HorizontalScrollTabBarHandle {
    scrollItemIntoView: (selector: string, behavior?: ScrollBehavior, padding?: number) => void
    refresh: () => void
    updateArrows: () => void
}

export const HorizontalScrollTabBar = forwardRef<HorizontalScrollTabBarHandle, HorizontalScrollTabBarProps>(
    function HorizontalScrollTabBar({rootClass = '', trackClass = '', children, suffix}, ref) {
        const translate = useTranslation()
        const {
            scrollerRef,
            showLeftArrow,
            showRightArrow,
            onScroll,
            scrollByPage,
            scrollItemIntoView,
            refresh,
            updateArrows
        } = useHorizontalScrollTabs()

        useImperativeHandle(ref, () => ({scrollItemIntoView, refresh, updateArrows}), [
            scrollItemIntoView,
            refresh,
            updateArrows
        ])

        return (
            <div className={`h-scroll-tab-bar${rootClass ? ` ${rootClass}` : ''}`}>
                <button
                    type="button"
                    className="h-scroll-tab-bar__arrow h-scroll-tab-bar__arrow--left"
                    aria-label={translate('components.share.feedback.horizontal.scroll.tab.bar.fd6dfdf1')}
                    style={showLeftArrow ? undefined : {display: 'none'}}
                    onClick={() => scrollByPage(-1)}
                >
                    <LeftOutlined />
                </button>

                <div
                    ref={scrollerRef as React.RefObject<HTMLDivElement>}
                    className="h-scroll-tab-bar__viewport"
                    onScroll={onScroll}
                >
                    <div className={`h-scroll-tab-bar__track${trackClass ? ` ${trackClass}` : ''}`}>{children}</div>
                </div>

                <button
                    type="button"
                    className="h-scroll-tab-bar__arrow h-scroll-tab-bar__arrow--right"
                    aria-label={translate('components.share.feedback.horizontal.scroll.tab.bar.65b8705a')}
                    style={showRightArrow ? undefined : {display: 'none'}}
                    onClick={() => scrollByPage(1)}
                >
                    <RightOutlined />
                </button>

                {suffix ? <div className="h-scroll-tab-bar__suffix">{suffix}</div> : null}
            </div>
        )
    }
)

export default HorizontalScrollTabBar
