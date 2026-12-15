export type Step3FormAssetTab = 'character' | 'prop'

export type ParsedFormEditorScopeKey = {
    tab: Step3FormAssetTab
    assetIndex: number
    formIndex: number
}

export function buildFormSlotKey(assetIndex: number, formIndex: number): string {
    return `${assetIndex}-${formIndex}`
}

export function buildFormEditorScopeKey(
    tab: Step3FormAssetTab,
    assetIndex: number,
    formIndex: number
): string {
    return `${tab}-${assetIndex}-${formIndex}`
}

export function formSlotKeyToEditorScopeKey(
    tab: Step3FormAssetTab,
    slotKey: string
): string | null {
    const bare = parseBareFormSlotKey(slotKey)
    if (!bare) return null
    return buildFormEditorScopeKey(tab, bare.assetIndex, bare.formIndex)
}

export function parseFormEditorScopeKey(key: string): ParsedFormEditorScopeKey | null {
    const raw = String(key || '').trim()
    const m = raw.match(/^(character|prop)-(\d+)-(\d+)$/i)
    if (!m) return null
    return {
        tab: m[1].toLowerCase() as Step3FormAssetTab,
        assetIndex: Number(m[2]),
        formIndex: Number(m[3])
    }
}

export function parseBareFormSlotKey(
    key: string
): { assetIndex: number; formIndex: number } | null {
    const raw = String(key || '').trim()
    if (!/^\d+-\d+$/.test(raw)) return null
    const [a, f] = raw.split('-')
    const assetIndex = Number(a)
    const formIndex = Number(f)
    if (!Number.isFinite(assetIndex) || !Number.isFinite(formIndex)) return null
    return {assetIndex, formIndex}
}

export function isLegacyBareFormSlotScopeKey(key: string): boolean {
    return parseBareFormSlotKey(key) != null
}

export function formEditorScopeKeyToSlotKey(key: string): string | null {
    const parsed = parseFormEditorScopeKey(key)
    if (parsed) return buildFormSlotKey(parsed.assetIndex, parsed.formIndex)
    const bare = parseBareFormSlotKey(key)
    if (bare) return buildFormSlotKey(bare.assetIndex, bare.formIndex)
    return null
}

export function legacyBareFormSlotAliasOf(editorScopeKey: string): string | null {
    const parsed = parseFormEditorScopeKey(editorScopeKey)
    if (!parsed) return null
    return buildFormSlotKey(parsed.assetIndex, parsed.formIndex)
}
