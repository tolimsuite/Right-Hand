'use client'

import {useTranslation} from '@/locales'
import type {KeyboardEvent as ReactKeyboardEvent} from 'react'
import {useEffect, useMemo, useRef, useState} from 'react'
import {CheckOutlined, InfoCircleOutlined, PlusOutlined, RightOutlined} from '@ant-design/icons'
import {message} from 'antd'
import dialogSelectSelIconMod from '@/assets/img/icon/dialog-select-sel.svg'
import type {GlobalSettingData} from '@/types/creation'
import {buildStyleLibraryCardId, type StyleLibraryCard, usePromptDictionary} from '@/hooks/use-prompt-dictionary'
import {EllipsisTooltip} from '@/components/share/feedback/ellipsis-tooltip'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {StyleThumbnail} from '@/components/share/media/style-thumbnail'
import {assetUrl} from '@/utils/asset-url'
import {useGlobalSettingStyleLibrary} from './global-setting/use-global-setting-style-library'
import GlobalSettingStyleFormModal, {
    type GlobalSettingStyleFormModalHandle
} from './global-setting/global-setting-style-form-modal'
import StyleLibraryMorePanel from './global-setting/style-library-more-panel'
import './global-setting/global-setting-styles'

const dialogSelectSelIcon = assetUrl(dialogSelectSelIconMod)

export interface GlobalSettingProps {
    modelValue: GlobalSettingData
    onModelValueChange: (value: GlobalSettingData) => void
    description?: string
    styleLibraryOnly?: boolean
    forceStyleLocked?: boolean
    styleLockHint?: string
    styleThumbSizePx?: number
}

export function GlobalSetting({
    modelValue,
    onModelValueChange,
    description: descriptionProp,
    styleLibraryOnly = false,
    forceStyleLocked = false,
    styleLockHint = '',
    styleThumbSizePx = 160
}: GlobalSettingProps) {
    const translate = useTranslation()
    const description = descriptionProp ?? translate('components.steps.global.setting.ff755863')
    void description

    const styleLocked = modelValue.styleLocked === true || forceStyleLocked === true
    const styleLockHintText = styleLockHint.trim()
        ? styleLockHint.trim()
        : translate('components.steps.global.setting.3ada6ba1')
    const styleLockActionMessage = forceStyleLocked
        ? translate('components.steps.global.setting.6dc67e03')
        : translate('components.steps.global.setting.5cac99b2')

    const modelValueRef = useRef(modelValue)
    modelValueRef.current = modelValue
    const emitRef = useRef(onModelValueChange)
    emitRef.current = onModelValueChange
    const styleLockedRef = useRef(styleLocked)
    styleLockedRef.current = styleLocked

    const VALID_ASPECT = useMemo(() => new Set<string>(['16:9', '9:16', '4:3', '3:4', '1:1', '21:9']), [])

    const {
        ensureLoaded,
        loaded: dictLoaded,
        aspectRatioEnumOptions,
        scriptTypeEnumOptions,
        creationModeEnumOptions,
        genModeEnumOptions
    } = usePromptDictionary()

    const aspectRatios = useMemo(
        () =>
            aspectRatioEnumOptions
                .filter((r) => VALID_ASPECT.has(r.value))
                .map((r) => ({
                    value: r.value as GlobalSettingData['aspectRatio'],
                    label: r.label
                })),
        [aspectRatioEnumOptions, VALID_ASPECT]
    )

    const scriptTypes = useMemo(
        () =>
            scriptTypeEnumOptions.map((r) => ({
                value: r.value as GlobalSettingData['scriptType'],
                label: r.label
            })),
        [scriptTypeEnumOptions]
    )

    const creationModes = useMemo(
        () =>
            creationModeEnumOptions.map((r) => ({
                value: r.value as GlobalSettingData['creationMode'],
                label: r.label
            })),
        [creationModeEnumOptions]
    )

    const modelStrategies = useMemo(
        () =>
            genModeEnumOptions.map((r) => ({
                value: r.value as GlobalSettingData['modelStrategy'],
                label: r.label
            })),
        [genModeEnumOptions]
    )

    const {
        styleScrollRootRef,
        mergedStyleList,
        styleLoadingMore,
        styleLoadError,
        styleHasMore,
        styleAppendTick,
        stylesLoaded,
        stylesLoadRevision,
        isStylePanelOpen,
        commonStylesLoaded,
        commonStylesLoadError,
        commonStyles,
        styleCategories,
        activeStyleCategoryCode,
        styleCategoriesLoading,
        styleCategoriesError,
        selectStyleCategory,
        selectedStyleShortcut,
        selectedStyleImageLoading,
        selectedStyleThumbnail,
        locatedStyleId,
        onFeaturedStylesScroll,
        locateSelectedStyle,
        selectStyle,
        isCurrentStyle,
        changeStylePanelOpen,
        toggleStylePanel,
        syncMyStylesFromCustom,
        loadAllStyles,
        getCustomStylesNow
    } = useGlobalSettingStyleLibrary({
        modelValue,
        onModelValueChange,
        styleLocked,
        styleLockActionMessage
    })

    useEffect(() => {
        if (!isStylePanelOpen || !stylesLoaded) return undefined
        const frame = requestAnimationFrame(onFeaturedStylesScroll)
        return () => cancelAnimationFrame(frame)
    }, [isStylePanelOpen, stylesLoaded, mergedStyleList.length, onFeaturedStylesScroll])

    useEffect(() => {
        void ensureLoaded()
    }, [])

    const prevStyleIdsRef = useRef<Set<string>>(new Set())
    const lastStyleAppendTickRef = useRef(0)
    const [appendedStyleIds, setAppendedStyleIds] = useState<ReadonlySet<string>>(new Set())
    useEffect(() => {
        const currentIds = new Set(mergedStyleList.map((s) => s.id))
        if (styleAppendTick > 0 && styleAppendTick !== lastStyleAppendTickRef.current) {
            const fresh = new Set<string>()
            currentIds.forEach((id) => {
                if (!prevStyleIdsRef.current.has(id)) fresh.add(id)
            })
            if (fresh.size) setAppendedStyleIds(fresh)
        }
        lastStyleAppendTickRef.current = styleAppendTick
        prevStyleIdsRef.current = currentIds
    }, [styleAppendTick, mergedStyleList])

    const updateValue = (key: keyof GlobalSettingData, value: any) => {
        onModelValueChange({
            ...modelValue,
            [key]: value
        })
    }

    const styleFormModalRef = useRef<GlobalSettingStyleFormModalHandle | null>(null)

    function openCreateStyleModal() {
        if (styleLockedRef.current) {
            message.warning(styleLockActionMessage)
            return
        }
        if (styleFormModalRef.current?.isCreatingStyle()) return
        if (activeStyleCategoryCode !== 'all') selectStyleCategory('all')
        changeStylePanelOpen(false)
        styleFormModalRef.current?.openCreateStyleModal()
    }

    async function handleStyleCreated(createdId: number) {
        await loadAllStyles(buildStyleLibraryCardId('custom', createdId))

        const newStyleId = buildStyleLibraryCardId('custom', createdId)
        const newStyle = getCustomStylesNow().find((s) => s.id === newStyleId)
        if (newStyle && !styleLockedRef.current) {
            emitRef.current({
                ...modelValueRef.current,
                selectedStyle: {
                    id: newStyle.id,
                    name: newStyle.name,
                    thumbnail: newStyle.thumbnail,
                    assetId: newStyle.assetId,
                    sourceFlag: newStyle.sourceFlag,
                    assetName: newStyle.assetName,
                    promptText: newStyle.promptText
                },
                style: newStyle.name,
                styleSelectionTouched: true,
                myStyles: getCustomStylesNow().map((s) => ({
                    id: s.id,
                    name: s.name,
                    thumbnail: s.thumbnail
                }))
            })
        } else {
            syncMyStylesFromCustom()
        }
    }

    function onCardActivateKeyDown(event: ReactKeyboardEvent, action: () => void) {
        if (event.key !== 'Enter' && event.key !== ' ' && event.key !== 'Spacebar') return
        event.preventDefault()
        action()
    }

    function renderAddStyleCard() {
        return (
            <div
                key="add-style"
                className={`style-card add-style${styleLocked ? ' is-style-locked' : ''}`}
                role="button"
                tabIndex={styleLocked ? -1 : 0}
                aria-disabled={styleLocked}
                aria-label={
                    styleLocked
                        ? translate('components.steps.global.setting.c6322bb4')
                        : translate('components.steps.global.setting.0a0f90f2')
                }
                onClick={openCreateStyleModal}
                onKeyDown={(event) => onCardActivateKeyDown(event, openCreateStyleModal)}
            >
                <PlusOutlined className="add-icon" />
                <span className="add-text">{translate('components.steps.global.setting.0a0f90f2')}</span>
            </div>
        )
    }

    function renderStyleCard(style: StyleLibraryCard) {
        const isActive = isCurrentStyle(style)
        const cardClass = [
            'style-card',
            isActive ? 'active' : '',
            style.featured ? 'featured' : '',
            styleLocked && !isActive ? 'is-style-locked' : '',
            locatedStyleId === style.id ? 'style-card--located' : '',
            appendedStyleIds.has(style.id) ? 'style-card-append-enter' : ''
        ]
            .filter(Boolean)
            .join(' ')

        return (
            <div
                key={style.id}
                data-style-card-id={style.id}
                className={cardClass}
                aria-disabled={styleLocked && !isActive}
                onClick={() => selectStyle(style)}
            >
                {style.featured && (
                    <span className="featured-badge">{translate('components.steps.global.setting.cf2834be')}</span>
                )}
                <span
                    className={`style-selected-mark${isActive ? ' style-selected-mark--visible' : ''}`}
                    aria-hidden="true"
                >
                    <img src={dialogSelectSelIcon} alt="" className="style-selected-mark__icon" />
                </span>
                <span className="style-active-ring" aria-hidden="true" />

                <div className="style-thumb">
                    <StyleThumbnail
                        key={`${stylesLoadRevision}-${style.id}`}
                        url={style.thumbnail || ''}
                        width={styleThumbSizePx}
                        name={style.name}
                    />
                </div>
                <div className="style-overlay">
                    <EllipsisTooltip title={style.name} />
                </div>
            </div>
        )
    }

    return (
        <div className="global-setting create-step-global-setting" data-onboarding="global-setting-form">
            <div className="setting-sections">
                {!styleLibraryOnly && (
                    <div className="setting-section">
                        <h3 className="section-title">{translate('components.steps.global.setting.db7d7cf9')}</h3>
                        {!dictLoaded ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.f54539fd')}</p>
                        ) : !aspectRatios.length ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.89d9ae34')}</p>
                        ) : (
                            <div className="option-group">
                                {aspectRatios.map((ratio) => (
                                    <div
                                        key={ratio.value}
                                        className={`option-card${modelValue.aspectRatio === ratio.value ? ' active' : ''}`}
                                        onClick={() => updateValue('aspectRatio', ratio.value)}
                                    >
                                        <div className="option-checkbox">
                                            {modelValue.aspectRatio === ratio.value && (
                                                <CheckOutlined className="check-icon" />
                                            )}
                                        </div>
                                        <span className="option-label">{ratio.label}</span>
                                    </div>
                                ))}
                            </div>
                        )}
                    </div>
                )}

                {!styleLibraryOnly && (
                    <div className="setting-section">
                        <h3 className="section-title">{translate('components.steps.global.setting.226526a3')}</h3>
                        {!dictLoaded ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.f54539fd')}</p>
                        ) : !scriptTypes.length ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.89d9ae34')}</p>
                        ) : (
                            <div className="option-group">
                                {scriptTypes.map((type) => (
                                    <div
                                        key={type.value}
                                        className={`option-card${modelValue.scriptType === type.value ? ' active' : ''}`}
                                        onClick={() => updateValue('scriptType', type.value)}
                                    >
                                        <span className="option-label">{type.label}</span>
                                    </div>
                                ))}
                            </div>
                        )}
                    </div>
                )}

                {!styleLibraryOnly && (
                    <div className="setting-section">
                        <h3 className="section-title">{translate('components.steps.global.setting.ab58aa0a')}</h3>
                        {!dictLoaded ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.f54539fd')}</p>
                        ) : !modelStrategies.length ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.89d9ae34')}</p>
                        ) : (
                            <div className="option-group">
                                {modelStrategies.map((strategy) => (
                                    <div
                                        key={strategy.value}
                                        className={`option-card${modelValue.modelStrategy === strategy.value ? ' active' : ''}`}
                                        onClick={() => updateValue('modelStrategy', strategy.value)}
                                    >
                                        <span className="option-label">{strategy.label}</span>
                                    </div>
                                ))}
                            </div>
                        )}
                    </div>
                )}

                {!styleLibraryOnly && (
                    <div className="setting-section">
                        <h3 className="section-title">
                            {translate('components.steps.global.setting.b16bc7cf')}
                            <InfoCircleOutlined className="info-icon" />
                        </h3>
                        {!dictLoaded ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.f54539fd')}</p>
                        ) : !creationModes.length ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.89d9ae34')}</p>
                        ) : (
                            <div className="option-group">
                                {creationModes.map((mode) => (
                                    <div
                                        key={mode.value}
                                        className={`option-card${modelValue.creationMode === mode.value ? ' active' : ''}`}
                                        onClick={() => updateValue('creationMode', mode.value)}
                                    >
                                        <span className="option-label">{mode.label}</span>
                                    </div>
                                ))}
                            </div>
                        )}
                    </div>
                )}

                <div className="setting-section">
                    {styleLocked && <p className="style-lock-hint">{styleLockHintText}</p>}
                    <div className="my-styles">
                        <h4 className="subsection-title title-one">
                            {translate('components.steps.global.setting.19756d88')}
                        </h4>
                        <div className="styles-grid">
                            {selectedStyleShortcut && (
                                <div
                                    className="style-card active selected-style-shortcut"
                                    role="button"
                                    tabIndex={0}
                                    aria-label={translate('components.steps.global.setting.c7f03e4f')}
                                    onClick={() => void locateSelectedStyle()}
                                    onKeyDown={(e) => onCardActivateKeyDown(e, () => void locateSelectedStyle())}
                                >
                                    <span className="current-style-badge">
                                        {translate('components.steps.global.setting.ffb541e3')}
                                    </span>
                                    <span
                                        className="style-selected-mark style-selected-mark--visible"
                                        aria-hidden="true"
                                    >
                                        <img src={dialogSelectSelIcon} alt="" className="style-selected-mark__icon" />
                                    </span>
                                    <span className="style-active-ring" aria-hidden="true" />

                                    <div className="style-thumb">
                                        {!selectedStyleThumbnail && selectedStyleImageLoading ? (
                                            <ShimmerImage
                                                alt={selectedStyleShortcut.name}
                                                wrapperClass="style-thumb-shimmer"
                                                imgClass="style-thumb-img"
                                            />
                                        ) : (
                                            <StyleThumbnail
                                                url={selectedStyleThumbnail}
                                                width={styleThumbSizePx}
                                                name={selectedStyleShortcut.name}
                                            />
                                        )}
                                    </div>
                                    <div className="style-overlay">
                                        <EllipsisTooltip title={selectedStyleShortcut.name} />
                                    </div>
                                </div>
                            )}
                        </div>
                    </div>

                    <div className="featured-styles">
                        <div className="subsection-header">
                            <h4 className="subsection-title">
                                {translate('components.steps.global.setting.dffb349b')}
                            </h4>
                            <button
                                type="button"
                                className="style-more-button"
                                aria-expanded={isStylePanelOpen}
                                aria-haspopup="dialog"
                                onClick={toggleStylePanel}
                            >
                                <span>{translate('components.steps.global.setting.98a1dacf')}</span>
                                <RightOutlined className="style-more-button__arrow" aria-hidden="true" />
                            </button>
                        </div>
                        {commonStylesLoadError ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.b6f8fc8e')}</p>
                        ) : !commonStylesLoaded ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.f54539fd')}</p>
                        ) : !commonStyles.length ? (
                            <p className="dict-placeholder">{translate('components.steps.global.setting.89d9ae34')}</p>
                        ) : null}
                        {commonStylesLoaded && !commonStylesLoadError && (
                            <div className="styles-grid">
                                {renderAddStyleCard()}
                                {commonStyles.map(renderStyleCard)}
                            </div>
                        )}
                    </div>

                    <StyleLibraryMorePanel
                        open={isStylePanelOpen}
                        onOpenChange={changeStylePanelOpen}
                        categories={styleCategories}
                        categoriesLoading={styleCategoriesLoading}
                        categoriesError={styleCategoriesError}
                        activeCategoryCode={activeStyleCategoryCode}
                        onSelectCategory={selectStyleCategory}
                        categoryDisabled={!stylesLoaded || styleLoadingMore}
                        scrollRootRef={styleScrollRootRef}
                        onScroll={onFeaturedStylesScroll}
                        loadError={styleLoadError}
                        loaded={stylesLoaded}
                        loadingMore={styleLoadingMore}
                        hasMore={styleHasMore}
                        hasItems={mergedStyleList.length > 0}
                        appending={styleLoadingMore}
                    >
                        {mergedStyleList.map(renderStyleCard)}
                    </StyleLibraryMorePanel>
                </div>
            </div>

            <GlobalSettingStyleFormModal
                ref={styleFormModalRef}
                styleLocked={styleLocked}
                styleLockActionMessage={styleLockActionMessage}
                onCreated={handleStyleCreated}
            />
        </div>
    )
}

export default GlobalSetting
