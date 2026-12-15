import {i18n, translate as translateGlobal} from '@/locales'
import type {AssetCenterCategoryTreeVO, UserAssetRow} from '@/types/business-api'
import {isMergedAssetOfficial} from '@/utils/merged-asset-source'
import {
    assetCenterItemToUserAssetRow,
    mergedAssetToUserAssetRow,
    userAssetCenterList,
    userAssetMergedPage
} from '@/utils/business-api'
import {
    CENTER_CATEGORY_TO_ASSET_TYPE,
    DOCUMENT_KEY_TO_API_TYPE,
    DOCUMENT_STRUCTURE,
    MATERIAL_CATEGORY_ROWS
} from './import-asset-modal-config'

export * from './import-asset-modal-config'
export * from './import-asset-modal-tree'

export function categoryCodeToApiType(categoryCode: string): string | undefined {
    return (
        CENTER_CATEGORY_TO_ASSET_TYPE[categoryCode] ??
        DOCUMENT_KEY_TO_API_TYPE[categoryCode]
    )
}

const IMAGE_CATEGORY_CODE_SET = new Set([
    'role_image',
    'scene_image',
    'prop_image',
    'storyboard_image',
    'character-image',
    'scene-image',
    'prop-image',
    'storyboard-image'
])

export function isImageCategoryCode(code: string | null | undefined): boolean {
    if (!code) return false
    if (IMAGE_CATEGORY_CODE_SET.has(code)) return true
    return code.endsWith('_image')
}

const VIDEO_CATEGORY_CODE_SET = new Set(['storyboard_video', 'storyboard-video'])

export function isVideoCategoryCode(code: string | null | undefined): boolean {
    if (!code) return false
    if (VIDEO_CATEGORY_CODE_SET.has(code)) return true
    return code.endsWith('_video')
}

export function resolveImportModalCategoryCode(
    category: string | null | undefined,
    selectedCategory?: { key?: string } | null
): string | null {
    if (selectedCategory?.key) return String(selectedCategory.key)
    const cat = String(category || '').trim()
    if (!cat || cat === 'material-library') return null
    if (cat.startsWith('material-')) return cat.replace(/^material-/, '')
    if (cat.startsWith('project-') || cat.startsWith('episode-')) return null
    const parts = cat.split('-')
    if (parts.length >= 3 && /^\d+$/.test(parts[0] ?? '') && /^\d+$/.test(parts[1] ?? '')) {
        return parts.slice(2).join('-')
    }
    const dash = cat.indexOf('-')
    if (dash > 0) return cat.slice(dash + 1)
    return null
}

export type ImportAssetDisplayMode = 'folder' | 'image' | 'video' | 'file'

export function resolveImportAssetDisplayMode(
    items: Array<{ type?: string; thumbnail?: string }>,
    categoryCode: string | null
): ImportAssetDisplayMode {
    if (!items.length) return 'folder'
    if (items.every((a) => a.type === 'folder')) return 'folder'
    if (isVideoCategoryCode(categoryCode)) return 'video'
    const mediaItems = items.filter((item) => item.type !== 'folder')
    if (mediaItems.length > 0 && mediaItems.every((item) => item.type === 'video')) return 'video'
    if (isImageCategoryCode(categoryCode)) return 'image'
    if (items.some((a) => a.type === 'image' && a.thumbnail)) return 'image'
    if (items.some((a) => a.type === 'video' && a.thumbnail)) return 'image'
    return 'file'
}

export function materialKeyToApiType(key: string): string {
    return MATERIAL_CATEGORY_ROWS.find((r) => r.key === key)?.apiType ?? 'file'
}

export function materialLabelToKey(label: string): string | null {
    const value = String(label || '').trim()
    return MATERIAL_CATEGORY_ROWS.find((r) =>
        r.key === value || r.labelKey === value || r.label === value
    )?.key ?? null
}

export function documentLabelToKey(label: string): string | null {
    const value = String(label || '').trim()
    return DOCUMENT_STRUCTURE.find((d) =>
        d.key === value || d.labelKey === value || d.label === value
    )?.key ?? null
}

function formatApiDate(s?: string | null): string {
    if (!s) return ''
    const d = new Date(s.replace(/-/g, '/'))
    if (Number.isNaN(d.getTime())) return s
    return i18n.formatDate(d)
}

export function mapUserAssetRowToImportItem(row: UserAssetRow) {
    const url = (row.refImageUrl || '').trim()
    const extras = row.extraImages
        ? String(row.extraImages)
            .split(/[;,\s]+/)
            .map((x) => x.trim())
            .filter(Boolean)
        : []
    const name = row.assetName || translateGlobal('components.supporting.utils.import.asset.modal.query.e62776b1')
    const categoryCode = String(row.assetType || '').trim()
    const video =
        isVideoCategoryCode(categoryCode) || /\.(mp4|webm|mov|avi|mkv|m4v)(\?|$)/i.test(url)
    const thumb = url || extras[0] || ''
    let type: 'image' | 'video' | 'script' = 'script'
    if (video) type = 'video'
    else if (thumb || isImageCategoryCode(categoryCode)) type = 'image'

    return {
        id: String(row.id),
        categoryCode,
        name,
        type,
        updatedAt: formatApiDate(row.updateTime || row.createTime),
        size: 0,
        thumbnail: type === 'video' ? '' : thumb,
        url: url || thumb,
        content: row.personalityDesc || '',
        raw: row
    }
}

export async function fetchOfficialTypeTotal(assetType: string): Promise<number> {
    const rows = await fetchOfficialMaterialAllRows()
    return countRowsByAssetType(rows).get(assetType) || 0
}

export async function fetchPersonalTypeTotal(
    projectId: number,
    episodeId: number,
    categoryCode?: string
): Promise<number> {
    const {total} = await userAssetCenterList({
        projectId,
        episodeId,
        ...(categoryCode ? {categoryCode} : {}),
        pageNum: 1,
        pageSize: 1
    })
    return total
}

const officialMaterialAllCache = {rows: null as UserAssetRow[] | null}
let officialMaterialAllInflight: Promise<UserAssetRow[]> | null = null

export function clearOfficialMaterialAllCache() {
    officialMaterialAllCache.rows = null
}

export async function fetchOfficialMaterialAllRows(
    options?: { force?: boolean }
): Promise<UserAssetRow[]> {
    if (officialMaterialAllInflight) return officialMaterialAllInflight
    if (!options?.force && officialMaterialAllCache.rows) {
        return officialMaterialAllCache.rows
    }
    if (options?.force) officialMaterialAllCache.rows = null

    const task: Promise<UserAssetRow[]> = (async () => {
        const pageSize = 100
        let pageNum = 1
        let total = Infinity
        const all: UserAssetRow[] = []
        let scanned = 0

        while (scanned < total) {
            const {list, total: t} = await userAssetMergedPage({
                pageNum,
                pageSize
            })
            total = Number.isFinite(t) ? t : list.length
            scanned += list.length
            all.push(...list.filter(item => isMergedAssetOfficial(item.sourceFlag)).map(mergedAssetToUserAssetRow))
            if (!list.length || list.length < pageSize) break
            pageNum += 1
            if (pageNum > 50) break
        }

        return all
    })()

    officialMaterialAllInflight = task
    try {
        const all = await task
        if (officialMaterialAllInflight === task) {
            officialMaterialAllCache.rows = all
        }
        return all
    } finally {
        if (officialMaterialAllInflight === task) {
            officialMaterialAllInflight = null
        }
    }
}

export function countRowsByAssetType(rows: UserAssetRow[]): Map<string, number> {
    const map = new Map<string, number>()
    for (const row of rows) {
        const type = String(row.assetType || '').trim()
        if (!type) continue
        map.set(type, (map.get(type) || 0) + 1)
    }
    return map
}

export function filterRowsByAssetType(
    rows: UserAssetRow[],
    assetType: string
): UserAssetRow[] {
    const type = String(assetType || '').trim()
    if (!type) return rows
    return rows.filter((r) => String(r.assetType || '').trim() === type)
}

export function buildMaterialFolderItems(
    countByType: Map<string, number>,
    updatedAt: string
): Array<{
    id: string
    name: string
    type: 'folder'
    updatedAt: string
    itemCount: number
}> {
    return MATERIAL_CATEGORY_ROWS.map((c) => ({
        id: `folder-m-${c.key}`,
        name: c.label,
        type: 'folder' as const,
        updatedAt,
        itemCount: countByType.get(c.apiType) || 0
    }))
}

export async function fetchOfficialAssetsAsRows(assetType: string): Promise<UserAssetRow[]> {
    return filterRowsByAssetType(await fetchOfficialMaterialAllRows(), assetType)
}

export async function fetchPersonalCenterRows(
    projectId: number,
    episodeId: number,
    categoryCode?: string,
    assetType?: string
): Promise<UserAssetRow[]> {
    const {list} = await userAssetCenterList({
        projectId,
        episodeId,
        ...(categoryCode ? {categoryCode} : {}),
        ...(assetType ? {assetType} : {}),
        pageNum: 1,
        pageSize: 100
    })
    return list.map(assetCenterItemToUserAssetRow)
}

const personalCenterAllCache = new Map<string, UserAssetRow[]>()
const personalCenterAllInflight = new Map<string, Promise<UserAssetRow[]>>()

function personalCenterCacheKey(projectId: number, episodeId: number): string {
    return `${projectId}:${episodeId}`
}

export function clearPersonalCenterAllCache(projectId?: number, episodeId?: number) {
    if (projectId == null) {
        personalCenterAllCache.clear()
        return
    }
    const key = personalCenterCacheKey(projectId, episodeId ?? 0)
    personalCenterAllCache.delete(key)
}

export async function fetchPersonalCenterAllRows(
    projectId: number,
    episodeId: number,
    options?: { force?: boolean }
): Promise<UserAssetRow[]> {
    const key = personalCenterCacheKey(projectId, episodeId)
    const inflight = personalCenterAllInflight.get(key)
    if (inflight) return inflight

    if (!options?.force && personalCenterAllCache.has(key)) {
        return personalCenterAllCache.get(key)!
    }
    if (options?.force) personalCenterAllCache.delete(key)

    const task: Promise<UserAssetRow[]> = (async () => {
        const pageSize = 100
        let pageNum = 1
        let total = Infinity
        const all: UserAssetRow[] = []

        while (all.length < total) {
            const {list, total: t} = await userAssetCenterList({
                projectId,
                episodeId,
                pageNum,
                pageSize
            })
            total = Number.isFinite(t) ? t : list.length
            all.push(...list.map(assetCenterItemToUserAssetRow))
            if (!list.length || list.length < pageSize) break
            pageNum += 1
            if (pageNum > 50) break
        }

        return all
    })()

    personalCenterAllInflight.set(key, task)
    try {
        const all = await task
        if (personalCenterAllInflight.get(key) === task) {
            personalCenterAllCache.set(key, all)
        }
        return all
    } finally {
        if (personalCenterAllInflight.get(key) === task) {
            personalCenterAllInflight.delete(key)
        }
    }
}

export function countRowsByCategoryCode(rows: UserAssetRow[]): Map<string, number> {
    const map = new Map<string, number>()
    for (const row of rows) {
        const code = String(row.assetType || '').trim()
        if (!code) continue
        map.set(code, (map.get(code) || 0) + 1)
    }
    return map
}

export function filterRowsByCategoryCode(
    rows: UserAssetRow[],
    categoryCode: string
): UserAssetRow[] {
    const code = String(categoryCode || '').trim()
    if (!code) return rows
    return rows.filter((r) => String(r.assetType || '').trim() === code)
}

export async function fetchPersonalCenterRowsByCategory(
    projectId: number,
    episodeId: number,
    categoryCode: string
): Promise<UserAssetRow[]> {
    const key = personalCenterCacheKey(projectId, episodeId)
    const cached = personalCenterAllCache.get(key)
    if (cached) return filterRowsByCategoryCode(cached, categoryCode)
    return fetchPersonalCenterRows(projectId, episodeId, categoryCode)
}

export function buildCategoryFolderItems(
    categories: AssetCenterCategoryTreeVO[],
    countByCode: Map<string, number>,
    idPrefix: string,
    updatedAt: string
): Array<{
    id: string
    name: string
    type: 'folder'
    updatedAt: string
    itemCount: number
}> {
    return categories.map((cat) => {
        const code = cat.categoryCode || ''
        const fromTree = typeof cat.assetCount === 'number' ? cat.assetCount : null
        const total = fromTree != null ? fromTree : countByCode.get(code) || 0
        return {
            id: `${idPrefix}${code}`,
            name: cat.categoryName || code,
            type: 'folder' as const,
            updatedAt,
            itemCount: total
        }
    })
}

export async function fetchPersonalRpsAsRows(
    projectId: number,
    episodeId: number,
    assetType: string
): Promise<UserAssetRow[]> {
    const doc = DOCUMENT_STRUCTURE.find((d) => d.apiType === assetType)
    const categoryCode = doc?.key ?? assetType
    return fetchPersonalCenterRows(projectId, episodeId, categoryCode, assetType)
}

export async function resolveCategoryFolderCount(
    projectId: number,
    episodeId: number,
    cat: AssetCenterCategoryTreeVO
): Promise<number> {
    if (typeof cat.assetCount === 'number') return cat.assetCount
    const code = cat.categoryCode
    if (!code) return 0
    try {
        const rows = await fetchPersonalCenterAllRows(projectId, episodeId)
        return countRowsByCategoryCode(rows).get(code) || 0
    } catch {
        return 0
    }
}
