'use client'

import {useTranslation} from '@/locales'
import {DownloadOutlined, FullscreenExitOutlined, PictureOutlined} from '@ant-design/icons'
import {type CSSProperties, useEffect, useLayoutEffect, useRef} from 'react'
import type {CanvasImageGalleryResult} from '@/utils/canvas/canvas-image-gallery'

export function ImageResultGallery({
    results,
    mainResultId,
    title,
    collapsed,
    canEdit,
    selectingResultId,
    onCollapse,
    onExpand,
    onSelect,
    onSelectMain,
    onDownload,
    onPreview,
    onMainIntrinsicSize
}: {
    results: CanvasImageGalleryResult[]
    mainResultId?: string
    title: string
    collapsed: boolean
    canEdit: boolean
    selectingResultId: string | null
    onCollapse: () => void
    onExpand: () => void
    onSelect: () => void
    onSelectMain: (resultId: string) => void
    onDownload: (result: CanvasImageGalleryResult) => void
    onPreview: (result: CanvasImageGalleryResult) => void
    onMainIntrinsicSize?: (width: number, height: number) => void
}) {
    const translate = useTranslation()
    const mainIndex = Math.max(
        0,
        results.findIndex((result) => result.resultId === mainResultId)
    )
    const main = results[mainIndex]
    const mainImage = useRef<HTMLImageElement>(null)
    const toggleButton = useRef<HTMLButtonElement>(null)
    const restoreToggleFocus = useRef(false)
    const columns = Math.ceil(Math.sqrt(results.length))
    const rows = Math.ceil(results.length / columns)

    useEffect(() => {
        const image = mainImage.current
        if (image?.naturalWidth) onMainIntrinsicSize?.(image.naturalWidth, image.naturalHeight)
    }, [main?.resultUrl, onMainIntrinsicSize])

    useLayoutEffect(() => {
        if (!restoreToggleFocus.current) return
        restoreToggleFocus.current = false
        toggleButton.current?.focus({preventScroll: true})
    }, [collapsed])

    if (!main) return null

    return (
        <div
            className={`image-gallery image-gallery--${collapsed ? 'collapsed' : 'expanded'}`}
            style={{'--gallery-columns': columns, '--gallery-rows': rows} as CSSProperties}
            onClick={onSelect}
        >
            {results.map((result, index) => {
                const primary = result.resultId === main.resultId
                const covered = collapsed && !primary
                const depth = primary ? 0 : index + (index < mainIndex ? 1 : 0)
                const spread = Math.min(depth, (depth * 3) / Math.max(1, results.length - 1))
                const imageAlt = covered
                    ? ''
                    : collapsed
                      ? translate('components.canvas.node.image.image.result.gallery.0a83dc02', {p0: title})
                      : primary
                        ? translate('components.canvas.node.image.image.result.gallery.imageAltMain', {
                              p0: title,
                              p1: index + 1
                          })
                        : translate('components.canvas.node.image.image.result.gallery.imageAlt', {
                              p0: title,
                              p1: index + 1
                          })
                return (
                    <div
                        className={`image-gallery__tile${primary ? ' is-primary' : ''}`}
                        key={result.resultId}
                        aria-hidden={covered || undefined}
                        style={
                            {
                                '--gallery-column': index % columns,
                                '--gallery-row': Math.floor(index / columns),
                                '--gallery-depth': depth,
                                '--gallery-spread': spread
                            } as CSSProperties
                        }
                    >
                        <img
                            ref={primary ? mainImage : undefined}
                            data-source-image={primary ? 'true' : undefined}
                            src={result.resultUrl}
                            alt={imageAlt}
                            draggable={false}
                            loading={primary || collapsed ? 'eager' : 'lazy'}
                            decoding="async"
                            onLoad={
                                primary
                                    ? (event) =>
                                          onMainIntrinsicSize?.(
                                              event.currentTarget.naturalWidth,
                                              event.currentTarget.naturalHeight
                                          )
                                    : undefined
                            }
                            onDoubleClick={(event) => {
                                event.stopPropagation()
                                onPreview(result)
                            }}
                        />
                        {!collapsed && primary ? (
                            <span className="image-gallery__primary-label">
                                {translate('components.canvas.node.image.image.result.gallery.50598988')}
                            </span>
                        ) : null}
                        {!collapsed ? (
                            <div className="image-gallery__actions nodrag">
                                <button
                                    type="button"
                                    aria-label={translate(
                                        'components.canvas.node.image.image.result.gallery.2c345599',
                                        {p0: index + 1}
                                    )}
                                    onClick={(event) => {
                                        event.stopPropagation()
                                        onDownload(result)
                                    }}
                                >
                                    <DownloadOutlined aria-hidden="true" />
                                    <span>
                                        {translate('components.canvas.node.image.image.result.gallery.8bc55578')}
                                    </span>
                                </button>
                                {primary ? (
                                    <button
                                        ref={toggleButton}
                                        type="button"
                                        aria-label={translate(
                                            'components.canvas.node.image.image.result.gallery.648b29f0'
                                        )}
                                        onClick={(event) => {
                                            event.stopPropagation()
                                            restoreToggleFocus.current = event.detail === 0
                                            onSelect()
                                            onCollapse()
                                        }}
                                    >
                                        <FullscreenExitOutlined aria-hidden="true" />
                                        <span>
                                            {translate('components.canvas.node.image.image.result.gallery.ca6af83f')}
                                        </span>
                                    </button>
                                ) : canEdit ? (
                                    <button
                                        type="button"
                                        aria-label={translate(
                                            'components.canvas.node.image.image.result.gallery.ce22143f',
                                            {p0: index + 1}
                                        )}
                                        disabled={selectingResultId !== null}
                                        onClick={(event) => {
                                            event.stopPropagation()
                                            onSelect()
                                            onSelectMain(result.resultId)
                                        }}
                                    >
                                        {selectingResultId === result.resultId
                                            ? translate('components.canvas.node.image.image.result.gallery.c0c4551f')
                                            : translate('components.canvas.node.image.image.result.gallery.ff999a97')}
                                    </button>
                                ) : null}
                            </div>
                        ) : null}
                    </div>
                )
            })}
            {collapsed ? (
                <button
                    ref={toggleButton}
                    type="button"
                    className="image-gallery__count nodrag"
                    aria-label={translate('components.canvas.node.image.image.result.gallery.51343a2c', {
                        p0: results.length
                    })}
                    onClick={(event) => {
                        event.stopPropagation()
                        restoreToggleFocus.current = event.detail === 0
                        onSelect()
                        onExpand()
                    }}
                >
                    <PictureOutlined aria-hidden="true" />{' '}
                    {translate('components.canvas.node.image.image.result.gallery.b74d2b6a', {p0: results.length})}
                </button>
            ) : null}
        </div>
    )
}
