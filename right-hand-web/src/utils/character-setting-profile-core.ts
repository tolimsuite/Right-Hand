import {translate as translateGlobal} from '@/locales'
import {localeMessageValues} from '@/locales/locale-values'
import zhCN from '@/locales/zh-CN/zh-CN'
import type {UserAssetRpsUpdateMainRequest} from '../types/business-api'
import {htmlToPlainText, scriptApiTextToEditorHtml} from './html-plain'

function zhText(key: string): string {
    return (zhCN as Record<string, string>)[key]
}

const SECTION_KEYS = {
    introduction: 'components.supporting.utils.character.setting.profile.core.5ac44449',
    alias: 'components.supporting.utils.character.setting.profile.core.dc865b3f',
    basic: 'components.supporting.utils.character.setting.profile.core.16236611',
    visualKeywords: 'components.supporting.utils.character.setting.profile.core.110778ad',
    personalityTags: 'components.supporting.utils.character.setting.profile.core.74b8935f',
    suggestedColors: 'components.supporting.utils.character.setting.profile.core.9bcf1c3d',
    primaryIdentifier: 'components.supporting.utils.character.setting.profile.core.7e7085db',
    variantList: 'components.supporting.utils.character.setting.profile.core.69a9e167',
    summary: 'components.supporting.utils.character.setting.profile.core.445d3f70',
    sceneVisual: 'components.supporting.utils.character.setting.profile.core.e4d03b9f',
    characterPlacement: 'components.supporting.utils.character.setting.profile.core.055eb946',
    crowd: 'components.supporting.utils.character.setting.profile.core.5bc6842a',
    propSummary: 'components.supporting.utils.character.setting.profile.core.6674c9ce',
    propVisual: 'components.supporting.utils.character.setting.profile.core.ebb33c3a'
} as const

export const CHARACTER_SETTING_SECTION = {
    introduction: zhText(SECTION_KEYS.introduction),
    alias: zhText(SECTION_KEYS.alias),
    basic: zhText(SECTION_KEYS.basic),
    visualKeywords: zhText(SECTION_KEYS.visualKeywords),
    personalityTags: zhText(SECTION_KEYS.personalityTags),
    suggestedColors: zhText(SECTION_KEYS.suggestedColors),
    primaryIdentifier: zhText(SECTION_KEYS.primaryIdentifier),
    variantList: zhText(SECTION_KEYS.variantList),
    summary: zhText(SECTION_KEYS.summary),
    sceneVisual: zhText(SECTION_KEYS.sceneVisual),
    characterPlacement: zhText(SECTION_KEYS.characterPlacement),
    crowd: zhText(SECTION_KEYS.crowd),
    propSummary: zhText(SECTION_KEYS.propSummary),
    propVisual: zhText(SECTION_KEYS.propVisual)
} as const

type SectionId = keyof typeof SECTION_KEYS

export const SCENE_SECTION_KEYS = new Set<string>([
    CHARACTER_SETTING_SECTION.summary,
    CHARACTER_SETTING_SECTION.sceneVisual,
    CHARACTER_SETTING_SECTION.characterPlacement,
    CHARACTER_SETTING_SECTION.crowd
])

export const PROP_SECTION_KEYS = new Set<string>([
    CHARACTER_SETTING_SECTION.propSummary,
    CHARACTER_SETTING_SECTION.propVisual
])

export const CHARACTER_SECTION_KEYS = new Set<string>([
    CHARACTER_SETTING_SECTION.introduction,
    CHARACTER_SETTING_SECTION.alias,
    CHARACTER_SETTING_SECTION.basic,
    CHARACTER_SETTING_SECTION.visualKeywords,
    CHARACTER_SETTING_SECTION.personalityTags,
    CHARACTER_SETTING_SECTION.suggestedColors,
    CHARACTER_SETTING_SECTION.primaryIdentifier,
    CHARACTER_SETTING_SECTION.variantList
])

export const CHARACTER_LOCKED_SECTION_TITLES = new Set<string>([
    CHARACTER_SETTING_SECTION.introduction,
    CHARACTER_SETTING_SECTION.basic,
    CHARACTER_SETTING_SECTION.visualKeywords,
    CHARACTER_SETTING_SECTION.personalityTags,
    CHARACTER_SETTING_SECTION.suggestedColors,
    CHARACTER_SETTING_SECTION.primaryIdentifier
])

const SECTION_TITLE_KEYS: Readonly<Record<string, string>> = Object.fromEntries(
    (Object.entries(SECTION_KEYS) as Array<[SectionId, string]>).map(([id, key]) => [
        CHARACTER_SETTING_SECTION[id],
        key
    ])
)

const SECTION_TITLE_ALIASES = new Map<string, string>()
for (const [id, key] of Object.entries(SECTION_KEYS) as Array<[SectionId, string]>) {
    const canonical = CHARACTER_SETTING_SECTION[id]
    for (const candidate of localeMessageValues(key)) SECTION_TITLE_ALIASES.set(candidate, canonical)
}

const BASIC_FIELD_KEYS = {
    gender: 'components.supporting.utils.character.setting.profile.core.d4231507',
    ageRange: 'components.supporting.utils.character.setting.profile.core.d5d0af4f',
    importance: 'components.supporting.utils.character.setting.profile.core.6e4c321c',
    archetype: 'components.supporting.utils.character.setting.profile.core.37f78627',
    eraPeriod: 'components.supporting.utils.character.setting.profile.core.eb20110e',
    occupation: 'components.supporting.utils.character.setting.profile.core.950a0151',
    costumeTier: 'components.supporting.utils.character.setting.profile.core.b15c36ac',
    socialClass: 'components.supporting.utils.character.setting.profile.core.fd99e2d6'
} as const

type CharacterBasicFieldLabel = keyof typeof BASIC_FIELD_KEYS

export const CHARACTER_BASIC_FIELD_LABELS = Object.values(BASIC_FIELD_KEYS).map(zhText)

function htmlToPlainPreserveLineBreaks(html: string): string {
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

function normalizeSectionTitleKey(title: string): string {
    return title
        .replace(/\s+/g, ' ')
        .trim()
        .replace(/[：:]+$/u, '')
        .trim()
}

function resolveSettingSectionTitle(title: string): string | undefined {
    return SECTION_TITLE_ALIASES.get(normalizeSectionTitleKey(title))
}

function localizeSettingSectionTitle(title: string): string {
    const key = SECTION_TITLE_KEYS[title]
    return key ? translateGlobal(key) : title
}

function localizedBasicFieldLabels(label: CharacterBasicFieldLabel): string[] {
    return Array.from(new Set(localeMessageValues(BASIC_FIELD_KEYS[label])))
}

function matchBasicFieldLabel(line: string, label: CharacterBasicFieldLabel): string | undefined {
    return localizedBasicFieldLabels(label).find((candidate) =>
        new RegExp(`^${escapeRe(candidate)}[：:]`).test(line.trim())
    )
}

function resolveBasicFieldLabel(line: string): CharacterBasicFieldLabel | undefined {
    return (Object.keys(BASIC_FIELD_KEYS) as CharacterBasicFieldLabel[]).find((label) =>
        Boolean(matchBasicFieldLabel(line, label))
    )
}

export function splitSettingHtmlBySectionTitles(html: string): Record<string, string> {
    const out: Record<string, string> = {}
    if (!html?.trim()) return out
    const reStrong = /<p[^>]*>\s*<strong[^>]*>\s*([^<]+?)\s*<\/strong>\s*<\/p>/gi
    const reSectionSpan = /<p[^>]*>\s*<span[^>]*\bscp-char-setting-section\b[^>]*>\s*([^<]+?)\s*<\/span>\s*<\/p>/gi
    const matches: {title: string; start: number; headerEnd: number}[] = []
    let m: RegExpExecArray | null
    while ((m = reStrong.exec(html)) !== null) {
        const title = resolveSettingSectionTitle(m[1])
        if (!title) continue
        matches.push({title, start: m.index, headerEnd: m.index + m[0].length})
    }
    while ((m = reSectionSpan.exec(html)) !== null) {
        const title = resolveSettingSectionTitle(m[1])
        if (!title) continue
        matches.push({title, start: m.index, headerEnd: m.index + m[0].length})
    }
    matches.sort((a, b) => a.start - b.start)
    for (let i = 0; i < matches.length; i++) {
        const bodyStart = matches[i].headerEnd
        const bodyEnd = i + 1 < matches.length ? matches[i + 1].start : html.length
        out[matches[i].title] = htmlToPlainPreserveLineBreaks(html.slice(bodyStart, bodyEnd))
    }
    return out
}

export function splitTagLikePlain(text: string): string[] {
    if (!text?.trim()) return []
    return text
        .split(/[,，、|/\n]+/)
        .map((s) => s.trim())
        .filter(Boolean)
}

export function sectionsLookStructuredFor(sections: Record<string, string>, keys: ReadonlySet<string>): boolean {
    return Object.keys(sections).some((k) => keys.has(k))
}

function matchCrowdSection(
    text: string,
    key: string,
    hasCrowd: 0 | 1
): Pick<UserAssetRpsUpdateMainRequest, 'hasCrowd' | 'crowdDescription'> | undefined {
    for (const label of localeMessageValues(key)) {
        if (text === label) return {hasCrowd, crowdDescription: ''}
        const match = text.match(new RegExp(`^${escapeRe(label)}\\s*[：:]\\s*(.*)$`, 'u'))
        if (match) return {hasCrowd, crowdDescription: (match[1] || '').trim()}
    }
    return undefined
}

export function parseSceneCrowdSection(
    text: string
): Pick<UserAssetRpsUpdateMainRequest, 'hasCrowd' | 'crowdDescription'> {
    const t = (text || '').trim()
    const empty: Pick<UserAssetRpsUpdateMainRequest, 'hasCrowd' | 'crowdDescription'> = {}
    if (!t) return empty
    return (
        matchCrowdSection(t, 'components.supporting.utils.character.setting.profile.core.crowd_present', 1) ??
        matchCrowdSection(t, 'components.supporting.utils.character.setting.profile.core.crowd_absent', 0) ?? {
            crowdDescription: t
        }
    )
}

export function parseCharacterBasicsSection(text: string): Partial<UserAssetRpsUpdateMainRequest> {
    const o: Partial<UserAssetRpsUpdateMainRequest> = {}
    if (!text?.trim()) return o

    const lines = text.split('\n').map((l) => l.replace(/\u200B/g, '').trim())

    const fields: Array<{
        field: CharacterBasicFieldLabel
        key: keyof UserAssetRpsUpdateMainRequest
        numeric?: boolean
    }> = [
        {field: 'gender', key: 'gender'},
        {field: 'ageRange', key: 'ageRange'},
        {field: 'importance', key: 'roleLevel'},
        {field: 'archetype', key: 'archetype'},
        {field: 'eraPeriod', key: 'eraPeriod'},
        {field: 'occupation', key: 'occupation'},
        {field: 'costumeTier', key: 'costumeTier', numeric: true},
        {field: 'socialClass', key: 'socialClass'}
    ]

    const startsFieldLabel = (line: string, label: CharacterBasicFieldLabel) =>
        Boolean(matchBasicFieldLabel(line, label))

    for (let i = 0; i < lines.length; i++) {
        const line = lines[i]
        if (!line) continue

        for (const {field, key, numeric} of fields) {
            const matchedLabel = matchBasicFieldLabel(line, field)
            if (!matchedLabel) continue

            const m = line.match(new RegExp(`^${escapeRe(matchedLabel)}[：:]\\s*(.*)$`))
            if (!m) continue

            const inlineRest = (m[1] || '').trim()

            if (inlineRest.length > 0) {
                if (numeric) {
                    const n = inlineRest.match(/^(\d+)$/)
                    if (n) (o as Record<string, unknown>)[key as string] = Number(n[1])
                } else {
                    ;(o as Record<string, string>)[key as string] = inlineRest
                }
            } else {
                let j = i + 1
                while (j < lines.length && lines[j] === '') j++
                if (j >= lines.length) {
                    if (!numeric) (o as Record<string, string>)[key as string] = ''
                } else {
                    const nextLine = lines[j]
                    const nextIsLabel = fields.some((f) => f.field !== field && startsFieldLabel(nextLine, f.field))
                    if (nextIsLabel) {
                        if (!numeric) (o as Record<string, string>)[key as string] = ''
                    } else if (numeric) {
                        const n = nextLine.trim().match(/^(\d+)$/)
                        if (n) (o as Record<string, unknown>)[key as string] = Number(n[1])
                    } else {
                        ;(o as Record<string, string>)[key as string] = nextLine.trim()
                    }
                }
            }
            break
        }
    }
    return o
}

export function sectionsLookStructured(sections: Record<string, string>): boolean {
    return sectionsLookStructuredFor(sections, CHARACTER_SECTION_KEYS)
}

export function profilePlainFromSettingHtml(html: string): {introduction: string; summary: string} {
    const introduction = htmlToPlainText(html ?? '').trim()
    const summary = introduction.length > 300 ? `${introduction.slice(0, 300).trim()}…` : introduction
    return {introduction, summary}
}

function settingBlock(label: string, body: string): string {
    const b = (body || '').trim()
    if (!b) return ''
    return `<p><strong>${label}</strong></p>${scriptApiTextToEditorHtml(b)}`
}

function escapeRe(s: string): string {
    return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function escapeInlineHtml(s: string): string {
    return (s || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
}

export function decorateCharacterBasicsPlainToHtml(plain: string): string {
    const lines = plain.split('\n')
    const out: string[] = []
    let i = 0

    const isFieldLabelStart = (s: string) => Boolean(resolveBasicFieldLabel(s))

    while (i < lines.length) {
        const raw = lines[i]
        const line = raw.replace(/\s+$/, '')
        const t = line.trim()

        if (!t) {
            out.push('<p><br /></p>')
            i++
            continue
        }

        const fieldLabel = resolveBasicFieldLabel(t)
        const matchedLabel = fieldLabel ? matchBasicFieldLabel(t, fieldLabel) : undefined
        if (fieldLabel && matchedLabel) {
            const mm = t.match(new RegExp(`^(${escapeRe(matchedLabel)})([：:])(.*)$`))
            if (!mm) {
                out.push(scriptApiTextToEditorHtml(t))
                i++
                continue
            }
            let val = mm[3]
                .trim()
                .replace(/\u200B/g, '')
                .trim()

            if (!val) {
                let j = i + 1
                while (j < lines.length && !lines[j].trim()) j++
                if (j < lines.length) {
                    const next = lines[j].trim()
                    if (!isFieldLabelStart(next)) {
                        val = next.replace(/\u200B/g, '').trim()
                        i = j
                    }
                }
            }

            out.push(
                `<p><span class="scp-char-setting-section">${translateGlobal(BASIC_FIELD_KEYS[fieldLabel])}${mm[2]}</span></p>`
            )
            out.push(val ? `<p>${escapeInlineHtml(val)}</p>` : '<p><br /></p>')
        } else {
            out.push(scriptApiTextToEditorHtml(t))
        }
        i++
    }
    return out.join('')
}

export function decorateCharacterSettingHtml(html: string): string {
    const trimmed = (html || '').trim()
    if (!trimmed) return ''
    const sections = splitSettingHtmlBySectionTitles(trimmed)
    if (!sectionsLookStructured(sections)) return trimmed

    const sectionOrder = [
        CHARACTER_SETTING_SECTION.introduction,
        CHARACTER_SETTING_SECTION.alias,
        CHARACTER_SETTING_SECTION.basic,
        CHARACTER_SETTING_SECTION.visualKeywords,
        CHARACTER_SETTING_SECTION.personalityTags,
        CHARACTER_SETTING_SECTION.suggestedColors,
        CHARACTER_SETTING_SECTION.primaryIdentifier,
        CHARACTER_SETTING_SECTION.variantList
    ]
    const parts: string[] = []
    for (const title of sectionOrder) {
        if (!(title in sections)) continue
        const body = sections[title] ?? ''
        const displayTitle = localizeSettingSectionTitle(title)
        if (title === CHARACTER_SETTING_SECTION.basic) {
            parts.push(
                `<p><span class="scp-char-setting-section">${displayTitle}</span></p>${decorateCharacterBasicsPlainToHtml(body)}`
            )
        } else if (CHARACTER_LOCKED_SECTION_TITLES.has(title)) {
            parts.push(
                `<p><span class="scp-char-setting-section">${displayTitle}</span></p>${scriptApiTextToEditorHtml(body)}`
            )
        } else {
            parts.push(settingBlock(displayTitle, body))
        }
    }
    for (const k of Object.keys(sections)) {
        if (sectionOrder.includes(k)) continue
        parts.push(settingBlock(k, sections[k] ?? ''))
    }
    return parts.join('')
}

export function decorateSceneSettingHtml(html: string): string {
    const trimmed = (html || '').trim()
    if (!trimmed) return ''
    const sections = splitSettingHtmlBySectionTitles(trimmed)
    if (!sectionsLookStructuredFor(sections, SCENE_SECTION_KEYS)) return trimmed
    const sectionOrder = [
        CHARACTER_SETTING_SECTION.summary,
        CHARACTER_SETTING_SECTION.sceneVisual,
        CHARACTER_SETTING_SECTION.characterPlacement,
        CHARACTER_SETTING_SECTION.crowd
    ]
    const parts: string[] = []
    for (const title of sectionOrder) {
        if (!(title in sections)) continue
        const body = sections[title] ?? ''
        parts.push(
            `<p><span class="scp-char-setting-section">${localizeSettingSectionTitle(title)}</span></p>${scriptApiTextToEditorHtml(body)}`
        )
    }
    for (const k of Object.keys(sections)) {
        if (sectionOrder.includes(k)) continue
        parts.push(settingBlock(k, sections[k] ?? ''))
    }
    return parts.join('')
}

export function decoratePropSettingHtml(html: string): string {
    const trimmed = (html || '').trim()
    if (!trimmed) return ''
    const sections = splitSettingHtmlBySectionTitles(trimmed)
    if (!sectionsLookStructuredFor(sections, PROP_SECTION_KEYS)) return trimmed
    const sectionOrder = [CHARACTER_SETTING_SECTION.propSummary, CHARACTER_SETTING_SECTION.propVisual]
    const parts: string[] = []
    for (const title of sectionOrder) {
        if (!(title in sections)) continue
        const body = sections[title] ?? ''
        parts.push(
            `<p><span class="scp-char-setting-section">${localizeSettingSectionTitle(title)}</span></p>${scriptApiTextToEditorHtml(body)}`
        )
    }
    for (const k of Object.keys(sections)) {
        if (sectionOrder.includes(k)) continue
        parts.push(settingBlock(k, sections[k] ?? ''))
    }
    return parts.join('')
}

export function extractScenePayloadFromSettingHtml(html: string): Partial<UserAssetRpsUpdateMainRequest> {
    const sections = splitSettingHtmlBySectionTitles(html || '')
    if (sectionsLookStructuredFor(sections, SCENE_SECTION_KEYS)) {
        const payload: Partial<UserAssetRpsUpdateMainRequest> = {}
        const hasSummary = CHARACTER_SETTING_SECTION.summary in sections
        const hasIntro = CHARACTER_SETTING_SECTION.sceneVisual in sections
        if (hasIntro && !hasSummary) {
            Object.assign(
                payload,
                profilePlainFromSettingHtml(
                    scriptApiTextToEditorHtml(sections[CHARACTER_SETTING_SECTION.sceneVisual] ?? '')
                )
            )
        } else if (hasSummary && !hasIntro) {
            Object.assign(
                payload,
                profilePlainFromSettingHtml(
                    scriptApiTextToEditorHtml(sections[CHARACTER_SETTING_SECTION.summary] ?? '')
                )
            )
        } else {
            if (CHARACTER_SETTING_SECTION.summary in sections)
                payload.summary = sections[CHARACTER_SETTING_SECTION.summary] ?? ''
            if (CHARACTER_SETTING_SECTION.sceneVisual in sections)
                payload.introduction = sections[CHARACTER_SETTING_SECTION.sceneVisual] ?? ''
        }
        if (CHARACTER_SETTING_SECTION.characterPlacement in sections) {
            const slots = (sections[CHARACTER_SETTING_SECTION.characterPlacement] ?? '')
                .split('\n')
                .map((s) => s.trim())
                .filter(Boolean)
            payload.availableSlots = JSON.stringify(slots)
        }
        if (CHARACTER_SETTING_SECTION.crowd in sections) {
            Object.assign(payload, parseSceneCrowdSection(sections[CHARACTER_SETTING_SECTION.crowd] ?? ''))
        }
        return payload
    }
    return profilePlainFromSettingHtml(html || '')
}

export function extractPropPayloadFromSettingHtml(html: string): Partial<UserAssetRpsUpdateMainRequest> {
    const sections = splitSettingHtmlBySectionTitles(html || '')
    if (sectionsLookStructuredFor(sections, PROP_SECTION_KEYS)) {
        const payload: Partial<UserAssetRpsUpdateMainRequest> = {}
        const hasSum = CHARACTER_SETTING_SECTION.propSummary in sections
        const hasIntro = CHARACTER_SETTING_SECTION.propVisual in sections
        if (hasIntro && !hasSum) {
            Object.assign(
                payload,
                profilePlainFromSettingHtml(
                    scriptApiTextToEditorHtml(sections[CHARACTER_SETTING_SECTION.propVisual] ?? '')
                )
            )
        } else if (hasSum && !hasIntro) {
            Object.assign(
                payload,
                profilePlainFromSettingHtml(
                    scriptApiTextToEditorHtml(sections[CHARACTER_SETTING_SECTION.propSummary] ?? '')
                )
            )
        } else {
            if (CHARACTER_SETTING_SECTION.propSummary in sections)
                payload.summary = sections[CHARACTER_SETTING_SECTION.propSummary] ?? ''
            if (CHARACTER_SETTING_SECTION.propVisual in sections)
                payload.introduction = sections[CHARACTER_SETTING_SECTION.propVisual] ?? ''
        }
        return payload
    }
    return profilePlainFromSettingHtml(html || '')
}

function displayNameRegex(prefixKey: string, digits: string): RegExp {
    const labels = localeMessageValues(prefixKey).map(escapeRe).join('|')
    return new RegExp(`^(?:${labels})\\s*${digits}\\s*[:：]\\s*(.+)$`, 'u')
}

const CHARACTER_DISPLAY_NAME_RE = displayNameRegex(
    'components.supporting.utils.character.setting.profile.core.display_prefix_character',
    '\\d+'
)
const SCENE_DISPLAY_NAME_RE = displayNameRegex(
    'components.supporting.utils.character.setting.profile.core.display_prefix_scene',
    '\\d*'
)
const PROP_DISPLAY_NAME_RE = displayNameRegex(
    'components.supporting.utils.character.setting.profile.core.display_prefix_prop',
    '\\d*'
)

export function parseCharacterDisplayName(full: string): string {
    const t = (full || '').trim()
    const m = t.match(CHARACTER_DISPLAY_NAME_RE)
    return (m ? m[1] : t).trim()
}

export function parseSceneDisplayName(full: string): string {
    const t = (full || '').trim()
    const m = t.match(SCENE_DISPLAY_NAME_RE)
    return (m ? m[1] : t).trim()
}

export function parsePropDisplayName(full: string): string {
    const t = (full || '').trim()
    const m = t.match(PROP_DISPLAY_NAME_RE)
    return (m ? m[1] : t).trim()
}
