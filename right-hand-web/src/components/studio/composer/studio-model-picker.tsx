'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {useEffect, useRef, useState} from 'react'
import {StudioModelMenuOption} from './studio-model-menu-option'
import {StudioModelMenuState} from './studio-model-menu-state'
import {useModels as useStudioModels} from '@/hooks/studio/use-catalog'
import {useStudioPreferredModelCode} from '@/hooks/studio/use-preferred-model-code'
import type {UserModelListItem} from '@/types/business-api'
import type {MediaKind as StudioMediaKind} from '@/types'
import {resolveUserModelProviderLogo} from '@/utils/user-model-option'
import {
    isComposerModelInOptions as isStudioComposerModelInOptions,
    pickComposerDefaultModel as pickStudioComposerDefaultModel
} from '@/utils/studio/composer-default-model'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioModelProviderIcon} from './studio-model-provider-icon'
import {type StudioPanelSelectSize, StudioPanelSelectTrigger} from './studio-panel-select-trigger'
import './studio-canvas-dropdown-styles'

export function StudioModelPicker({
    value,
    mediaKind,
    sceneCode,
    options: optionsProp,
    optionsLoading = false,
    optionsError = '',
    optionsReload,
    preferredModelCode: preferredModelCodeProp,
    selectedModelMeta,
    preserveInvalidSelection = false,
    syncDefaults = true,
    variant = 'chip',
    popupPlacement,
    disabled = false,
    size = 'default',
    ariaLabel,
    onChange
}: {
    value?: string
    mediaKind?: StudioMediaKind
    sceneCode?: string
    options?: UserModelListItem[]
    optionsLoading?: boolean
    optionsError?: string
    optionsReload?: () => void
    preferredModelCode?: string
    selectedModelMeta?: {modelName?: string; isFree?: boolean; costCredits?: number | null}
    preserveInvalidSelection?: boolean
    syncDefaults?: boolean
    popupPlacement?: 'topRight'
    disabled?: boolean
    variant?: 'chip' | 'panel'
    size?: StudioPanelSelectSize
    ariaLabel?: string
    onChange: (value: string, model: UserModelListItem) => void
}) {
    const translate = useTranslation()
    const resolvedAriaLabel = ariaLabel ?? translate('components.studio.composer.studio.model.picker.2decaa81')
    const catalog = useStudioModels(mediaKind ?? 'image', {enabled: optionsProp == null})
    const [open, setOpen] = useState(false)
    const options = optionsProp ?? catalog.data
    const loading = optionsProp ? optionsLoading : catalog.loading
    const error = optionsProp ? optionsError : catalog.error
    const reload = optionsProp ? optionsReload : catalog.reload
    const preferredFromConfig = useStudioPreferredModelCode(sceneCode)
    const preferredModelCode = String(preferredModelCodeProp || preferredFromConfig || '').trim()
    const hasSavedModelMeta = selectedModelMeta != null
    const savedModelName = selectedModelMeta?.modelName
    const savedIsFree = selectedModelMeta?.isFree
    const savedCostCredits = selectedModelMeta?.costCredits
    const matched = isStudioComposerModelInOptions(options, value)
        ? options.find((item) => String(item.modelCode || '').trim() === String(value || '').trim())
        : undefined
    const fallback = pickStudioComposerDefaultModel(options, [preferredModelCode])
    const invalidSelection = preserveInvalidSelection && Boolean(value) && !matched
    const selected = matched ?? (invalidSelection || !syncDefaults ? undefined : fallback)
    const selectedValue = selected?.modelCode
    const label =
        selected?.modelName ??
        (loading
            ? translate('components.studio.composer.studio.model.picker.e90c332e')
            : error
              ? translate('components.studio.composer.studio.model.picker.ea18a811')
              : invalidSelection
                ? translate('components.studio.composer.studio.model.picker.d26fe13b')
                : options.length
                  ? translate('components.studio.composer.studio.model.picker.47eb1006')
                  : translate('components.studio.composer.studio.model.picker.85e639d2'))
    const onChangeRef = useRef(onChange)
    const providerIcon = (
        <StudioModelProviderIcon
            logo={selected ? resolveUserModelProviderLogo(selected) : ''}
            name={selected?.modelName}
        />
    )

    useEffect(() => {
        onChangeRef.current = onChange
    }, [onChange])

    useEffect(() => {
        if (!syncDefaults || !options.length) return
        const current = options.find((item) => String(item.modelCode || '').trim() === String(value || '').trim())
        if (preserveInvalidSelection && value && !current) return
        const next = current ?? pickStudioComposerDefaultModel(options, [preferredModelCode])
        if (!next) return
        if (
            current &&
            (!hasSavedModelMeta ||
                (savedModelName === next.modelName &&
                    savedIsFree === next.isFree &&
                    savedCostCredits === next.costCredits))
        )
            return
        onChangeRef.current(next.modelCode, next)
    }, [
        options,
        preferredModelCode,
        savedModelName,
        savedIsFree,
        savedCostCredits,
        hasSavedModelMeta,
        preserveInvalidSelection,
        syncDefaults,
        value
    ])

    if (popupPlacement)
        return (
            <StudioCanvasDropdownPopover
                open={!disabled && open}
                onOpenChange={(next) => setOpen(!disabled && next)}
                placement={popupPlacement}
                autoAdjustOverflow
                align={{overflow: {adjustX: true, adjustY: true, shiftX: true}}}
                getPopupContainer={getStudioComposerPopupContainer}
                ariaLabel={resolvedAriaLabel}
                activeKey={selectedValue}
                items={options.map((item) => ({
                    key: item.modelCode,
                    label: item.modelName,
                    description: item.providerName || item.modelCode,
                    showSelectionCheck: false,
                    icon: <StudioModelProviderIcon logo={resolveUserModelProviderLogo(item)} name={item.modelName} />
                }))}
                onSelect={(code) => {
                    const item = options.find((model) => model.modelCode === code)
                    if (!disabled && item) onChange(code, item)
                }}
                trigger={
                    <StudioCanvasTooltip
                        title={disabled ? translate('components.studio.composer.studio.model.picker.c93ed83f') : label}
                        open={open ? false : undefined}
                    >
                        <StudioComposerChip
                            className="studio-composer-chip--model"
                            icon={providerIcon}
                            label={label}
                            aria-label={resolvedAriaLabel}
                            aria-haspopup="menu"
                            aria-expanded={!disabled && open}
                            disabled={disabled || loading || !options.length}
                        />
                    </StudioCanvasTooltip>
                }
            />
        )

    return (
        <StudioCanvasPopover
            open={open}
            onOpenChange={setOpen}
            trigger="click"
            placement={variant === 'panel' ? 'topRight' : undefined}
            nodePlacement={variant !== 'panel'}
            arrow={false}
            getPopupContainer={getStudioComposerPopupContainer}
            classNames={{
                root: 'studio-composer-popover studio-composer-popover--canvas studio-canvas-dropdown-popover'
            }}
            content={
                <div className="studio-model-menu studio-model-menu--fixed">
                    <StudioModelMenuState
                        loading={loading}
                        error={error}
                        hasModels={Boolean(options.length)}
                        hasMatches
                        retry={reload}
                    />
                    <div
                        className="studio-model-menu__list canvas-popover-scroll"
                        role="listbox"
                        aria-busy={loading}
                        aria-label={resolvedAriaLabel}
                    >
                        {options.map((item) => (
                            <StudioModelMenuOption
                                key={item.modelCode}
                                item={item}
                                selected={item.modelCode === selectedValue}
                                onSelect={() => {
                                    onChange(item.modelCode, item)
                                    setOpen(false)
                                }}
                            />
                        ))}
                    </div>
                </div>
            }
        >
            {variant === 'panel' ? (
                <span className="canvas-dropdown-popover__trigger">
                    <StudioPanelSelectTrigger
                        label={label}
                        icon={providerIcon}
                        ariaLabel={resolvedAriaLabel}
                        size={size}
                        disabled={disabled}
                    />
                </span>
            ) : (
                <StudioCanvasTooltip title={label} open={open ? false : undefined}>
                    <StudioComposerChip
                        className="studio-composer-chip--model"
                        icon={providerIcon}
                        label={label}
                        aria-label={resolvedAriaLabel}
                        aria-haspopup="listbox"
                        aria-expanded={open}
                    />
                </StudioCanvasTooltip>
            )}
        </StudioCanvasPopover>
    )
}
