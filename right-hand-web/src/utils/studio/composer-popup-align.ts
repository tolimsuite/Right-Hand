const aligners = new Set<() => void>()

export function registerComposerPopupAlign(align: () => void): () => void {
    aligners.add(align)
    return () => {
        aligners.delete(align)
    }
}

export function realignComposerPopups(): void {
    for (const align of aligners) align()
}
