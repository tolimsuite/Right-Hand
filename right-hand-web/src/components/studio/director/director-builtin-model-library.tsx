'use client'

import {useTranslation} from '@/locales'
import {type RefObject, useEffect, useRef, useState} from 'react'
import {AppstoreAddOutlined, ReloadOutlined, SearchOutlined} from '@ant-design/icons'
import {App, Button, Input} from 'antd'
import type {DirectorSceneData} from '@/types'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {addDirectorModelAssetInstance} from '@/utils/studio/director-model-assets'
import {
    type CanvasLibraryModel,
    canvasModelCategories,
    canvasModelList,
    canvasModelUse
} from '@/utils/canvas/canvas-model-library'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {StudioPanelSelectTrigger} from '../composer/studio-panel-select-trigger'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useInfiniteScrollPagination} from '@/hooks/use-infinite-scroll-pagination'
import {InfiniteScrollLoadFooter} from '@/components/share/feedback/infinite-scroll-load-footer'
import './director-model-library-styles'

export function DirectorBuiltinModelLibrary({
    scene,
    onChange,
    onSelectObject,
    scrollRoot
}: {
    scene: DirectorSceneData
    onChange: (scene: DirectorSceneData) => void
    onSelectObject: (id: string | null) => void
    scrollRoot: RefObject<HTMLDivElement | null>
}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const runtime = useCanvasProjectRuntime()
    const sceneRef = useRef(scene)
    const mounted = useRef(true)
    useEffect(() => {
        mounted.current = true
        return () => {
            mounted.current = false
        }
    }, [])
    useEffect(() => {
        sceneRef.current = scene
    }, [scene])
    const [keyword, setKeyword] = useState('')
    const [search, setSearch] = useState('')
    const [categories, setCategories] = useState<Array<{id: string; name: string}>>([])
    const [categoryId, setCategoryId] = useState(''),
        [categoryOpen, setCategoryOpen] = useState(false)
    const [busy, setBusy] = useState('')
    const [error, setError] = useState('')
    const lock = useRef(false)
    const {items, loading, loadingMore, initialLoaded, loadError, hasMore, loadNextPage, setLoadMoreTrigger} =
        useInfiniteScrollPagination(
            scrollRoot,
            async (pageNum, pageSize) => {
                const rows = await canvasModelList({
                    pageNum,
                    pageSize,
                    categoryId: categoryId || undefined,
                    keyword: search || undefined
                })
                return {rows, hasMore: rows.length === pageSize}
            },
            {
                pageSize: 10,
                appendDelayMs: 250,
                onError: (reason) =>
                    setError(
                        reason instanceof Error
                            ? reason.message
                            : translate('components.studio.director.director.builtin.model.library.47a63606')
                    )
            }
        )
    const models = [...new Map(items.map((model) => [model.id, model])).values()]
    useEffect(() => {
        let active = true
        void canvasModelCategories()
            .then((groups) => {
                if (active) setCategories(groups)
            })
            .catch(() => {
                if (active)
                    message.warning(translate('components.studio.director.director.builtin.model.library.aa88fdbf'))
            })
        return () => {
            active = false
        }
    }, [message])
    useEffect(() => {
        const timer = window.setTimeout(() => setSearch(keyword.trim()), 250)
        return () => window.clearTimeout(timer)
    }, [keyword])
    useEffect(() => {
        setError('')
        void loadNextPage(true)
    }, [categoryId, search, loadNextPage])
    const add = async (model: CanvasLibraryModel) => {
        if (lock.current) return
        if (!runtime?.project) {
            message.error(translate('components.studio.director.director.builtin.model.library.9459af46'))
            return
        }
        const initialState = useStudioUiStore.getState()
        const scope = initialState.scopeKey,
            sceneId = sceneRef.current.id,
            openNodeId = initialState.directorOpenNodeId
        lock.current = true
        setBusy(model.id)
        try {
            const assetId = `library-${model.id}`
            const existing = sceneRef.current.modelAssets?.find(
                (asset) => asset.id === assetId && asset.resourceId && asset.bundle
            )
            const registered = existing
                ? {resourceId: existing.resourceId!, bundle: existing.bundle!}
                : await canvasModelUse(runtime.project.workspace.workspaceId, model.id, `library_${model.id}`)
            const state = useStudioUiStore.getState()
            if (
                !mounted.current ||
                state.scopeKey !== scope ||
                sceneRef.current.id !== sceneId ||
                state.directorOpenNodeId !== openNodeId ||
                !state.nodes.some((node) => node.id === openNodeId)
            )
                return
            const result = addDirectorModelAssetInstance(sceneRef.current, {
                id: assetId,
                resourceId: String(registered.resourceId),
                bundle: registered.bundle,
                name: model.name,
                fileName: 'model.glb',
                url:
                    registered.bundle.files.find((file) => file.path === registered.bundle.rootPath)?.resourceUrl || '',
                format: 'glb',
                kind: JSON.parse(model.metadataJson || '{}').skinned ? 'actor' : 'prop',
                source: 'library',
                byteSize: model.fileSize,
                createdAt: new Date().toISOString()
            })
            sceneRef.current = result.scene
            onChange(result.scene)
            onSelectObject(result.object.id)
        } catch (error) {
            if (mounted.current && useStudioUiStore.getState().scopeKey === scope)
                message.error(
                    error instanceof Error
                        ? error.message
                        : translate('components.studio.director.director.builtin.model.library.a389613b')
                )
        } finally {
            lock.current = false
            if (mounted.current) setBusy('')
        }
    }
    return (
        <section
            className="director-builtin-models"
            aria-label={translate('components.studio.director.director.builtin.model.library.0000293d')}
        >
            <div className="director-model-filters">
                <Input
                    className="director-model-search"
                    prefix={<SearchOutlined aria-hidden />}
                    aria-label={translate('components.studio.director.director.builtin.model.library.3fb03cec')}
                    placeholder={translate('components.studio.director.director.builtin.model.library.00aa5c42')}
                    value={keyword}
                    onChange={(event) => setKeyword(event.target.value)}
                    allowClear
                />
                <StudioCanvasDropdownPopover
                    open={categoryOpen}
                    onOpenChange={setCategoryOpen}
                    ariaLabel={translate('components.studio.director.director.builtin.model.library.6cec8046')}
                    items={[
                        {
                            key: '',
                            label: translate('components.studio.director.director.builtin.model.library.e4da822e')
                        },
                        ...categories.map((category) => ({key: category.id, label: category.name}))
                    ]}
                    activeKey={categoryId}
                    onSelect={(key) => {
                        setCategoryId(key)
                        setCategoryOpen(false)
                    }}
                    trigger={
                        <StudioPanelSelectTrigger
                            className="director-model-category"
                            label={
                                categories.find((category) => category.id === categoryId)?.name ||
                                translate('components.studio.director.director.builtin.model.library.e4da822e')
                            }
                            ariaLabel={translate('components.studio.director.director.builtin.model.library.6cec8046')}
                            aria-haspopup="menu"
                            aria-expanded={categoryOpen}
                        />
                    }
                />
            </div>
            {initialLoaded && !loading && !loadError && !models.length ? (
                <div className="director-model-empty" role="status">
                    <AppstoreAddOutlined aria-hidden />
                    <span>{translate('components.studio.director.director.builtin.model.library.cd02024a')}</span>
                    <small>{translate('components.studio.director.director.builtin.model.library.a8d28e85')}</small>
                </div>
            ) : null}
            {[...new Set(models.map((model) => model.categoryName))].map((category) => (
                <section key={category}>
                    <h4>{category}</h4>
                    <div className="director-choice-list">
                        {models
                            .filter((model) => model.categoryName === category)
                            .map((model) => (
                                <StudioCanvasTooltip
                                    key={model.id}
                                    title={translate(
                                        'components.studio.director.director.builtin.model.library.0022f720',
                                        {
                                            p0: model.name ?? '',
                                            p1: model.versionNo ?? ''
                                        }
                                    )}
                                    placement="right"
                                >
                                    <button
                                        type="button"
                                        disabled={Boolean(busy) || loading}
                                        aria-label={translate(
                                            'components.studio.director.director.builtin.model.library.e54e26ca',
                                            {p0: model.name ?? ''}
                                        )}
                                        onClick={() => void add(model)}
                                    >
                                        {model.thumbnailUrl ? (
                                            <img
                                                src={model.thumbnailUrl}
                                                alt=""
                                                width={32}
                                                height={32}
                                                loading="lazy"
                                            />
                                        ) : (
                                            <AppstoreAddOutlined />
                                        )}
                                        <span>{model.name}</span>
                                        <em>{busy === model.id ? '…' : '+'}</em>
                                    </button>
                                </StudioCanvasTooltip>
                            ))}
                    </div>
                </section>
            ))}
            {loadError && !loadingMore ? (
                <div className="director-model-load-error" role="alert">
                    <strong>{translate('components.studio.director.director.builtin.model.library.4ac87f04')}</strong>
                    <span>
                        {error || translate('components.studio.director.director.builtin.model.library.5c92acc0')}
                    </span>
                    <Button
                        icon={<ReloadOutlined />}
                        aria-label={translate('components.studio.director.director.builtin.model.library.1ea013db')}
                        onClick={() => void loadNextPage(!models.length)}
                    >
                        {translate('components.studio.director.director.builtin.model.library.ca03b1cf')}
                    </Button>
                </div>
            ) : null}
            {initialLoaded && hasMore && !loading && !loadingMore && !loadError ? (
                <div className="director-model-load-trigger" ref={setLoadMoreTrigger} aria-hidden="true" />
            ) : null}
            <InfiniteScrollLoadFooter
                loading={loading || loadingMore}
                hasMore={hasMore}
                hasItems={models.length > 0}
                loadingText={translate('components.studio.director.director.builtin.model.library.363e3b2a')}
                endText={translate('components.studio.director.director.builtin.model.library.74cca1a8')}
            />
        </section>
    )
}
