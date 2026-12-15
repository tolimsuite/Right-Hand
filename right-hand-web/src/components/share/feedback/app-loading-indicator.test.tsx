import {createElement} from 'react'
import {renderToStaticMarkup} from 'react-dom/server'
import {expect, it} from 'vitest'
import {AppLoadingIndicator} from './app-loading-indicator'
import {RouteLoadingScreen} from './page-loading-overlay'

it('renders the brand mark, signal and two-line startup copy', () => {
    const html = renderToStaticMarkup(
        createElement(AppLoadingIndicator, {
            label: '正在打开创作空间',
            detail: '准备当前页面',
            brand: 'Right-Hand'
        })
    )

    expect(html).toContain('app-loading-indicator__mark')
    expect(html).toContain('app-loading-indicator__signal')
    expect(html).toContain('正在打开创作空间')
    expect(html).toContain('准备当前页面')
    expect(html).not.toContain('Right-Hand')
})

it('keeps the inline loader compact with a single status line', () => {
    const html = renderToStaticMarkup(
        createElement(AppLoadingIndicator, {
            label: '正在准备流程页面…',
            detail: '准备当前页面',
            brand: 'Right-Hand',
            inline: true
        })
    )

    expect(html).toContain('app-loading-indicator--inline')
    expect(html).toContain('app-loading-indicator__mark')
    expect(html).toContain('正在准备流程页面…')
    expect(html).not.toContain('app-loading-indicator__detail')
})

it('renders full-screen route loading with shared status semantics', () => {
    const html = renderToStaticMarkup(
        createElement(RouteLoadingScreen, {
            label: '正在进入创作流程…',
            detail: '准备当前页面',
            brand: 'Right-Hand'
        })
    )

    expect(html).toContain('route-overlay app-loading-screen')
    expect(html).toContain('role="status"')
    expect(html).toContain('aria-live="polite"')
    expect(html).toContain('aria-label="正在进入创作流程…，准备当前页面"')
    expect(html).toContain('准备当前页面')
})
