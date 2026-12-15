export interface NestedAssetLibraryImportOptions<T> {
    closeAssetLibrary: () => void
    importAsset: (payload: T) => Promise<boolean>
    closeOwner: () => void
    payload: T
}

export async function runNestedAssetLibraryImport<T>(
    options: NestedAssetLibraryImportOptions<T>
): Promise<boolean> {
    options.closeAssetLibrary()
    const accepted = await options.importAsset(options.payload)
    if (!accepted) return false
    options.closeOwner()
    return true
}
