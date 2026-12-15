export function mapRpsFormsToAlignedFormIds(
    forms: Array<{ id?: number | null } | null | undefined> | null | undefined
): number[] {
    return (forms ?? []).map((f) => {
        const n = Number(f?.id)
        return Number.isFinite(n) && n > 0 ? n : 0
    })
}

export function findAlignedFormIndexByFormId(
    formIds: Array<number | null | undefined> | null | undefined,
    formId: number
): number {
    const fid = Number(formId)
    if (!Number.isFinite(fid) || fid <= 0) return -1
    const ids = formIds ?? []
    for (let i = 0; i < ids.length; i++) {
        if (Number(ids[i]) === fid) return i
    }
    return -1
}
