'use client'

import {useTranslation} from '@/locales'
import {Input} from 'antd'
import type {ModelOption} from '@/types/model-agent-options'
import {assetUrl} from '@/utils/asset-url'
import {emptyImageIconUrl as emptyImageIconRaw} from '@/utils/empty-image-icon'
import type {SelectOption} from '@/utils/model-capability'
import {
    createDefaultNineGridAngles,
    DEFAULT_NINE_GRID_ANGLE_PROMPTS,
    NINE_GRID_CELL_LABELS
} from '@/utils/nine-grid-camera-angles'
import GenerateModelConfigBlock from './generate-model-config-block'
import ModelSelectDropdown from './model-select-dropdown'
import './nine-grid-generate-panel-styles'

const {TextArea} = Input

const emptyImageIconUrl = assetUrl(emptyImageIconRaw)

export interface NineGridGeneratePanelProps {
    referenceImageUrl: string
    angles: string[]
    modelValue: ModelOption
    modelOptions: ModelOption[]
    modelExpanded: boolean
    aspectRatio: string
    aspectRatioOptions?: SelectOption<string>[]
    onAnglesChange: (value: string[]) => void
    onModelExpandedChange: (value: boolean) => void
    onSelectModel: (model: ModelOption) => void
    onAspectRatioChange: (value: string) => void
}

export function NineGridGeneratePanel({
                                          referenceImageUrl,
                                          angles,
                                          modelValue,
                                          modelOptions,
                                          modelExpanded,
                                          aspectRatio,
                                          aspectRatioOptions,
                                          onAnglesChange,
                                          onModelExpandedChange,
                                          onSelectModel,
                                          onAspectRatioChange
                                      }: NineGridGeneratePanelProps) {
    const translate = useTranslation()
    const cellLabels = NINE_GRID_CELL_LABELS
    const defaultAngles = [...DEFAULT_NINE_GRID_ANGLE_PROMPTS]

    function onAngleInput(index: number, value: string) {
        const next = [...angles]
        while (next.length < 9) next.push('')
        next[index] = value
        onAnglesChange(next)
    }

    function resetAngles() {
        onAnglesChange(createDefaultNineGridAngles())
    }

    return (
        <div className="nine-grid-generate-panel">
            <div className="nine-grid-section">
                <div className="nine-grid-section__label">
                    <span className="nine-grid-dot"/>
                    {translate('components.steps.nine.grid.generate.panel.044b17cd')}</div>
                <p className="nine-grid-hint">{translate('components.steps.nine.grid.generate.panel.20abc7b5')}</p>
                <div className="nine-grid-reference">
                    {referenceImageUrl ? (
                        <img
                            src={referenceImageUrl}
                            alt={translate('components.steps.nine.grid.generate.panel.044b17cd')}
                            className="nine-grid-reference__img"
                        />
                    ) : (
                        <div className="nine-grid-reference__empty">
                            <img src={emptyImageIconUrl} alt="" className="empty-image-icon empty-image-icon--md"/>
                            <span>{translate('components.steps.nine.grid.generate.panel.848fe6cb')}</span>
                        </div>
                    )}
                </div>
            </div>

            <div className="nine-grid-section">
                <div className="nine-grid-section__head">
                    <div className="nine-grid-section__label">
                        <span className="nine-grid-dot"/>
                        {translate('components.steps.nine.grid.generate.panel.0f8a8b9c')}</div>
                    <button type="button" className="nine-grid-reset-btn" onClick={resetAngles}>
                        {translate('components.steps.nine.grid.generate.panel.e655512d')}</button>
                </div>
                <p className="nine-grid-hint">{translate('components.steps.nine.grid.generate.panel.58df0784')}</p>
                <div className="nine-grid-cells">
                    {cellLabels.map((label, idx) => (
                        <div key={idx} className="nine-grid-cell">
                            <label className="nine-grid-cell__label">{label}</label>
                            <TextArea
                                value={angles[idx]}
                                rows={2}
                                maxLength={200}
                                className="nine-grid-cell__input"
                                placeholder={defaultAngles[idx]}
                                onChange={(e) => onAngleInput(idx, e.target.value)}
                            />
                        </div>
                    ))}
                </div>
            </div>

            <GenerateModelConfigBlock
                aspectRatio={aspectRatio}
                count={1}
                quality={'2k'}
                aspectRatioOptions={aspectRatioOptions}
                countOptions={[]}
                qualityOptions={[]}
                selectClass="setting-select"
                density="storyboard"
                showQuality3k={false}
                showAction={false}
                showTitle={true}
                title={translate('components.steps.nine.grid.generate.panel.3e11906f')}
                onAspectRatioChange={(v) => onAspectRatioChange(v)}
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

export default NineGridGeneratePanel
