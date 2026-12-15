'use client'

import {useTranslation} from '@/locales'
import {useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react'
import {BgColorsOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import {message} from 'antd'
import type {GlobalSettingData} from "@/types/creation"
import type {CanvasNode as StudioCanvasNode} from "@/types"
import {useCreationStore} from "@/stores/canvas/creation"
import {useUiStore as useStudioUiStore} from "@/stores/canvas/ui"
import {StyleLibraryMorePanel} from '@/components/steps/global-setting/style-library-more-panel'
import {useGlobalSettingStyleLibrary} from '@/components/steps/global-setting/use-global-setting-style-library'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioStyleCard} from './studio-style-card'
import {usePanelPresence as useStudioPanelPresence} from "@/hooks/studio/use-panel-presence"
import {useEscapeLayer as useStudioEscapeLayer} from "@/hooks/studio/use-escape-layer"
import "@/components/steps/global-setting/global-setting-styles"

type SelectedStyle = NonNullable<GlobalSettingData['selectedStyle']>

export function StudioStylePicker({node}: { node: StudioCanvasNode }) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const {rendered} = useStudioPanelPresence(open)
    const triggerRef = useRef<HTMLButtonElement>(null)
    const restoreFocus = useRef(false)
    useLayoutEffect(() => {
        if (rendered || !restoreFocus.current) return
        restoreFocus.current = false
        if (document.activeElement === document.body) triggerRef.current?.focus({preventScroll: true})
    }, [rendered])
    const options = node.data.generationOptions ?? {}
    const selectedStyle: SelectedStyle | null = options.styleId ? {
        id: options.styleId,
        name: options.styleName ?? translate('components.studio.composer.studio.style.picker.ca070d14'),
        thumbnail: options.stylePreviewUrl ?? '',
        promptText: options.stylePrompt
    } : null

    return (
        <span className="studio-style-panel">
      <StudioComposerChip
          ref={triggerRef}
          icon={<StudioChromeIcon name="nodeStyle" fallback={<BgColorsOutlined/>}/>}
          label={options.styleName ?? translate('components.studio.composer.studio.style.picker.f9bcf74a')}
          active={Boolean(options.styleId)}
          onClick={() => {
              restoreFocus.current = true
              setOpen(true)
          }}
      />
            {rendered ? (
                <StudioStyleLibraryDialog
                    open={open}
                    selectedStyle={selectedStyle}
                    onSelect={(style) => {
                        useStudioUiStore.getState().updateNodeData(node.id, {
                            generationOptions: {
                                ...options,
                                styleId: style.id,
                                styleName: style.name,
                                stylePreviewUrl: style.thumbnail,
                                stylePrompt: style.promptText?.trim() || undefined
                            }
                        })
                        setOpen(false)
                    }}
                    onClose={() => setOpen(false)}
                />
            ) : null}
    </span>
    )
}

export function StudioStyleLibraryDialog({
                                             open,
                                             selectedStyle,
                                             onSelect,
                                             onClose
                                         }: {
    open: boolean
    selectedStyle: SelectedStyle | null
    onSelect: (style: SelectedStyle) => void
    onClose: () => void
}) {
    const translate = useTranslation()
    const globalSetting = useCreationStore((state) => state.formData.globalSetting)
    const modelValue = useMemo<GlobalSettingData>(() => ({
        ...globalSetting,
        selectedStyle
    }), [globalSetting, selectedStyle])
    const library = useGlobalSettingStyleLibrary({
        modelValue,
        styleLocked: false,
        styleLockActionMessage: '',
        onModelValueChange: (next) => {
            if (!next.styleSelectionTouched || !next.selectedStyle) return
            onSelect(next.selectedStyle)
        }
    })
    const changeStylePanelOpen = library.changeStylePanelOpen
    useEffect(() => changeStylePanelOpen(open), [changeStylePanelOpen, open])
    useStudioEscapeLayer(open, onClose)

    return (
        <StyleLibraryMorePanel
            open={open && library.isStylePanelOpen}
            onOpenChange={(open) => {
                changeStylePanelOpen(open)
                if (!open) onClose()
            }}
            categories={library.styleCategories}
            categoriesLoading={library.styleCategoriesLoading}
            categoriesError={library.styleCategoriesError}
            activeCategoryCode={library.activeStyleCategoryCode}
            onSelectCategory={library.selectStyleCategory}
            scrollRootRef={library.styleScrollRootRef}
            onScroll={library.onFeaturedStylesScroll}
            loadError={library.styleLoadError}
            loaded={library.stylesLoaded}
            loadingMore={library.styleLoadingMore}
            hasMore={library.styleHasMore}
            hasItems={library.mergedStyleList.length > 0}
        >
            {library.mergedStyleList.map((style) => (
                <StudioStyleCard
                    key={style.id}
                    id={style.id} name={style.name} thumbnail={style.thumbnail} featured={style.featured}
                    selected={library.isCurrentStyle(style)}
                    onSelect={() => {
                        if (!style.promptText?.trim()) {
                            message.warning(translate('components.studio.composer.studio.style.picker.d35e0c3f'))
                            return
                        }
                        if (library.isCurrentStyle(style)) {
                            onSelect(style)
                            return
                        }
                        library.selectStyle(style)
                    }}
                />
            ))}
        </StyleLibraryMorePanel>
    )
}
