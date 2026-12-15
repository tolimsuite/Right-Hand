import {translate as translateGlobal} from '@/locales'
import type {UserAssetRpsUpdateMainRequest} from '../types/business-api'
import {
    extractPropPayloadFromSettingHtml,
    extractScenePayloadFromSettingHtml,
    parseCharacterBasicsSection,
    parseCharacterDisplayName,
    parsePropDisplayName,
    parseSceneDisplayName,
    profilePlainFromSettingHtml,
    sectionsLookStructured,
    splitSettingHtmlBySectionTitles,
    splitTagLikePlain
} from './character-setting-profile-core'
import {expectedAppearancesFromPlain} from './rps-update-main-payload'

function isFilledStr(v: unknown): boolean {
    if (v == null) return false
    const s = String(v).trim()
    return s.length > 0
}

function isValidSentinel(v: unknown): boolean {
    return isFilledStr(v)
}

export function extractCharacterPayloadFromSettingHtml(
    html: string
): Partial<UserAssetRpsUpdateMainRequest> {
    const sections = splitSettingHtmlBySectionTitles(html || '')
    const payload: Partial<UserAssetRpsUpdateMainRequest> = {}

    if (sectionsLookStructured(sections)) {
        if ('角色介绍' in sections) payload.introduction = sections['角色介绍'] ?? ''
        if ('别名' in sections) {
            const raw = sections['别名'] ?? ''
            payload.aliasesName = splitTagLikePlain(raw).join(',')
        }
        if ('基本信息' in sections) {
            Object.assign(payload, parseCharacterBasicsSection(sections['基本信息'] ?? ''))
        }
        if ('视觉关键词' in sections) {
            payload.visualKeywords = splitTagLikePlain(sections['视觉关键词'] ?? '')
        }
        if ('性格标签' in sections) {
            payload.personalityTags = splitTagLikePlain(sections['性格标签'] ?? '')
        }
        if ('推荐色系' in sections) {
            payload.suggestedColors = splitTagLikePlain(sections['推荐色系'] ?? '')
        }
        if ('主要识别特征' in sections) {
            payload.primaryIdentifier = (sections['主要识别特征'] ?? '').trim()
        }
        if ('子形象列表' in sections) {
            const plain = sections['子形象列表'] ?? ''
            const j = expectedAppearancesFromPlain(plain)
            payload.expectedAppearances = j !== undefined ? j : plain.trim() === '' ? [] : undefined
        }
        return payload
    }

    const {introduction} = profilePlainFromSettingHtml(html || '')
    return {introduction}
}

export function buildUpdateMainPayloadFromSettingHtml(
    html: string,
    variant: 'character' | 'scene' | 'prop'
): Partial<UserAssetRpsUpdateMainRequest> {
    if (variant === 'scene') return extractScenePayloadFromSettingHtml(html)
    if (variant === 'character') return extractCharacterPayloadFromSettingHtml(html)
    return extractPropPayloadFromSettingHtml(html)
}

export function getCharacterSettingValidationError(
    html: string,
    assetDisplayName: string
): string | null {
    const name = parseCharacterDisplayName(assetDisplayName)
    if (!name) return translateGlobal('components.supporting.utils.character.setting.payload.9b221f0f')

    const p = extractCharacterPayloadFromSettingHtml(html)

    if (!isValidSentinel(p.gender)) return translateGlobal('components.supporting.utils.character.setting.payload.08eb429d')
    if (!isValidSentinel(p.ageRange)) return translateGlobal('components.supporting.utils.character.setting.payload.00774e19')
    if (!isFilledStr(p.introduction)) return translateGlobal('components.supporting.utils.character.setting.payload.2e552aff')
    if (!isValidSentinel(p.archetype)) return translateGlobal('components.supporting.utils.character.setting.payload.451a7aa0')
    if (!isValidSentinel(p.eraPeriod)) return translateGlobal('components.supporting.utils.character.setting.payload.916df270')
    if (!isValidSentinel(p.occupation)) return translateGlobal('components.supporting.utils.character.setting.payload.28ccf15f')
    if (!isValidSentinel(p.roleLevel)) return translateGlobal('components.supporting.utils.character.setting.payload.03e4585d')
    if (p.costumeTier == null || !Number.isFinite(Number(p.costumeTier))) return translateGlobal('components.supporting.utils.character.setting.payload.cebf1875')
    if (!isValidSentinel(p.socialClass)) return translateGlobal('components.supporting.utils.character.setting.payload.ca22743f')

    const vk = p.visualKeywords
    if (!Array.isArray(vk) || vk.length === 0) return translateGlobal('components.supporting.utils.character.setting.payload.48d016e3')

    const pt = p.personalityTags
    if (!Array.isArray(pt) || pt.length === 0) return translateGlobal('components.supporting.utils.character.setting.payload.cf77c36f')

    const sc = p.suggestedColors
    if (!Array.isArray(sc) || sc.length === 0) return translateGlobal('components.supporting.utils.character.setting.payload.41229ac7')

    if (!isFilledStr(p.primaryIdentifier)) return translateGlobal('components.supporting.utils.character.setting.payload.3e5fd940')

    return null
}

export function getSceneSettingValidationError(html: string, assetDisplayName: string): string | null {
    const name = parseSceneDisplayName(assetDisplayName)
    if (!name) return translateGlobal('components.supporting.utils.character.setting.payload.9b221f0f')

    const p = extractScenePayloadFromSettingHtml(html)
    if (!isFilledStr(p.summary)) return translateGlobal('components.supporting.utils.character.setting.payload.dc3c124b')
    if (!isFilledStr(p.introduction)) return translateGlobal('components.supporting.utils.character.setting.payload.2b03a6ae')

    const slotsRaw = p.availableSlots
    if (!isFilledStr(slotsRaw)) return translateGlobal('components.supporting.utils.character.setting.payload.a4f862a4')
    try {
        const arr = JSON.parse(String(slotsRaw)) as unknown
        if (!Array.isArray(arr)) return translateGlobal('components.supporting.utils.character.setting.payload.345ac6e6')
        const nonEmpty = arr.filter((x) => typeof x === 'string' && String(x).trim().length > 0)
        if (nonEmpty.length === 0) return translateGlobal('components.supporting.utils.character.setting.payload.a4f862a4')
    } catch {
        return translateGlobal('components.supporting.utils.character.setting.payload.345ac6e6')
    }

    if (p.hasCrowd !== 0 && p.hasCrowd !== 1) return translateGlobal('components.supporting.utils.character.setting.payload.7e751fe7')
    if (p.crowdDescription === undefined) return translateGlobal('components.supporting.utils.character.setting.payload.7e751fe7')

    return null
}

export function getPropSettingValidationError(html: string, assetDisplayName: string): string | null {
    const name = parsePropDisplayName(assetDisplayName)
    if (!name) return translateGlobal('components.supporting.utils.character.setting.payload.9b221f0f')

    const p = extractPropPayloadFromSettingHtml(html)
    if (!isFilledStr(p.summary)) return translateGlobal('components.supporting.utils.character.setting.payload.dc3c124b')
    if (!isFilledStr(p.introduction)) return translateGlobal('components.supporting.utils.character.setting.payload.2b03a6ae')

    return null
}
