'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover as StudioCanvasPopover} from "@/components/canvas/chrome/canvas-popover"
import {useState} from 'react'
import {AppstoreOutlined, SettingOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import {useUiStore as useStudioUiStore} from "@/stores/canvas/ui"
import type {CanvasNode as StudioCanvasNode} from "@/types"
import {
    buildStoryboardCompositionNodePatch as buildStudioStoryboardCompositionNodePatch,
    getStoryboardComposition as getStudioStoryboardComposition
} from "@/utils/studio/storyboard-composition"
import {getComposerPopupContainer as getStudioComposerPopupContainer} from "@/utils/studio/composer-popup-container"
import {
    StudioStoryboardCompositionClearIcon,
    StudioStoryboardCompositionPanel
} from './studio-storyboard-composition-panel'

export function StudioStoryboardCompositionTag({node}: { node: StudioCanvasNode }) {
    const translate = useTranslation()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const [open, setOpen] = useState(false)
    const item = getStudioStoryboardComposition(node.data.storyboardCompositionId)
    if (!item) return null

    const applyComposition = (id: string) => {
        const next = getStudioStoryboardComposition(id)
        if (!next) return
        const patch = buildStudioStoryboardCompositionNodePatch(next)
        updateNodeData(node.id, {
            storyboardCompositionId: next.id,
            model: undefined,
            modelName: undefined,
            modelCostCredits: undefined,
            modelIsFree: undefined,
            imagePurpose: patch.imagePurpose,
            generationOptions: {
                ...(node.data.generationOptions ?? {}),
                ...(patch.generationOptions ?? {})
            }
        })
        setOpen(false)
    }

    const clearComposition = () => {
        updateNodeData(node.id, {storyboardCompositionId: undefined})
        setOpen(false)
    }

    return (
        <StudioCanvasPopover
            open={open}
            onOpenChange={setOpen}
            trigger="click"
            nodePlacement
            arrow={false}
            destroyOnHidden={false}
            getPopupContainer={getStudioComposerPopupContainer}
            classNames={{root: 'studio-composer-popover studio-composer-popover--canvas'}}
            content={
                <StudioStoryboardCompositionPanel
                    activeId={item.id}
                    onSelect={applyComposition}
                />
            }
        >
            <button
                type="button"
                className="studio-storyboard-composition-tag"
                aria-label={translate('components.studio.composer.studio.storyboard.composition.tag.7bf83c64', {p0: (item.label) ?? ''})}
            >
                <i className="studio-storyboard-composition-tag__icon" aria-hidden>
                    <StudioChromeIcon name="nodeStoryboard" fallback={<AppstoreOutlined/>}/>
                </i>
                <span className="studio-storyboard-composition-tag__label">{item.label}</span>
                <StudioChromeIcon name="settings" size="1em" className="studio-storyboard-composition-tag__gear"
                                  fallback={<SettingOutlined className="studio-storyboard-composition-tag__gear"
                                                             aria-hidden/>}/>
                <StudioStoryboardCompositionClearIcon onClick={clearComposition}/>
            </button>
        </StudioCanvasPopover>
    )
}
