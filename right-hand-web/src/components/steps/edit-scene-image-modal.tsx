'use client'

import {useTranslation} from '@/locales'
import {FlowActionIcon} from '@/components/share/feedback/flow-action-icon'

import {CreateEditorViewport} from '@/components/share/viewport/create-editor-viewport'

import {useMemo, useRef, useState} from 'react'
import {Button, Input, message, Modal, Tooltip} from 'antd'
import {ArrowLeftOutlined, FolderOutlined, LoadingOutlined, PictureOutlined, UploadOutlined} from '@ant-design/icons'
import {HorizontalScrollTabBar} from '@/components/share/feedback/horizontal-scroll-tab-bar'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {HistoryRecordWrap} from '@/components/share/feedback/history-record-wrap'
import {EllipsisTooltip} from '@/components/share/feedback/ellipsis-tooltip'
import {BillingQuoteConfirm} from '@/components/share/billing/billing-quote-confirm'
import {SubmitAreaBilling} from '@/components/share/billing/submit-area-billing'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import {SceneSettingModal} from './scene-setting-modal'
import {resolveSettingEditBlockedTooltip} from './edit-scene-image/setting-edit-permission'
import {
    buildSceneModalGenerateRequest,
    resolveSceneModalGenerationFormId
} from './edit-scene-image/scene-modal-generate-request'
import {ImportScriptModal} from './import-script-modal'
import {DialogueDrawPanel} from './dialogue-draw-panel'
import {UpscaleModelPopover} from './upscale-model-popover'
import {SettingCardImagePopover} from './setting-card-image-popover'
import {SelectSceneImageModal} from './select-scene-image-modal'
import {TouchEditModal} from './touch-edit-modal'
import {MultiAngleCameraModal} from './multi-angle-camera-modal'
import {FORM_IMAGE_REFERENCE_LIMIT} from '@/utils/form-image-edit-prefill'
import {shouldShowAssetImageRegenerateAction} from '@/utils/asset-image-action-mode'
import {assetUrl} from '@/utils/asset-url'
import {isFormIdUnderActiveStep3FormImageTask} from '@/utils/step3-form-image-task-registry'
import {storyboardPromptHtmlToPlain} from '@/utils/storyboard-prompt-asset-ref'
import {EDIT_ASSET_PROMPT_MAX_CHARS} from '@/utils/html-plain'
import {resolveModelPromptCharacterLimit} from '@/utils/model-capability'
import type {BillingQuoteRequest} from '@/types/business-api'
import {useEditSceneImageModalController} from './edit-scene-image/use-edit-scene-image-modal-controller'
import type {CanvasToolbarKey, EditSceneImageModalProps} from './edit-scene-image/types'
import drawingNorIconRaw from '@/assets/img/icon/drawing-nor.svg'
import drawingSelIconRaw from '@/assets/img/icon/drawing-sel.svg'
import chatNorIconRaw from '@/assets/img/icon/chat-nor.svg'
import chatSelIconRaw from '@/assets/img/icon/chat-sel.svg'
import hdNorIconRaw from '@/assets/img/icon/hd-nor.svg'
import hdSelIconRaw from '@/assets/img/icon/hd-sel.svg'
import cameraNorIconRaw from '@/assets/img/icon/camera-nor.svg'
import cameraSelIconRaw from '@/assets/img/icon/camera-sel.svg'
import addIconRaw from '@/assets/img/icon/add.svg'
import addSelIconRaw from '@/assets/img/icon/add-sel.svg'
import fourlNorIconRaw from '@/assets/img/icon/fourl-nor.svg'
import fourlSelIconRaw from '@/assets/img/icon/fourl-sel.svg'
import deleteIconRaw from '@/assets/img/icon/del-black.svg'
import regenerateIconRaw from '@/assets/img/icon/autGenerate.svg'
import regenerateNorIconRaw from '@/assets/img/icon/cxsc-icon.svg'
import '@/styles/feedback/history-record-card-styles'
import './edit-scene-image/edit-scene-image-styles'
import './edit-scene-image/edit-scene-image-panels-styles'
import './edit-scene-image/edit-scene-image-stage-styles'

const drawingNorIcon = assetUrl(drawingNorIconRaw)
const drawingSelIcon = assetUrl(drawingSelIconRaw)
const chatNorIcon = assetUrl(chatNorIconRaw)
const chatSelIcon = assetUrl(chatSelIconRaw)
const hdNorIcon = assetUrl(hdNorIconRaw)
const hdSelIcon = assetUrl(hdSelIconRaw)
const cameraNorIcon = assetUrl(cameraNorIconRaw)
const cameraSelIcon = assetUrl(cameraSelIconRaw)
const addIcon = assetUrl(addIconRaw)
const addSelIcon = assetUrl(addSelIconRaw)
const fourlNorIcon = assetUrl(fourlNorIconRaw)
const fourlSelIcon = assetUrl(fourlSelIconRaw)
const deleteIcon = assetUrl(deleteIconRaw)
const regenerateIcon = assetUrl(regenerateIconRaw)
const regenerateNorIcon = assetUrl(regenerateNorIconRaw)

const canvasToolbarIconMap: Record<CanvasToolbarKey, {nor: string; sel: string}> = {
    drawing: {nor: drawingNorIcon, sel: drawingSelIcon},
    regenerate: {nor: regenerateNorIcon, sel: regenerateIcon},
    chat: {nor: chatNorIcon, sel: chatSelIcon},
    hd: {nor: hdNorIcon, sel: hdSelIcon},
    camera: {nor: cameraNorIcon, sel: cameraSelIcon},
    add: {nor: addIcon, sel: addSelIcon},
    fourGrid: {nor: fourlNorIcon, sel: fourlSelIcon}
}

export type {EditSceneImageModalProps}

export function EditSceneImageModal(props: EditSceneImageModalProps) {
    const translate = useTranslation()
    const c = useEditSceneImageModalController(props)

    const [canvasToolbarHoverKey, setCanvasToolbarHoverKey] = useState<CanvasToolbarKey | null>(null)
    const autoRegenerateSubmittingScopesRef = useRef(new Set<string>())
    const [autoRegenerateSubmittingScopeKeys, setAutoRegenerateSubmittingScopeKeys] = useState<string[]>([])
    const getCanvasToolbarIcon = (key: CanvasToolbarKey) =>
        canvasToolbarHoverKey === key ? canvasToolbarIconMap[key].sel : canvasToolbarIconMap[key].nor

    const currentImg = c.currentImg()
    const currentSceneImages = c.currentSceneImages()
    const currentSceneIndex = c.currentSceneIndex.value
    const settingEditBlockedTooltip = resolveSettingEditBlockedTooltip(
        props.manualSettingEditBlockedTooltip,
        currentSceneIndex
    )
    const currentAutoRegenerateScopeKey = `${c.currentModalLiveGenScopeKey()}::${c.buildEditorScopeKeyForSceneIndex(currentSceneIndex)}`
    const showAutoRegenerate = Boolean(
        props.onAutoRegenerateImage &&
        shouldShowAssetImageRegenerateAction(currentImg, props.canAutoGenerateImage?.(currentSceneIndex) === true)
    )
    const autoRegenerateSubmitting = autoRegenerateSubmittingScopeKeys.includes(currentAutoRegenerateScopeKey)
    const selectedDialogueModel = c.selectedDialogueModel()
    const selectedDialogueModelCode = String(selectedDialogueModel?.id || '').trim()
    const dialoguePromptMaxLength = resolveModelPromptCharacterLimit(
        c.selectedDialogueRawModel(),
        storyboardPromptHtmlToPlain(c.dialogueInstructionHtml.value || ''),
        EDIT_ASSET_PROMPT_MAX_CHARS
    )
    const currentImageFormId = Number((currentImg as {rpsFormId?: unknown} | null)?.rpsFormId ?? NaN)
    const resolvedCurrentFormId = resolveSceneModalGenerationFormId(
        currentImg as Record<string, unknown> | null,
        c.activeRpsFormIds()
    )
    const quoteRequest = useMemo<BillingQuoteRequest | null>(() => {
        if (!props.open) return null
        const prompt = storyboardPromptHtmlToPlain(c.dialogueInstructionHtml.value || '').trim()
        const modelCode = selectedDialogueModelCode
        if (!modelCode) return null
        const referenceImages = c.dialogueSourceImages.value
            .map((image) => String(image.url || '').trim())
            .filter(Boolean)
        const settings = c.resolveDialogueOutputSettings()
        const aspectRatio = String(settings.aspectRatio || '').trim() || '1:1'
        const size =
            String(settings.quality || '')
                .trim()
                .toUpperCase() || '2K'
        const imageCount = Math.max(1, Math.min(4, Number(settings.count) || 1))
        if (resolvedCurrentFormId != null && prompt) {
            const payload = buildSceneModalGenerateRequest({
                formId: resolvedCurrentFormId,
                genMode: 'chat',
                ...(referenceImages.length ? {referenceImages} : {}),
                prompt,
                modelCode,
                aspectRatio,
                size,
                imageCount
            })
            return {quoteType: 'FORM_EDIT_CHAT_IMAGE', payload: {...payload}}
        }
        return {
            quoteType: 'MEDIA_IMAGE_PRICING',
            payload: {
                modelCode,
                generateMode: referenceImages.length ? 'IMAGE_EDIT' : 'TEXT_TO_IMAGE',
                size,
                resolution: size,
                aspectRatio,
                imageCount,
                expectedImageCount: imageCount,
                referenceImageCount: referenceImages.length
            }
        }
    }, [
        c.dialogueInstructionHtml.value,
        c.dialogueSettings.value,
        c.dialogueSourceImages.value,
        props.open,
        resolvedCurrentFormId,
        selectedDialogueModelCode
    ])
    const generationQuote = useBillingQuote(quoteRequest)
    const quoteModel = selectedDialogueModel
    const quoteModelSelected = Boolean(quoteModel?.id)
    const quoteIdleText =
        quoteModelSelected && !quoteRequest ? translate('components.steps.edit.scene.image.modal.29541231') : ''
    const isAutoRegenerateTaskRunning = (sceneIndex: number) => {
        const hasCurrentImageFormId =
            sceneIndex === currentSceneIndex && Number.isFinite(currentImageFormId) && currentImageFormId > 0
        const formId = hasCurrentImageFormId ? currentImageFormId : c.resolveFormIdForSceneIndex(sceneIndex)
        if (formId != null && isFormIdUnderActiveStep3FormImageTask(formId)) return true
        return c.resolveActiveSceneModalTaskKind(sceneIndex) === 'form-image'
    }
    const autoRegenerateGenerating = isAutoRegenerateTaskRunning(currentSceneIndex)
    const autoRegenerateDisabled = autoRegenerateSubmitting || autoRegenerateGenerating

    const handleAutoRegenerate = async () => {
        const action = props.onAutoRegenerateImage
        const sceneIndex = c.currentSceneIndex.get()
        const imageIndex = c.currentImageIndex.get()
        const image = c.currentImg()
        const scopeKey = `${c.currentModalLiveGenScopeKey()}::${c.buildEditorScopeKeyForSceneIndex(sceneIndex)}`
        if (
            !action ||
            autoRegenerateSubmittingScopesRef.current.has(scopeKey) ||
            isAutoRegenerateTaskRunning(sceneIndex) ||
            !shouldShowAssetImageRegenerateAction(image, props.canAutoGenerateImage?.(sceneIndex) === true)
        ) {
            return
        }

        autoRegenerateSubmittingScopesRef.current.add(scopeKey)
        setAutoRegenerateSubmittingScopeKeys((scopeKeys) =>
            scopeKeys.includes(scopeKey) ? scopeKeys : [...scopeKeys, scopeKey]
        )
        try {
            await action(sceneIndex, imageIndex, image)
        } catch (error: unknown) {
            const err = error as {msg?: string; message?: string}
            message.error(err?.msg || err?.message || translate('components.steps.edit.scene.image.modal.9f2fb2d0'))
        } finally {
            autoRegenerateSubmittingScopesRef.current.delete(scopeKey)
            setAutoRegenerateSubmittingScopeKeys((scopeKeys) => scopeKeys.filter((item) => item !== scopeKey))
        }
    }

    const autoRegenerateButton = (
        <Button
            type="text"
            size="small"
            loading={autoRegenerateSubmitting || autoRegenerateGenerating}
            disabled={autoRegenerateDisabled}
            className={canvasToolbarHoverKey === 'regenerate' ? 'toolbar-tab-hover' : ''}
            onMouseEnter={() => setCanvasToolbarHoverKey('regenerate')}
            onMouseLeave={() => setCanvasToolbarHoverKey(null)}
            onClick={props.resolveAutoRegenerateBillingRequest ? undefined : () => void handleAutoRegenerate()}
            icon={<FlowActionIcon className="toolbar-tab-icon" src={getCanvasToolbarIcon('regenerate')} />}
        >
            {translate('components.steps.edit.scene.image.modal.68a267f5')}
        </Button>
    )

    return (
        <Modal
            open={props.open}
            width={'100vw'}
            style={{top: 0, paddingBottom: 0, maxWidth: '100vw'}}
            footer={null}
            closable={false}
            mask={{closable: false}}
            wrapClassName="create-flow-modal edit-scene-image-modal"
            className="edit-scene-image-modal"
            onCancel={c.handleCancel}
        >
            <CreateEditorViewport className="edit-scene-image-container">
                <div className="modal-header">
                    <Button type="text" className="back-btn" icon={<ArrowLeftOutlined />} onClick={c.handleCancel}>
                        <span>{translate('components.steps.edit.scene.image.modal.a10537c5')}</span>
                    </Button>
                    <HorizontalScrollTabBar
                        ref={c.sceneTabBarRef}
                        rootClass="scene-switcher"
                        trackClass="scene-switcher-track"
                    >
                        {props.scenes.map((scene, index) => (
                            <div
                                key={index}
                                className={[
                                    'scene-image-tab',
                                    (
                                        c.isSelectingSceneImage.value
                                            ? c.selectedSceneImageIndex.value === index
                                            : c.currentSceneIndex.value === index
                                    )
                                        ? 'active'
                                        : '',
                                    c.isSelectingSceneImage.value ? 'selecting-mode' : '',
                                    c.isSceneModalImageGenerating(index) ? 'scene-image-tab--generating' : ''
                                ]
                                    .filter(Boolean)
                                    .join(' ')}
                                onClick={() =>
                                    c.isSelectingSceneImage.value
                                        ? c.selectSceneImageFromTab(index)
                                        : c.switchScene(index)
                                }
                            >
                                <div className="scene-image-thumbnail">
                                    {c.getFirstSceneImage(index)?.url ? (
                                        <ShimmerImage
                                            src={c.getFirstSceneImage(index)!.url}
                                            imgClass="thumbnail-image"
                                            objectFit="cover"
                                            revealDirection="fade"
                                        />
                                    ) : (
                                        <div className="thumbnail-placeholder">
                                            <PictureOutlined />
                                        </div>
                                    )}
                                    {c.isSceneModalImageGenerating(index) && (
                                        <div className="scene-tab-generating-mask" role="status" aria-live="polite">
                                            <LoadingOutlined spin className="scene-tab-generating-mask__icon" />
                                        </div>
                                    )}
                                </div>
                                <span className="scene-label">{scene.name}</span>
                            </div>
                        ))}
                    </HorizontalScrollTabBar>
                </div>

                <div className="main-content-wrapper">
                    <div className="right-panel">
                        {c.rightPanelLoading.value ? (
                            <div className="panel-skeleton right-panel-skeleton">
                                <div className="skeleton-stage-layout">
                                    <aside className="skeleton-history-panel">
                                        <div className="skeleton-panel-title"></div>
                                        <div className="skeleton-history-list">
                                            {[1, 2, 3, 4, 5, 6].map((n) => (
                                                <div key={`sk-h-${n}`} className="skeleton-history-item"></div>
                                            ))}
                                        </div>
                                        <div className="skeleton-history-actions">
                                            <div className="skeleton-btn"></div>
                                            <div className="skeleton-btn"></div>
                                        </div>
                                    </aside>

                                    <section className="skeleton-canvas-panel">
                                        <div className="skeleton-canvas-toolbar">
                                            {[1, 2, 3, 4, 5].map((n) => (
                                                <div key={`sk-t-${n}`} className="skeleton-chip"></div>
                                            ))}
                                        </div>
                                        <div className="skeleton-canvas-main"></div>
                                    </section>

                                    <aside className="skeleton-config-panel">
                                        <div className="skeleton-config-tabs">
                                            <div className="skeleton-tab"></div>
                                            <div className="skeleton-tab"></div>
                                        </div>
                                        <div className="skeleton-file-row"></div>
                                        <div className="skeleton-textarea"></div>
                                        <div className="skeleton-select-row">
                                            <div className="skeleton-select"></div>
                                            <div className="skeleton-select"></div>
                                            <div className="skeleton-select"></div>
                                            <div className="skeleton-select"></div>
                                        </div>
                                        <div className="skeleton-primary-btn"></div>
                                    </aside>
                                </div>
                            </div>
                        ) : (
                            <div className="figma-stage-layout">
                                <aside className="stage-history-panel">
                                    <h4 className="panel-title">
                                        {translate('components.steps.edit.scene.image.modal.170e4628')}
                                    </h4>
                                    <div className="history-list">
                                        {currentSceneImages.map((img, index) => (
                                            <HistoryRecordWrap
                                                key={`history-${index}`}
                                                showSetMain={c.canSetMainFromHistory(index)}
                                                isMain={c.isHistoryItemMain(index)}
                                                setMainLabel={c.addImageButtonLabel()}
                                                selectedMainLabel={translate(
                                                    'components.steps.edit.scene.image.modal.3fff8d6e'
                                                )}
                                                unsetMainLabel={translate(
                                                    'components.steps.edit.scene.image.modal.8ad1b396'
                                                )}
                                                setMainLoading={c.isAddingSceneImage() || c.isCancellingAdd()}
                                                onSetMain={() => void c.handleSetMainFromHistory(index)}
                                                onUnsetMain={() => void c.handleCancelAddImage(index)}
                                            >
                                                <button
                                                    type="button"
                                                    className={[
                                                        'history-item',
                                                        c.currentImageIndex.value === index ? 'active' : '',
                                                        c.isHistoryItemMain(index) ? 'history-item--main' : '',
                                                        c.isHistoryItemGenerating(index)
                                                            ? 'history-item--generating'
                                                            : ''
                                                    ]
                                                        .filter(Boolean)
                                                        .join(' ')}
                                                    onClick={() => void c.switchImage(index)}
                                                >
                                                    {img.url ? (
                                                        <ShimmerImage
                                                            src={img.url}
                                                            alt={translate(
                                                                'components.steps.edit.scene.image.modal.8f0b96d8',
                                                                {p0: index + 1}
                                                            )}
                                                            imgClass="history-item__image"
                                                            objectFit="cover"
                                                            revealDirection="fade"
                                                        />
                                                    ) : !c.isHistoryItemGenerating(index) ? (
                                                        <div className="history-empty">
                                                            {translate(
                                                                'components.steps.edit.scene.image.modal.c5713785'
                                                            )}
                                                        </div>
                                                    ) : null}
                                                    {c.isHistoryItemGenerating(index) && (
                                                        <div
                                                            className="history-generating-mask"
                                                            role="status"
                                                            aria-live="polite"
                                                        >
                                                            <LoadingOutlined
                                                                spin
                                                                className="history-generating-mask__icon"
                                                            />
                                                        </div>
                                                    )}
                                                    {c.canDeleteHistoryImage(img) && (
                                                        <div
                                                            className="history-delete-icon"
                                                            role="button"
                                                            tabIndex={0}
                                                            onClick={(e) => {
                                                                e.stopPropagation()
                                                                e.preventDefault()
                                                                c.handleDeleteImage(index)
                                                            }}
                                                            onKeyDown={(e) => {
                                                                if (e.key === 'Enter') {
                                                                    e.stopPropagation()
                                                                    e.preventDefault()
                                                                    c.handleDeleteImage(index)
                                                                }
                                                            }}
                                                        >
                                                            <img
                                                                src={deleteIcon}
                                                                alt={translate(
                                                                    'components.steps.edit.scene.image.modal.274c0925'
                                                                )}
                                                            />
                                                        </div>
                                                    )}
                                                </button>
                                            </HistoryRecordWrap>
                                        ))}
                                    </div>
                                    <div className="history-actions">
                                        <Button block icon={<UploadOutlined />} onClick={c.handleUploadLocalImage}>
                                            <EllipsisTooltip
                                                title={translate('components.steps.edit.scene.image.modal.14afd08c')}
                                            />
                                        </Button>
                                        <Button block icon={<FolderOutlined />} onClick={c.handleOpenAssetLibrary}>
                                            <EllipsisTooltip
                                                title={translate('components.steps.edit.scene.image.modal.6fe326de')}
                                            />
                                        </Button>
                                    </div>
                                </aside>

                                <section className="stage-canvas-panel">
                                    <div className="canvas-content-stack">
                                        <div className="canvas-toolbar">
                                            {c.showTouchEditToolbar && (
                                                <Button
                                                    type="text"
                                                    size="small"
                                                    className={
                                                        canvasToolbarHoverKey === 'drawing' ? 'toolbar-tab-hover' : ''
                                                    }
                                                    onMouseEnter={() => setCanvasToolbarHoverKey('drawing')}
                                                    onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                    onClick={() => c.handleModifyImage(c.currentImageIndex.value)}
                                                    icon={
                                                        <FlowActionIcon
                                                            className="toolbar-tab-icon"
                                                            src={getCanvasToolbarIcon('drawing')}
                                                        />
                                                    }
                                                >
                                                    {translate('components.steps.edit.scene.image.modal.06a6e283')}
                                                </Button>
                                            )}
                                            {showAutoRegenerate && props.resolveAutoRegenerateBillingRequest ? (
                                                <BillingQuoteConfirm
                                                    key={currentAutoRegenerateScopeKey}
                                                    disabled={autoRegenerateDisabled}
                                                    title={translate(
                                                        'components.steps.edit.scene.image.modal.d5f4cbac'
                                                    )}
                                                    resolveRequest={() => {
                                                        const sceneIndex = c.currentSceneIndex.get()
                                                        return props.resolveAutoRegenerateBillingRequest!(
                                                            sceneIndex,
                                                            c.currentImageIndex.get(),
                                                            c.currentImg()
                                                        )
                                                    }}
                                                    onConfirm={handleAutoRegenerate}
                                                >
                                                    {autoRegenerateButton}
                                                </BillingQuoteConfirm>
                                            ) : showAutoRegenerate ? (
                                                autoRegenerateButton
                                            ) : null}
                                            {c.showToolbarSettingCard() && !c.whiteBaseImageReadyForSettingCard() ? (
                                                <Tooltip
                                                    title={translate(
                                                        'components.steps.edit.scene.image.modal.0ca9563c'
                                                    )}
                                                >
                                                    <span className="canvas-toolbar-tooltip-wrap">
                                                        <Button
                                                            type="text"
                                                            size="small"
                                                            disabled
                                                            className={
                                                                canvasToolbarHoverKey === 'chat'
                                                                    ? 'toolbar-tab-hover'
                                                                    : ''
                                                            }
                                                            onMouseEnter={() => setCanvasToolbarHoverKey('chat')}
                                                            onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                            icon={
                                                                <FlowActionIcon
                                                                    className="toolbar-tab-icon"
                                                                    src={getCanvasToolbarIcon('chat')}
                                                                />
                                                            }
                                                        >
                                                            {translate(
                                                                'components.steps.edit.scene.image.modal.bfa7ae97'
                                                            )}
                                                        </Button>
                                                    </span>
                                                </Tooltip>
                                            ) : c.showToolbarSettingCard() ? (
                                                <SettingCardImagePopover
                                                    imageIndex={c.currentImageIndex.value}
                                                    isSupported={c.isSettingCardTypeSupported()}
                                                    isWhiteBaseReady={c.whiteBaseImageReadyForSettingCard()}
                                                    generating={c.showSettingCardToolbarLoading()}
                                                    billingImageId={
                                                        Number.isFinite(
                                                            Number(
                                                                (
                                                                    currentImg as {
                                                                        rpsImageId?: unknown
                                                                    } | null
                                                                )?.rpsImageId
                                                            )
                                                        ) &&
                                                        Number(
                                                            (
                                                                currentImg as {
                                                                    rpsImageId?: unknown
                                                                } | null
                                                            )?.rpsImageId
                                                        ) > 0
                                                            ? Number(
                                                                  (currentImg as {rpsImageId?: unknown} | null)
                                                                      ?.rpsImageId
                                                              )
                                                            : undefined
                                                    }
                                                    onSelect={(payload) => void c.handleSettingCardSelect(payload)}
                                                >
                                                    <Button
                                                        type="text"
                                                        size="small"
                                                        loading={c.showSettingCardToolbarLoading()}
                                                        disabled={c.showSettingCardToolbarLoading()}
                                                        className={
                                                            canvasToolbarHoverKey === 'chat' ? 'toolbar-tab-hover' : ''
                                                        }
                                                        onMouseEnter={() => setCanvasToolbarHoverKey('chat')}
                                                        onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                        icon={
                                                            <FlowActionIcon
                                                                className="toolbar-tab-icon"
                                                                src={getCanvasToolbarIcon('chat')}
                                                            />
                                                        }
                                                    >
                                                        {translate('components.steps.edit.scene.image.modal.bfa7ae97')}
                                                    </Button>
                                                </SettingCardImagePopover>
                                            ) : c.isSceneEditMode() ? (
                                                <Button
                                                    type="text"
                                                    size="small"
                                                    loading={c.showSceneSplitToolbarLoading()}
                                                    disabled={c.showSceneSplitToolbarLoading()}
                                                    className={
                                                        canvasToolbarHoverKey === 'fourGrid' ? 'toolbar-tab-hover' : ''
                                                    }
                                                    onMouseEnter={() => setCanvasToolbarHoverKey('fourGrid')}
                                                    onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                    onClick={() =>
                                                        void c.handleSceneSplitFourGrid(c.currentImageIndex.value)
                                                    }
                                                    icon={
                                                        <FlowActionIcon
                                                            className="toolbar-tab-icon"
                                                            src={getCanvasToolbarIcon('fourGrid')}
                                                        />
                                                    }
                                                >
                                                    {translate('components.steps.edit.scene.image.modal.8de07fec')}
                                                </Button>
                                            ) : (
                                                <Button
                                                    type="text"
                                                    size="small"
                                                    className={
                                                        canvasToolbarHoverKey === 'chat' ? 'toolbar-tab-hover' : ''
                                                    }
                                                    onMouseEnter={() => setCanvasToolbarHoverKey('chat')}
                                                    onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                    onClick={() => c.handleDialogueImage(c.currentImageIndex.value)}
                                                    icon={
                                                        <FlowActionIcon
                                                            className="toolbar-tab-icon"
                                                            src={getCanvasToolbarIcon('chat')}
                                                        />
                                                    }
                                                >
                                                    {translate('components.steps.edit.scene.image.modal.e0aa7452')}
                                                </Button>
                                            )}
                                            <UpscaleModelPopover
                                                imageIndex={c.currentImageIndex.value}
                                                resolutionFormat="lower"
                                                generating={c.showUpscaleToolbarLoading()}
                                                prefetchedModels={c.upscaleModelPool.value}
                                                billingTarget={
                                                    Number.isFinite(
                                                        Number(
                                                            (
                                                                currentImg as {
                                                                    rpsImageId?: unknown
                                                                } | null
                                                            )?.rpsImageId
                                                        )
                                                    ) &&
                                                    Number(
                                                        (
                                                            currentImg as {
                                                                rpsImageId?: unknown
                                                            } | null
                                                        )?.rpsImageId
                                                    ) > 0
                                                        ? {
                                                              kind: 'form',
                                                              imageId: Number(
                                                                  (currentImg as {rpsImageId?: unknown} | null)
                                                                      ?.rpsImageId
                                                              )
                                                          }
                                                        : undefined
                                                }
                                                onSelect={(payload) => void c.handleUpscaleModelSelect(payload)}
                                            >
                                                <Button
                                                    type="text"
                                                    size="small"
                                                    loading={c.showUpscaleToolbarLoading()}
                                                    disabled={c.showUpscaleToolbarLoading()}
                                                    className={
                                                        canvasToolbarHoverKey === 'hd' ? 'toolbar-tab-hover' : ''
                                                    }
                                                    onMouseEnter={() => setCanvasToolbarHoverKey('hd')}
                                                    onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                    icon={
                                                        <FlowActionIcon
                                                            className="toolbar-tab-icon"
                                                            src={getCanvasToolbarIcon('hd')}
                                                        />
                                                    }
                                                >
                                                    {translate('components.steps.edit.scene.image.modal.3fc59932')}
                                                </Button>
                                            </UpscaleModelPopover>
                                            <Button
                                                type="text"
                                                size="small"
                                                loading={c.showMultiViewToolbarLoading()}
                                                disabled={c.showMultiViewToolbarLoading()}
                                                className={
                                                    canvasToolbarHoverKey === 'camera' ? 'toolbar-tab-hover' : ''
                                                }
                                                onMouseEnter={() => setCanvasToolbarHoverKey('camera')}
                                                onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                onClick={() => c.handleMultiAngle(c.currentImageIndex.value)}
                                                icon={
                                                    <FlowActionIcon
                                                        className="toolbar-tab-icon"
                                                        src={getCanvasToolbarIcon('camera')}
                                                    />
                                                }
                                            >
                                                {translate('components.steps.edit.scene.image.modal.681dbb1a')}
                                            </Button>
                                            {currentImg?._pending ? (
                                                <Button
                                                    type="text"
                                                    size="small"
                                                    loading={c.isAddingSceneImage()}
                                                    disabled={c.isAddingSceneImage()}
                                                    className={
                                                        canvasToolbarHoverKey === 'add' ? 'toolbar-tab-hover' : ''
                                                    }
                                                    onMouseEnter={() => setCanvasToolbarHoverKey('add')}
                                                    onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                    onClick={() => void c.handleAddSceneImage()}
                                                    icon={
                                                        <FlowActionIcon
                                                            className="toolbar-tab-icon"
                                                            src={getCanvasToolbarIcon('add')}
                                                        />
                                                    }
                                                >
                                                    {c.addImageButtonLabel()}
                                                </Button>
                                            ) : currentImg && c.isCurrentImageCancelAddVisible() ? (
                                                <Button
                                                    type="text"
                                                    size="small"
                                                    loading={c.isCancellingAdd()}
                                                    disabled={
                                                        Boolean(c.cancelAddDisabledTooltip()) || c.isCancellingAdd()
                                                    }
                                                    className={
                                                        canvasToolbarHoverKey === 'add' ? 'toolbar-tab-hover' : ''
                                                    }
                                                    onMouseEnter={() => setCanvasToolbarHoverKey('add')}
                                                    onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                    onClick={() =>
                                                        void c.handleCancelAddImage(c.currentImageIndex.value)
                                                    }
                                                    icon={
                                                        <FlowActionIcon
                                                            className="toolbar-tab-icon"
                                                            src={getCanvasToolbarIcon('add')}
                                                        />
                                                    }
                                                >
                                                    {c.cancelAddDisabledTooltip() ? (
                                                        <Tooltip title={c.cancelAddDisabledTooltip()}>
                                                            <span>
                                                                {translate(
                                                                    'components.steps.edit.scene.image.modal.bf6dfec2'
                                                                )}
                                                            </span>
                                                        </Tooltip>
                                                    ) : (
                                                        <>
                                                            {translate(
                                                                'components.steps.edit.scene.image.modal.bf6dfec2'
                                                            )}
                                                        </>
                                                    )}
                                                </Button>
                                            ) : (
                                                <Button
                                                    type="text"
                                                    size="small"
                                                    loading={c.isAddingSceneImage()}
                                                    disabled={c.isAddingSceneImage()}
                                                    className={
                                                        canvasToolbarHoverKey === 'add' ? 'toolbar-tab-hover' : ''
                                                    }
                                                    onMouseEnter={() => setCanvasToolbarHoverKey('add')}
                                                    onMouseLeave={() => setCanvasToolbarHoverKey(null)}
                                                    onClick={() => void c.handleAddSceneImage()}
                                                    icon={
                                                        <FlowActionIcon
                                                            className="toolbar-tab-icon"
                                                            src={getCanvasToolbarIcon('add')}
                                                        />
                                                    }
                                                >
                                                    {c.addImageButtonLabel()}
                                                </Button>
                                            )}
                                        </div>
                                        {currentImg && (
                                            <div className="scene-canvas-meta">
                                                <div className="scene-canvas-meta-left">
                                                    {c.editingImageTitleIndex.value === c.currentImageIndex.value ? (
                                                        <Input
                                                            value={c.editingImageTitle.value}
                                                            onChange={(e) => c.editingImageTitle.set(e.target.value)}
                                                            size="small"
                                                            className="scene-meta-title-input"
                                                            onBlur={() =>
                                                                void c.handleImageTitleBlur(c.currentImageIndex.value)
                                                            }
                                                            onPressEnter={() =>
                                                                void c.handleImageTitleBlur(c.currentImageIndex.value)
                                                            }
                                                        />
                                                    ) : (
                                                        <span
                                                            className="scene-canvas-meta-title"
                                                            onClick={() =>
                                                                c.startEditImageTitle(c.currentImageIndex.value)
                                                            }
                                                        >
                                                            {c.currentImageDisplayTitle()}
                                                        </span>
                                                    )}
                                                </div>
                                            </div>
                                        )}
                                        <div
                                            className={`canvas-preview${c.currentImageIndex.value >= 0 ? ' is-selected' : ''}`}
                                        >
                                            <div className="canvas-image-frame canvas-image-frame--enhance-wrap">
                                                {c.showSceneSplitOverlay() ? (
                                                    <div
                                                        className="canvas-upscale-mask"
                                                        role="status"
                                                        aria-live="polite"
                                                    >
                                                        <LoadingOutlined spin className="canvas-upscale-mask__icon" />
                                                        <p className="canvas-upscale-mask__text">
                                                            {c.sceneSplitProgressText.value}
                                                        </p>
                                                    </div>
                                                ) : c.showCanvasTaskRunningOverlay() ? (
                                                    <div
                                                        className="canvas-upscale-mask"
                                                        role="status"
                                                        aria-live="polite"
                                                    >
                                                        <LoadingOutlined spin className="canvas-upscale-mask__icon" />
                                                        <p className="canvas-upscale-mask__text">
                                                            {c.upscaleProgressText.value}
                                                        </p>
                                                    </div>
                                                ) : c.showUpscaleFailedOverlay() ? (
                                                    <div
                                                        className="canvas-upscale-mask canvas-upscale-mask--failed"
                                                        role="alert"
                                                    >
                                                        <p className="canvas-upscale-mask__err">
                                                            {c.upscaleFailedMessage.value}
                                                        </p>
                                                        <Button
                                                            size="small"
                                                            type="primary"
                                                            ghost
                                                            onClick={c.clearUpscaleOverlay}
                                                        >
                                                            {translate(
                                                                'components.steps.edit.scene.image.modal.2dd92c70'
                                                            )}
                                                        </Button>
                                                    </div>
                                                ) : null}
                                                {currentImg?.url ? (
                                                    <ShimmerImage
                                                        src={currentImg.url}
                                                        imgClass="canvas-image"
                                                        objectFit="contain"
                                                        revealDirection="fade"
                                                        wrapperClass="canvas-shimmer-image"
                                                        onClick={c.handlePreviewCanvasImage}
                                                    />
                                                ) : c.showCurrentGeneratingPlaceholder() ? (
                                                    <div className="canvas-empty canvas-generating">
                                                        <LoadingOutlined spin className="canvas-upscale-mask__icon" />
                                                        <p className="canvas-generating__text">
                                                            {c.sceneGenerateOverlayText()}
                                                        </p>
                                                    </div>
                                                ) : (
                                                    <div className="canvas-empty">
                                                        {translate('components.steps.edit.scene.image.modal.a5ec8e97')}
                                                    </div>
                                                )}
                                            </div>
                                        </div>
                                    </div>
                                </section>

                                <aside className="stage-config-panel">
                                    <div className="config-tabs">
                                        <button type="button" className="config-tab active">
                                            {translate('components.steps.edit.scene.image.modal.e0aa7452')}
                                        </button>
                                    </div>
                                    <div className="scene-config-below-tabs">
                                        <div className="scene-config-scroll create-modal-config-scroll">
                                            <div className="config-body create-modal-config-body">
                                                <DialogueDrawPanel
                                                    sourceType="asset"
                                                    maxSourceCount={FORM_IMAGE_REFERENCE_LIMIT}
                                                    sourceImages={c.dialogueSourceImages.value}
                                                    instructionHtml={c.dialogueInstructionHtml.value}
                                                    promptMaxLength={dialoguePromptMaxLength}
                                                    modelValue={c.selectedDialogueModel()}
                                                    modelOptions={c.dialogueModelOptions}
                                                    modelExpanded={c.dialogueModelDropdownExpanded.value}
                                                    aspectRatio={c.dialogueSettings.value.aspectRatio}
                                                    count={c.dialogueSettings.value.count}
                                                    quality={c.dialogueSettings.value.quality}
                                                    aspectRatioOptions={c.dialogueAspectRatioSelectOptions}
                                                    countOptions={c.dialogueCountSelectOptions}
                                                    qualityOptions={c.dialogueQualitySelectOptions}
                                                    onOpenSourcePicker={() => c.showDialogueImportModal.set(true)}
                                                    onRemoveSourceImage={c.removeDialogueSourceImage}
                                                    onInstructionHtmlChange={(v) => c.dialogueInstructionHtml.set(v)}
                                                    onModelExpandedChange={(v) =>
                                                        c.dialogueModelDropdownExpanded.set(v)
                                                    }
                                                    onSelectModel={c.handleSelectDialogueModel}
                                                    onAspectRatioChange={(v) =>
                                                        c.updateDialogueDimensions({aspectRatio: v})
                                                    }
                                                    onCountChange={(v) =>
                                                        c.dialogueSettings.set({...c.dialogueSettings.get(), count: v})
                                                    }
                                                    onQualityChange={(v) => c.updateDialogueDimensions({quality: v})}
                                                />
                                            </div>
                                        </div>
                                        <div className="scene-config-footer">
                                            <SubmitAreaBilling
                                                modelSelected={quoteModelSelected}
                                                billing={quoteModel?.billing}
                                                hasQuoteRequest={Boolean(quoteRequest)}
                                                quote={generationQuote.quote}
                                                loading={generationQuote.loading}
                                                error={generationQuote.error}
                                                showQuoteError
                                                idleText={quoteIdleText}
                                            />
                                            <Button
                                                type="primary"
                                                size="large"
                                                className="generate-btn"
                                                loading={c.showGenerateFooterButtonLoading()}
                                                disabled={c.showGenerateFooterButtonLoading()}
                                                onClick={() => void c.handleStartDialogueGenerate()}
                                            >
                                                {translate('components.steps.edit.scene.image.modal.e32e0c2c')}
                                            </Button>
                                        </div>
                                    </div>
                                </aside>
                            </div>
                        )}
                    </div>
                </div>
            </CreateEditorViewport>

            <SceneSettingModal
                open={c.showSceneSettingModal.value}
                onOpenChange={(v) => c.showSceneSettingModal.set(v)}
                settingVariant={
                    props.imageType === 'character' ? 'character' : props.imageType === 'prop' ? 'prop' : 'scene'
                }
                promptOnly={props.imageType !== 'form'}
                editable={!settingEditBlockedTooltip}
                readOnlyTip={settingEditBlockedTooltip || undefined}
                sceneName={c.currentScene().name}
                initialContent={c.sceneSettingContent.value}
                onSyncTitle={c.handleSettingModalSyncSceneTitle}
                onSave={c.handleSaveSceneSetting}
                onSaveAndUpdate={c.handleSaveAndUpdateSceneSetting}
            />

            <ImportScriptModal
                open={c.showAssetLibraryModal.value}
                onOpenChange={(v) => c.showAssetLibraryModal.set(v)}
                title={translate('components.steps.edit.scene.image.modal.e2ab9353')}
                acceptAssetType="image"
                onImport={c.handleAssetLibraryImport}
            />
            <SelectSceneImageModal
                open={c.showDialogueImportModal.value}
                onOpenChange={(v) => c.showDialogueImportModal.set(v)}
                scenes={c.scenesForImportModal()}
                editingSceneIndex={c.currentSceneIndex.value}
                multiple
                title={translate('components.steps.edit.scene.image.modal.944854fb')}
                onSelectMultiple={c.handleDialogueImportMultiple}
            />
            <MultiAngleCameraModal
                open={c.showMultiAngleModal.value}
                onOpenChange={(v) => c.showMultiAngleModal.set(v)}
                imageUrl={c.multiAngleImageUrl.value}
                modelValue={c.multiViewSelectedModel()}
                modelOptions={c.multiViewModelOptions}
                modelExpanded={c.multiViewModelDropdownExpanded.value}
                onModelExpandedChange={(v) => c.multiViewModelDropdownExpanded.set(v)}
                onSelectModel={c.handleSelectMultiViewModel}
                billingTarget={
                    resolvedCurrentFormId != null
                        ? {
                              kind: 'form',
                              formId: resolvedCurrentFormId,
                              aspectRatio: c.dialogueSettings.value.aspectRatio || '1:1'
                          }
                        : undefined
                }
                onGenerate={(payload) => void c.handleMultiAngleGenerate(payload)}
            />
            {c.showTouchEditToolbar && (
                <TouchEditModal
                    open={c.showTouchEditModal.value}
                    onOpenChange={(v) => c.showTouchEditModal.set(v)}
                    imageUrl={c.touchEditImageUrl.value}
                />
            )}
        </Modal>
    )
}

export default EditSceneImageModal
