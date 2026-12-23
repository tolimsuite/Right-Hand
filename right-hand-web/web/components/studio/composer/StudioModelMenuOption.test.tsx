import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import { mapUserModelListItemToModelOption } from '~/utils/userModelOption'
import { StudioModelMenuOption } from './StudioModelMenuOption'

function videoModel(overrides: Partial<UserModelListItem> = {}): UserModelListItem {
  return {
    id: 1,
    modelCode: 'custom-model-happywan',
    modelName: 'HappyWan 视频模型',
    description: 'HappyWan 视频模型，支持文生与图生视频。',
    providerName: 'tencentHub',
    modelType: 'video',
    parameterSchema: [],
    parameterRules: [],
    ...overrides,
  }
}

const render = (item: UserModelListItem) => renderToStaticMarkup(createElement(StudioModelMenuOption, { item, selected: false, onSelect: () => undefined }))

describe('StudioModelMenuOption', () => {
  it('shows the formal model name and its own description instead of provider or code', () => {
    const html = render(videoModel())
    const visible = html.replace(/<[^>]+>/g, ' ')
    expect(visible).toContain('HappyWan 视频模型')
    expect(visible).toContain('HappyWan 视频模型，支持文生与图生视频。')
    expect(visible).not.toContain('tencentHub')
    expect(visible).not.toContain('custom-model-happywan')
  })

  it('uses the configured model logo and a neutral monogram when it is missing', () => {
    const withLogo = render(videoModel({ modelName: 'Kling-Video-v4.5-preview', modelLogo: '/brand-icons/kling.png' }))
    expect(withLogo).toContain('src="/brand-icons/kling.png"')
    const withoutLogo = render(videoModel())
    expect(withoutLogo).toContain('studio-model-neutral-logo')
    expect(withoutLogo).not.toContain('<img')
    expect(withoutLogo).toContain('>H</span>')
  })

  it('carries the description through the shared option mapper', () => {
    const option = mapUserModelListItemToModelOption(videoModel())
    expect(option.name).toBe('HappyWan 视频模型')
    expect(option.desc).toBe('HappyWan 视频模型，支持文生与图生视频。')
  })
})
