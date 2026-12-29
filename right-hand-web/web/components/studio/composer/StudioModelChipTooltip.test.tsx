import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { StudioModelChipTooltipTitle } from './StudioModelChipTooltip'

const render = (label: string, description?: string | null) =>
  renderToStaticMarkup(createElement(StudioModelChipTooltipTitle, { label, description }))

describe('StudioModelChipTooltipTitle', () => {
  it('shows the selected model name and description together', () => {
    const html = render('Kimi K3.2 Flash', 'Kimi K3.2 Flash 文本模型，支持 100 万 tokens 上下文、图片与视频理解及深度思考。')
    const visible = html.replace(/<[^>]+>/g, ' ')
    expect(visible).toContain('Kimi K3.2 Flash')
    expect(visible).toContain('Kimi K3.2 Flash 文本模型，支持 100 万 tokens 上下文、图片与视频理解及深度思考。')
    expect(html).toContain('studio-model-chip-tooltip__desc')
  })

  it('renders only the model name when no description is configured', () => {
    expect(render('Kimi K3.2 Flash', '')).toBe('Kimi K3.2 Flash')
    expect(render('Kimi K3.2 Flash', '   ')).toBe('Kimi K3.2 Flash')
    expect(render('Kimi K3.2 Flash', null)).toBe('Kimi K3.2 Flash')
    expect(render('Kimi K3.2 Flash')).not.toContain('studio-model-chip-tooltip')
  })
})
