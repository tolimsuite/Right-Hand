'use client'

import {useTranslation} from '@/locales'
import {CloseOutlined, LoadingOutlined} from '@ant-design/icons'
import {Modal} from 'antd'
import ModalTitleWatermark from '@/components/modal-title-watermark'
import CreateFirstStepFormBody from '@/components/steps/create-first-step-form-body'
import type {GlobalSettingData} from '@/types/creation'
import './create-first-step-modal-styles'

type RatioValue = '16:9' | '9:16' | '4:3' | '3:4' | '1:1' | '21:9'
type ProjectTypeValue = 'movie' | 'series'
type ScriptTypeValue = GlobalSettingData['scriptType']
type StrategyValue = GlobalSettingData['modelStrategy']
type CreationModeValue = GlobalSettingData['creationMode']

export interface CreateFirstStepModalProps {
    open: boolean
    title: string
    projectType: ProjectTypeValue
    aspectRatio: RatioValue
    scriptType: ScriptTypeValue
    modelStrategy: StrategyValue
    creationMode: CreationModeValue
    modelValue: GlobalSettingData
    confirmLoading?: boolean
    flowEditMode?: boolean
    projectTypeLocked?: boolean
    contentConfigLocked?: boolean
    contentConfigLockReason?: 'storyboard' | 'assets'
    syncProjectTypeFromParent?: boolean
    hideProjectType?: boolean
    onOpenChange: (open: boolean) => void
    onTitleChange: (value: string) => void
    onProjectTypeChange: (value: ProjectTypeValue) => void
    onAspectRatioChange: (value: RatioValue) => void
    onScriptTypeChange: (value: ScriptTypeValue) => void
    onModelStrategyChange: (value: StrategyValue) => void
    onCreationModeChange: (value: CreationModeValue) => void
    onModelValueChange: (value: GlobalSettingData) => void
    onConfirm: () => void
}

export function CreateFirstStepModal({
                                         open,
                                         title,
                                         projectType,
                                         aspectRatio,
                                         scriptType,
                                         modelStrategy,
                                         creationMode,
                                         modelValue,
                                         confirmLoading = false,
                                         flowEditMode = false,
                                         projectTypeLocked = false,
                                         contentConfigLocked = false,
                                         contentConfigLockReason,
                                         syncProjectTypeFromParent = false,
                                         hideProjectType = false,
                                         onOpenChange,
                                         onTitleChange,
                                         onProjectTypeChange,
                                         onAspectRatioChange,
                                         onScriptTypeChange,
                                         onModelStrategyChange,
                                         onCreationModeChange,
                                         onModelValueChange,
                                         onConfirm
                                     }: CreateFirstStepModalProps) {
    const translate = useTranslation()
    const confirmButtonLabel = flowEditMode ? translate('components.steps.create.first.step.modal.5b4f366c') : translate('components.steps.create.first.step.modal.537a7362')
    const confirmLoadingLabel = flowEditMode ? translate('components.steps.create.first.step.modal.cd027a93') : translate('components.steps.create.first.step.modal.7b0aa97e')
    const modalTitleText = flowEditMode ? translate('components.steps.create.first.step.modal.2a17fedd') : translate('components.steps.create.first.step.modal.976eaeb4')

    function onConfirmClick() {
        if (confirmLoading) return
        onConfirm()
    }

    return (
        <Modal
            open={open}
            footer={null}
            closable={false}
            destroyOnHidden
            width={1100}
            wrapClassName="create-flow-modal create-first-step-wrap"
            className="create-first-step-modal"
            onCancel={() => onOpenChange(false)}
        >
            <div className="modal-shell">
                <button
                    className={`close-btn${confirmLoading ? ' is-disabled' : ''}`}
                    type="button"
                    aria-label={translate('components.steps.create.first.step.modal.329a817a', {p0: (modalTitleText) ?? ''})}
                    disabled={confirmLoading}
                    onClick={() => !confirmLoading && onOpenChange(false)}
                >
                    <CloseOutlined/>
                </button>

                <div className="modal-title">
                    <ModalTitleWatermark title={modalTitleText} watermark="NEW"/>
                </div>

                <CreateFirstStepFormBody
                    open={open}
                    flowEditMode={flowEditMode}
                    projectTypeLocked={projectTypeLocked}
                    contentConfigLocked={contentConfigLocked}
                    contentConfigLockReason={contentConfigLockReason}
                    syncProjectTypeFromParent={syncProjectTypeFromParent}
                    hideProjectType={hideProjectType}
                    title={title}
                    projectType={projectType}
                    aspectRatio={aspectRatio}
                    scriptType={scriptType}
                    modelStrategy={modelStrategy}
                    creationMode={creationMode}
                    modelValue={modelValue}
                    className="modal-body"
                    onTitleChange={onTitleChange}
                    onProjectTypeChange={onProjectTypeChange}
                    onAspectRatioChange={onAspectRatioChange}
                    onScriptTypeChange={onScriptTypeChange}
                    onModelStrategyChange={onModelStrategyChange}
                    onCreationModeChange={onCreationModeChange}
                    onModelValueChange={onModelValueChange}
                />

                <div className="modal-actions">
                    <button
                        type="button"
                        className={`btn btn-secondary${confirmLoading ? ' is-disabled' : ''}`}
                        onClick={() => !confirmLoading && onOpenChange(false)}
                    >
                        <div
                            className="text-gradient">{translate('components.steps.create.first.step.modal.000894d0')}</div>
                    </button>
                    <button
                        type="button"
                        className="btn btn-primary"
                        data-onboarding="create-modal-confirm"
                        disabled={confirmLoading}
                        onClick={onConfirmClick}
                    >
                        {confirmLoading && <LoadingOutlined spin className="btn-loading-icon"/>}
                        <span>{confirmLoading ? confirmLoadingLabel : confirmButtonLabel}</span>
                    </button>
                </div>
            </div>
        </Modal>
    )
}

export default CreateFirstStepModal
