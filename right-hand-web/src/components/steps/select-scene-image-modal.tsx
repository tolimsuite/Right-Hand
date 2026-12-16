'use client'

import {useLocale, useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, message, Modal} from 'antd'
import {CloseOutlined, FolderOutlined, UploadOutlined} from '@ant-design/icons'
import HorizontalScrollTabBar, {
    type HorizontalScrollTabBarHandle
} from '@/components/share/feedback/horizontal-scroll-tab-bar'
import ModalTitleWatermark from '@/components/modal-title-watermark'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {noDataIconUrl as noDataIconRaw} from '@/utils/empty-image-icon'
import ImportScriptModal from './import-script-modal'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {assetUrl} from '@/utils/asset-url'
import {useStackedModalZIndex} from '@/hooks/use-stacked-modal-z-index'
import {MEDIA_SOURCE, resolveMediaSourceLabel} from '@/utils/steps/media-source'
import './select-scene-image-modal-styles'

const noDataIconUrl = assetUrl(noDataIconRaw)

export interface SelectSceneImageModalProps {
    open: boolean
    scenes: Array<{name: string; images?: any[]}>
    editingSceneIndex: number
    multiple?: boolean
    title?: string
    onOpenChange: (open: boolean) => void
    onSelect?: (sceneIndex: number, imageIndex: number, image: any) => void
    onSelectMultiple?: (payload: {sceneIndex: number; images: any[]}) => void
}

const formatDate = (dateString: string, locale: ReturnType<typeof useLocale>) => {
    if (!dateString) return ''
    const date = new Date(dateString)
    return date.toLocaleString(locale, {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit'
    })
}

export function SelectSceneImageModal({
    open,
    scenes,
    editingSceneIndex,
    multiple = false,
    title: titleProp,
    onOpenChange,
    onSelect,
    onSelectMultiple
}: SelectSceneImageModalProps) {
    const translate = useTranslation()
    const locale = useLocale()
    const title = titleProp ?? translate('components.steps.select.scene.image.modal.f0b8b843')
    const sceneTabBarRef = useRef<HorizontalScrollTabBarHandle | null>(null)

    function refreshSceneTabBar() {
        sceneTabBarRef.current?.refresh()
    }

    function scrollActiveSceneTabIntoView() {
        requestAnimationFrame(() => {
            sceneTabBarRef.current?.scrollItemIntoView('.import-tab--active')
            sceneTabBarRef.current?.refresh()
        })
    }

    const [currentSceneIndex, setCurrentSceneIndex] = useState(editingSceneIndex)
    const [selectedImageIndex, setSelectedImageIndex] = useState<number | null>(null)
    const [selectedImageIndexSet, setSelectedImageIndexSet] = useState<Set<number>>(new Set())
    const isMulti = !!multiple
    const [showAssetLibraryModal, setShowAssetLibraryModal] = useState(false)
    const [extraImagesBySceneIndex, setExtraImagesBySceneIndex] = useState<Record<number, any[]>>({})
    const modalZIndex = useStackedModalZIndex(open)
    const assetLibraryZIndex = modalZIndex + 100

    const currentSceneImages = [
        ...(scenes[currentSceneIndex]?.images || []),
        ...(extraImagesBySceneIndex[currentSceneIndex] || [])
    ]

    const switchScene = (index: number) => {
        setCurrentSceneIndex(index)
        setSelectedImageIndex(null)
        setSelectedImageIndexSet(new Set())
        scrollActiveSceneTabIntoView()
    }

    useEffect(() => {
        if (open) {
            requestAnimationFrame(() => {
                refreshSceneTabBar()
                scrollActiveSceneTabIntoView()
            })
        }
    }, [open, scenes.length])

    const selectImage = (index: number) => {
        if (isMulti) {
            setSelectedImageIndexSet((prev) => {
                const next = new Set(prev)
                if (next.has(index)) next.delete(index)
                else next.add(index)
                return next
            })
            return
        }
        setSelectedImageIndex(index)
    }

    const handleCancel = () => {
        setShowAssetLibraryModal(false)
        onOpenChange(false)
        setSelectedImageIndex(null)
        setSelectedImageIndexSet(new Set())
    }

    const handleConfirm = () => {
        if (isMulti) {
            if (selectedImageIndexSet.size === 0) {
                message.warning(translate('components.steps.select.scene.image.modal.e3608983'))
                return
            }
            const indices = Array.from(selectedImageIndexSet).sort((a, b) => a - b)
            const images = indices.map((i) => currentSceneImages[i]).filter(Boolean)
            if (!images.length) {
                message.error(translate('components.steps.select.scene.image.modal.6643db08'))
                return
            }
            onSelectMultiple?.({sceneIndex: currentSceneIndex, images})
            onOpenChange(false)
            setSelectedImageIndexSet(new Set())
            return
        }

        if (selectedImageIndex === null) {
            message.warning(translate('components.steps.select.scene.image.modal.a3077c87'))
            return
        }

        const image = currentSceneImages[selectedImageIndex]
        if (!image) {
            message.error(translate('components.steps.select.scene.image.modal.ab90efcb'))
            return
        }

        onSelect?.(currentSceneIndex, selectedImageIndex, image)
        onOpenChange(false)
        setSelectedImageIndex(null)
        message.success(translate('components.steps.select.scene.image.modal.ca4429a5'))
    }

    const handleUploadLocalImage = () => {
        const input = document.createElement('input')
        input.type = 'file'
        input.accept = 'image/*'
        input.onchange = async (e: Event) => {
            const target = e.target as HTMLInputElement
            const file = target.files?.[0]
            if (!file) return

            const url = await uploadImageToOssWithToast(file)
            if (!url) return

            const now = new Date().toISOString()
            setExtraImagesBySceneIndex((prev) => {
                const list = prev[currentSceneIndex] || []
                const total = (scenes[currentSceneIndex]?.images?.length || 0) + list.length
                return {
                    ...prev,
                    [currentSceneIndex]: [
                        ...list,
                        {
                            id: `local-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
                            url,
                            thumbnail: url,
                            title:
                                file.name.replace(/\.[^/.]+$/, '') ||
                                translate('components.steps.select.scene.image.modal.697a70dd', {p0: total + 1}),
                            source: MEDIA_SOURCE.UPLOAD,
                            importDate: now
                        }
                    ]
                }
            })
            message.success(translate('components.steps.select.scene.image.modal.08a5618b'))
        }
        input.click()
    }

    const handleAssetLibraryImport = (asset: any) => {
        const imageUrl = asset?.url || asset?.thumbnail
        if (!imageUrl) {
            message.warning(translate('components.steps.select.scene.image.modal.d0c1ad51'))
            return false
        }

        const now = new Date().toISOString()
        setExtraImagesBySceneIndex((prev) => {
            const list = prev[currentSceneIndex] || []
            const total = (scenes[currentSceneIndex]?.images?.length || 0) + list.length
            return {
                ...prev,
                [currentSceneIndex]: [
                    ...list,
                    {
                        id: `asset-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
                        url: imageUrl,
                        thumbnail: imageUrl,
                        title:
                            asset?.name ||
                            translate('components.steps.select.scene.image.modal.697a70dd', {p0: total + 1}),
                        source: MEDIA_SOURCE.ASSET_LIBRARY,
                        importDate: now
                    }
                ]
            }
        })
        setShowAssetLibraryModal(false)
        message.success(translate('components.steps.select.scene.image.modal.bf99e6fd'))
        return true
    }

    useEffect(() => {
        if (open) return
        setShowAssetLibraryModal(false)
    }, [open])

    return (
        <Modal
            open={open}
            width={1200}
            footer={null}
            title={null}
            closable={false}
            centered
            zIndex={modalZIndex}
            className="select-scene-image-modal"
            wrapClassName="create-flow-modal select-scene-image-modal-wrap"
            onCancel={handleCancel}
        >
            <div className="select-scene-shell">
                <header className="modal-header">
                    <div className="header-top">
                        <ModalTitleWatermark title={title} watermark="IMPORT" />
                        <button
                            type="button"
                            className="select-scene-close"
                            aria-label={translate('components.steps.select.scene.image.modal.5d549bfd')}
                            onClick={handleCancel}
                        >
                            <CloseOutlined />
                        </button>
                    </div>
                    <div className="header-tabs">
                        <div className="import-tab-bar__inner">
                            <HorizontalScrollTabBar
                                ref={sceneTabBarRef}
                                trackClass="import-tab-inner"
                                suffix={
                                    <div className="scene-count">
                                        {translate('components.steps.select.scene.image.modal.3dddc550', {
                                            p0: scenes.length ?? ''
                                        })}
                                    </div>
                                }
                            >
                                {scenes.map((scene, index) => (
                                    <button
                                        key={index}
                                        type="button"
                                        className={`import-tab${currentSceneIndex === index ? ' import-tab--active' : ''}`}
                                        onClick={() => switchScene(index)}
                                    >
                                        <span className="scene-tab-name">
                                            {scene.name ||
                                                translate('components.steps.select.scene.image.modal.2c8382e5', {
                                                    p0: index + 1
                                                })}
                                        </span>
                                    </button>
                                ))}
                            </HorizontalScrollTabBar>
                        </div>
                    </div>
                </header>

                <div className="select-scene-body">
                    <div className="import-container">
                        <div className="content-area">
                            {currentSceneImages.length === 0 ? (
                                <div className="empty-state">
                                    <div className="empty-icon-wrapper">
                                        <img
                                            src={noDataIconUrl}
                                            alt=""
                                            className="empty-image-icon empty-image-icon--xl"
                                        />
                                    </div>
                                    <p className="empty-text">
                                        {translate('components.steps.select.scene.image.modal.831d1b72')}
                                    </p>
                                </div>
                            ) : (
                                <div className="images-grid">
                                    {currentSceneImages.map((img, index) => (
                                        <div
                                            key={img.id || index}
                                            className={`image-card${
                                                (
                                                    isMulti
                                                        ? selectedImageIndexSet.has(index)
                                                        : selectedImageIndex === index
                                                )
                                                    ? ' selected'
                                                    : ''
                                            }`}
                                            onClick={() => selectImage(index)}
                                        >
                                            <div className="image-wrapper">
                                                {img.url ? (
                                                    <ShimmerImage
                                                        src={img.url}
                                                        imgClass="scene-image"
                                                        wrapperClass="scene-image-shimmer"
                                                        objectFit="cover"
                                                        revealDirection="fade"
                                                    />
                                                ) : (
                                                    <div className="image-placeholder">
                                                        <img
                                                            src={noDataIconUrl}
                                                            alt=""
                                                            className="empty-image-icon empty-image-icon--md"
                                                        />
                                                        <p>
                                                            {translate(
                                                                'components.steps.select.scene.image.modal.9ebaa3a2'
                                                            )}
                                                        </p>
                                                    </div>
                                                )}
                                            </div>
                                            <div className="image-info">
                                                <p className="image-title">
                                                    {img.title ||
                                                        translate(
                                                            'components.steps.select.scene.image.modal.697a70dd',
                                                            {p0: index + 1}
                                                        )}
                                                </p>
                                                <div className="image-meta">
                                                    {img.source && (
                                                        <span className="image-source">
                                                            {resolveMediaSourceLabel(img.source, translate)}
                                                        </span>
                                                    )}
                                                    {img.importDate && (
                                                        <span className="image-date">
                                                            {formatDate(img.importDate, locale)}
                                                        </span>
                                                    )}
                                                </div>
                                            </div>
                                        </div>
                                    ))}
                                </div>
                            )}
                        </div>
                    </div>
                </div>

                <footer className="modal-footer">
                    <div className="footer-left">
                        <Button icon={<UploadOutlined />} onClick={handleUploadLocalImage}>
                            {translate('components.steps.select.scene.image.modal.14afd08c')}
                        </Button>
                        <Button icon={<FolderOutlined />} onClick={() => setShowAssetLibraryModal(true)}>
                            {translate('components.steps.select.scene.image.modal.6fe326de')}
                        </Button>
                    </div>
                    <div className="footer-right">
                        <Button onClick={handleCancel}>
                            {translate('components.steps.select.scene.image.modal.000894d0')}
                        </Button>
                        <Button
                            type="primary"
                            onClick={handleConfirm}
                            disabled={isMulti ? selectedImageIndexSet.size === 0 : selectedImageIndex === null}
                        >
                            {isMulti
                                ? translate('components.steps.select.scene.image.modal.e2ab9353')
                                : translate('components.steps.select.scene.image.modal.72902391')}
                        </Button>
                    </div>
                </footer>
            </div>

            <ImportScriptModal
                open={showAssetLibraryModal}
                onOpenChange={setShowAssetLibraryModal}
                title={translate('components.steps.select.scene.image.modal.e2ab9353')}
                acceptAssetType="image"
                zIndex={assetLibraryZIndex}
                onImport={handleAssetLibraryImport}
            />
        </Modal>
    )
}

export default SelectSceneImageModal
