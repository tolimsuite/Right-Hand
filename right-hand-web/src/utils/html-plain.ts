import {translate as translateGlobal} from '@/locales'
import {localeMessageValues} from '@/locales/locale-values'

const TAG_RE = /<[^>]+>/g

export function htmlToPlainText(html: string): string {
    if (!html) return ''
    return html
        .replace(TAG_RE, '')
        .replace(/&nbsp;/gi, ' ')
        .replace(/&lt;/g, '<')
        .replace(/&gt;/g, '>')
        .replace(/&amp;/g, '&')
        .replace(/&quot;/g, '"')
        .replace(/\s+/g, ' ')
        .trim()
}

export function htmlPlainTextLength(html: string): number {
    return htmlToPlainText(html).length
}

export const STORY_SCRIPT_MAX_CHARS_MOVIE = 10_000

export const STORY_SCRIPT_MAX_CHARS_SERIES = 100_000

export const EDIT_ASSET_PROMPT_MAX_CHARS = 100_000

export function plainPureTextCharCount(text: string): number {
    if (!text) return 0
    const matches = text.match(/[\p{L}\p{N}]/gu)
    return matches?.length ?? 0
}

export function htmlPureTextCharCount(html: string): number {
    return plainPureTextCharCount(htmlToPlainPreserveLineBreaks(html))
}

export function isHtmlContentEmpty(html: string): boolean {
    return htmlPlainTextLength(html) === 0
}

export function looksLikeHtmlFragment(s: string): boolean {
    return /<\/?[a-z][\w-]*\b/i.test(s)
}

export function looksLikeMarkdown(s: string): boolean {
    const t = (s || '').trim()
    if (!t) return false
    return /^(#{1,6}\s|[-*+]\s|\d+\.\s|>\s)|(\n|^)(#{1,6}\s|[-*+]\s|\d+\.\s|>\s)|\*\*[^*\n]+\*\*|__[^_\n]+__/.test(
        t
    )
}

const STORY_SCRIPT_SECTION_LABELS = [
    'components.supporting.utils.html.plain.section.script_content',
    'components.supporting.utils.html.plain.section.image_description',
    'components.supporting.utils.html.plain.section.narrative_function',
    'components.supporting.utils.html.plain.section.time_position',
    'components.supporting.utils.html.plain.section.reference_info',
    'components.supporting.utils.html.plain.section.camera_angle',
    'components.supporting.utils.html.plain.section.sound_effects'
].flatMap(localeMessageValues)

function decodeHtmlEntities(s: string): string {
    return s
        .replace(/&nbsp;/gi, ' ')
        .replace(/&lt;/g, '<')
        .replace(/&gt;/g, '>')
        .replace(/&amp;/g, '&')
        .replace(/&quot;/g, '"')
}

function escapeHtml(s: string): string {
    return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
}

export function htmlToPlainPreserveLineBreaks(html: string): string {
    if (!html) return ''
    let s = html
        .replace(/<\/p>\s*<p[^>]*>/gi, '\n')
        .replace(/<br\s*\/?>/gi, '\n')
        .replace(/<\/div>\s*<div[^>]*>/gi, '\n')
        .replace(/<\/li>\s*<li[^>]*>/gi, '\n')
    s = s
        .replace(/<[^>]+>/g, '')
        .replace(/&nbsp;/gi, ' ')
        .replace(/&lt;/g, '<')
        .replace(/&gt;/g, '>')
        .replace(/&amp;/g, '&')
        .replace(/&quot;/g, '"')
    return s
        .split('\n')
        .map((line) => line.replace(/\s+/g, ' ').trim())
        .join('\n')
        .replace(/\n{3,}/g, '\n\n')
        .trim()
}

function htmlToMarkdownViaRegex(html: string): string {
    const s = html
        .replace(/<br\s*\/?>/gi, '\n')
        .replace(/<\/p>\s*<p[^>]*>/gi, '\n\n')
        .replace(/<\/div>\s*<div[^>]*>/gi, '\n\n')
        .replace(/<h([1-6])[^>]*>/gi, (_, n) => `${'#'.repeat(Number(n))} `)
        .replace(/<\/h[1-6]>/gi, '\n\n')
        .replace(/<\/li>\s*<li[^>]*>/gi, '\n')
        .replace(/<li[^>]*>/gi, '- ')
        .replace(/<\/(ul|ol)>/gi, '\n\n')
        .replace(/<(ul|ol)[^>]*>/gi, '')
        .replace(/<blockquote[^>]*>/gi, '> ')
        .replace(/<\/blockquote>/gi, '\n\n')
        .replace(/<(strong|b)[^>]*>/gi, '**')
        .replace(/<\/(strong|b)>/gi, '**')
        .replace(/<(em|i)[^>]*>/gi, '*')
        .replace(/<\/(em|i)>/gi, '*')
        .replace(/<(s|del)[^>]*>/gi, '~~')
        .replace(/<\/(s|del)>/gi, '~~')
        .replace(/<[^>]+>/g, '')
    return decodeHtmlEntities(s)
        .replace(/\n{3,}/g, '\n\n')
        .trim()
}

function htmlToMarkdownViaDom(html: string): string {
    const root = document.createElement('div')
    root.innerHTML = html

    function inline(node: Node): string {
        if (node.nodeType === Node.TEXT_NODE) {
            return decodeHtmlEntities(node.textContent || '')
        }
        if (node.nodeType !== Node.ELEMENT_NODE) return ''
        const el = node as HTMLElement
        const tag = el.tagName.toLowerCase()
        const inner = Array.from(el.childNodes).map(inline).join('')
        switch (tag) {
            case 'br':
                return '\n'
            case 'strong':
            case 'b':
                return inner ? `**${inner}**` : ''
            case 'em':
            case 'i':
                return inner ? `*${inner}*` : ''
            case 'u':
                return inner ? `<u>${inner}</u>` : ''
            case 's':
            case 'del':
                return inner ? `~~${inner}~~` : ''
            default:
                return inner
        }
    }

    function block(node: Node): string {
        if (node.nodeType === Node.TEXT_NODE) {
            const t = decodeHtmlEntities(node.textContent || '').trim()
            return t ? `${t}\n\n` : ''
        }
        if (node.nodeType !== Node.ELEMENT_NODE) return ''
        const el = node as HTMLElement
        const tag = el.tagName.toLowerCase()
        switch (tag) {
            case 'p': {
                const text = Array.from(el.childNodes)
                    .map(inline)
                    .join('')
                    .replace(/\n+$/, '')
                if (!text.trim()) return '\n'
                return `${text}\n\n`
            }
            case 'h1':
            case 'h2':
            case 'h3':
            case 'h4':
            case 'h5':
            case 'h6': {
                const level = Number(tag[1])
                const text = Array.from(el.childNodes).map(inline).join('').trim()
                return text ? `${'#'.repeat(level)} ${text}\n\n` : ''
            }
            case 'blockquote': {
                const text = Array.from(el.childNodes)
                    .map(block)
                    .join('')
                    .trim()
                if (!text) return ''
                return `${text
                    .split('\n')
                    .map((line) => `> ${line}`)
                    .join('\n')}\n\n`
            }
            case 'ul':
            case 'ol': {
                let idx = 0
                return (
                    Array.from(el.children)
                        .filter((c) => c.tagName.toLowerCase() === 'li')
                        .map((li) => {
                            idx += 1
                            const prefix = tag === 'ol' ? `${idx}. ` : '- '
                            const text = Array.from(li.childNodes).map(inline).join('').trim()
                            return `${prefix}${text}`
                        })
                        .join('\n') + '\n\n'
                )
            }
            case 'div':
                return Array.from(el.childNodes).map(block).join('')
            default:
                return Array.from(el.childNodes).map(block).join('')
        }
    }

    return Array.from(root.childNodes)
        .map(block)
        .join('')
        .replace(/\n{3,}/g, '\n\n')
        .trim()
}

export function htmlToMarkdownForStoryScript(html: string): string {
    const raw = (html || '').trim()
    if (!raw) return ''
    if (!looksLikeHtmlFragment(raw)) return raw
    if (typeof document !== 'undefined') {
        try {
            return htmlToMarkdownViaDom(raw)
        } catch {
            return htmlToMarkdownViaRegex(raw)
        }
    }
    return htmlToMarkdownViaRegex(raw)
}

function applyInlineMarkdown(line: string): string {
    return applyEscapedInlineMarkdown(escapeHtml(line))
}

function applyEscapedInlineMarkdown(escaped: string): string {
    let s = escaped
    s = s.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
    s = s.replace(/\*([^*]+)\*/g, '<em>$1</em>')
    s = s.replace(/~~([^~]+)~~/g, '<s>$1</s>')
    s = s.replace(/&lt;u&gt;([^&]*)&lt;\/u&gt;/g, '<u>$1</u>')
    return s
}

function applyAssistantTableInlineMarkdown(line: string): string {
    let escaped = '', previous = 0, codeMarkerLength = 0
    const literal = (text: string) => codeMarkerLength
        ? text.replace(/[&<>*~]/g, character => `&#${character.charCodeAt(0)};`)
        : escapeHtml(text)
    for (const match of line.matchAll(/`+|<br[ \t]*\/?>/gi)) {
        const index = match.index ?? 0
        escaped += literal(line.slice(previous, index))
        const token = match[0]
        let slashes = 0
        for (let cursor = index - 1; cursor >= 0 && line[cursor] === '\\'; cursor -= 1) slashes += 1
        if (token.startsWith('`')) {
            if (codeMarkerLength === token.length) codeMarkerLength = 0
            else if (!codeMarkerLength && slashes % 2 === 0) codeMarkerLength = token.length
            escaped += token
        } else escaped += !codeMarkerLength && slashes % 2 === 0 ? '<br/>' : literal(token)
        previous = index + token.length
    }
    escaped += literal(line.slice(previous))
    return applyEscapedInlineMarkdown(escaped)
}

interface SafeMarkdownRenderOptions {
    assistantFences?: boolean
    assistantSections?: boolean
    assistantTables?: boolean
}

function splitMarkdownTableRow(line: string): string[] | null {
    let value = line.trim()
    if (!value.includes('|')) return null
    if (value.startsWith('|')) value = value.slice(1)
    if (value.endsWith('|') && !value.endsWith('\\|')) value = value.slice(0, -1)
    const cells: string[] = []
    let cell = ''
    for (let index = 0; index < value.length; index += 1) {
        const character = value[index]
        if (character === '\\' && value[index + 1] === '|') {
            cell += '|'
            index += 1
        } else if (character === '|') {
            cells.push(cell.trim())
            cell = ''
        } else {
            cell += character
        }
    }
    cells.push(cell.trim())
    return cells.length >= 2 ? cells : null
}

function assistantMarkdownTable(lines: string[], start: number): { html: string; next: number } | null {
    const headers = splitMarkdownTableRow(lines[start] || '')
    const separators = splitMarkdownTableRow(lines[start + 1] || '')
    if (!headers || !separators || headers.length !== separators.length || headers.length > 12
        || !separators.every(cell => /^:?-{3,}:?$/.test(cell))) return null
    const rows: string[][] = []
    let next = start + 2
    while (next < lines.length && lines[next].trim()) {
        const cells = splitMarkdownTableRow(lines[next])
        if (!cells || cells.length > headers.length) break
        rows.push([...cells, ...Array<string>(headers.length - cells.length).fill('')])
        next += 1
        if (rows.length > 200) return null
    }
    const head = `<thead><tr>${headers.map(cell => `<th scope="col">${applyAssistantTableInlineMarkdown(cell)}</th>`).join('')}</tr></thead>`
    const body = rows.length ? `<tbody>${rows.map(row => `<tr>${row.map(cell => `<td>${applyAssistantTableInlineMarkdown(cell)}</td>`).join('')}</tr>`).join('')}</tbody>` : ''
    return {
        html: translateGlobal('components.supporting.utils.html.plain.4e5b3f54', {
            p0: (head) ?? '',
            p1: (body) ?? ''
        }), next
    }
}

function assistantMarkdownFence(lines: string[], start: number): { html: string; next: number } | null {
    const opening = /^\s*(`{3,}|~{3,})[ \t]*([A-Za-z0-9_.+-]{1,64})?[ \t]*$/.exec((lines[start] || '').replace(/\r$/, ''))
    if (!opening) return null
    const marker = opening[1]
    const closing = new RegExp(`^\\s*${marker[0]}{${marker.length},}\\s*$`)
    const content: string[] = []
    let next = start + 1
    while (next < lines.length && !closing.test(lines[next].replace(/\r$/, ''))) {
        content.push(lines[next].replace(/\r$/, ''))
        next += 1
    }
    if (next < lines.length) next += 1
    const language = opening[2] ? translateGlobal('components.supporting.utils.html.plain.a4165ae6', {p0: (opening[2]) ?? ''}) : ''
    return {
        html: translateGlobal('components.supporting.utils.html.plain.e572008e', {
            p0: (language) ?? '',
            p1: (escapeHtml(content.join('\n'))) ?? ''
        }), next
    }
}

function markdownHeading(line: string, assistantSections?: boolean) {
    const atx = /^(#{1,6})\s+(.+)$/.exec(line)
    if (atx) return {level: atx[1].length, text: atx[2]}
    const label = assistantSections ? /^\*\*([^*]{1,60}[：:])\*\*$/.exec(line.trim()) : null
    return label ? {level: 2, text: label[1]} : null
}

function safeMarkdownToHtml(md: string, options: SafeMarkdownRenderOptions = {}): string {
    const t = (md || '').trim()
    if (!t) return ''

    const lines = t.split('\n')
    const blocks: string[] = []
    let i = 0

    while (i < lines.length) {
        const line = lines[i]
        if (!line.trim()) {
            i += 1
            continue
        }

        const fence = options.assistantFences ? assistantMarkdownFence(lines, i) : null
        if (fence) {
            blocks.push(fence.html)
            i = fence.next
            continue
        }

        const table = options.assistantTables ? assistantMarkdownTable(lines, i) : null
        if (table) {
            blocks.push(table.html)
            i = table.next
            continue
        }

        const heading = markdownHeading(line, options.assistantSections)
        if (heading) {
            const {level, text} = heading
            blocks.push(`<h${level}>${applyInlineMarkdown(text)}</h${level}>`)
            i += 1
            continue
        }

        if (/^>\s?/.test(line)) {
            const quoteLines: string[] = []
            while (i < lines.length && /^>\s?/.test(lines[i])) {
                quoteLines.push(lines[i].replace(/^>\s?/, ''))
                i += 1
            }
            blocks.push(
                `<blockquote><p>${quoteLines.map(applyInlineMarkdown).join('<br/>')}</p></blockquote>`
            )
            continue
        }

        if (/^[-*+]\s/.test(line) || /^\d+\.\s/.test(line)) {
            const items: string[] = []
            const ordered = /^\d+\.\s/.test(line)
            while (i < lines.length && (/^[-*+]\s/.test(lines[i]) || /^\d+\.\s/.test(lines[i]))) {
                items.push(lines[i].replace(/^([-*+]|\d+\.)\s+/, ''))
                i += 1
            }
            const tag = ordered ? 'ol' : 'ul'
            blocks.push(
                `<${tag}>${items.map((it) => `<li>${applyInlineMarkdown(it)}</li>`).join('')}</${tag}>`
            )
            continue
        }

        const paraLines: string[] = []
        while (i < lines.length && lines[i].trim()) {
            if (paraLines.length && ((options.assistantFences && assistantMarkdownFence(lines, i))
                || (options.assistantTables && assistantMarkdownTable(lines, i))
                || (options.assistantSections && (markdownHeading(lines[i], true) || /^(?:>|[-*+]\s|\d+\.\s)/.test(lines[i]))))) break
            paraLines.push(lines[i])
            i += 1
        }
        blocks.push(`<p>${paraLines.map(applyInlineMarkdown).join('<br/>')}</p>`)
    }

    return blocks.join('')
}

export function markdownToStoryScriptEditorHtml(md: string): string {
    return safeMarkdownToHtml(md)
}

export function markdownToAssistantConversationHtml(md: string): string {
    return safeMarkdownToHtml(md, {assistantFences: true, assistantTables: true, assistantSections: true})
}

export function normalizeLegacyStoryScriptPlain(text: string): string {
    const t = (text || '').trim()
    if (!t || /\n/.test(t)) return t
    let s = t
    for (const label of STORY_SCRIPT_SECTION_LABELS) {
        s = s.replace(new RegExp(label, 'g'), `\n${label}`)
    }
    return s.replace(/^\n+/, '').trim()
}

export function scriptApiTextToEditorHtml(text: string): string {
    const t = normalizeLegacyStoryScriptPlain((text || '').trim())
    if (!t) return ''
    if (looksLikeHtmlFragment(t)) return t
    if (looksLikeMarkdown(t)) return markdownToStoryScriptEditorHtml(t)
    const esc = t
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
    return `<p>${esc.replace(/\n/g, '<br/>')}</p>`
}

export function storyScriptOriginalTextForApi(html: string): string {
    return htmlToMarkdownForStoryScript(html)
}

export function resolveStoryScriptEditorHtmlAfterApiLoad(
    apiText: string,
    previousEditorHtml: string
): string {
    const text = (apiText || '').trim()
    if (!text) return ''
    const prev = (previousEditorHtml || '').trim()
    if (
        prev &&
        looksLikeHtmlFragment(prev) &&
        storyScriptOriginalTextForApi(prev) === storyScriptOriginalTextForApi(text)
    ) {
        return prev
    }
    return scriptApiTextToEditorHtml(text)
}
