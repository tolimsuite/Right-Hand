'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {ControlOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import type {AudioClientContract} from "@/types/audio-model"
import {audioConstraints} from "@/utils/audio-model-contract"
import {projectAudioSettingGroups, studioAudioSettingChipLabel} from '@/utils/studio/audio-setting-groups'
import {CanvasPopover as StudioCanvasPopover} from "@/components/canvas/chrome/canvas-popover"
import {getComposerPopupContainer as getStudioComposerPopupContainer} from "@/utils/studio/composer-popup-container"
import {StudioComposerChip} from './studio-composer-chip'
import {StudioAudioCapabilityFields} from './studio-audio-capability-panel'

export function StudioAudioParamsPopover({contract, value, errors, onChange, onUpload, disabled}: {
    contract: AudioClientContract;
    value: Record<string, unknown>;
    errors: Record<string, string>
    onChange: (next: Record<string, unknown>) => void;
    onUpload: (path: string, file: File) => Promise<void>;
    disabled?: boolean
}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const label = studioAudioSettingChipLabel(contract, projectAudioSettingGroups(contract, value, audioConstraints(contract, value)))
    return <StudioCanvasPopover trigger="click" nodePlacement arrow={false} open={!disabled && open}
                                onOpenChange={value => {
                                    if (!disabled) setOpen(value)
                                }}
                                getPopupContainer={getStudioComposerPopupContainer}
                                classNames={{root: 'studio-composer-popover studio-composer-popover--canvas'}}
                                content={<div
                                    className="studio-audio-settings studio-params-panel studio-params-panel--audio">
                                    <StudioAudioCapabilityFields {...{
                                        contract,
                                        value,
                                        errors,
                                        onChange,
                                        onUpload,
                                        disabled
                                    }} />
                                </div>}>
        <StudioComposerChip className="studio-composer-chip--audio"
                            icon={<StudioChromeIcon name="generationParams" fallback={<ControlOutlined/>}/>}
                            label={label} title={label}
                            aria-label={translate('components.studio.composer.studio.audio.params.popover.eba27e2e')}
                            disabled={disabled}/>
    </StudioCanvasPopover>
}
