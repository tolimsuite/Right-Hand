import type {UserModelListItem} from '@/types/business-api'

export function findModelByReference(
    models: readonly UserModelListItem[],
    reference: string | number | null | undefined
): UserModelListItem | null {
    const value = String(reference ?? '').trim()
    if (!value) return null
    const current = models.find((model) => model.modelCode === value || String(model.id) === value)
    if (current) return current
    const previous = models.filter(
        (model) => model.legacyModelCodes?.includes(value) || model.legacyModelIds?.some((id) => String(id) === value)
    )
    return previous.length === 1 ? previous[0] : null
}
