import {translate as translateGlobal} from '@/locales'

export const STUDIO_ASSET_LIBRARY_DISCLAIMER_TITLE_KEY =
    'components.utils.studio.disclaimer.fa043935'

export const STUDIO_ASSET_LIBRARY_DISCLAIMER_BODY_KEY =
    'components.utils.studio.disclaimer.1b79d033'

export function studioAssetLibraryDisclaimerTitle(): string {
    return translateGlobal(STUDIO_ASSET_LIBRARY_DISCLAIMER_TITLE_KEY)
}

export function studioAssetLibraryDisclaimerBody(): string {
    return translateGlobal(STUDIO_ASSET_LIBRARY_DISCLAIMER_BODY_KEY)
}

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
