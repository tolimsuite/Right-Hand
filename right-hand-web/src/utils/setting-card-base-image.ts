
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

const SETTING_CARD_RESULT_SOURCE_TYPES = new Set(['ai_builder'])

export function normalizeSettingCardBaseSourceType(raw: unknown): string {
    const s = String(raw || '')
        .trim()
        .toLowerCase()
    if (!s) return ''
    if (s === 'ai') return 'ai_auto'
    if (s === 'upload' || s === 'local') return 'upload'
    return s
}

export function resolveSettingCardBaseSourceType(img: unknown): string {
    if (!img || typeof img !== 'object') return ''
    const row = img as Record<string, unknown>
    const server = normalizeSettingCardBaseSourceType(
        row._serverSourceType ?? row.sourceType ?? row.source_type
    )
    if (server) return server

    const rps = normalizeSettingCardBaseSourceType(row._rpsSourceType)
    if (rps) return rps

    const label = String(row.source || '')
        .trim()
        .toLowerCase()
    if (!label) return ''
    if (label === 'server' || matchesLocalizedPattern(label, 'components.utils.match.setting_card.auto_source', 'i')) return 'ai_edit_chat'
    if (matchesLocalizedPattern(label, 'components.utils.match.setting_card.upload_source', 'i')) return 'upload'
    if (matchesLocalizedPattern(label, 'components.utils.match.setting_card.official_source', 'i')) return 'official'
    return ''
}

export function isSettingCardBaseSourceType(sourceType: unknown): boolean {
    const t = normalizeSettingCardBaseSourceType(sourceType)
    if (!t || SETTING_CARD_RESULT_SOURCE_TYPES.has(t)) return false
    if (t === 'upload') return true
    if (t === 'official' || t === 'migrate') return false
    return t === 'ai' || t.startsWith('ai_')
}

export function isSettingCardBaseImage(img: unknown): boolean {
    const row = img as { rpsImageId?: number; url?: string; thumbnail?: string } | null
    const url = String(row?.url ?? row?.thumbnail ?? '').trim()
    if (!url) return false
    const rid = Number(row?.rpsImageId)
    if (!Number.isFinite(rid) || rid <= 0) return false
    return isSettingCardBaseSourceType(resolveSettingCardBaseSourceType(img))
}
