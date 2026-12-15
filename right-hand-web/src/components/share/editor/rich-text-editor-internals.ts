import type QuillDelta from 'quill-delta'


type DeltaCtor = typeof QuillDelta

export function protectedEmbedMultiset(delta: {
    ops: ReadonlyArray<{ insert?: unknown }>
}): Map<string, number> {
    const m = new Map<string, number>()
    for (const op of delta.ops) {
        const ins = op.insert
        if (ins == null || typeof ins !== 'object' || Array.isArray(ins)) continue
        if ('characterSettingKey' in ins) {
            const k = `k:${String((ins as { characterSettingKey: string }).characterSettingKey)}`
            m.set(k, (m.get(k) ?? 0) + 1)
        }
        if ('characterSettingSection' in ins) {
            const k = `s:${String((ins as { characterSettingSection: string }).characterSettingSection)}`
            m.set(k, (m.get(k) ?? 0) + 1)
        }
    }
    return m
}

export function protectedMultisetLost(
    before: Map<string, number>,
    after: Map<string, number>
): boolean {
    for (const [key, c] of before) {
        if ((after.get(key) ?? 0) < c) return true
    }
    return false
}

export function deltaHasPositiveDelete(
    delta: { ops?: ReadonlyArray<{ delete?: number }> } | null | undefined
): boolean {
    if (!delta?.ops) return false
    return delta.ops.some((op) => typeof op.delete === 'number' && op.delete > 0)
}

export function protectedStructureFingerprint(html: string): string {
    if (typeof window === 'undefined' || !html?.trim()) return ''
    try {
        const doc = new DOMParser().parseFromString(`<div id="scp-fp">${html}</div>`, 'text/html')
        const root = doc.getElementById('scp-fp')
        if (!root) return ''
        const keys = [...root.querySelectorAll('.scp-char-setting-key')].map((e) =>
            (e.textContent ?? '').trim()
        )
        const secs = [...root.querySelectorAll('.scp-char-setting-section')].map((e) =>
            (e.textContent ?? '').trim()
        )
        const pack = (arr: string[], p: string) =>
            arr
                .filter(Boolean)
                .map((t) => `${p}:${t}`)
                .sort()
                .join('|')
        return `${pack(keys, 'k')}##${pack(secs, 's')}`
    } catch {
        return html
    }
}

const PASTE_TEXT_COLOR = 'var(--ant-color-text)'

export function stripExternalPasteAttrs(attrs?: Record<string, unknown>) {
    const next: Record<string, unknown> = {...(attrs ?? {})}
    delete next.background
    delete next['background-color']
    delete next.color
    next.color = PASTE_TEXT_COLOR
    return next
}

export function normalizeClipboardDelta(
    Delta: DeltaCtor,
    delta: InstanceType<DeltaCtor>
): InstanceType<DeltaCtor> {
    const d = new Delta()
    for (const op of delta.ops) {
        const ins = op.insert
        if (ins !== undefined && ins !== null) {
            if (typeof ins === 'string') {
                d.insert(ins, stripExternalPasteAttrs(op.attributes))
            } else {
                d.insert(ins, op.attributes ? stripExternalPasteAttrs(op.attributes) : op.attributes)
            }
        } else if (op.retain !== undefined) {
            d.retain(
                op.retain as number,
                op.attributes ? stripExternalPasteAttrs(op.attributes) : op.attributes
            )
        } else if (op.delete !== undefined) {
            d.delete(op.delete as number)
        }
    }
    return d
}

export function sanitizePastedHtml(html: string): string {
    if (!html?.trim()) return html
    try {
        const doc = new DOMParser().parseFromString(html, 'text/html')
        doc.body.querySelectorAll<HTMLElement>('*').forEach((el) => {
            el.style.removeProperty('background')
            el.style.removeProperty('background-color')
            el.style.removeProperty('-webkit-text-fill-color')
            el.style.removeProperty('color')
            el.removeAttribute('bgcolor')
        })
        return doc.body.innerHTML
    } catch {
        return html
    }
}
