export function nodeVisualElement(node: HTMLElement): HTMLElement {
    return (
        node.querySelector<HTMLElement>('.node-card, .group-card') ??
        node.querySelector<HTMLElement>('.image-node-preview, .node-card__preview') ??
        node
    )
}

export function nodeVisualRect(node: HTMLElement): DOMRect {
    const rect = nodeVisualElement(node).getBoundingClientRect()
    return rect.width > 0 && rect.height > 0 ? rect : node.getBoundingClientRect()
}
