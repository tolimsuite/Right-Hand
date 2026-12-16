'use client'

import {useTranslation} from '@/locales'
import {useRef} from 'react'
import {Switch} from 'antd'
import {CloseOutlined, LeftOutlined, RightOutlined} from '@ant-design/icons'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {assetUrl} from '@/utils/asset-url'
import dialogAddIconRaw from '@/assets/img/icon/dialog-add.svg'
import type {PanelReferenceImage, PanelSelectModalType, StoryboardGeneratePanelMode} from './types'

const dialogAddIcon = assetUrl(dialogAddIconRaw)

interface AssetRowsProps {
    mode: StoryboardGeneratePanelMode
    showStoryboardVideoAssets: boolean
    nineGridEnabled: boolean
    referenceImage: PanelReferenceImage
    sceneImages: any[]
    characterImages: any[]
    propImages: any[]
    otherImages: any[]
    onNineGridEnabledChange?: (value: boolean) => void
    onStoryboardVideoReferenceClick: () => void
    onClearReference?: () => void
    onOpenSelectModal?: (type: PanelSelectModalType) => void
    onPreviewAssetImage?: (img: any) => void
    onRemoveOtherImage?: (index: number) => void
}

export function StoryboardPanelAssetRows({
    mode,
    showStoryboardVideoAssets,
    nineGridEnabled,
    referenceImage,
    sceneImages,
    characterImages,
    propImages,
    otherImages,
    onNineGridEnabledChange,
    onStoryboardVideoReferenceClick,
    onClearReference,
    onOpenSelectModal,
    onPreviewAssetImage,
    onRemoveOtherImage
}: AssetRowsProps) {
    const translate = useTranslation()
    const sceneRowRef = useRef<HTMLDivElement | null>(null)
    const characterRowRef = useRef<HTMLDivElement | null>(null)
    const propRowRef = useRef<HTMLDivElement | null>(null)

    function scrollRow(row: 'scene' | 'character' | 'prop', direction: number) {
        const refMap = {
            scene: sceneRowRef,
            character: characterRowRef,
            prop: propRowRef
        }
        const el = refMap[row].current
        if (!el) return
        const step = 200
        try {
            el.scrollBy({left: step * direction, behavior: 'smooth'})
        } catch {
            el.scrollLeft += step * direction
        }
    }

    if (mode === 'storyboardVideo' && showStoryboardVideoAssets) {
        const hasReference = !!(referenceImage?.url || referenceImage?.thumbnail)
        return (
            <div className="asset-panel">
                <div className="asset-row asset-row-switch">
                    <div className="asset-label">
                        <span className="asset-dot" />
                        {translate('components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.6edce571')}
                    </div>
                    <Switch
                        checked={nineGridEnabled}
                        disabled={!referenceImage}
                        size="small"
                        onChange={(checked) => onNineGridEnabledChange?.(checked)}
                    />
                </div>
                <div className="asset-row">
                    <div className="asset-reference-single">
                        <div className="asset-reference-item" onClick={onStoryboardVideoReferenceClick}>
                            {hasReference ? (
                                <ShimmerImage
                                    src={String(referenceImage?.url || referenceImage?.thumbnail || '')}
                                    imgClass="asset-reference-img"
                                    objectFit="cover"
                                    revealDirection="fade"
                                />
                            ) : (
                                <div className="asset-reference-placeholder">
                                    <img src={dialogAddIcon} alt="" />
                                    <span>
                                        {translate(
                                            'components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.3a7b7e08'
                                        )}
                                    </span>
                                </div>
                            )}
                            {hasReference ? (
                                <div
                                    className="asset-reference-remove"
                                    onClick={(e) => {
                                        e.stopPropagation()
                                        onClearReference?.()
                                    }}
                                >
                                    <CloseOutlined />
                                </div>
                            ) : null}
                        </div>
                    </div>
                </div>
            </div>
        )
    }

    function renderScrollRow(
        label: string,
        images: any[],
        rowKey: 'scene' | 'character' | 'prop',
        rowRef: React.RefObject<HTMLDivElement | null>,
        importText: string
    ) {
        return (
            <div className="asset-row">
                <div className="asset-label">{label}</div>
                <div className="asset-horizontal-wrap">
                    {images.length > 1 ? (
                        <button
                            type="button"
                            className="asset-arrow asset-arrow-left"
                            onClick={() => scrollRow(rowKey, -1)}
                        >
                            <LeftOutlined />
                        </button>
                    ) : null}
                    <div ref={rowRef} className="asset-horizontal">
                        {images.map((img, idx) => (
                            <div
                                key={img.id || idx}
                                className="asset-thumb-item"
                                onClick={() => onPreviewAssetImage?.(img)}
                            >
                                {img.url || img.thumbnail ? (
                                    <ShimmerImage
                                        src={img.url || img.thumbnail}
                                        imgClass="asset-thumb-img"
                                        objectFit="cover"
                                        revealDirection="fade"
                                    />
                                ) : null}
                                <span className="asset-thumb-name">{img.title || img.name || label}</span>
                            </div>
                        ))}
                        <button
                            type="button"
                            className="asset-card asset-card-inline"
                            onClick={() => onOpenSelectModal?.(rowKey)}
                        >
                            <div className="asset-icon">
                                <img src={dialogAddIcon} alt="" />
                            </div>
                            <span>{importText}</span>
                        </button>
                    </div>
                    {images.length > 1 ? (
                        <button
                            type="button"
                            className="asset-arrow asset-arrow-right"
                            onClick={() => scrollRow(rowKey, 1)}
                        >
                            <RightOutlined />
                        </button>
                    ) : null}
                </div>
            </div>
        )
    }

    return (
        <div className="asset-panel">
            {renderScrollRow(
                translate('components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.9b3f6f21'),
                sceneImages,
                'scene',
                sceneRowRef,
                translate('components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.f0b8b843')
            )}
            {renderScrollRow(
                translate('components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.f07d3c17'),
                characterImages,
                'character',
                characterRowRef,
                translate('components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.32869c19')
            )}
            {renderScrollRow(
                translate('components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.fc405cb4'),
                propImages,
                'prop',
                propRowRef,
                translate('components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.f88568e2')
            )}
            <div className="asset-row asset-row-other">
                <div className="asset-label">
                    {translate('components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.aa90484c')}
                </div>
                <div className="asset-other-content">
                    <div className="asset-grid asset-grid-other-top">
                        <button type="button" className="asset-card small" onClick={() => onOpenSelectModal?.('pose')}>
                            <div className="asset-icon">
                                <img src={dialogAddIcon} alt="" />
                            </div>
                            <span>
                                {translate(
                                    'components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.01e7b4cc'
                                )}
                            </span>
                        </button>
                        <button
                            type="button"
                            className="asset-card small"
                            onClick={() => onOpenSelectModal?.('expression')}
                        >
                            <div className="asset-icon">
                                <img src={dialogAddIcon} alt="" />
                            </div>
                            <span>
                                {translate(
                                    'components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.e02bd0d9'
                                )}
                            </span>
                        </button>
                        <button
                            type="button"
                            className="asset-card small"
                            onClick={() => onOpenSelectModal?.('effect')}
                        >
                            <div className="asset-icon">
                                <img src={dialogAddIcon} alt="" />
                            </div>
                            <span>
                                {translate(
                                    'components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.4b674b2c'
                                )}
                            </span>
                        </button>
                        <button type="button" className="asset-card small" onClick={() => onOpenSelectModal?.('draft')}>
                            <div className="asset-icon">
                                <img src={dialogAddIcon} alt="" />
                            </div>
                            <span>
                                {translate(
                                    'components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.52c4de1c'
                                )}
                            </span>
                        </button>
                    </div>
                    {otherImages.length > 0 ? (
                        <div className="asset-horizontal-wrap">
                            <div className="asset-horizontal">
                                {otherImages.map((img, idx) => (
                                    <div
                                        key={img.id || idx}
                                        className="asset-thumb-item asset-thumb-item--removable"
                                        onClick={() => onPreviewAssetImage?.(img)}
                                    >
                                        {img.url || img.thumbnail ? (
                                            <ShimmerImage
                                                src={img.url || img.thumbnail}
                                                imgClass="asset-thumb-img"
                                                objectFit="cover"
                                                revealDirection="fade"
                                            />
                                        ) : null}
                                        <span className="asset-thumb-name">
                                            {img.title ||
                                                img.name ||
                                                translate(
                                                    'components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.2fc12261'
                                                )}
                                        </span>
                                        <button
                                            type="button"
                                            className="asset-thumb-remove"
                                            title={translate(
                                                'components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.cde7cc12'
                                            )}
                                            onClick={(e) => {
                                                e.stopPropagation()
                                                onRemoveOtherImage?.(idx)
                                            }}
                                        >
                                            ×
                                        </button>
                                    </div>
                                ))}
                                <button
                                    type="button"
                                    className="asset-card asset-card-inline"
                                    onClick={() => onOpenSelectModal?.('other')}
                                >
                                    <div className="asset-icon">+</div>
                                    <span>
                                        {translate(
                                            'components.steps.storyboard.generate.panel.storyboard.panel.asset.rows.6e7b24bb'
                                        )}
                                    </span>
                                </button>
                            </div>
                        </div>
                    ) : null}
                </div>
            </div>
        </div>
    )
}
