import {createElement} from 'react'
import {renderToStaticMarkup} from 'react-dom/server'
import {expect, it} from 'vitest'
import {LOCAL_STUDIO_CREDITS, StudioCreditMenuPanel} from './studio-credit-menu-panel'

it('shows local credits without account or login actions', () => {
    const html = renderToStaticMarkup(
        createElement(StudioCreditMenuPanel, {balance: LOCAL_STUDIO_CREDITS}),
    )

    expect(html).toContain('本地积分')
    expect(html).toContain('120')
    expect(html).toContain('不产生真实扣费')
    expect(html).not.toMatch(/登录|注册|账户设置|退出登录/)
})
