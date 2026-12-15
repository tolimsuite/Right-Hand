'use client'

import {useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {Button, Tooltip} from 'antd'
import {FileTextOutlined, PictureOutlined} from '@ant-design/icons'
import {assetUrl} from '@/utils/asset-url'
import scriptGrayIconMod from '@/assets/img/icon/script_gray.svg'
import './prompt-script-file-header-styles'

const scriptGrayIcon = assetUrl(scriptGrayIconMod)

export interface PromptScriptFileHeaderProps {
    fileName: string
    iconType?: 'scene' | 'file-text'
    showReferenceButton?: boolean
    referenceDisplayMode?: 'button' | 'label'
    showGeneratePromptButton?: boolean
    generatePromptLoading?: boolean
    generatePromptExtra?: ReactNode
    sceneFileClickable?: boolean
    settingClickBlockedTooltip?: string
    theme?: 'panel' | 'modal-dark' | 'scene-modal'
    onClickFile?: () => void
    onImportReference?: () => void
    onGeneratePrompt?: () => void
}

export function PromptScriptFileHeader({
                                           fileName,
                                           iconType = 'file-text',
                                           showReferenceButton = true,
                                           referenceDisplayMode = 'button',
                                           showGeneratePromptButton = true,
                                           generatePromptLoading = false,
                                           generatePromptExtra = null,
                                           sceneFileClickable = true,
                                           settingClickBlockedTooltip = undefined,
                                           theme = 'panel',
                                           onClickFile,
                                           onImportReference,
                                           onGeneratePrompt
                                       }: PromptScriptFileHeaderProps) {
    const translate = useTranslation()
    const hasActions = showReferenceButton || showGeneratePromptButton

    function handleFileClick() {
        if (sceneFileClickable) {
            onClickFile?.()
        }
    }

    const fileInfoInner = (
        <>
            {iconType === 'scene' ? (
                <img src={scriptGrayIcon} className="file-icon file-icon--img" alt=""/>
            ) : (
                <FileTextOutlined className="file-icon"/>
            )}
            <span className="scene-file-name">{fileName}</span>
        </>
    )

    const generatePromptButton =
        showGeneratePromptButton && theme === 'scene-modal' ? (
            <Button
                className="generate-prompt-btn generate-prompt-btn--gradient"
                type="primary"
                loading={generatePromptLoading}
                disabled={generatePromptLoading}
                onClick={() => onGeneratePrompt?.()}
            >
                <span
                    className="text-gradient">{translate('components.steps.prompt.script.file.header.e35725a2')}</span>
            </Button>
        ) : showGeneratePromptButton && theme === 'modal-dark' ? (
            <Button
                className="generate-prompt-btn generate-prompt-btn--gradient"
                loading={generatePromptLoading}
                disabled={generatePromptLoading}
                onClick={() => onGeneratePrompt?.()}
            >
                <span
                    className="text-gradient">{translate('components.steps.prompt.script.file.header.e35725a2')}</span>
            </Button>
        ) : showGeneratePromptButton ? (
            <Button
                type="primary"
                className="generate-prompt-btn generate-prompt-btn--gradient"
                loading={generatePromptLoading}
                disabled={generatePromptLoading}
                onClick={() => onGeneratePrompt?.()}
            >
                <span
                    className="text-gradient">{translate('components.steps.prompt.script.file.header.e35725a2')}</span>
            </Button>
        ) : null

    return (
        <div
            className={[
                'prompt-script-file-header',
                !hasActions ? 'prompt-script-file-header--no-actions' : '',
                `prompt-script-file-header--${theme}`
            ]
                .filter(Boolean)
                .join(' ')}
        >
            {settingClickBlockedTooltip ? (
                <Tooltip title={settingClickBlockedTooltip}>
                    <div className="scene-file-info scene-file-info--blocked">{fileInfoInner}</div>
                </Tooltip>
            ) : (
                <div
                    className={`scene-file-info${sceneFileClickable ? ' scene-file-info--clickable' : ''}`}
                    onClick={handleFileClick}
                >
                    {fileInfoInner}
                </div>
            )}
            {hasActions ? (
                <div className="prompt-row-actions">
                    {showReferenceButton && referenceDisplayMode === 'label' ? (
                        <span className="ref-link-label">
              <PictureOutlined className="ref-link-label__icon"/>
                            {translate('components.steps.prompt.script.file.header.044b17cd')}</span>
                    ) : showReferenceButton ? (
                        <Button
                            type="text"
                            className="ref-link-btn"
                            onClick={() => onImportReference?.()}
                            icon={<PictureOutlined/>}
                        >
                            {translate('components.steps.prompt.script.file.header.044b17cd')}</Button>
                    ) : null}
                    {showGeneratePromptButton ? (
                        <div className="generate-prompt-with-quote">
                            {generatePromptExtra}
                            {generatePromptButton}
                        </div>
                    ) : null}
                </div>
            ) : null}
        </div>
    )
}

export default PromptScriptFileHeader
