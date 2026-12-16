'use client'

import {useTranslation} from '@/locales'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'

import {useEffect, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import {CheckOutlined, PlusOutlined, SearchOutlined, StarFilled, StarOutlined} from '@ant-design/icons'
import {StudioSegmentedTabs} from '@/components/studio/composer/studio-segmented-tabs'
import lightningIconRaw from '@/assets/img/icon/lightning.svg'
import {assetUrl} from '@/utils/asset-url'
import {message, Modal} from 'antd'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {
    CANVAS_DROPDOWN_POPOVER_CLASS as STUDIO_CANVAS_DROPDOWN_POPOVER_CLASS,
    CanvasDropdownMenu as StudioCanvasDropdownMenu
} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {useStudioSkillWorkspace} from '@/components/studio/skills/studio-skill-workspace-provider'
import {readSkillAuthoringFiles} from '@/utils/studio/canvas-skill-authoring'
import {type CanvasSkillItem, filterCanvasSkillItems} from '@/utils/studio/canvas-skill-catalog'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import type {useCanvasSkillCatalog} from '@/hooks/studio/use-canvas-skill-catalog'
import {StudioCanvasSkillGallery} from './studio-canvas-skill-gallery'
import '../composer/studio-runtime-workspace-styles'
import './studio-canvas-skill-picker-styles'

type Tab = 'general' | 'favorites' | 'mine'
type Catalog = ReturnType<typeof useCanvasSkillCatalog> & {
    search?: (keyword: string, scope?: 'OFFICIAL' | 'OWNED' | 'FAVORITES') => Promise<void>
    hasMore?: boolean
    loadMore?: () => Promise<void>
}
type HoverPreview = {item: CanvasSkillItem; top: number; left: number}

function previewPosition(rect: DOMRect): {top: number; left: number} {
    const width = 248
    const gap = 12
    const left = rect.left - width - gap
    return {
        top: Math.max(12, Math.min(rect.top, window.innerHeight - 230)),
        left: left >= 8 ? left : rect.right + gap
    }
}

function previewCover(item: CanvasSkillItem) {
    let hash = 0
    for (const char of item.code || item.name) hash = (hash * 33 + char.charCodeAt(0)) % 360
    return {['--skill-hue' as string]: String(hash)}
}

const skillGlyphUrl = assetUrl(lightningIconRaw)

export function StudioCanvasSkillGlyph() {
    useTranslation()
    return (
        <span
            className="canvas-skill-glyph"
            style={{['--canvas-skill-glyph' as string]: `url("${skillGlyphUrl}")`}}
            aria-hidden
        >
            <i />
        </span>
    )
}

export function StudioCanvasSkillPicker({
    selectedCode,
    catalog,
    onSelect,
    disabled = false,
    executionReady = false,
    open: controlledOpen,
    onOpenChange
}: {
    selectedCode: string
    defaultModelCode: string
    catalog: Catalog
    onSelect: (code: string) => void
    disabled?: boolean
    executionReady?: boolean
    open?: boolean
    onOpenChange?: (open: boolean) => void
}) {
    const translate = useTranslation()
    const {items, groups, favorites, loading, error, reload, toggleFavorite} = catalog
    const [localOpen, setLocalOpen] = useState(false)
    const open = controlledOpen ?? localOpen
    const setOpen = (value: boolean) => {
        setLocalOpen(value)
        onOpenChange?.(value)
    }
    const [createOpen, setCreateOpen] = useState(false)
    const [importOpen, setImportOpen] = useState(false)
    const workspace = useStudioSkillWorkspace()
    const [galleryOpen, setGalleryOpen] = useState(false)
    const [tab, setTab] = useState<Tab>('general')
    const [query, setQuery] = useState('')
    const [importing, setImporting] = useState(false)
    const [hover, setHover] = useState<HoverPreview | null>(null)
    const [preview, setPreview] = useState<HoverPreview | null>(null)
    const [previewVisible, setPreviewVisible] = useState(false)
    const fileRef = useRef<HTMLInputElement>(null)
    const folderRef = useRef<HTMLInputElement>(null)
    const hoverTimer = useRef<number | null>(null)
    const previewOpen = useRef(false)
    const importFlight = useRef(false)
    const mounted = useRef(true)
    useEffect(() => {
        mounted.current = true
        return () => {
            mounted.current = false
        }
    }, [])

    useEffect(() => {
        if (open && !catalog.search) void reload()
        else if (!open) {
            setHover(null)
            setCreateOpen(false)
        }
    }, [open, reload, catalog.search])
    useEffect(() => {
        if (!open || !catalog.search) return
        const timer = window.setTimeout(
            () => {
                void catalog.search?.(query, tab === 'mine' ? 'OWNED' : tab === 'favorites' ? 'FAVORITES' : 'OFFICIAL')
            },
            query ? 250 : 0
        )
        return () => window.clearTimeout(timer)
    }, [open, query, tab, catalog.search])
    useEffect(
        () => () => {
            if (hoverTimer.current !== null) window.clearTimeout(hoverTimer.current)
        },
        []
    )
    useEffect(() => {
        if (!hover) {
            previewOpen.current = false
            setPreviewVisible(false)
            const timer = window.setTimeout(() => setPreview(null), 220)
            return () => window.clearTimeout(timer)
        }
        const opening = !previewOpen.current
        previewOpen.current = true
        setPreview(hover)
        if (!opening) {
            setPreviewVisible(true)
            return
        }
        let inner = 0
        const outer = requestAnimationFrame(() => {
            inner = requestAnimationFrame(() => setPreviewVisible(true))
        })
        return () => {
            cancelAnimationFrame(outer)
            cancelAnimationFrame(inner)
        }
    }, [hover])

    const filtered = filterCanvasSkillItems(items, {tab, query, favorites})
    const clearHoverSoon = () => {
        if (hoverTimer.current !== null) window.clearTimeout(hoverTimer.current)
        hoverTimer.current = window.setTimeout(() => setHover(null), 80)
    }
    const keepHover = () => {
        if (hoverTimer.current !== null) window.clearTimeout(hoverTimer.current)
    }
    const changeCreateOpen = (value: boolean) => {
        if (value) {
            keepHover()
            setHover(null)
        }
        setCreateOpen(value)
    }

    const importFiles = async (files: FileList | null) => {
        if (!files?.length || importFlight.current || !workspace) return
        importFlight.current = true
        setImporting(true)
        try {
            const material = await readSkillAuthoringFiles(Array.from(files))
            if (!mounted.current) return
            setImportOpen(false)
            setCreateOpen(false)
            setOpen(false)
            workspace.beginAuthoring(material)
        } catch (cause) {
            message.error(
                cause instanceof Error
                    ? cause.message
                    : translate('components.studio.shell.studio.canvas.skill.picker.bfb130b3')
            )
        } finally {
            importFlight.current = false
            setImporting(false)
            if (fileRef.current) fileRef.current.value = ''
            if (folderRef.current) folderRef.current.value = ''
        }
    }

    return (
        <>
            <StudioCanvasPopover
                surface="content"
                trigger="click"
                arrow={false}
                open={open && (!disabled || Boolean(catalog.search))}
                onOpenChange={(value) => {
                    if (!disabled || catalog.search || !value) setOpen(value)
                }}
                placement="topLeft"
                getPopupContainer={getStudioComposerPopupContainer}
                destroyOnHidden
                classNames={{root: 'canvas-skill-picker-popover'}}
                content={
                    <section
                        className="canvas-skill-picker"
                        role="dialog"
                        aria-label={translate('components.studio.shell.studio.canvas.skill.picker.80f52d33')}
                    >
                        <header className="canvas-skill-picker__header">
                            <div>
                                <strong>{translate('components.shared.bddaf3a9')}</strong>
                                <small>
                                    {translate('components.studio.shell.studio.canvas.skill.picker.1a1974ae')}
                                </small>
                            </div>
                            <div className="canvas-skill-picker__header-actions">
                                <StudioCanvasPopover
                                    trigger={['hover', 'click']}
                                    arrow={false}
                                    placement="bottomRight"
                                    open={createOpen && open && !disabled}
                                    onOpenChange={changeCreateOpen}
                                    getPopupContainer={getStudioComposerPopupContainer}
                                    classNames={{root: STUDIO_CANVAS_DROPDOWN_POPOVER_CLASS}}
                                    zIndex={1400}
                                    destroyOnHidden
                                    content={
                                        <StudioCanvasDropdownMenu
                                            ariaLabel={translate(
                                                'components.studio.shell.studio.canvas.skill.picker.bb40d347'
                                            )}
                                            items={[
                                                {
                                                    key: 'create',
                                                    label: translate(
                                                        'components.studio.shell.studio.canvas.skill.picker.6acede87'
                                                    ),
                                                    description: translate(
                                                        'components.studio.shell.studio.canvas.skill.picker.5c75e42f'
                                                    ),
                                                    icon: <StudioIconGlyph name="skill" />,
                                                    disabled: !workspace,
                                                    disabledHint: translate(
                                                        'components.studio.shell.studio.canvas.skill.picker.fbe86e41'
                                                    )
                                                },
                                                {
                                                    key: 'import',
                                                    label: translate(
                                                        'components.studio.shell.studio.canvas.skill.picker.d315fbde'
                                                    ),
                                                    description: translate(
                                                        'components.studio.shell.studio.canvas.skill.picker.c75415e0'
                                                    ),
                                                    icon: <StudioIconGlyph name="upload" />,
                                                    disabled: !workspace || importing,
                                                    disabledHint: importing
                                                        ? translate(
                                                              'components.studio.shell.studio.canvas.skill.picker.9ee9f120'
                                                          )
                                                        : translate(
                                                              'components.studio.shell.studio.canvas.skill.picker.fbe86e41'
                                                          )
                                                }
                                            ]}
                                            onSelect={(key) => {
                                                setCreateOpen(false)
                                                setOpen(false)
                                                if (key === 'create') workspace?.beginAuthoring()
                                                else setImportOpen(true)
                                            }}
                                        />
                                    }
                                >
                                    <button
                                        type="button"
                                        className="canvas-skill-picker__header-button"
                                        aria-haspopup="menu"
                                        aria-expanded={createOpen}
                                    >
                                        <PlusOutlined />{' '}
                                        {translate('components.studio.shell.studio.canvas.skill.picker.66bad3de')}
                                    </button>
                                </StudioCanvasPopover>
                                <button
                                    type="button"
                                    className="canvas-skill-picker__header-button"
                                    onClick={() => {
                                        setOpen(false)
                                        setGalleryOpen(true)
                                    }}
                                >
                                    {translate('components.studio.shell.studio.canvas.skill.picker.7797d7f2')}
                                </button>
                            </div>
                        </header>
                        <div className="canvas-skill-picker__filters">
                            <StudioSegmentedTabs
                                className="canvas-skill-picker__tabs"
                                ariaLabel={translate('components.studio.shell.studio.canvas.skill.picker.f6c32c34')}
                                value={tab}
                                onChange={setTab}
                                options={[
                                    {
                                        value: 'general',
                                        label: translate('components.studio.shell.studio.canvas.skill.picker.1177f25c')
                                    },
                                    {
                                        value: 'favorites',
                                        label: translate('components.studio.shell.studio.canvas.skill.picker.9a07dcee')
                                    },
                                    {
                                        value: 'mine',
                                        label: translate('components.studio.shell.studio.canvas.skill.picker.2808c7b1')
                                    }
                                ]}
                            />
                            <label className="canvas-skill-picker__search">
                                <SearchOutlined />
                                <input
                                    value={query}
                                    onChange={(event) => setQuery(event.target.value)}
                                    placeholder={translate(
                                        'components.studio.shell.studio.canvas.skill.picker.bf9023e9'
                                    )}
                                    aria-label={translate(
                                        'components.studio.shell.studio.canvas.skill.picker.bf9023e9'
                                    )}
                                />
                            </label>
                        </div>
                        {selectedCode && !executionReady ? (
                            <p className="canvas-skill-picker__notice">
                                {translate('components.studio.shell.studio.canvas.skill.picker.a62003e3')}
                            </p>
                        ) : null}
                        <div
                            className="canvas-skill-picker__list"
                            role="list"
                            aria-label={translate('components.studio.shell.studio.canvas.skill.picker.814ede7b')}
                            aria-busy={loading || importing}
                            onScroll={() => setHover(null)}
                        >
                            {loading ? (
                                <p className="canvas-skill-picker__empty">
                                    {translate('components.studio.shell.studio.canvas.skill.picker.f3df90f6')}
                                </p>
                            ) : null}
                            {error ? (
                                <button
                                    type="button"
                                    className="canvas-skill-picker__retry"
                                    onClick={() => void reload()}
                                >
                                    {translate('components.studio.shell.studio.canvas.skill.picker.072111ee', {
                                        p0: error ?? ''
                                    })}
                                </button>
                            ) : null}
                            {!loading && !error && !filtered.length ? (
                                <p className="canvas-skill-picker__empty">
                                    {query
                                        ? translate('components.studio.shell.studio.canvas.skill.picker.cf5f0a38')
                                        : tab === 'favorites'
                                          ? translate('components.studio.shell.studio.canvas.skill.picker.08d0735b')
                                          : translate('components.studio.shell.studio.canvas.skill.picker.6277f25e')}
                                </p>
                            ) : null}
                            {(catalog.search ? filtered : !loading && !error ? filtered : []).map((item) => (
                                <div
                                    key={item.code || 'general'}
                                    role="listitem"
                                    className={`canvas-skill-picker__row${selectedCode === item.code ? ' is-selected' : ''}`}
                                    onMouseEnter={(event) => {
                                        keepHover()
                                        setHover({
                                            item,
                                            ...previewPosition(event.currentTarget.getBoundingClientRect())
                                        })
                                    }}
                                    onMouseLeave={clearHoverSoon}
                                >
                                    <button
                                        type="button"
                                        disabled={disabled || !item.available}
                                        aria-pressed={selectedCode === item.code}
                                        className="canvas-skill-picker__item"
                                        onClick={() => {
                                            onSelect(item.code)
                                            setOpen(false)
                                        }}
                                    >
                                        <StudioCanvasSkillGlyph />
                                        <span className="canvas-skill-picker__copy">
                                            <span>
                                                <strong>{item.name}</strong>
                                                {!item.available ? (
                                                    <em>
                                                        {translate(
                                                            'components.studio.shell.studio.canvas.skill.picker.169757c8'
                                                        )}
                                                    </em>
                                                ) : null}
                                            </span>
                                            <small>
                                                {!item.available
                                                    ? item.unavailableReason ||
                                                      translate(
                                                          'components.studio.shell.studio.canvas.skill.picker.c4d176bf'
                                                      )
                                                    : item.description || item.group}
                                            </small>
                                        </span>
                                        {selectedCode === item.code ? (
                                            <CheckOutlined className="canvas-skill-picker__check" />
                                        ) : null}
                                    </button>
                                    {item.code ? (
                                        <StudioCanvasTooltip
                                            title={
                                                favorites.includes(item.code)
                                                    ? translate(
                                                          'components.studio.shell.studio.canvas.skill.picker.25837d60'
                                                      )
                                                    : translate(
                                                          'components.studio.shell.studio.canvas.skill.picker.25f5ede0'
                                                      )
                                            }
                                        >
                                            <button
                                                type="button"
                                                className="canvas-skill-picker__star"
                                                aria-label={translate(
                                                    favorites.includes(item.code)
                                                        ? 'components.studio.shell.studio.canvas.skill.picker.0e403595'
                                                        : 'components.studio.shell.studio.canvas.skill.picker.244855d9',
                                                    {p0: item.name}
                                                )}
                                                aria-pressed={favorites.includes(item.code)}
                                                onClick={() => toggleFavorite(item.code)}
                                            >
                                                {favorites.includes(item.code) ? <StarFilled /> : <StarOutlined />}
                                            </button>
                                        </StudioCanvasTooltip>
                                    ) : null}
                                </div>
                            ))}
                        </div>
                        <footer className="canvas-skill-picker__footer">
                            {translate('components.studio.shell.studio.canvas.skill.picker.71e62da5', {
                                p0: filtered.length ?? ''
                            })}
                            {catalog.hasMore ? (
                                <button type="button" disabled={loading} onClick={() => void catalog.loadMore?.()}>
                                    {translate('components.studio.shell.studio.canvas.skill.picker.105d64d7')}
                                </button>
                            ) : null}
                        </footer>
                    </section>
                }
            >
                <StudioCanvasTooltip
                    title={
                        selectedCode
                            ? translate('components.studio.shell.studio.canvas.skill.picker.475e8654', {
                                  p0: translate('components.shared.bddaf3a9'),
                                  p1: items.find((item) => item.code === selectedCode)?.name || selectedCode
                              })
                            : translate('components.studio.shell.studio.canvas.skill.picker.5e1ca8f3')
                    }
                    placement="top"
                >
                    <StudioComposerChip
                        className={`canvas-agent-tool-select is-icon-only${selectedCode ? ' is-skill-selected' : ''}`}
                        icon={<StudioIconGlyph name="skill" />}
                        label={translate('components.shared.bddaf3a9')}
                        arrow={false}
                        active={open && (!disabled || Boolean(catalog.search))}
                        disabled={disabled && !catalog.search}
                        aria-label={
                            selectedCode
                                ? translate('components.studio.shell.studio.canvas.skill.picker.2a8de3e5', {
                                      p0: (items.find((item) => item.code === selectedCode)?.name || selectedCode) ?? ''
                                  })
                                : translate('components.studio.shell.studio.canvas.skill.picker.f9902941')
                        }
                        aria-haspopup="dialog"
                        aria-expanded={open}
                    />
                </StudioCanvasTooltip>
            </StudioCanvasPopover>
            {preview && !createOpen
                ? createPortal(
                      <aside
                          className={`canvas-skill-preview${previewVisible ? ' is-shown' : ''}`}
                          style={{top: preview.top, left: preview.left}}
                          role="note"
                          aria-label={preview.item.name}
                          onMouseEnter={keepHover}
                          onMouseLeave={clearHoverSoon}
                      >
                          <span
                              className="canvas-skill-preview__cover"
                              style={preview.item.iconUrl ? undefined : previewCover(preview.item)}
                          >
                              {preview.item.iconUrl ? <img src={preview.item.iconUrl} alt="" /> : null}
                          </span>
                          <div className="canvas-skill-preview__body">
                              <strong>{preview.item.name}</strong>
                              <p>{preview.item.description || preview.item.group}</p>
                          </div>
                      </aside>,
                      document.body
                  )
                : null}
            <Modal
                open={importOpen}
                onCancel={() => {
                    if (!importing) setImportOpen(false)
                }}
                title={translate('components.studio.shell.studio.canvas.skill.picker.d315fbde')}
                footer={null}
                width={520}
                centered
                destroyOnHidden
                className="create-flow-modal canvas-skill-import-modal"
                mask={{closable: !importing}}
                closable={!importing}
                keyboard={!importing}
            >
                <p>{translate('components.studio.shell.studio.canvas.skill.picker.792c6249')}</p>
                <div className="canvas-skill-picker__create-menu" aria-busy={importing}>
                    <button type="button" disabled={importing} onClick={() => fileRef.current?.click()}>
                        <StudioIconGlyph name="upload" />
                        <span>
                            <strong>{translate('components.studio.shell.studio.canvas.skill.picker.576a63b2')}</strong>
                            <small>{translate('components.studio.shell.studio.canvas.skill.picker.e44a2276')}</small>
                        </span>
                    </button>
                    <button type="button" disabled={importing} onClick={() => folderRef.current?.click()}>
                        <StudioIconGlyph name="library" />
                        <span>
                            <strong>{translate('components.studio.shell.studio.canvas.skill.picker.be5685a1')}</strong>
                            <small>{translate('components.studio.shell.studio.canvas.skill.picker.deff7b93')}</small>
                        </span>
                    </button>
                </div>
                {importing ? (
                    <p role="status">{translate('components.studio.shell.studio.canvas.skill.picker.48caf3e8')}</p>
                ) : null}
            </Modal>
            <input
                ref={fileRef}
                type="file"
                accept=".md,text/markdown,text/plain"
                hidden
                onChange={(event) => void importFiles(event.target.files)}
            />
            <input
                ref={folderRef}
                type="file"
                hidden
                {...{webkitdirectory: '', directory: ''}}
                onChange={(event) => void importFiles(event.target.files)}
            />
            <StudioCanvasSkillGallery
                open={galleryOpen}
                items={items}
                groups={groups}
                favorites={favorites}
                onClose={() => setGalleryOpen(false)}
                onToggleFavorite={toggleFavorite}
                onSelect={onSelect}
                onSearch={catalog.search}
                hasMore={catalog.hasMore}
                onLoadMore={catalog.loadMore}
                loading={loading}
            />
        </>
    )
}
