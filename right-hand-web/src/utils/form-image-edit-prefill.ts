export const FORM_IMAGE_REFERENCE_LIMIT = 4

export interface FormImageEditPrefillSource {
    promptText?: unknown
    referenceImages?: unknown
    imageUrl?: unknown
}

export interface FormImageEditPrefill {
    promptText: string
    sourceImages: Array<{ url: string }>
}

export interface SelectedFormImageSource {
    url?: unknown
    title?: unknown
    name?: unknown
}

export function resolveFormImageEditPrefill(
    source: FormImageEditPrefillSource | null | undefined,
    maxReferenceImages = FORM_IMAGE_REFERENCE_LIMIT
): FormImageEditPrefill {
    const rawPrompt = typeof source?.promptText === 'string' ? source.promptText : ''
    const promptText = rawPrompt.trim() ? rawPrompt : ''
    const limit = Math.max(0, Math.trunc(maxReferenceImages))
    const seen = new Set<string>()
    const sourceImages: Array<{ url: string }> = []

    if (Array.isArray(source?.referenceImages) && limit > 0) {
        for (const candidate of source.referenceImages) {
            if (typeof candidate !== 'string') continue
            const url = candidate.trim()
            if (!url || seen.has(url)) continue
            seen.add(url)
            sourceImages.push({url})
            if (sourceImages.length >= limit) break
        }
    }

    return {promptText, sourceImages}
}

export function resolveDialogueToolbarSourceImages(
    prefilled: Array<{ url: string; title?: string }>,
    selectedImage: SelectedFormImageSource | null | undefined
): Array<{ url: string; title?: string }> {
    if (prefilled.length > 0) return prefilled.map((item) => ({...item}))

    const url = typeof selectedImage?.url === 'string' ? selectedImage.url.trim() : ''
    if (!url) return []
    const rawTitle =
        typeof selectedImage?.title === 'string'
            ? selectedImage.title
            : typeof selectedImage?.name === 'string'
                ? selectedImage.name
                : ''
    const title = rawTitle.trim()
    return [{url, ...(title ? {title} : {})}]
}

export interface FormImageDialoguePrefillDecisionInput {
    modalOpen: boolean
    preserveComposer: boolean
    selectionChanged: boolean
    modalJustOpened: boolean
    currentInstructionPlain: string
    incomingPromptText: string
}

export function shouldApplyFormImageDialoguePrefill(
    input: FormImageDialoguePrefillDecisionInput
): boolean {
    if (!input.modalOpen) return false
    if (input.preserveComposer) return false
    if (input.modalJustOpened || input.selectionChanged) return true
    return !input.currentInstructionPlain.trim() && Boolean(input.incomingPromptText.trim())
}
