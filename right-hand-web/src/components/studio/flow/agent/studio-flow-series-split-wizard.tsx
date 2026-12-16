'use client'

import {useLocale, useTranslation} from '@/locales'
import {useRef, useState} from 'react'
import {Alert, Button, Input, message, Modal} from 'antd'
import {CloudUploadOutlined} from '@ant-design/icons'
import type {ScriptSplitPreviewVO} from '@/types/business-api'
import {useCreationStore} from '@/stores/canvas/creation'
import {useScriptLimits} from '@/hooks/use-script-limits'
import {plainPureTextCharCount} from '@/utils/html-plain'
import {userScriptSplitConfirm, userScriptSplitPreview} from '@/utils/business-api'
import {defaultScriptEpisodeKeyword} from '@/utils/business/script'
import {assertScriptPlainTextFile, validateScriptUploadFile} from '@/utils/script-file-upload'

const MAX_SCRIPT_BYTES = 10 * 1024 * 1024

export function StudioFlowSeriesSplitWizard({
    open,
    projectId,
    onOpenChange,
    onCompleted,
    markFlowEntered = true
}: {
    open: boolean
    projectId: number
    onOpenChange: (open: boolean) => void
    onCompleted?: () => void
    markFlowEntered?: boolean
}) {
    const translate = useTranslation()
    const locale = useLocale()
    const limits = useScriptLimits(open)
    const busy = useRef(false)
    const [validationError, setValidationError] = useState('')
    const fileInputRef = useRef<HTMLInputElement | null>(null)
    const [pendingFile, setPendingFile] = useState<File | null>(null)
    const [episodeKeyword, setEpisodeKeyword] = useState(defaultScriptEpisodeKeyword())
    const [scriptText, setScriptText] = useState('')
    const [previewData, setPreviewData] = useState<ScriptSplitPreviewVO | null>(null)
    const [parsing, setParsing] = useState(false)
    const [confirming, setConfirming] = useState(false)

    const reset = () => {
        setValidationError('')
        setPendingFile(null)
        setEpisodeKeyword(defaultScriptEpisodeKeyword())
        setScriptText('')
        setPreviewData(null)
        setParsing(false)
        setConfirming(false)
    }

    const assignFile = (file: File | undefined) => {
        if (!file) return
        const formatError = validateScriptUploadFile(file)
        if (formatError) {
            message.warning(formatError)
            return
        }
        if (file.size > MAX_SCRIPT_BYTES) {
            message.warning(translate('components.studio.flow.agent.studio.flow.series.split.wizard.61bfcca3'))
            return
        }
        setValidationError('')
        setPendingFile(file)
        setPreviewData(null)
        setScriptText('')
    }

    const onPreviewSplit = async () => {
        const file = pendingFile
        if (!file || !limits || busy.current) return
        busy.current = true
        setValidationError('')
        setParsing(true)
        try {
            await assertScriptPlainTextFile(file)
            const bytes = await file.arrayBuffer()
            let text: string
            try {
                text = new TextDecoder('utf-8', {fatal: true}).decode(bytes)
            } catch {
                setValidationError(translate('components.studio.flow.agent.studio.flow.series.split.wizard.556b3734'))
                return
            }
            if (!text.trim()) {
                message.error(translate('components.studio.flow.agent.studio.flow.series.split.wizard.5569a7e8'))
                return
            }
            if (plainPureTextCharCount(text.replace(/<\/?br\s*\/?>/gi, '')) > limits.seriesMaxChars) {
                setValidationError(
                    translate('components.studio.flow.agent.studio.flow.series.split.wizard.37c91b74', {
                        p0: new Intl.NumberFormat(locale).format(limits.seriesMaxChars)
                    })
                )
                return
            }
            const keyword = episodeKeyword.trim() || defaultScriptEpisodeKeyword()
            const preview = await userScriptSplitPreview({
                projectId,
                scriptText: text,
                episodeKeyword: keyword
            })
            if (!preview.totalEpisodes || !preview.items.length) {
                message.error(translate('components.studio.flow.agent.studio.flow.series.split.wizard.64358c59'))
                return
            }
            const oversized = preview.items.find((item) => (item.charCount ?? 0) > limits.episodeMaxChars)
            if (oversized) {
                setValidationError(
                    translate('components.studio.flow.agent.studio.flow.series.split.wizard.2f3f1696', {
                        p0: oversized.episodeNo
                    })
                )
                return
            }
            setScriptText(text)
            setEpisodeKeyword(String(preview.episodeKeyword || keyword))
            setPreviewData(preview)
        } catch (error) {
            setValidationError(
                (
                    error as {
                        msg?: string
                        message?: string
                    }
                )?.msg ||
                    (error as Error)?.message ||
                    translate('components.studio.flow.agent.studio.flow.series.split.wizard.192aeb74')
            )
        } finally {
            busy.current = false
            setParsing(false)
        }
    }

    const onConfirmSplit = async () => {
        if (!previewData || busy.current) return
        const text = scriptText
        if (!text.trim()) {
            message.error(translate('components.studio.flow.agent.studio.flow.series.split.wizard.ce97be9e'))
            return
        }
        busy.current = true
        setValidationError('')
        setConfirming(true)
        try {
            const keyword = episodeKeyword.trim() || defaultScriptEpisodeKeyword()
            const result = await userScriptSplitConfirm({
                projectId,
                scriptText: text,
                episodeKeyword: keyword,
                firstEpisodeNo: previewData.firstEpisodeNo
            })
            if (markFlowEntered) useCreationStore.getState().setSeriesFlowEnteredStoryScript(true)
            message.success(
                translate('components.studio.flow.agent.studio.flow.series.split.wizard.717c3c29', {
                    p0: result.totalEpisodes
                })
            )
            onOpenChange(false)
            reset()
            onCompleted?.()
        } catch (error) {
            setValidationError(
                (
                    error as {
                        msg?: string
                        message?: string
                    }
                )?.msg ||
                    (error as Error)?.message ||
                    translate('components.studio.flow.agent.studio.flow.series.split.wizard.0c11840a')
            )
        } finally {
            busy.current = false
            setConfirming(false)
        }
    }

    return (
        <Modal
            open={open}
            title={translate('components.studio.flow.agent.studio.flow.series.split.wizard.ec78ebec')}
            className="create-flow-modal"
            okText={
                previewData
                    ? translate('components.studio.flow.agent.studio.flow.series.split.wizard.147013de')
                    : translate('components.studio.flow.agent.studio.flow.series.split.wizard.589cc0b0')
            }
            cancelText={translate('components.studio.flow.agent.studio.flow.series.split.wizard.000894d0')}
            confirmLoading={previewData ? confirming : parsing}
            okButtonProps={{disabled: !pendingFile || !limits}}
            cancelButtonProps={{disabled: parsing || confirming}}
            onCancel={() => {
                if (busy.current) return
                onOpenChange(false)
                reset()
            }}
            onOk={() => void (previewData ? onConfirmSplit() : onPreviewSplit())}
        >
            <div className="studio-flow-series-split">
                <p>{translate('components.studio.flow.agent.studio.flow.series.split.wizard.e26628ce')}</p>
                <p>
                    {limits
                        ? translate('components.studio.flow.agent.studio.flow.series.split.wizard.13869f57', {
                              p0: new Intl.NumberFormat(locale).format(limits.seriesMaxChars),
                              p1: new Intl.NumberFormat(locale).format(limits.episodeMaxChars)
                          })
                        : translate('components.studio.flow.agent.studio.flow.series.split.wizard.d097366e')}
                </p>
                <input
                    ref={fileInputRef}
                    type="file"
                    accept=".txt,text/plain"
                    hidden
                    onChange={(event) => {
                        assignFile(event.target.files?.[0])
                        event.target.value = ''
                    }}
                />
                <Button
                    disabled={parsing || confirming}
                    icon={<CloudUploadOutlined />}
                    onClick={() => fileInputRef.current?.click()}
                >
                    {pendingFile
                        ? pendingFile.name
                        : translate('components.studio.flow.agent.studio.flow.series.split.wizard.e940b8b1')}
                </Button>
                <label className="studio-flow-series-split__field">
                    <span>{translate('components.studio.flow.agent.studio.flow.series.split.wizard.d5c6f590')}</span>
                    <Input
                        value={episodeKeyword}
                        placeholder={translate('components.studio.flow.agent.studio.flow.series.split.wizard.7152a790')}
                        disabled={parsing || confirming}
                        onChange={(event) => {
                            setEpisodeKeyword(event.target.value)
                            setPreviewData(null)
                            setValidationError('')
                        }}
                    />
                </label>
                {validationError ? <Alert type="error" showIcon title={validationError} /> : null}
                {previewData ? (
                    <ul className="studio-flow-series-split__preview" style={{maxHeight: '38vh', overflowY: 'auto'}}>
                        {previewData.items.map((item) => (
                            <li key={item.episodeNo}>
                                <strong>
                                    {translate(
                                        'components.studio.flow.agent.studio.flow.series.split.wizard.4adb6daf',
                                        {p0: item.episodeNo ?? ''}
                                    )}
                                </strong>
                                <span>
                                    {translate(
                                        'components.studio.flow.agent.studio.flow.series.split.wizard.04f51e05',
                                        {
                                            p0:
                                                (item.title ||
                                                    translate(
                                                        'components.studio.flow.agent.studio.flow.series.split.wizard.e62776b1'
                                                    )) ??
                                                '',
                                            p1: item.charCount ?? 0
                                        }
                                    )}
                                </span>
                                {item.description ? <p>{item.description}</p> : null}
                            </li>
                        ))}
                    </ul>
                ) : null}
            </div>
        </Modal>
    )
}
