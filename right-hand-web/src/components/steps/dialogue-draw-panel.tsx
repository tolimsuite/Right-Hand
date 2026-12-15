'use client'

import {useTranslation} from '@/locales'
import RichTextEditor from '@/components/share/editor/rich-text-editor'
import type {ModelOption} from '@/types/model-agent-options'
import type {SelectOption} from '@/utils/model-capability'
import './dialogue-draw-panel-styles'
import GenerateModelConfigBlock from './generate-model-config-block'
import GenerateSourceImagesStrip from './generate-source-images-strip'
import ModelSelectDropdown from './model-select-dropdown'
import {EDIT_ASSET_PROMPT_MAX_CHARS} from '@/utils/html-plain'

type DialogueSourceType = 'storyboard' | 'asset'
type DialogueSourceImage = { url: string; title?: string }

export interface DialogueDrawPanelProps {
    sourceType: DialogueSourceType
    sourceImages: DialogueSourceImage[]
    instructionHtml: string
    modelValue: ModelOption
    modelOptions: ModelOption[]
    modelExpanded: boolean
    aspectRatio: string
    count: number
    quality: string
    aspectRatioOptions?: SelectOption<string>[]
    countOptions?: SelectOption<number>[]
    qualityOptions?: SelectOption<string>[]
    promptMaxLength?: number
    maxSourceCount?: number
    onRemoveSourceImage: (index: number) => void
    onOpenSourcePicker: () => void
    onInstructionHtmlChange: (value: string) => void
    onModelExpandedChange: (value: boolean) => void
    onSelectModel: (model: ModelOption) => void
    onAspectRatioChange: (value: string) => void
    onCountChange: (value: number) => void
    onQualityChange: (value: string) => void
}

export function DialogueDrawPanel({
                                      sourceType,
                                      sourceImages,
                                      instructionHtml,
                                      modelValue,
                                      modelOptions,
                                      modelExpanded,
                                      aspectRatio,
                                      count,
                                      quality,
                                      aspectRatioOptions,
                                      countOptions,
                                      qualityOptions,
                                      promptMaxLength = EDIT_ASSET_PROMPT_MAX_CHARS,
                                      maxSourceCount = 4,
                                      onRemoveSourceImage,
                                      onOpenSourcePicker,
                                      onInstructionHtmlChange,
                                      onModelExpandedChange,
                                      onSelectModel,
                                      onAspectRatioChange,
                                      onCountChange,
                                      onQualityChange
                                  }: DialogueDrawPanelProps) {
    const translate = useTranslation()
    return (
        <div className="dialogue-draw-panel create-modal-tab-panel" data-source-type={sourceType}>
            <div className="create-modal-tab-chrome dialogue-draw-panel__chrome">
                <GenerateSourceImagesStrip
                    images={sourceImages}
                    showAdder={sourceImages.length < maxSourceCount}
                    showAdderText={!sourceImages.length}
                    adderText={translate('components.steps.dialogue.draw.panel.3a7b7e08')}
                    emptyHint={maxSourceCount === 1 && !sourceImages.length ? translate('components.steps.dialogue.draw.panel.2f8cd674') : ''}
                    onRemove={(index) => onRemoveSourceImage(index)}
                    onOpenAdder={() => onOpenSourcePicker()}
                />
            </div>

            <div className="create-modal-prompt-shell">
                <RichTextEditor
                    value={instructionHtml}
                    className="dialogue-instruction"
                    placeholder={translate('components.steps.dialogue.draw.panel.e978f311')}
                    maxLength={promptMaxLength}
                    showCount
                    onChange={(value: string) => onInstructionHtmlChange(value)}
                />
            </div>

            <GenerateModelConfigBlock
                aspectRatio={aspectRatio}
                count={count}
                quality={quality}
                aspectRatioOptions={aspectRatioOptions}
                countOptions={countOptions}
                qualityOptions={qualityOptions}
                selectClass="setting-select"
                density="scene"
                showQuality3k={true}
                showAction={false}
                onAspectRatioChange={(v) => onAspectRatioChange(v)}
                onCountChange={(v) => onCountChange(v)}
                onQualityChange={(v) => onQualityChange(v)}
                modelSlot={
                    <ModelSelectDropdown
                        value={modelValue}
                        options={modelOptions}
                        expanded={modelExpanded}
                        onToggle={() => onModelExpandedChange(!modelExpanded)}
                        onClose={() => onModelExpandedChange(false)}
                        onSelect={(model: ModelOption) => onSelectModel(model)}
                    />
                }
            />
        </div>
    )
}

export default DialogueDrawPanel
