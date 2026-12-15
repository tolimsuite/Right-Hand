export interface ModelFreeStatusSource {
    isFree?: boolean | null
}

export function shouldShowModelFreeBadge(model: ModelFreeStatusSource): boolean {
    return model.isFree === true
}
