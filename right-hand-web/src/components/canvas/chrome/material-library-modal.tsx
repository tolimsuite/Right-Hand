'use client'

import {useTranslation} from '@/locales'
import '@/components/studio/composer/studio-library-modals-styles'
import {useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {message, Modal} from 'antd'
import type {MergedAssetVO, UserAssetCustomTypeItem, UserAssetStyleCategoryItem} from '@/types/business-api'
import type {CanvasNode, ComposerRef, SavedAsset} from '@/types'
import {userAssetCustomTypeList, userAssetMergedPage, userAssetStyleCategoryList} from '@/utils/business-api'
import {resolveMediaPlaybackUrl} from '@/utils/media-fetch'
import {mapMergedAssetsToStyleCards} from '@/utils/map-merged-style-assets'
import {StudioStyleCard} from '@/components/studio/composer/studio-style-card'
import type {MaterialNodeKind} from '@/utils/studio/node-kind'
import {
    type CatalogMaterialPick,
    catalogMaterialReference,
    materialAssetKey,
    materialOfficialTypes,
    mergeMaterialCatalog,
    officialAssetToNodeData,
    styleCardToNodeData
} from '@/utils/studio/material-library'

type ProjectMedia = 'image' | 'video' | 'audio'
type Section =
    | {source: 'project'; media: ProjectMedia}
    | {source: 'official'; assetType?: string}
    | {source: 'style'; categoryCode?: string}

const PAGE_SIZE = 60
const EMPTY_NODES: CanvasNode[] = []
const EMPTY_ASSETS: SavedAsset[] = []

export type MaterialPick = {kind: 'project'; ref: ComposerRef} | CatalogMaterialPick

export function MaterialLibraryModal({
    open,
    onOpenChange,
    nodes = EMPTY_NODES,
    assets = EMPTY_ASSETS,
    replacementKind,
    onPick
}: {
    open: boolean
    onOpenChange: (open: boolean) => void
    nodes?: CanvasNode[]
    assets?: SavedAsset[]
    replacementKind?: MaterialNodeKind
    onPick: (pick: MaterialPick) => void
}) {
    const translate = useTranslation()
    const [section, setSection] = useState<Section>(() =>
        replacementKind === 'style_library'
            ? {source: 'style'}
            : replacementKind === 'official_asset'
              ? {source: 'official'}
              : {source: 'project', media: 'image'}
    )
    const [officialTypes, setOfficialTypes] = useState<UserAssetCustomTypeItem[]>([])
    const [styleCategories, setStyleCategories] = useState<UserAssetStyleCategoryItem[]>([])
    const [catalog, setCatalog] = useState<MergedAssetVO[]>([])
    const [page, setPage] = useState(1)
    const [hasMore, setHasMore] = useState(false)
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')
    const loadingRef = useRef(false)
    const requestRef = useRef(0)
    const pickedRef = useRef(false)

    useEffect(() => {
        if (!open) return
        pickedRef.current = false
        let alive = true
        void userAssetCustomTypeList()
            .then((types) => {
                if (alive) setOfficialTypes(types)
            })
            .catch(() => {
                if (alive) setOfficialTypes([])
            })
        void userAssetStyleCategoryList()
            .then((rows) => {
                if (alive) setStyleCategories(rows.filter((item) => item.code && item.label))
            })
            .catch(() => {
                if (alive) setStyleCategories([])
            })
        return () => {
            alive = false
        }
    }, [open])

    const officialNav = useMemo(() => materialOfficialTypes(officialTypes), [officialTypes])
    const projectItems = useMemo(() => {
        if (section.source !== 'project') return []
        const mediaKind = section.media
        const saved = assets.filter((asset) => asset.mediaKind === mediaKind || asset.kind === mediaKind)
        const fromNodes = nodes
            .filter(
                (node) => node.data.kind !== 'style_library' && node.data.mediaUrl && node.data.mediaKind === mediaKind
            )
            .map((node) => ({
                id: node.id,
                title: node.data.title,
                mediaUrl: node.data.mediaUrl!,
                sourceNodeId: node.id
            }))
        const savedItems = saved.map((asset) => ({
            id: asset.id,
            title: asset.title,
            mediaUrl: asset.mediaUrl,
            sourceNodeId: asset.sourceNodeId
        }))
        return [
            ...new Map(
                [...savedItems, ...fromNodes].map((item) => [`${item.sourceNodeId ?? ''}:${item.mediaUrl}`, item])
            ).values()
        ]
    }, [assets, nodes, section])

    const loadCatalog = useCallback(
        async (next: Exclude<Section, {source: 'project'}>, nextPage: number) => {
            const request = ++requestRef.current
            loadingRef.current = true
            setLoading(true)
            setError('')
            try {
                let catalogPage = nextPage
                for (;;) {
                    const {list, total} = await userAssetMergedPage({
                        sourceFlag: next.source === 'official' ? 'official' : undefined,
                        assetType: next.source === 'style' ? 'style' : next.assetType,
                        categoryCode: next.source === 'style' ? next.categoryCode : undefined,
                        pageNum: catalogPage,
                        pageSize: PAGE_SIZE
                    })
                    if (request !== requestRef.current) return
                    const items = list.filter((asset) =>
                        next.source === 'style' ? asset.assetType === 'style' : asset.assetType !== 'style'
                    )
                    const more = catalogPage * PAGE_SIZE < total
                    if (!items.length && more) {
                        catalogPage += 1
                        continue
                    }
                    setCatalog((current) => mergeMaterialCatalog(nextPage === 1 ? [] : current, items))
                    setPage(catalogPage)
                    setHasMore(more)
                    break
                }
            } catch {
                if (request !== requestRef.current) return
                if (nextPage === 1) setCatalog([])
                setError(translate('components.canvas.chrome.material.library.modal.ec364e60'))
            } finally {
                if (request === requestRef.current) {
                    loadingRef.current = false
                    setLoading(false)
                }
            }
        },
        [translate]
    )

    useEffect(() => {
        if (!open || section.source === 'project') {
            requestRef.current += 1
            loadingRef.current = false
            return
        }
        setCatalog([])
        void loadCatalog(section, 1)
    }, [loadCatalog, open, section])

    const chooseSection = (next: Section) => {
        setCatalog([])
        setPage(1)
        setHasMore(false)
        setError('')
        setSection(next)
    }

    const pickProject = (item: {id: string; title: string; mediaUrl: string; sourceNodeId?: string}) => {
        if (section.source !== 'project' || pickedRef.current) return
        pickedRef.current = true
        const onCanvas = Boolean(item.sourceNodeId && nodes.some((node) => node.id === item.sourceNodeId))
        onPick({
            kind: 'project',
            ref: {
                id: onCanvas ? `node:${item.sourceNodeId}` : `asset:${item.id}`,
                kind: onCanvas ? 'node' : 'asset',
                ...(onCanvas ? {nodeId: item.sourceNodeId} : {assetId: item.id}),
                title: item.title,
                mediaKind: section.media,
                previewUrl: item.mediaUrl
            }
        })
        onOpenChange(false)
    }

    const styleSection = section.source === 'style'
    const catalogItems = catalog.map((asset) => {
        const [style] = styleSection ? mapMergedAssetsToStyleCards([asset]) : []
        return {
            key: materialAssetKey(asset),
            title:
                style?.name ??
                (asset.assetName || translate('components.canvas.chrome.material.library.modal.7a7138ba')),
            preview: style?.thumbnail ?? String(asset.imageUrl || ''),
            asset,
            style
        }
    })

    const pickCatalog = ({asset, style}: (typeof catalogItems)[number]) => {
        if (pickedRef.current) return
        if (style && !style.promptText?.trim()) {
            message.warning(translate('components.canvas.chrome.material.library.modal.d35e0c3f'))
            return
        }
        const data = style ? styleCardToNodeData(style) : officialAssetToNodeData(asset)
        if (!data) {
            message.warning(translate('components.canvas.chrome.material.library.modal.f42bbb8d'))
            return
        }
        pickedRef.current = true
        onPick({
            kind: 'node',
            nodeKind: style ? 'style_library' : 'official_asset',
            data,
            ref: catalogMaterialReference(asset, data)
        })
        onOpenChange(false)
    }

    return (
        <Modal
            open={open}
            title={
                <span className="material-library__title">
                    {replacementKind
                        ? replacementKind === 'style_library'
                            ? translate('components.canvas.chrome.material.library.modal.a5ee5fbb')
                            : translate('components.canvas.chrome.material.library.modal.fc53e196')
                        : translate('components.canvas.chrome.material.library.modal.ae26058f')}
                </span>
            }
            footer={null}
            width="min(1080px, calc(100vw - 32px))"
            centered
            className="material-library dialog-viewport"
            onCancel={() => onOpenChange(false)}
        >
            <div className="material-library__body">
                <nav
                    className="material-library__nav"
                    aria-label={translate('components.canvas.chrome.material.library.modal.dba48107')}
                >
                    {!replacementKind ? (
                        <>
                            <h3>{translate('components.canvas.chrome.material.library.modal.8b9ceee2')}</h3>
                            {(['image', 'video', 'audio'] as const).map((media) => (
                                <button
                                    key={media}
                                    type="button"
                                    className={
                                        section.source === 'project' && section.media === media ? 'is-active' : ''
                                    }
                                    onClick={() => chooseSection({source: 'project', media})}
                                >
                                    {media === 'image'
                                        ? translate('components.canvas.chrome.material.library.modal.1f7ddfb7')
                                        : media === 'video'
                                          ? translate('components.canvas.chrome.material.library.modal.f0387568')
                                          : translate('components.canvas.chrome.material.library.modal.4ff8df03')}
                                </button>
                            ))}
                        </>
                    ) : null}
                    {replacementKind !== 'style_library' ? (
                        <>
                            <h3>{translate('components.canvas.chrome.material.library.modal.dd1b191c')}</h3>
                            <button
                                type="button"
                                className={section.source === 'official' && !section.assetType ? 'is-active' : ''}
                                onClick={() => chooseSection({source: 'official'})}
                            >
                                {translate('components.canvas.chrome.material.library.modal.a163379e')}
                            </button>
                            {officialNav.map((item) => (
                                <button
                                    key={item.code}
                                    type="button"
                                    className={
                                        section.source === 'official' && section.assetType === item.code
                                            ? 'is-active'
                                            : ''
                                    }
                                    onClick={() => chooseSection({source: 'official', assetType: item.code})}
                                >
                                    {item.name}
                                </button>
                            ))}
                        </>
                    ) : null}
                    {replacementKind !== 'official_asset' ? (
                        <>
                            <h3>{translate('components.canvas.chrome.material.library.modal.f9bcf74a')}</h3>
                            <button
                                type="button"
                                className={section.source === 'style' && !section.categoryCode ? 'is-active' : ''}
                                onClick={() => chooseSection({source: 'style'})}
                            >
                                {translate('components.canvas.chrome.material.library.modal.ddba2734')}
                            </button>
                            {styleCategories.map((item) => (
                                <button
                                    key={item.code}
                                    type="button"
                                    className={
                                        section.source === 'style' && section.categoryCode === item.code
                                            ? 'is-active'
                                            : ''
                                    }
                                    onClick={() => chooseSection({source: 'style', categoryCode: item.code})}
                                >
                                    {item.label}
                                </button>
                            ))}
                        </>
                    ) : null}
                </nav>
                <div className="material-library__main">
                    <div
                        className={`material-library__grid${styleSection ? ' material-library__grid--styles' : ''}`}
                        onScroll={(event) => {
                            if (section.source === 'project' || loadingRef.current || !hasMore) return
                            const node = event.currentTarget
                            if (node.scrollHeight - node.scrollTop - node.clientHeight < 160)
                                void loadCatalog(section, page + 1)
                        }}
                    >
                        {section.source === 'project' ? (
                            projectItems.length ? (
                                projectItems.map((item) => (
                                    <button
                                        key={`${item.sourceNodeId ?? 'asset'}:${item.id}`}
                                        type="button"
                                        className="material-library__card"
                                        onClick={() => pickProject(item)}
                                    >
                                        <div className="material-library__preview">
                                            {section.media === 'video' ? (
                                                <video
                                                    src={`${resolveMediaPlaybackUrl(item.mediaUrl)}#t=0.1`}
                                                    muted
                                                    playsInline
                                                    preload="metadata"
                                                />
                                            ) : section.media === 'audio' ? (
                                                <i>
                                                    {translate(
                                                        'components.canvas.chrome.material.library.modal.4ff8df03'
                                                    )}
                                                </i>
                                            ) : (
                                                <img src={item.mediaUrl} alt="" loading="lazy" decoding="async" />
                                            )}
                                        </div>
                                        <span>{item.title}</span>
                                    </button>
                                ))
                            ) : (
                                <div className="material-library__empty">
                                    {translate('components.canvas.chrome.material.library.modal.afcdbf68')}
                                </div>
                            )
                        ) : error ? (
                            <div className="material-library__empty">{error}</div>
                        ) : catalogItems.length ? (
                            catalogItems.map((item) =>
                                item.style ? (
                                    <StudioStyleCard
                                        key={item.key}
                                        id={item.style.id}
                                        name={item.title}
                                        thumbnail={item.preview}
                                        featured={item.style.featured}
                                        onSelect={() => pickCatalog(item)}
                                    />
                                ) : (
                                    <button
                                        key={item.key}
                                        type="button"
                                        className="material-library__card"
                                        onClick={() => pickCatalog(item)}
                                    >
                                        <div className="material-library__preview">
                                            {item.preview ? (
                                                <img src={item.preview} alt="" loading="lazy" decoding="async" />
                                            ) : (
                                                <i>
                                                    {translate(
                                                        'components.canvas.chrome.material.library.modal.dcbc4315'
                                                    )}
                                                </i>
                                            )}
                                        </div>
                                        <span>{item.title}</span>
                                    </button>
                                )
                            )
                        ) : loading ? (
                            <div className="material-library__empty">
                                {translate('components.canvas.chrome.material.library.modal.96627a49')}
                            </div>
                        ) : (
                            <div className="material-library__empty">
                                {section.source === 'style'
                                    ? translate('components.canvas.chrome.material.library.modal.7d60f70e')
                                    : translate('components.canvas.chrome.material.library.modal.cd625552')}
                            </div>
                        )}
                        {loading && catalogItems.length ? (
                            <div className="material-library__more">
                                {translate('components.canvas.chrome.material.library.modal.34f34fe0')}
                            </div>
                        ) : null}
                    </div>
                </div>
            </div>
        </Modal>
    )
}
