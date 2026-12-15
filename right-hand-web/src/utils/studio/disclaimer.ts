export const STUDIO_ASSET_LIBRARY_DISCLAIMER_TITLE = '资料库使用声明'

export const STUDIO_ASSET_LIBRARY_DISCLAIMER_BODY =
  '你即将使用官方资料库中的图片、音频、视频、截取帧及真人真像参考。请确保你对上传内容拥有合法权利，且不会将资料用于违法、侵权或未经授权的人物形象商用。Right-Hand 对用户上传与生成结果的合规性不承担保证责任。继续使用即表示你已阅读并同意本声明。'

const STORAGE_PREFIX = 'right_hand:studio_asset_library_disclaimer:'

export function disclaimerStorageKey(userId: string | undefined): string {
  return `${STORAGE_PREFIX}${userId || 'anonymous'}`
}

export function hasSignedDisclaimer(
  storage: Pick<Storage, 'getItem'>,
  userId?: string
): boolean {
  return storage.getItem(disclaimerStorageKey(userId)) === 'accepted'
}

export function signDisclaimer(
  storage: Pick<Storage, 'setItem'>,
  userId?: string
): void {
  storage.setItem(disclaimerStorageKey(userId), 'accepted')
}
