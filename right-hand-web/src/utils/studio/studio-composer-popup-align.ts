const aligners = new Set<() => void>()

export function registerStudioComposerPopupAlign(align: () => void): () => void {
  aligners.add(align)
  return () => {
    aligners.delete(align)
  }
}

export function realignStudioComposerPopups(): void {
  for (const align of aligners) align()
}
