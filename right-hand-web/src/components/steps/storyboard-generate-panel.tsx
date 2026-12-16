'use client'

import {useTranslation} from '@/locales'
import {type CSSProperties, forwardRef, useImperativeHandle, useMemo, useRef} from 'react'
import {Button, Input} from 'antd'
import {BulbOutlined, CopyOutlined, DeleteOutlined} from '@ant-design/icons'
import {RichTextEditor, type RichTextEditorHandle} from '@/components/share/editor/rich-text-editor'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import {GenerateSourceImagesStrip} from './generate-source-images-strip'
import {SettingSelectField} from './setting-select-field'
import {PromptScriptFileHeader} from './prompt-script-file-header'
import {StoryboardParamSettingsModal, type StoryboardParamSettingsModalHandle} from './storyboard-param-settings-modal'
import type {PromptAssetItem} from '@/utils/storyboard-prompt-asset-ref'
import {EDIT_ASSET_PROMPT_MAX_CHARS} from '@/utils/html-plain'
import {useStoryboardGeneratePanelLayout} from './storyboard-generate-panel/use-storyboard-generate-panel-layout'
import {useStoryboardPanelPromptSync} from './storyboard-generate-panel/use-storyboard-panel-prompt-sync'
import {StoryboardPanelAssetRows} from './storyboard-generate-panel/storyboard-panel-asset-rows'
import type {
    PanelSelectModalType,
    ResolvedStoryboardGeneratePanelProps,
    StoryboardGeneratePanelHandle,
    StoryboardGeneratePanelProps
} from './storyboard-generate-panel/types'
import './storyboard-generate-panel/storyboard-generate-panel-styles'

export type {
    StoryboardGeneratePanelHandle,
    StoryboardGeneratePanelProps,
    StoryboardGeneratePanelMode
} from './storyboard-generate-panel/types'

export const StoryboardGeneratePanel = forwardRef<StoryboardGeneratePanelHandle, StoryboardGeneratePanelProps>(
    function StoryboardGeneratePanel(rawProps, ref) {
        const translate = useTranslation()
        const props: ResolvedStoryboardGeneratePanelProps = {
            ...rawProps,
            sceneFileName: rawProps.sceneFileName ?? '',
            sceneFileClickable: rawProps.sceneFileClickable ?? true,
            showScriptFileHeader: rawProps.showScriptFileHeader ?? true,
            showReferenceButton: rawProps.showReferenceButton ?? false,
            referenceDisplayMode: rawProps.referenceDisplayMode ?? 'button',
            showGeneratePromptButton: rawProps.showGeneratePromptButton ?? true,
            generatePromptLoading: rawProps.generatePromptLoading ?? false,
            showSavePromptButton: rawProps.showSavePromptButton ?? false,
            savePromptLoading: rawProps.savePromptLoading ?? false,
            headerTheme: rawProps.headerTheme ?? 'panel',
            iconType: rawProps.iconType ?? 'file-text',
            usePreciseLayout: rawProps.usePreciseLayout ?? true,
            useParamSettingsModal: rawProps.useParamSettingsModal ?? true,
            suppressPromptReactiveSync: rawProps.suppressPromptReactiveSync ?? false,
            showStoryboardVideoAssets: rawProps.showStoryboardVideoAssets ?? true,
            referenceImages: rawProps.referenceImages ?? [],
            referenceAudios: rawProps.referenceAudios ?? [],
            referenceVideos: rawProps.referenceVideos ?? [],
            imageToVideoReferenceImages: rawProps.imageToVideoReferenceImages ?? [],
            referenceImportLabel:
                rawProps.referenceImportLabel ?? translate('components.steps.storyboard.generate.panel.3a7b7e08'),
            promptMaxLength: rawProps.promptMaxLength ?? EDIT_ASSET_PROMPT_MAX_CHARS
        }
        const propsRef = useRef(props)
        propsRef.current = props

        const paramSettingsModalRef = useRef<StoryboardParamSettingsModalHandle | null>(null)
        const promptEditorExpandedRef = useRef<RichTextEditorHandle | null>(null)
        const promptEditorCollapsedRef = useRef<RichTextEditorHandle | null>(null)

        const panelRootRef = useRef<HTMLDivElement | null>(null)
        const headerWrapRef = useRef<HTMLDivElement | null>(null)
        const slotWrapRef = useRef<HTMLDivElement | null>(null)
        const promptCollapsedRef = useRef<HTMLDivElement | null>(null)

        const {isCompactHeight, panelCssVars, promptHeightExpanded, promptHeightCollapsed} =
            useStoryboardGeneratePanelLayout({
                usePreciseLayout: props.usePreciseLayout,
                isSettingExpanded: props.isSettingExpanded,
                panelRootRef,
                headerWrapRef,
                slotWrapRef,
                promptCollapsedRef
            })

        const sync = useStoryboardPanelPromptSync({
            props,
            propsRef,
            promptEditorExpandedRef,
            promptEditorCollapsedRef
        })
        const promptQuote = useBillingQuote(props.promptBillingRequest ?? null)
        const {
            paramSettingsOpen,
            setParamSettingsOpen,
            paramSettingsOpenRef,
            enablePromptAssetRefs,
            enablePromptParamRefs,
            storyboardPromptAssets,
            storyboardPromptParamGroups,
            storyboardVideoReferenceList,
            multiParamAssetReferenceList,
            onPromptParamChange,
            onDraftToggleAssetRef,
            onDraftSyncAssetRefs,
            onParamSettingsConfirm,
            insertPromptAssetRefsAtCaret,
            onMultiParamStripRemove,
            dictionary
        } = sync

        const referenceAudioStripItems = useMemo(
            () =>
                (props.referenceAudios ?? []).map((a: any, i: number) => ({
                    ...a,
                    kind: 'audio' as const,
                    id: a.id ?? `audio-${i}`,
                    title: a.title || a.name,
                    name: a.name || a.title
                })),
            [props.referenceAudios]
        )
        const referenceVideoStripItems = useMemo(
            () =>
                (props.referenceVideos ?? []).map((video: any, index: number) => ({
                    ...video,
                    kind: 'video' as const,
                    id: video.id ?? video.referenceVideoRecordId ?? `video-${index}`,
                    title: video.title || video.name,
                    name: video.name || video.title
                })),
            [props.referenceVideos]
        )

        const storyboardVideoStripItems = useMemo(
            () => [
                ...storyboardVideoReferenceList.map((img: any) => ({...img, kind: 'image' as const})),
                ...referenceAudioStripItems
            ],
            [storyboardVideoReferenceList, referenceAudioStripItems]
        )

        const multiParamStripItems = useMemo(
            () => [
                ...multiParamAssetReferenceList.map((img: any) => ({...img, kind: 'image' as const})),
                ...referenceVideoStripItems,
                ...referenceAudioStripItems
            ],
            [multiParamAssetReferenceList, referenceVideoStripItems, referenceAudioStripItems]
        )

        function onStoryboardVideoStripRemove(index: number) {
            const imgCount = storyboardVideoReferenceList.length
            if (index < imgCount) {
                propsRef.current.onRemoveReferenceImage?.(index)
                return
            }
            propsRef.current.onRemoveReferenceAudio?.(index - imgCount)
        }

        function onStoryboardVideoReferenceClick() {
            const r = propsRef.current.referenceImage
            if (r?.url || r?.thumbnail) {
                propsRef.current.onPreviewReference?.()
            } else {
                propsRef.current.onImportReference?.()
            }
        }

        function onStoryboardVideoReferenceThumbClick(img: {url?: string; thumbnail?: string}) {
            if (img?.url || img?.thumbnail) {
                propsRef.current.onPreviewReferenceImage?.(img)
            } else {
                propsRef.current.onImportReference?.()
            }
        }

        function onSceneFileClick() {
            if (propsRef.current.sceneFileClickable) {
                propsRef.current.onOpenScript?.()
            }
        }

        useImperativeHandle(
            ref,
            () => ({
                isParamSettingsOpen: () => paramSettingsOpenRef.current,
                applyParamDraftAssets: (type: PanelSelectModalType, items: any[], syncPrompt?: boolean) => {
                    paramSettingsModalRef.current?.appendDraftImages(type as any, items, syncPrompt)
                },
                applyParamDraftReference: (item: any) => {
                    paramSettingsModalRef.current?.appendDraftReferences([item])
                },
                applyParamDraftReferences: (items: any[]) => {
                    paramSettingsModalRef.current?.appendDraftReferences(items)
                },
                insertPromptAssetRefsAtCaret
            }),
            []
        )

        const rootClass = [
            'storyboard-generate-panel',
            isCompactHeight && !props.useParamSettingsModal ? 'is-compact-height' : '',
            props.useParamSettingsModal ? 'use-param-modal' : ''
        ]
            .filter(Boolean)
            .join(' ')

        function renderPromptFooterActions(showSave: boolean) {
            return (
                <div className="prompt-actions">
                    {showSave && props.showSavePromptButton ? (
                        <Button
                            type="primary"
                            size="small"
                            className="save-prompt-btn"
                            loading={props.savePromptLoading}
                            disabled={props.savePromptLoading || props.generatePromptLoading}
                            onClick={() => props.onSavePrompt?.()}
                        >
                            {translate('components.steps.storyboard.generate.panel.e8700223')}
                        </Button>
                    ) : null}
                    <Button type="text" size="small" onClick={() => props.onCopyPrompt?.()}>
                        <CopyOutlined />
                    </Button>
                    <Button type="text" size="small" onClick={() => props.onPromptChange?.('')}>
                        <DeleteOutlined />
                    </Button>
                </div>
            )
        }

        function renderSettingBody() {
            if (props.mode === 'storyboardVideo') {
                return (
                    <>
                        <div className="setting-field">
                            <div className="setting-title">
                                {translate('components.steps.storyboard.generate.panel.978d39c4')}
                            </div>
                            <SettingSelectField
                                modelValue={props.selectedCameraMovement ?? null}
                                options={dictionary.cameraMovementOptions}
                                placeholder={translate('components.steps.storyboard.generate.panel.e816841e')}
                                panelTitle={translate('components.steps.storyboard.generate.panel.5fd6fb32')}
                                open={props.activeVideoSettingKey === 'cameraMovement'}
                                onOpenChange={(v: boolean) =>
                                    props.onActiveVideoSettingKeyChange?.(v ? 'cameraMovement' : null)
                                }
                                onModelValueChange={(v) => props.onSelectedCameraMovementChange?.(v)}
                            />
                            <div className="setting-textarea">
                                <Input
                                    value={props.cameraMovementDesc ?? ''}
                                    placeholder={translate('components.steps.storyboard.generate.panel.9b80c0cb')}
                                    className="setting-input-with-actions"
                                    onChange={(e) => props.onCameraMovementDescChange?.(e.target.value)}
                                    suffix={
                                        <>
                                            <DeleteOutlined
                                                className="input-action"
                                                onClick={(e) => {
                                                    e.stopPropagation()
                                                    props.onCameraMovementDescChange?.('')
                                                }}
                                            />
                                            <CopyOutlined
                                                className="input-action"
                                                onClick={(e) => {
                                                    e.stopPropagation()
                                                    props.onCopyCameraMovementDesc?.()
                                                }}
                                            />
                                        </>
                                    }
                                />
                            </div>
                        </div>
                        <div className="setting-field">
                            <div className="setting-title">
                                {translate('components.steps.storyboard.generate.panel.92c9b568')}
                            </div>
                            <SettingSelectField
                                modelValue={props.selectedShootingTechnique ?? null}
                                options={dictionary.shootingTechniqueOptions}
                                placeholder={translate('components.steps.storyboard.generate.panel.8d09e888')}
                                panelTitle={translate('components.steps.storyboard.generate.panel.f77e67b0')}
                                open={props.activeVideoSettingKey === 'shootingTechnique'}
                                onOpenChange={(v: boolean) =>
                                    props.onActiveVideoSettingKeyChange?.(v ? 'shootingTechnique' : null)
                                }
                                onModelValueChange={(v) => props.onSelectedShootingTechniqueChange?.(v)}
                            />
                        </div>
                    </>
                )
            }
            if (props.mode === 'imageToVideo') {
                return (
                    <div className="setting-field">
                        <div className="setting-title">
                            {translate('components.steps.storyboard.generate.panel.92c9b568')}
                        </div>
                        <SettingSelectField
                            modelValue={props.selectedShootingTechnique ?? null}
                            options={dictionary.shootingTechniqueOptions}
                            placeholder={translate('components.steps.storyboard.generate.panel.8d09e888')}
                            panelTitle={translate('components.steps.storyboard.generate.panel.f77e67b0')}
                            open={props.activeVideoSettingKey === 'shootingTechnique'}
                            onOpenChange={(v: boolean) =>
                                props.onActiveVideoSettingKeyChange?.(v ? 'shootingTechnique' : null)
                            }
                            onModelValueChange={(v) => props.onSelectedShootingTechniqueChange?.(v)}
                        />
                    </div>
                )
            }
            const imageFields: Array<{
                key: string
                title: string
                value: {key: string; value: string} | null | undefined
                options: typeof dictionary.compositionOptions
                placeholder: string
                panelTitle: string
                onChange?: (v: {key: string; value: string} | null) => void
            }> = [
                {
                    key: 'shotSize',
                    title: translate('components.steps.storyboard.generate.panel.d56da378'),
                    value: props.selectedShotSize,
                    options: dictionary.shotSizeOptions,
                    placeholder: translate('components.steps.storyboard.generate.panel.87646b8d'),
                    panelTitle: translate('components.steps.storyboard.generate.panel.fb5e468f'),
                    onChange: props.onSelectedShotSizeChange
                },
                {
                    key: 'cameraAngle',
                    title: translate('components.steps.storyboard.generate.panel.d8634fd3'),
                    value: props.selectedCameraAngle,
                    options: dictionary.cameraAngleOptions,
                    placeholder: translate('components.steps.storyboard.generate.panel.2b514581'),
                    panelTitle: translate('components.steps.storyboard.generate.panel.73b0025a'),
                    onChange: props.onSelectedCameraAngleChange
                },
                {
                    key: 'focalLength',
                    title: translate('components.steps.storyboard.generate.panel.ebb2a33a'),
                    value: props.selectedFocalLength,
                    options: dictionary.focalLengthOptions,
                    placeholder: translate('components.steps.storyboard.generate.panel.2a307bf2'),
                    panelTitle: translate('components.steps.storyboard.generate.panel.fa72fa7f'),
                    onChange: props.onSelectedFocalLengthChange
                },
                {
                    key: 'colorTone',
                    title: translate('components.steps.storyboard.generate.panel.2c75f617'),
                    value: props.selectedColorTone,
                    options: dictionary.colorToneOptions,
                    placeholder: translate('components.steps.storyboard.generate.panel.c34c371c'),
                    panelTitle: translate('components.steps.storyboard.generate.panel.ef5e4313'),
                    onChange: props.onSelectedColorToneChange
                },
                {
                    key: 'lighting',
                    title: translate('components.steps.storyboard.generate.panel.06f095e9'),
                    value: props.selectedLighting,
                    options: dictionary.lightingOptions,
                    placeholder: translate('components.steps.storyboard.generate.panel.220b91db'),
                    panelTitle: translate('components.steps.storyboard.generate.panel.79b025e6'),
                    onChange: props.onSelectedLightingChange
                },
                {
                    key: 'technique',
                    title: translate('components.steps.storyboard.generate.panel.aa39191b'),
                    value: props.selectedTechnique,
                    options: dictionary.techniqueOptions,
                    placeholder: translate('components.steps.storyboard.generate.panel.56daf246'),
                    panelTitle: translate('components.steps.storyboard.generate.panel.30611e63'),
                    onChange: props.onSelectedTechniqueChange
                }
            ]
            return (
                <>
                    <div className="setting-field">
                        <div className="setting-title">
                            {translate('components.steps.storyboard.generate.panel.60b805c4')}
                        </div>
                        <SettingSelectField
                            modelValue={props.selectedComposition ?? null}
                            options={dictionary.compositionOptions}
                            placeholder={translate('components.steps.storyboard.generate.panel.62654206')}
                            panelTitle={translate('components.steps.storyboard.generate.panel.14a9f765')}
                            open={props.activeSettingKey === 'composition'}
                            onOpenChange={(v: boolean) => props.onActiveSettingKeyChange?.(v ? 'composition' : null)}
                            onModelValueChange={(v) => props.onSelectedCompositionChange?.(v)}
                        />
                        <div className="setting-textarea">
                            <RichTextEditor
                                value={props.compositionDesc ?? ''}
                                minHeight="52px"
                                placeholder={translate('components.steps.storyboard.generate.panel.730435af')}
                                onChange={(v) => props.onCompositionDescChange?.(v)}
                            />
                            <div className="setting-actions">
                                <Button type="text" size="small" onClick={() => props.onCopyCompositionDesc?.()}>
                                    <CopyOutlined />
                                </Button>
                                <Button type="text" size="small" onClick={() => props.onCompositionDescChange?.('')}>
                                    <DeleteOutlined />
                                </Button>
                            </div>
                        </div>
                    </div>
                    {imageFields.map((field) => (
                        <div key={field.key} className="setting-field">
                            <div className="setting-title">{field.title}</div>
                            <SettingSelectField
                                modelValue={field.value ?? null}
                                options={field.options}
                                placeholder={field.placeholder}
                                panelTitle={field.panelTitle}
                                open={props.activeSettingKey === field.key}
                                onOpenChange={(v: boolean) => props.onActiveSettingKeyChange?.(v ? field.key : null)}
                                onModelValueChange={(v) => field.onChange?.(v)}
                            />
                        </div>
                    ))}
                </>
            )
        }

        return (
            <div ref={panelRootRef} className={rootClass} style={panelCssVars as CSSProperties}>
                {props.showScriptFileHeader ? (
                    <div ref={headerWrapRef}>
                        <PromptScriptFileHeader
                            iconType={props.iconType}
                            theme={props.headerTheme}
                            fileName={props.sceneFileName}
                            showReferenceButton={props.showReferenceButton}
                            referenceDisplayMode={props.referenceDisplayMode}
                            showGeneratePromptButton={props.showGeneratePromptButton}
                            generatePromptLoading={props.generatePromptLoading}
                            generatePromptExtra={
                                props.showGeneratePromptButton ? (
                                    <BillingQuoteHint
                                        quote={promptQuote.quote}
                                        loading={promptQuote.loading}
                                        error={promptQuote.error}
                                        active={Boolean(props.promptBillingRequest)}
                                    />
                                ) : null
                            }
                            sceneFileClickable={props.sceneFileClickable}
                            onClickFile={onSceneFileClick}
                            onImportReference={() => props.onImportReference?.()}
                            onGeneratePrompt={() => props.onGeneratePrompt?.()}
                        />
                    </div>
                ) : null}

                {!props.useParamSettingsModal ? (
                    <div className={`storyboard-top${props.isSettingExpanded ? ' storyboard-top-expanded' : ''}`}>
                        <div className="storyboard-left-col">
                            <StoryboardPanelAssetRows
                                mode={props.mode}
                                showStoryboardVideoAssets={props.showStoryboardVideoAssets}
                                nineGridEnabled={props.nineGridEnabled ?? false}
                                referenceImage={props.referenceImage ?? null}
                                sceneImages={props.sceneImages}
                                characterImages={props.characterImages}
                                propImages={props.propImages}
                                otherImages={props.otherImages}
                                onNineGridEnabledChange={props.onNineGridEnabledChange}
                                onStoryboardVideoReferenceClick={onStoryboardVideoReferenceClick}
                                onClearReference={props.onClearReference}
                                onOpenSelectModal={props.onOpenSelectModal}
                                onPreviewAssetImage={props.onPreviewAssetImage}
                                onRemoveOtherImage={props.onRemoveOtherImage}
                            />
                            {props.isSettingExpanded ? (
                                <div className="storyboard-prompt storyboard-prompt-in-left-col">
                                    <RichTextEditor
                                        ref={promptEditorExpandedRef}
                                        value={props.prompt}
                                        placeholder={props.promptPlaceholder}
                                        minHeight={promptHeightExpanded}
                                        maxHeight={promptHeightExpanded}
                                        maxLength={props.promptMaxLength}
                                        showCount
                                        enablePromptAssetRefs={enablePromptAssetRefs}
                                        promptAssets={storyboardPromptAssets}
                                        enablePromptParamRefs={enablePromptParamRefs}
                                        promptParamGroups={storyboardPromptParamGroups}
                                        onChange={(v) => props.onPromptChange?.(v)}
                                        onPromptParamChange={onPromptParamChange}
                                    />
                                    <div className="prompt-footer">{renderPromptFooterActions(true)}</div>
                                </div>
                            ) : null}
                        </div>
                        <div className={`setting-panel${props.isSettingExpanded ? ' expanded' : ''}`}>
                            <div className="setting-body">{renderSettingBody()}</div>
                            <div
                                className="setting-header"
                                onClick={() => props.onIsSettingExpandedChange?.(!props.isSettingExpanded)}
                            >
                                <div className="text-gradient">
                                    <span>
                                        {props.isSettingExpanded
                                            ? translate('components.steps.storyboard.generate.panel.ca6af83f')
                                            : translate('components.steps.storyboard.generate.panel.33193a16')}
                                    </span>
                                </div>
                            </div>
                        </div>
                    </div>
                ) : null}

                {props.useParamSettingsModal ? (
                    <div
                        ref={promptCollapsedRef}
                        className="storyboard-prompt storyboard-prompt-full storyboard-prompt-modal create-modal-prompt-shell"
                    >
                        {props.promptPrefix}
                        {props.mode === 'storyboardVideo' ? (
                            <GenerateSourceImagesStrip
                                key="i2v-storyboard-video"
                                variant="i2v"
                                useShimmer
                                enablePreview
                                images={storyboardVideoStripItems}
                                showAdder={storyboardVideoReferenceList.length < 1}
                                showAdderText
                                adderText={translate('components.steps.storyboard.generate.panel.3a7b7e08')}
                                onRemove={onStoryboardVideoStripRemove}
                                onPreview={onStoryboardVideoReferenceThumbClick}
                                onOpenAdder={() => props.onImportReference?.()}
                            />
                        ) : props.mode === 'imageToVideo' ||
                          (props.mode === 'storyboard' && props.onImportReference) ? (
                            <GenerateSourceImagesStrip
                                key={props.mode}
                                variant="i2v"
                                useShimmer
                                enablePreview
                                images={multiParamStripItems}
                                showAdder
                                showAdderText
                                adderText={props.referenceImportLabel}
                                onRemove={onMultiParamStripRemove}
                                onPreview={(img) => props.onPreviewAssetImage?.(img)}
                                onOpenAdder={() => props.onImportReference?.()}
                            />
                        ) : props.mode === 'edgeVideo' && referenceAudioStripItems.length > 0 ? (
                            <GenerateSourceImagesStrip
                                key="i2v-edge-audio"
                                variant="i2v"
                                useShimmer
                                enablePreview
                                images={referenceAudioStripItems}
                                showAdder={false}
                                onRemove={(index) => props.onRemoveReferenceAudio?.(index)}
                            />
                        ) : null}
                        <RichTextEditor
                            ref={promptEditorCollapsedRef}
                            value={props.prompt}
                            placeholder={props.promptPlaceholder}
                            minHeight="120px"
                            maxLength={props.promptMaxLength}
                            showCount
                            enablePromptAssetRefs={enablePromptAssetRefs}
                            promptAssets={storyboardPromptAssets}
                            enablePromptParamRefs={enablePromptParamRefs}
                            promptParamGroups={storyboardPromptParamGroups}
                            onChange={(v) => props.onPromptChange?.(v)}
                            onPromptParamChange={onPromptParamChange}
                        />
                        <div className="prompt-footer prompt-footer-modal">
                            {renderPromptFooterActions(false)}
                            {props.mode !== 'storyboardVideo' && props.mode !== 'edgeVideo' ? (
                                <div className="prompt-footer-right">
                                    <button
                                        type="button"
                                        className="param-settings-btn"
                                        onClick={() => setParamSettingsOpen(true)}
                                    >
                                        <BulbOutlined aria-hidden />
                                        <span>{translate('components.steps.storyboard.generate.panel.83ca69d8')}</span>
                                    </button>
                                </div>
                            ) : null}
                        </div>
                    </div>
                ) : !props.isSettingExpanded ? (
                    <div ref={promptCollapsedRef} className="storyboard-prompt storyboard-prompt-full">
                        <RichTextEditor
                            ref={promptEditorCollapsedRef}
                            value={props.prompt}
                            placeholder={props.promptPlaceholder}
                            minHeight={promptHeightCollapsed}
                            maxHeight={promptHeightCollapsed}
                            maxLength={props.promptMaxLength}
                            showCount
                            enablePromptAssetRefs={enablePromptAssetRefs}
                            promptAssets={storyboardPromptAssets}
                            enablePromptParamRefs={enablePromptParamRefs}
                            promptParamGroups={storyboardPromptParamGroups}
                            onChange={(v) => props.onPromptChange?.(v)}
                            onPromptParamChange={onPromptParamChange}
                        />
                        <div className="prompt-footer">{renderPromptFooterActions(false)}</div>
                    </div>
                ) : null}

                <div ref={slotWrapRef} className="storyboard-slot-wrap">
                    {props.children}
                </div>

                {props.useParamSettingsModal && props.mode !== 'storyboardVideo' && props.mode !== 'edgeVideo' ? (
                    <StoryboardParamSettingsModal
                        ref={paramSettingsModalRef}
                        open={paramSettingsOpen}
                        onOpenChange={setParamSettingsOpen}
                        mode={props.mode}
                        sceneImages={props.sceneImages}
                        characterImages={props.characterImages}
                        propImages={props.propImages}
                        otherImages={props.otherImages}
                        nineGridEnabled={props.nineGridEnabled}
                        referenceImage={props.referenceImage}
                        referenceImages={props.referenceImages}
                        selectedComposition={props.selectedComposition}
                        selectedShotSize={props.selectedShotSize}
                        selectedCameraAngle={props.selectedCameraAngle}
                        selectedFocalLength={props.selectedFocalLength}
                        selectedColorTone={props.selectedColorTone}
                        selectedLighting={props.selectedLighting}
                        selectedTechnique={props.selectedTechnique}
                        compositionDesc={props.compositionDesc}
                        activeSettingKey={props.activeSettingKey}
                        selectedCameraMovement={props.selectedCameraMovement}
                        cameraMovementDesc={props.cameraMovementDesc}
                        selectedShootingTechnique={props.selectedShootingTechnique}
                        activeVideoSettingKey={props.activeVideoSettingKey}
                        imageToVideoNineGridEnabled={props.imageToVideoNineGridEnabled ?? props.nineGridEnabled}
                        imageToVideoReferenceImages={props.imageToVideoReferenceImages ?? props.referenceImages}
                        imageToVideoSelectedCameraMovement={
                            props.imageToVideoSelectedCameraMovement ?? props.selectedCameraMovement
                        }
                        imageToVideoCameraMovementDesc={
                            props.imageToVideoCameraMovementDesc ?? props.cameraMovementDesc
                        }
                        imageToVideoSelectedShootingTechnique={
                            props.imageToVideoSelectedShootingTechnique ?? props.selectedShootingTechnique
                        }
                        imageToVideoActiveVideoSettingKey={
                            props.imageToVideoActiveVideoSettingKey ?? props.activeVideoSettingKey
                        }
                        prompt={props.prompt}
                        extraPromptAssets={props.extraPromptAssets}
                        onOpenSelectModal={(type) => props.onOpenSelectModal?.(type as PanelSelectModalType)}
                        onPreviewAssetImage={(img) => props.onPreviewAssetImage?.(img)}
                        onImportReference={props.onImportReference}
                        onPreviewReference={() => props.onPreviewReference?.()}
                        onToggleAssetRef={onDraftToggleAssetRef}
                        onSyncAssetRefs={onDraftSyncAssetRefs}
                        onConfirm={onParamSettingsConfirm}
                    />
                ) : null}
            </div>
        )
    }
)

export default StoryboardGeneratePanel

export type {PromptAssetItem}
