export function isMergedAssetUserOwned(sourceFlag: string | null | undefined): boolean {
    const flag = String(sourceFlag || '')
        .trim()
        .toLowerCase()
    return flag === 'custom' || flag === 'user'
}

export function isMergedAssetOfficial(sourceFlag: string | null | undefined): boolean {
    const flag = String(sourceFlag || '')
        .trim()
        .toLowerCase()
    return flag === 'official' || flag === 'offical'
}
