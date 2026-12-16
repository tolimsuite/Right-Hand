'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {Button, Input, message, Switch} from 'antd'
import {CopyOutlined, DeleteOutlined} from '@ant-design/icons'
import SettingSelectField from '../setting-select-field'
import RichTextEditor from '@/components/share/editor/rich-text-editor'
import {htmlPlainTextLength} from '@/utils/html-plain'
import type {SettingSelectOption} from '@/hooks/use-prompt-dictionary'
import type {ParamSettingsDraftState, ParamSettingsMode} from './param-settings-draft'

interface DictOptions {
    cameraMovementOptions: SettingSelectOption[]
    shootingTechniqueOptions: SettingSelectOption[]
    compositionOptions: SettingSelectOption[]
    shotSizeOptions: SettingSelectOption[]
    cameraAngleOptions: SettingSelectOption[]
    focalLengthOptions: SettingSelectOption[]
    colorToneOptions: SettingSelectOption[]
    lightingOptions: SettingSelectOption[]
    techniqueOptions: SettingSelectOption[]
}

interface Props {
    mode: ParamSettingsMode
    draft: ParamSettingsDraftState
    dict: DictOptions
    onPatchDraft: (patch: Partial<ParamSettingsDraftState>) => void
}

function copyDraftText(text: string) {
    if (!text) return
    navigator.clipboard.writeText(text)
    message.success(translateGlobal('components.steps.storyboard.param.settings.param.settings.right.panel.b975768e'))
}

function copyDraftHtml(html: string) {
    if (!htmlPlainTextLength(html)) return
    navigator.clipboard.writeText(html)
    message.success(translateGlobal('components.steps.storyboard.param.settings.param.settings.right.panel.b975768e'))
}

export function ParamSettingsRightPanel({mode, draft, dict, onPatchDraft}: Props) {
    const translate = useTranslation()
    const draftI2vPrimaryReference = (() => {
        const first = draft.i2vReferenceImages[0]
        if (!first?.url && !first?.thumbnail) return null
        return first
    })()

    if (mode === 'storyboardVideo') {
        return (
            <>
                <div className="spsm-readonly-hint">
                    {translate('components.steps.storyboard.param.settings.param.settings.right.panel.436b9b4f')}
                </div>
                <div className="spsm-readonly-block">
                    <div className="spsm-field">
                        <div className="spsm-switch-row">
                            <div className="spsm-switch-label">
                                <span className="spsm-dot" />
                                {translate(
                                    'components.steps.storyboard.param.settings.param.settings.right.panel.6edce571'
                                )}
                            </div>
                            <Switch checked={draft.nineGridEnabled} disabled={true} size="small" />
                        </div>
                    </div>
                    <div className="spsm-field">
                        <div className="spsm-field-title">
                            {translate(
                                'components.steps.storyboard.param.settings.param.settings.right.panel.978d39c4'
                            )}
                        </div>
                        <SettingSelectField
                            modelValue={draft.selectedCameraMovement}
                            options={dict.cameraMovementOptions}
                            placeholder={translate(
                                'components.steps.storyboard.param.settings.param.settings.right.panel.e816841e'
                            )}
                            panelTitle={translate(
                                'components.steps.storyboard.param.settings.param.settings.right.panel.5fd6fb32'
                            )}
                            open={false}
                        />
                        <div className="spsm-textarea-wrap">
                            <Input
                                value={draft.cameraMovementDesc}
                                placeholder={translate(
                                    'components.steps.storyboard.param.settings.param.settings.right.panel.9b80c0cb'
                                )}
                                className="spsm-input-actions"
                                disabled
                                readOnly
                            />
                        </div>
                    </div>
                    <div className="spsm-field">
                        <div className="spsm-field-title">
                            {translate(
                                'components.steps.storyboard.param.settings.param.settings.right.panel.92c9b568'
                            )}
                        </div>
                        <SettingSelectField
                            modelValue={draft.selectedShootingTechnique}
                            options={dict.shootingTechniqueOptions}
                            placeholder={translate(
                                'components.steps.storyboard.param.settings.param.settings.right.panel.8d09e888'
                            )}
                            panelTitle={translate(
                                'components.steps.storyboard.param.settings.param.settings.right.panel.f77e67b0'
                            )}
                            open={false}
                        />
                    </div>
                </div>
            </>
        )
    }

    if (mode === 'imageToVideo') {
        return (
            <>
                <div className="spsm-field">
                    <div className="spsm-switch-row">
                        <div className="spsm-switch-label">
                            <span className="spsm-dot" />
                            {translate(
                                'components.steps.storyboard.param.settings.param.settings.right.panel.6edce571'
                            )}
                        </div>
                        <Switch
                            checked={draft.i2vNineGridEnabled}
                            onChange={(v) => onPatchDraft({i2vNineGridEnabled: v})}
                            disabled={!draftI2vPrimaryReference}
                            size="small"
                        />
                    </div>
                </div>
                <div className="spsm-field">
                    <div className="spsm-field-title">
                        {translate('components.steps.storyboard.param.settings.param.settings.right.panel.978d39c4')}
                    </div>
                    <SettingSelectField
                        modelValue={draft.i2vSelectedCameraMovement}
                        onModelValueChange={(v) => onPatchDraft({i2vSelectedCameraMovement: v})}
                        options={dict.cameraMovementOptions}
                        placeholder={translate(
                            'components.steps.storyboard.param.settings.param.settings.right.panel.e816841e'
                        )}
                        panelTitle={translate(
                            'components.steps.storyboard.param.settings.param.settings.right.panel.5fd6fb32'
                        )}
                        open={draft.i2vActiveVideoSettingKey === 'cameraMovement'}
                        onOpenChange={(v) => onPatchDraft({i2vActiveVideoSettingKey: v ? 'cameraMovement' : null})}
                    />
                    <div className="spsm-textarea-wrap">
                        <Input
                            value={draft.i2vCameraMovementDesc}
                            onChange={(e) => onPatchDraft({i2vCameraMovementDesc: e.target.value})}
                            placeholder={translate(
                                'components.steps.storyboard.param.settings.param.settings.right.panel.9b80c0cb'
                            )}
                            className="spsm-input-actions"
                            suffix={
                                <>
                                    <DeleteOutlined
                                        className="spsm-input-action"
                                        onClick={(e) => {
                                            e.stopPropagation()
                                            onPatchDraft({i2vCameraMovementDesc: ''})
                                        }}
                                    />
                                    <CopyOutlined
                                        className="spsm-input-action"
                                        onClick={(e) => {
                                            e.stopPropagation()
                                            copyDraftText(draft.i2vCameraMovementDesc)
                                        }}
                                    />
                                </>
                            }
                        />
                    </div>
                </div>
                <div className="spsm-field">
                    <div className="spsm-field-title">
                        {translate('components.steps.storyboard.param.settings.param.settings.right.panel.92c9b568')}
                    </div>
                    <SettingSelectField
                        modelValue={draft.i2vSelectedShootingTechnique}
                        onModelValueChange={(v) => onPatchDraft({i2vSelectedShootingTechnique: v})}
                        options={dict.shootingTechniqueOptions}
                        placeholder={translate(
                            'components.steps.storyboard.param.settings.param.settings.right.panel.8d09e888'
                        )}
                        panelTitle={translate(
                            'components.steps.storyboard.param.settings.param.settings.right.panel.f77e67b0'
                        )}
                        open={draft.i2vActiveVideoSettingKey === 'shootingTechnique'}
                        onOpenChange={(v) => onPatchDraft({i2vActiveVideoSettingKey: v ? 'shootingTechnique' : null})}
                    />
                </div>
            </>
        )
    }

    return (
        <>
            <div className="spsm-field">
                <div className="spsm-field-title">
                    {translate('components.steps.storyboard.param.settings.param.settings.right.panel.60b805c4')}
                </div>
                <SettingSelectField
                    modelValue={draft.selectedComposition}
                    onModelValueChange={(v) => onPatchDraft({selectedComposition: v})}
                    options={dict.compositionOptions}
                    placeholder={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.62654206'
                    )}
                    panelTitle={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.14a9f765'
                    )}
                    open={draft.activeSettingKey === 'composition'}
                    onOpenChange={(v) => onPatchDraft({activeSettingKey: v ? 'composition' : null})}
                />
                <div className="spsm-textarea-wrap spsm-textarea-wrap--rich">
                    <RichTextEditor
                        value={draft.compositionDesc}
                        onChange={(v) => onPatchDraft({compositionDesc: v})}
                        minHeight="238px"
                        placeholder={translate(
                            'components.steps.storyboard.param.settings.param.settings.right.panel.730435af'
                        )}
                    />
                    <div className="spsm-textarea-actions">
                        <Button type="text" size="small" onClick={() => copyDraftHtml(draft.compositionDesc)}>
                            <CopyOutlined />
                        </Button>
                        <Button type="text" size="small" onClick={() => onPatchDraft({compositionDesc: ''})}>
                            <DeleteOutlined />
                        </Button>
                    </div>
                </div>
            </div>
            <div className="spsm-field">
                <div className="spsm-field-title">
                    {translate('components.steps.storyboard.param.settings.param.settings.right.panel.d56da378')}
                </div>
                <SettingSelectField
                    modelValue={draft.selectedShotSize}
                    onModelValueChange={(v) => onPatchDraft({selectedShotSize: v})}
                    options={dict.shotSizeOptions}
                    placeholder={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.87646b8d'
                    )}
                    panelTitle={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.fb5e468f'
                    )}
                    open={draft.activeSettingKey === 'shotSize'}
                    onOpenChange={(v) => onPatchDraft({activeSettingKey: v ? 'shotSize' : null})}
                />
            </div>
            <div className="spsm-field">
                <div className="spsm-field-title">
                    {translate('components.steps.storyboard.param.settings.param.settings.right.panel.d8634fd3')}
                </div>
                <SettingSelectField
                    modelValue={draft.selectedCameraAngle}
                    onModelValueChange={(v) => onPatchDraft({selectedCameraAngle: v})}
                    options={dict.cameraAngleOptions}
                    placeholder={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.2b514581'
                    )}
                    panelTitle={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.73b0025a'
                    )}
                    open={draft.activeSettingKey === 'cameraAngle'}
                    onOpenChange={(v) => onPatchDraft({activeSettingKey: v ? 'cameraAngle' : null})}
                />
            </div>
            <div className="spsm-field">
                <div className="spsm-field-title">
                    {translate('components.steps.storyboard.param.settings.param.settings.right.panel.ebb2a33a')}
                </div>
                <SettingSelectField
                    modelValue={draft.selectedFocalLength}
                    onModelValueChange={(v) => onPatchDraft({selectedFocalLength: v})}
                    options={dict.focalLengthOptions}
                    placeholder={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.2a307bf2'
                    )}
                    panelTitle={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.fa72fa7f'
                    )}
                    open={draft.activeSettingKey === 'focalLength'}
                    onOpenChange={(v) => onPatchDraft({activeSettingKey: v ? 'focalLength' : null})}
                />
            </div>
            <div className="spsm-field">
                <div className="spsm-field-title">
                    {translate('components.steps.storyboard.param.settings.param.settings.right.panel.2c75f617')}
                </div>
                <SettingSelectField
                    modelValue={draft.selectedColorTone}
                    onModelValueChange={(v) => onPatchDraft({selectedColorTone: v})}
                    options={dict.colorToneOptions}
                    placeholder={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.c34c371c'
                    )}
                    panelTitle={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.ef5e4313'
                    )}
                    open={draft.activeSettingKey === 'colorTone'}
                    onOpenChange={(v) => onPatchDraft({activeSettingKey: v ? 'colorTone' : null})}
                />
            </div>
            <div className="spsm-field">
                <div className="spsm-field-title">
                    {translate('components.steps.storyboard.param.settings.param.settings.right.panel.06f095e9')}
                </div>
                <SettingSelectField
                    modelValue={draft.selectedLighting}
                    onModelValueChange={(v) => onPatchDraft({selectedLighting: v})}
                    options={dict.lightingOptions}
                    placeholder={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.220b91db'
                    )}
                    panelTitle={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.79b025e6'
                    )}
                    open={draft.activeSettingKey === 'lighting'}
                    onOpenChange={(v) => onPatchDraft({activeSettingKey: v ? 'lighting' : null})}
                />
            </div>
            <div className="spsm-field">
                <div className="spsm-field-title">
                    {translate('components.steps.storyboard.param.settings.param.settings.right.panel.aa39191b')}
                </div>
                <SettingSelectField
                    modelValue={draft.selectedTechnique}
                    onModelValueChange={(v) => onPatchDraft({selectedTechnique: v})}
                    options={dict.techniqueOptions}
                    placeholder={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.56daf246'
                    )}
                    panelTitle={translate(
                        'components.steps.storyboard.param.settings.param.settings.right.panel.30611e63'
                    )}
                    open={draft.activeSettingKey === 'technique'}
                    onOpenChange={(v) => onPatchDraft({activeSettingKey: v ? 'technique' : null})}
                />
            </div>
        </>
    )
}

export default ParamSettingsRightPanel
