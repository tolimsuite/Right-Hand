import { afterEach, describe, expect, it, vi } from 'vitest'
import { resolveAssetCoverUrl } from './assetCoverUrl'

describe('resolveAssetCoverUrl', () => {
  afterEach(() => {
    vi.unstubAllEnvs()
  })

  it('routes RightHand profile and legacy asset covers through the dev proxy', () => {
    vi.stubEnv('NODE_ENV', 'development')
    expect(resolveAssetCoverUrl('/profile/aid/style/sample/1-linghu_01.jpg'))
      .toBe('/url/profile/aid/style/sample/1-linghu_01.jpg')
    expect(resolveAssetCoverUrl('/aid/style/sample/1-linghu_01.jpg'))
      .toBe('/url/profile/aid/style/sample/1-linghu_01.jpg')
  })

  it('keeps production profile paths and leaves external media URLs untouched', () => {
    vi.stubEnv('NODE_ENV', 'production')
    expect(resolveAssetCoverUrl('/profile/aid/style/sample/1-linghu_01.jpg'))
      .toBe('/profile/aid/style/sample/1-linghu_01.jpg')
    expect(resolveAssetCoverUrl('https://cdn.aidstudio.com.cn/aid/style/sample/1-linghu_01.jpg'))
      .toBe('https://cdn.aidstudio.com.cn/aid/style/sample/1-linghu_01.jpg')
  })

  it('returns an empty value for a missing cover', () => {
    expect(resolveAssetCoverUrl('')).toBe('')
    expect(resolveAssetCoverUrl(null)).toBe('')
  })
})
