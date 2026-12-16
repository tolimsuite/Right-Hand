'use client'

import {type Locale, translate as translateGlobal, useLocale, useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {message, Modal} from 'antd'
import {CloseOutlined, FileTextOutlined, VideoCameraOutlined} from '@ant-design/icons'
import PreviewableImageThumb from '@/components/share/media/previewable-image-thumb'
import ImagePreviewViewer from '@/components/share/media/image-preview-viewer'
import {noDataIconUrl as noDataIconRaw} from '@/utils/empty-image-icon'
import dialogSelectNorRaw from '@/assets/img/icon/dialog-select-nor.svg'
import dialogSelectSelRaw from '@/assets/img/icon/dialog-select-sel.svg'
import fileGrayRaw from '@/assets/img/icon/file_gray.svg'
import {assetUrl} from '@/utils/asset-url'
import {userAssetCenterDetail} from '@/utils/business-api'
import type {AssetCenterCategoryTreeVO, AssetCenterDetailVO} from '@/types/business-api'
import {scriptApiTextToEditorHtml} from '@/utils/html-plain'
import {sanitizeDisplayHtml} from '@/utils/safe-display-html'
import {useStackedModalZIndex} from '@/hooks/use-stacked-modal-z-index'
import {ImportAssetVideoThumb} from './import-asset-video-thumb'
import {
    type ImportScriptModalProps,
    isAcceptedImportAsset,
    isVisibleImportAsset
} from './import-script/import-script-modal-state'
import {
    buildCategoryFolderItems,
    buildMaterialFolderItems,
    countRowsByAssetType,
    countRowsByCategoryCode,
    episodeDisplayLabel,
    fetchOfficialAssetsAsRows,
    fetchOfficialMaterialAllRows,
    fetchPersonalCenterAllRows,
    fetchPersonalCenterRowsByCategory,
    fetchPersonalTypeTotal,
    findAssetCenterEpisode,
    findAssetCenterProject,
    getEpisodeCategories,
    mapUserAssetRowToImportItem,
    materialKeyToApiType,
    materialLabelToKey,
    resolveCurrentEpisodeNode,
    resolveImportAssetDisplayMode,
    resolveImportModalCategoryCode,
    resolveNodeAssetCount
} from '@/utils/import-asset-modal-query'
import './import-asset-list-styles'

const noDataIconUrl = assetUrl(noDataIconRaw)
const dialogSelectNorIcon = assetUrl(dialogSelectNorRaw)
const dialogSelectSelIcon = assetUrl(dialogSelectSelRaw)
const fileGrayIconUrl = assetUrl(fileGrayRaw)

export interface ImportAssetListProps {
    category: string | null
    type: string
    projectId?: string | null
    episodeId?: number | null
    assetCenterTree?: AssetCenterCategoryTreeVO[]
    currentPath?: string[]
    selectedCategory?: any
    multiple?: boolean
    selectedAssetIds?: string[]
    acceptAssetType?: NonNullable<ImportScriptModalProps['acceptAssetType']>
    modalOpen?: boolean
    sourceAssets?: Record<string, any>[]
    onSelect: (asset: any) => void
    onNavigate: (folderName: string) => void
}

function escapeHtml(text: string): string {
    return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}

function buildPreviewContent(detail: AssetCenterDetailVO): {imageUrl: string; html: string} {
    const c = detail.content ?? {}
    const imageUrl = String(detail.imageUrl || '').trim()
    const videoUrl = String(detail.videoUrl || '').trim()
    const audioUrl = String(detail.audioUrl || '').trim()
    const coverUrl = String(detail.coverUrl || '').trim()

    if (imageUrl) {
        return {imageUrl, html: ''}
    }
    if (videoUrl) {
        return {
            imageUrl: '',
            html: `<video class="import-asset-preview-modal__video" src="${escapeHtml(videoUrl)}" controls playsinline></video>`
        }
    }
    if (audioUrl) {
        return {
            imageUrl: '',
            html: `<audio class="import-asset-preview-modal__audio" src="${escapeHtml(audioUrl)}" controls></audio>`
        }
    }

    const originalText = typeof c.originalText === 'string' ? c.originalText.trim() : ''
    if (originalText) {
        return {
            imageUrl: '',
            html: `<div class="import-asset-preview-modal__rich">${scriptApiTextToEditorHtml(originalText)}</div>`
        }
    }
    const storyScript = typeof c.storyScript === 'string' ? c.storyScript.trim() : ''
    if (storyScript) {
        return {
            imageUrl: '',
            html: `<pre class="import-asset-preview-modal__plain">${escapeHtml(storyScript)}</pre>`
        }
    }
    const text =
        (typeof c.dialogueText === 'string' && c.dialogueText.trim()) ||
        (typeof c.ttsText === 'string' && c.ttsText.trim()) ||
        (typeof c.promptText === 'string' && c.promptText.trim()) ||
        (typeof c.introduction === 'string' && c.introduction.trim()) ||
        (typeof c.summary === 'string' && c.summary.trim()) ||
        ''
    if (text) {
        return {
            imageUrl: '',
            html: `<pre class="import-asset-preview-modal__plain">${escapeHtml(text)}</pre>`
        }
    }
    if (coverUrl) {
        return {imageUrl: coverUrl, html: ''}
    }
    return {imageUrl: '', html: translateGlobal('components.steps.import.asset.list.026385f1')}
}

function formatTime(time: string, locale: Locale) {
    const raw = String(time || '').trim()
    if (!raw) return ''
    const date = new Date(raw.includes('-') ? raw.replace(/-/g, '/') : raw)
    if (Number.isNaN(date.getTime())) return ''
    return date.toLocaleDateString(locale)
}

function showAssetMeta(asset: any, locale: Locale) {
    return !!formatTime(asset.updatedAt, locale)
}

export function ImportAssetList({
    category,
    type,
    projectId = null,
    episodeId = null,
    assetCenterTree = [],
    currentPath = [],
    selectedCategory = null,
    multiple = false,
    selectedAssetIds = [],
    acceptAssetType = 'all',
    modalOpen = true,
    sourceAssets,
    onSelect,
    onNavigate
}: ImportAssetListProps) {
    const translate = useTranslation()
    const locale = useLocale()
    const [selectedAssetId, setSelectedAssetId] = useState<string | null>(null)
    const [listLoading, setListLoading] = useState(false)
    const [assets, setAssets] = useState<any[]>([])
    const loadSeqRef = useRef(0)

    const activeCategoryCode = resolveImportModalCategoryCode(category, selectedCategory)

    const displayMode = resolveImportAssetDisplayMode(assets, activeCategoryCode)

    const [previewOpen, setPreviewOpen] = useState(false)
    const [previewLoading, setPreviewLoading] = useState(false)
    const [previewTitle, setPreviewTitle] = useState('')
    const [previewImageUrl, setPreviewImageUrl] = useState('')
    const [previewHtml, setPreviewHtml] = useState('')
    const previewModalZIndex = useStackedModalZIndex(previewOpen)

    useEffect(() => {
        if (modalOpen) return
        setPreviewOpen(false)
        setPreviewLoading(false)
        setPreviewImageUrl('')
        setPreviewHtml('')
        setPreviewTitle('')
    }, [modalOpen])

    const previewModalWidth =
        typeof window === 'undefined' ? 1200 : Math.min(1200, Math.max(320, window.innerWidth - 48))

    const isAssetSelected = (asset: any) => {
        if (multiple && selectedAssetIds?.length) {
            return selectedAssetIds.includes(asset.id)
        }
        return selectedAssetId === asset.id
    }

    function closePreview() {
        setPreviewOpen(false)
        setPreviewImageUrl('')
        setPreviewHtml('')
        setPreviewTitle('')
    }

    async function handleFilePreview(asset: any) {
        if (asset.importSource === 'OFFICIAL_ASSET') {
            setPreviewTitle(asset.name || translate('components.steps.import.asset.list.16a0a9b0'))
            setPreviewOpen(true)
            setPreviewLoading(false)
            setPreviewImageUrl(asset.type === 'image' ? String(asset.url || asset.thumbnail || '') : '')
            setPreviewHtml(
                asset.type === 'video'
                    ? '<video src="' + escapeHtml(String(asset.url || '')) + '" controls playsinline></video>'
                    : asset.type === 'image'
                      ? ''
                      : '<pre>' + escapeHtml(String(asset.content || '')) + '</pre>'
            )
            return
        }
        if (sourceAssets && typeof asset.content === 'string') {
            setPreviewTitle(asset.name || translate('components.steps.import.asset.list.16a0a9b0'))
            setPreviewOpen(true)
            setPreviewLoading(false)
            setPreviewImageUrl(asset.type === 'image' ? String(asset.url || '') : '')
            setPreviewHtml(
                asset.type === 'video'
                    ? '<video src="' + escapeHtml(String(asset.url || '')) + '" controls playsinline></video>'
                    : asset.type === 'image'
                      ? ''
                      : '<pre>' + escapeHtml(asset.content) + '</pre>'
            )
            return
        }
        const raw = asset?.raw ?? {}
        const id = String(raw.id ?? asset.id)
        const categoryCode =
            activeCategoryCode || String(asset.categoryCode || raw.categoryCode || raw.assetType || '').trim()
        if (!/^[1-9][0-9]{0,18}$/.test(id) || BigInt(id) > 9223372036854775807n) {
            message.warning(translate('components.steps.import.asset.list.54e30c50'))
            return
        }
        if (!categoryCode) {
            message.warning(translate('components.steps.import.asset.list.3a9b5eba'))
            return
        }
        setPreviewTitle(asset.name || translate('components.steps.import.asset.list.16a0a9b0'))
        setPreviewOpen(true)
        setPreviewLoading(true)
        setPreviewImageUrl('')
        setPreviewHtml('')
        try {
            const detail = await userAssetCenterDetail({
                categoryCode,
                id
            })
            setPreviewTitle(
                detail.name ||
                    detail.categoryName ||
                    asset.name ||
                    translate('components.steps.import.asset.list.16a0a9b0')
            )
            const content = buildPreviewContent(detail)
            setPreviewImageUrl(content.imageUrl)
            setPreviewHtml(sanitizeDisplayHtml(content.html))
        } catch (e: any) {
            message.error(e?.msg ?? e?.message ?? translate('components.steps.import.asset.list.3d74159d'))
            setPreviewOpen(false)
        } finally {
            setPreviewLoading(false)
        }
    }

    async function runLoadAssets(seq: number): Promise<any[] | null> {
        if (sourceAssets) {
            const selectedCode = String(selectedCategory?.key || '')
            const folderName = currentPath.at(-1)
            if (selectedCode && !category?.startsWith('project-'))
                return sourceAssets.filter((asset) => asset.categoryCode === selectedCode)
            if (folderName) return sourceAssets.filter((asset) => asset.categoryName === folderName)
            const categories = [
                ...new Map(sourceAssets.map((asset) => [asset.categoryCode, asset.categoryName])).entries()
            ]
            return categories.map(([code, name]) => ({
                id: 'folder-source-' + code,
                name,
                type: 'folder',
                itemCount: sourceAssets.filter((asset) => asset.categoryCode === code).length
            }))
        }
        const path0 = currentPath.length === 0
        const nowLabel = () => new Date().toISOString()

        if (type === 'material' && path0 && category === 'material-library') {
            const allRows = await fetchOfficialMaterialAllRows()
            if (seq !== loadSeqRef.current) return null
            return buildMaterialFolderItems(countRowsByAssetType(allRows), nowLabel())
        }

        if (type === 'material' && path0 && category?.startsWith('material-') && category !== 'material-library') {
            const key = category.replace('material-', '')
            const apiType = materialKeyToApiType(key)
            const rows = await fetchOfficialAssetsAsRows(apiType)
            if (seq !== loadSeqRef.current) return null
            return rows.map(mapUserAssetRowToImportItem)
        }

        if (type === 'material' && !path0) {
            const folderLabel = currentPath[currentPath.length - 1] || ''
            const key = materialLabelToKey(folderLabel)
            if (key) {
                const apiType = materialKeyToApiType(key)
                const rows = await fetchOfficialAssetsAsRows(apiType)
                if (seq !== loadSeqRef.current) return null
                return rows.map(mapUserAssetRowToImportItem)
            }
        }

        if (type === 'current' && path0 && category?.startsWith('project-')) {
            const pid = projectId ? Number(projectId) : NaN
            const ep = episodeId != null && episodeId >= 0 ? Number(episodeId) : 0
            if (!Number.isFinite(pid) || pid <= 0) {
                return []
            }
            const episodeNode = resolveCurrentEpisodeNode(assetCenterTree, pid, ep)
            const categories = getEpisodeCategories(episodeNode)
            const needListCount = categories.some((c) => typeof c.assetCount !== 'number')
            const countByCode = needListCount
                ? countRowsByCategoryCode(await fetchPersonalCenterAllRows(pid, ep))
                : new Map<string, number>()
            if (seq !== loadSeqRef.current) return null
            return buildCategoryFolderItems(categories, countByCode, 'folder-p-', nowLabel())
        }

        if (type === 'current' && path0 && category && !category.startsWith('project-')) {
            const dash = category.indexOf('-')
            if (dash > 0) {
                const projectIdStr = category.slice(0, dash)
                const docKey = category.slice(dash + 1)
                const pid = Number(projectIdStr)
                const ep = episodeId != null && episodeId >= 0 ? Number(episodeId) : 0
                if (Number.isFinite(pid) && pid > 0 && docKey) {
                    const rows = await fetchPersonalCenterRowsByCategory(pid, ep, docKey)
                    if (seq !== loadSeqRef.current) return null
                    return rows.map(mapUserAssetRowToImportItem)
                }
            }
        }

        if (type === 'current' && !path0 && projectId) {
            const folderLabel = currentPath[currentPath.length - 1] || ''
            const pid = Number(projectId)
            const ep = episodeId != null && episodeId >= 0 ? Number(episodeId) : 0
            const episodeNode = resolveCurrentEpisodeNode(assetCenterTree, pid, ep)
            const cat = getEpisodeCategories(episodeNode).find(
                (c) => (c.categoryName || c.categoryCode) === folderLabel
            )
            if (cat?.categoryCode && Number.isFinite(pid) && pid > 0) {
                const rows = await fetchPersonalCenterRowsByCategory(pid, ep, cat.categoryCode)
                if (seq !== loadSeqRef.current) return null
                return rows.map(mapUserAssetRowToImportItem)
            }
        }

        if (type === 'history' && path0 && category?.startsWith('project-')) {
            const pid = Number(category.replace(/^project-/, ''))
            const project = findAssetCenterProject(assetCenterTree, pid)
            const episodes = project?.children ?? []

            if (episodes.length === 1) {
                const ep = episodes[0]!
                const epId = ep.episodeId ?? 0
                const categories = getEpisodeCategories(ep)
                const needListCount = categories.some((c) => typeof c.assetCount !== 'number')
                const countByCode = needListCount
                    ? countRowsByCategoryCode(await fetchPersonalCenterAllRows(pid, epId))
                    : new Map<string, number>()
                if (seq !== loadSeqRef.current) return null
                return buildCategoryFolderItems(categories, countByCode, `folder-hc-${pid}-${epId}-`, nowLabel())
            }

            const folders = await Promise.all(
                (project?.children ?? []).map(async (ep) => {
                    const epId = ep.episodeId ?? 0
                    const cached = resolveNodeAssetCount(ep)
                    const total = cached != null ? cached : await fetchPersonalTypeTotal(pid, epId)
                    return {
                        id: `folder-he-${pid}-${epId}`,
                        name: episodeDisplayLabel(ep),
                        type: 'folder' as const,
                        updatedAt: nowLabel(),
                        itemCount: total ?? 0
                    }
                })
            )
            if (seq !== loadSeqRef.current) return null
            return folders
        }

        if (type === 'history' && path0 && category?.startsWith('episode-')) {
            const m = category.match(/^episode-(\d+)-(\d+)$/)
            if (m) {
                const pid = Number(m[1])
                const ep = Number(m[2])
                const project = findAssetCenterProject(assetCenterTree, pid)
                const episode = findAssetCenterEpisode(project, ep)
                const categories = getEpisodeCategories(episode)
                const needListCount = categories.some((c) => typeof c.assetCount !== 'number')
                const countByCode = needListCount
                    ? countRowsByCategoryCode(await fetchPersonalCenterAllRows(pid, ep))
                    : new Map<string, number>()
                if (seq !== loadSeqRef.current) return null
                return buildCategoryFolderItems(categories, countByCode, `folder-hc-${pid}-${ep}-`, nowLabel())
            }
        }

        if (type === 'history' && category) {
            const dash = category.indexOf('-')
            if (dash > 0) {
                const parts = category.split('-')
                const pid = Number(parts[0])
                if (!Number.isFinite(pid) || pid <= 0) {
                    return []
                }
                let ep = 0
                let docKey = ''
                if (parts.length >= 3 && /^\d+$/.test(parts[1] ?? '')) {
                    ep = Number(parts[1])
                    docKey = parts.slice(2).join('-')
                } else {
                    docKey = parts.slice(1).join('-')
                    ep = episodeId != null && episodeId >= 0 ? Number(episodeId) : 0
                }
                if (docKey && docKey !== 'project') {
                    const rows = await fetchPersonalCenterRowsByCategory(pid, ep, docKey)
                    if (seq !== loadSeqRef.current) return null
                    return rows.map(mapUserAssetRowToImportItem)
                }
            }
        }

        if (type === 'history') {
            return []
        }

        return []
    }

    async function loadAssets() {
        const seq = ++loadSeqRef.current
        setListLoading(true)
        setAssets([])
        try {
            const next = await runLoadAssets(seq)
            if (next != null && seq === loadSeqRef.current) {
                setAssets(
                    next
                        .map((asset) => ({
                            ...asset,
                            importSource: sourceAssets
                                ? 'CANVAS_NODE'
                                : type === 'material'
                                  ? 'OFFICIAL_ASSET'
                                  : 'ASSET_CENTER'
                        }))
                        .filter((asset) => isVisibleImportAsset(asset, acceptAssetType))
                )
            }
        } catch (e: any) {
            if (seq === loadSeqRef.current) {
                message.error(e?.msg ?? e?.message ?? translate('components.steps.import.asset.list.19c4478b'))
                setAssets([])
            }
        } finally {
            if (seq === loadSeqRef.current) setListLoading(false)
        }
    }

    useEffect(() => {
        setSelectedAssetId(null)
        void loadAssets()
    }, [
        category,
        type,
        projectId,
        episodeId,
        assetCenterTree,
        currentPath,
        selectedCategory,
        acceptAssetType,
        sourceAssets
    ])

    const selectAsset = (asset: any) => {
        if (asset.type === 'folder') {
            onNavigate(asset.name)
            return
        }
        if (!isAcceptedImportAsset(asset, acceptAssetType)) {
            onSelect(asset)
            return
        }
        if (multiple) {
            setSelectedAssetId(null)
            onSelect(asset)
        } else {
            setSelectedAssetId(selectedAssetId === asset.id ? null : asset.id)
            onSelect(asset)
        }
    }

    const handleAssetThumbnailClick = (asset: any) => {
        if (asset.type === 'folder') {
            onNavigate(asset.name)
            return
        }
        if (!isAcceptedImportAsset(asset, acceptAssetType)) {
            void handleFilePreview(asset)
            return
        }
        if (displayMode === 'file' || asset.type === 'script' || asset.type === 'video') {
            void handleFilePreview(asset)
            return
        }
        selectAsset(asset)
    }

    const handleThumbnailClick = handleAssetThumbnailClick

    return (
        <div className="asset-list">
            {listLoading ? (
                <div className="asset-list__loading">{translate('components.steps.import.asset.list.f54539fd')}</div>
            ) : assets.length === 0 ? (
                <div className="empty-state">
                    <div className="empty-icon-wrapper">
                        <img src={noDataIconUrl} alt="" className="empty-image-icon empty-image-icon--xl" />
                    </div>
                    <p className="empty-text">{translate('components.steps.import.asset.list.89d9ae34')}</p>
                </div>
            ) : displayMode === 'folder' ? (
                <div className="assets-grid assets-grid--folder">
                    {assets.map((asset) => (
                        <div
                            key={asset.id}
                            className={`asset-card is-folder${isAssetSelected(asset) ? ' active' : ''}`}
                            onClick={() => selectAsset(asset)}
                        >
                            <div
                                className="asset-thumbnail asset-thumbnail--folder"
                                onClick={(e) => {
                                    e.stopPropagation()
                                    handleThumbnailClick(asset)
                                }}
                            >
                                <img src={fileGrayIconUrl} alt="" className="asset-icon folder-icon" />
                            </div>
                            <div className="asset-info">
                                <div className="asset-name">{asset.name}</div>
                                <div className="asset-meta">
                                    <span className="asset-count">
                                        {translate('components.steps.import.asset.list.6012dfc8', {
                                            p0: asset.itemCount ?? 0
                                        })}
                                    </span>
                                    {showAssetMeta(asset, locale) && (
                                        <span className="asset-time">{formatTime(asset.updatedAt, locale)}</span>
                                    )}
                                </div>
                            </div>
                        </div>
                    ))}
                </div>
            ) : displayMode === 'video' ? (
                <div className="assets-grid assets-grid--image">
                    {assets.map((asset) => (
                        <div
                            key={asset.id}
                            className={`asset-card asset-card--image${isAssetSelected(asset) ? ' asset-card--selected' : ''}`}
                            onClick={() => selectAsset(asset)}
                        >
                            <div className="asset-thumbnail aspect-video min-h-[100px] items-stretch justify-stretch">
                                {asset.url ? (
                                    <ImportAssetVideoThumb src={asset.url} title={asset.name} />
                                ) : (
                                    <VideoCameraOutlined className="asset-icon asset-icon--center" />
                                )}
                                {asset.featured && (
                                    <span className="featured-badge">
                                        {translate('components.steps.import.asset.list.cf2834be')}
                                    </span>
                                )}
                                <img
                                    className="asset-card-select"
                                    src={isAssetSelected(asset) ? dialogSelectSelIcon : dialogSelectNorIcon}
                                    alt=""
                                    role="checkbox"
                                    aria-checked={isAssetSelected(asset)}
                                    onClick={(event) => {
                                        event.stopPropagation()
                                        selectAsset(asset)
                                    }}
                                />
                            </div>
                            <div className="asset-info asset-info--image">
                                <div className="asset-name">{asset.name}</div>
                            </div>
                        </div>
                    ))}
                </div>
            ) : displayMode === 'image' ? (
                <div className="assets-grid assets-grid--image">
                    {assets.map((asset) => (
                        <div
                            key={asset.id}
                            className={`asset-card asset-card--image${isAssetSelected(asset) ? ' asset-card--selected' : ''}`}
                            onClick={() => selectAsset(asset)}
                        >
                            <div
                                className="asset-thumbnail asset-thumbnail--image"
                                onClick={(e) => {
                                    e.stopPropagation()
                                    handleAssetThumbnailClick(asset)
                                }}
                            >
                                {asset.thumbnail ? (
                                    <PreviewableImageThumb
                                        src={asset.thumbnail}
                                        alt={asset.name}
                                        title={asset.name}
                                        objectFit="cover"
                                    />
                                ) : (
                                    <img src={noDataIconUrl} alt="" className="asset-image-placeholder" />
                                )}
                                {asset.featured && (
                                    <span className="featured-badge">
                                        {translate('components.steps.import.asset.list.cf2834be')}
                                    </span>
                                )}
                                <img
                                    className="asset-card-select"
                                    src={isAssetSelected(asset) ? dialogSelectSelIcon : dialogSelectNorIcon}
                                    alt=""
                                    role="checkbox"
                                    aria-checked={isAssetSelected(asset)}
                                    onClick={(e) => {
                                        e.stopPropagation()
                                        selectAsset(asset)
                                    }}
                                />
                            </div>
                            <div className="asset-info asset-info--image">
                                <div className="asset-name">{asset.name}</div>
                            </div>
                        </div>
                    ))}
                </div>
            ) : (
                <div className="assets-grid assets-grid--card">
                    {assets.map((asset) => (
                        <div
                            key={asset.id}
                            className={`asset-card${isAssetSelected(asset) ? ' active' : ''}`}
                            onClick={() => selectAsset(asset)}
                        >
                            <div
                                className="asset-thumbnail asset-thumbnail--file"
                                onClick={(e) => {
                                    e.stopPropagation()
                                    handleAssetThumbnailClick(asset)
                                }}
                            >
                                {asset.type === 'video' ? (
                                    <VideoCameraOutlined className="asset-icon asset-icon--center" />
                                ) : (
                                    <FileTextOutlined className="asset-icon asset-icon--center" />
                                )}
                                {asset.featured && (
                                    <span className="featured-badge">
                                        {translate('components.steps.import.asset.list.cf2834be')}
                                    </span>
                                )}
                            </div>
                            <div className="asset-info">
                                <div className="asset-name">{asset.name}</div>
                                {showAssetMeta(asset, locale) && (
                                    <div className="asset-meta">
                                        {showAssetMeta(asset, locale) && (
                                            <span className="asset-time">{formatTime(asset.updatedAt, locale)}</span>
                                        )}
                                    </div>
                                )}
                            </div>
                        </div>
                    ))}
                </div>
            )}

            <Modal
                open={previewOpen}
                width={previewModalWidth}
                footer={null}
                title={null}
                closable={false}
                centered
                zIndex={previewModalZIndex}
                className="import-asset-preview-modal"
                wrapClassName="create-flow-modal import-asset-preview-modal-wrap"
                destroyOnHidden
                onCancel={closePreview}
            >
                <div className="import-asset-preview-modal-shell">
                    <header className="import-asset-preview-modal-header">
                        <h3 className="import-asset-preview-modal-title">{previewTitle}</h3>
                        <button
                            type="button"
                            className="import-asset-preview-modal-close"
                            aria-label={translate('components.steps.import.asset.list.5d549bfd')}
                            onClick={closePreview}
                        >
                            <CloseOutlined />
                        </button>
                    </header>
                    <div className="import-asset-preview-modal-content">
                        {previewLoading ? (
                            <div className="import-asset-preview-modal__loading">
                                {translate('components.steps.import.asset.list.19c35cb1')}
                            </div>
                        ) : previewImageUrl ? (
                            <ImagePreviewViewer url={previewImageUrl} alt={previewTitle} maxHeight="62vh" />
                        ) : (
                            <div
                                className="import-asset-preview-modal__body"
                                dangerouslySetInnerHTML={{__html: previewHtml}}
                            />
                        )}
                    </div>
                </div>
            </Modal>
        </div>
    )
}

export default ImportAssetList
