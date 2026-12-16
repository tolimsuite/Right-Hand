'use client'

import {useTranslation} from '@/locales'
import type {FlowAssetFormPreview} from '@/types'
import {openImagePreviewModal} from '@/utils/open-image-preview-modal'
import {CanvasTooltip} from './canvas-tooltip'

export function FlowAssetGallery({assetTitle, forms}: {assetTitle: string; forms: FlowAssetFormPreview[]}) {
    const translate = useTranslation()
    return (
        <section
            className="flow-asset-gallery nodrag nowheel"
            aria-label={translate('components.canvas.chrome.flow.asset.gallery.3c3eb694', {p0: assetTitle ?? ''})}
        >
            <div className="flow-asset-gallery__track">
                {forms.map((form) => (
                    <article key={form.formId} className="flow-asset-gallery__form">
                        <header>
                            <strong>{form.name}</strong>
                            <span>
                                {translate('components.canvas.chrome.flow.asset.gallery.3e07579a', {
                                    p0: form.images.length ?? ''
                                })}
                            </span>
                        </header>
                        {form.prompt ? (
                            <CanvasTooltip title={form.prompt}>
                                <p>{form.prompt}</p>
                            </CanvasTooltip>
                        ) : null}
                        {form.images.length ? (
                            <div className="flow-asset-gallery__images">
                                {form.images.map((image, imageIndex) => (
                                    <button
                                        key={String(image.imageId)}
                                        type="button"
                                        className={image.selected ? 'is-selected' : ''}
                                        aria-label={translate('components.canvas.chrome.flow.asset.gallery.c82831dd', {
                                            p0: form.name,
                                            p1:
                                                image.name ||
                                                translate('components.canvas.chrome.flow.asset.gallery.50be2922', {
                                                    p0: imageIndex + 1
                                                })
                                        })}
                                        onClick={(event) => {
                                            event.stopPropagation()
                                            openImagePreviewModal({
                                                url: image.imageUrl,
                                                title: `${assetTitle} · ${form.name}${image.name ? ` · ${image.name}` : ''}`
                                            })
                                        }}
                                    >
                                        <img
                                            src={image.imageUrl}
                                            alt={`${form.name}${image.name || translate('components.canvas.chrome.flow.asset.gallery.50be2922', {p0: imageIndex + 1})}`}
                                            draggable={false}
                                        />
                                        {image.selected ? (
                                            <span>
                                                {translate('components.canvas.chrome.flow.asset.gallery.50598988')}
                                            </span>
                                        ) : null}
                                    </button>
                                ))}
                            </div>
                        ) : (
                            <small>{translate('components.canvas.chrome.flow.asset.gallery.26431df3')}</small>
                        )}
                    </article>
                ))}
            </div>
        </section>
    )
}
