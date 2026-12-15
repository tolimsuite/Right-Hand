export function moveItemBeforeIndex<T>(items: T[], fromIndex: number, insertBeforeIndex: number): T[] {
    const len = items.length
    if (len <= 1) return [...items]
    if (fromIndex < 0 || fromIndex >= len) return [...items]
    if (insertBeforeIndex < 0 || insertBeforeIndex > len) return [...items]
    if (fromIndex === insertBeforeIndex) return [...items]
    const next = [...items]
    const [moved] = next.splice(fromIndex, 1)
    let at = insertBeforeIndex
    if (fromIndex < insertBeforeIndex) at = insertBeforeIndex - 1
    at = Math.max(0, Math.min(at, next.length))
    next.splice(at, 0, moved)
    return next
}
