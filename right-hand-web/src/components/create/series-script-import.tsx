'use client'

import {translate as translateGlobal, useLocale, useTranslation} from '@/locales'
import type {ChangeEvent, DragEvent as ReactDragEvent} from 'react'
import {useEffect, useRef, useState} from 'react'
import {message} from 'antd'
import {
    ApartmentOutlined,
    CloseOutlined,
    CloudUploadOutlined,
    FileTextOutlined,
    LoadingOutlined
} from '@ant-design/icons'
import {useScriptLimits} from '@/hooks/use-script-limits'
import {plainPureTextCharCount} from '@/utils/html-plain'
import {useCreationStore} from '@/stores/canvas/creation'
import {creationStepAdvance, userScriptSplitConfirm, userScriptSplitPreview} from '@/utils/business-api'
import {defaultScriptEpisodeKeyword} from '@/utils/business/script'
import type {ScriptSplitConfirmVO, ScriptSplitPreviewVO} from '@/types/business-api'
import {assertScriptPlainTextFile, validateScriptUploadFile} from '@/utils/script-file-upload'
import {noDataIconUrl as emptyImageIconRaw} from '@/utils/empty-image-icon'
import {fetchUserProjectDetailOnce} from '@/utils/user-project-detail-once'
import {assetUrl} from '@/utils/asset-url'
import './series-script-import-styles'

const emptyImageIconUrl = assetUrl(emptyImageIconRaw)

const MAX_SCRIPT_BYTES = 10 * 1024 * 1024

function formatFileSize(bytes: number): string {
    if (bytes < 1024) return `${bytes}B`
    const kb = bytes / 1024
    if (kb < 1024) return `${kb >= 10 ? kb.toFixed(0) : kb.toFixed(2)}KB`
    const mb = kb / 1024
    return `${mb.toFixed(2)}MB`
}

async function readFileAsText(file: File): Promise<string> {
    const bytes = await file.arrayBuffer()
    try {
        return new TextDecoder('utf-8', {fatal: true}).decode(bytes)
    } catch {
        throw new Error(translateGlobal('components.create.series.script.import.556b3734'))
    }
}

interface SeriesScriptImportProps {
    projectId: number
    onImported: (result: ScriptSplitConfirmVO) => void
    onSkip?: () => void
    onBusyChange?: (busy: boolean) => void
}

export function SeriesScriptImport({projectId, onImported, onSkip, onBusyChange}: SeriesScriptImportProps) {
    const translate = useTranslation()
    const locale = useLocale()
    const operationRef = useRef(0)
    const busyRef = useRef(false)
    const mountedRef = useRef(false)
    useEffect(() => {
        mountedRef.current = true
        return () => {
            mountedRef.current = false
            operationRef.current += 1
            busyRef.current = false
        }
    }, [])

    const limits = useScriptLimits()
    const fileInputRef = useRef<HTMLInputElement | null>(null)
    const [pendingFile, setPendingFile] = useState<File | null>(null)
    const [displayFileName, setDisplayFileName] = useState('')
    const [isDragging, setIsDragging] = useState(false)
    const [parsing, setParsing] = useState(false)
    const [confirming, setConfirming] = useState(false)
    const [episodeKeyword, setEpisodeKeyword] = useState('')
    const [scriptText, setScriptText] = useState('')
    const [previewData, setPreviewData] = useState<ScriptSplitPreviewVO | null>(null)
    const dragDepthRef = useRef(0)

    useEffect(() => {
        onBusyChange?.(parsing || confirming)
        return () => onBusyChange?.(false)
    }, [parsing, confirming, onBusyChange])

    const hasFile = !!pendingFile

    const fileSizeLabel = pendingFile ? formatFileSize(pendingFile.size) : ''

    function openPicker() {
        fileInputRef.current?.click()
    }

    function assignFile(file: File | undefined) {
        if (!file || !limits || busyRef.current) return
        const formatError = validateScriptUploadFile(file)
        if (formatError) {
            message.warning(formatError)
            return
        }
        if (file.size > MAX_SCRIPT_BYTES) {
            message.warning(translate('components.create.series.script.import.61bfcca3'))
            return
        }
        setPendingFile(file)
        setDisplayFileName(file.name)
        setPreviewData(null)
        setScriptText('')
    }

    function removeFile() {
        if (busyRef.current) return
        setPendingFile(null)
        setDisplayFileName('')
        setPreviewData(null)
        setScriptText('')
    }

    function backToFile() {
        if (busyRef.current) return
        setPreviewData(null)
        setScriptText('')
    }

    function onFileChange(e: ChangeEvent<HTMLInputElement>) {
        const input = e.target
        assignFile(input.files?.[0])
        input.value = ''
    }

    function onDragEnter(e: ReactDragEvent<HTMLDivElement>) {
        e.preventDefault()
        if (hasFile || previewData) return
        dragDepthRef.current += 1
        setIsDragging(true)
    }

    function onDragOver(e: ReactDragEvent<HTMLDivElement>) {
        e.preventDefault()
        if (hasFile || previewData) return
        setIsDragging(true)
    }

    function onDragLeave(e: ReactDragEvent<HTMLDivElement>) {
        e.preventDefault()
        dragDepthRef.current = Math.max(0, dragDepthRef.current - 1)
        if (dragDepthRef.current === 0) setIsDragging(false)
    }

    function onDrop(e: ReactDragEvent<HTMLDivElement>) {
        e.preventDefault()
        dragDepthRef.current = 0
        setIsDragging(false)
        if (hasFile || previewData) return
        assignFile(e.dataTransfer?.files?.[0])
    }

    async function onPreviewSplit() {
        const file = pendingFile
        if (!file || busyRef.current) return
        if (!limits) {
            message.warning(translate('components.create.series.script.import.c2877391'))
            return
        }
        busyRef.current = true
        const operation = ++operationRef.current
        const isCurrent = () => mountedRef.current && operationRef.current === operation
        const keyword = episodeKeyword.trim() || defaultScriptEpisodeKeyword()
        setParsing(true)
        try {
            const formatError = validateScriptUploadFile(file)
            if (formatError) {
                message.warning(formatError)
                return
            }
            try {
                await assertScriptPlainTextFile(file)
            } catch (e: unknown) {
                const err = e as {message?: string}
                if (isCurrent())
                    message.error(err?.message || translate('components.create.series.script.import.2dc1aa8f'))
                return
            }

            if (!isCurrent()) return
            const detail = await fetchUserProjectDetailOnce(projectId)
            if (!isCurrent()) return
            if (detail.projectType !== 'series') {
                message.warning(translate('components.create.series.script.import.75d3b313'))
                return
            }

            const text = await readFileAsText(file)
            if (!isCurrent()) return
            if (!text.trim()) {
                message.error(translate('components.create.series.script.import.5569a7e8'))
                return
            }

            if (plainPureTextCharCount(text.replace(/<\/?br\s*\/?>/gi, '')) > limits.seriesMaxChars) {
                message.error(
                    translate('components.create.series.script.import.series_limit_exceeded', {
                        p0: new Intl.NumberFormat(locale).format(limits.seriesMaxChars)
                    })
                )
                return
            }
            const preview = await userScriptSplitPreview({
                projectId,
                scriptText: text,
                episodeKeyword: keyword
            })
            if (!isCurrent()) return
            if (!preview.totalEpisodes || !preview.items.length) {
                message.error(translate('components.create.series.script.import.64358c59'))
                return
            }

            const oversized = preview.items.find((item) => (item.charCount ?? 0) > limits.episodeMaxChars)
            if (oversized) {
                message.error(
                    translate('components.create.series.script.import.episode_limit_exceeded', {
                        p0: oversized.episodeNo
                    })
                )
                return
            }
            setScriptText(text)
            setEpisodeKeyword(keyword)
            setPreviewData(preview)
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            if (isCurrent())
                message.error(err?.msg || err?.message || translate('components.create.series.script.import.192aeb74'))
        } finally {
            if (isCurrent()) {
                busyRef.current = false
                setParsing(false)
            }
        }
    }

    async function onConfirmSplit() {
        if (!previewData || busyRef.current) return
        const text = scriptText
        if (!text.trim()) {
            message.error(translate('components.create.series.script.import.ce97be9e'))
            return
        }

        busyRef.current = true
        const operation = ++operationRef.current
        const isCurrent = () => mountedRef.current && operationRef.current === operation
        setConfirming(true)
        try {
            const keyword = episodeKeyword.trim() || defaultScriptEpisodeKeyword()
            const result = await userScriptSplitConfirm({
                projectId,
                scriptText: text,
                episodeKeyword: keyword,
                firstEpisodeNo: previewData.firstEpisodeNo
            })

            if (!isCurrent()) return
            setPreviewData(null)
            setPendingFile(null)
            setScriptText('')
            const first = result.episodes?.[0]
            const firstEpisodeId = Number(first?.episodeId)
            if (
                useCreationStore.getState().currentProjectId === projectId &&
                Number.isFinite(firstEpisodeId) &&
                firstEpisodeId > 0
            ) {
                useCreationStore.getState().setCurrentProjectContext({projectId, episodeId: firstEpisodeId})
            }

            try {
                await creationStepAdvance({
                    projectId,
                    episodeId: Number.isFinite(firstEpisodeId) && firstEpisodeId > 0 ? firstEpisodeId : undefined,
                    completedStep: 2
                })
            } catch {}

            if (!isCurrent()) return
            useCreationStore.getState().setSeriesFlowEnteredStoryScript(true)
            message.success(
                translate('components.create.series.script.import.184c58ed', {p0: result.totalEpisodes ?? ''})
            )
            onImported(result)
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            if (isCurrent())
                message.error(err?.msg || err?.message || translate('components.create.series.script.import.35448cae'))
        } finally {
            if (isCurrent()) {
                busyRef.current = false
                setConfirming(false)
            }
        }
    }

    return (
        <div
            className={`series-script-upload${isDragging && !hasFile && !previewData ? ' is-dragging' : ''}`}
            onDragEnter={onDragEnter}
            onDragOver={onDragOver}
            onDragLeave={onDragLeave}
            onDrop={onDrop}
        >
            {!hasFile && !previewData ? (
                <div className="series-script-upload__panel" data-onboarding="series-upload-area">
                    <div className="series-script-upload__icon" aria-hidden="true">
                        <img src={emptyImageIconUrl} alt="" className="empty-image-icon empty-image-icon--xl" />
                    </div>
                    <p className="series-script-upload__hint">
                        {limits
                            ? translate('components.create.series.script.import.limits_hint', {
                                  p0: new Intl.NumberFormat(locale).format(limits.seriesMaxChars),
                                  p1: new Intl.NumberFormat(locale).format(limits.episodeMaxChars)
                              })
                            : translate('components.create.series.script.import.2d3b90d2')}
                    </p>
                    <input
                        ref={fileInputRef}
                        type="file"
                        className="series-script-upload__input"
                        accept=".txt,text/plain"
                        onChange={onFileChange}
                    />
                    <button
                        type="button"
                        className="series-script-upload__btn"
                        disabled={confirming}
                        onClick={openPicker}
                    >
                        <CloudUploadOutlined className="series-script-upload__btn-ico" />
                        <span className="series-script-upload__btn-text">
                            {confirming
                                ? translate('components.create.series.script.import.e88b8409')
                                : translate('components.create.series.script.import.9a35a98d')}
                        </span>
                    </button>
                    {onSkip ? (
                        <button
                            type="button"
                            className="series-script-upload__skip"
                            disabled={confirming}
                            onClick={onSkip}
                        >
                            {translate('components.create.series.script.import.98d9898e')}
                        </button>
                    ) : null}
                </div>
            ) : !previewData ? (
                <div className="series-script-upload__done">
                    <header className="series-script-upload__intro">
                        <span className="series-script-upload__step">
                            {translate('components.create.series.script.import.90d7fa0f')}
                        </span>
                        <h2>{translate('components.create.series.script.import.95f28725')}</h2>
                        <p>{translate('components.create.series.script.import.72af0015')}</p>
                    </header>
                    <div className="series-script-upload__file-card">
                        <div className="series-script-upload__word-badge" aria-hidden="true">
                            <FileTextOutlined />
                        </div>
                        <div className="series-script-upload__file-info">
                            <div className="series-script-upload__file-name">{displayFileName}</div>
                            <div className="series-script-upload__file-meta">TXT · {fileSizeLabel}</div>
                        </div>
                        <button
                            type="button"
                            className="series-script-upload__close"
                            aria-label={translate('components.create.series.script.import.26a28332')}
                            disabled={parsing || confirming}
                            onClick={removeFile}
                        >
                            <CloseOutlined />
                        </button>
                    </div>

                    <label className="series-script-upload__keyword">
                        <span className="series-script-upload__keyword-label">
                            {translate('components.create.series.script.import.4a458493')}
                        </span>
                        <input
                            disabled={parsing || confirming}
                            value={episodeKeyword}
                            onChange={(e) => setEpisodeKeyword(e.target.value)}
                            type="text"
                            className="series-script-upload__keyword-input"
                            placeholder={translate('components.create.series.script.import.8178c815')}
                            aria-describedby="series-script-keyword-hint"
                            maxLength={50}
                        />
                        <span id="series-script-keyword-hint" className="series-script-upload__guide">
                            {translate('components.create.series.script.import.1c485a73')}
                        </span>
                    </label>

                    <button
                        type="button"
                        className="series-script-upload__parse"
                        data-onboarding="series-parse-result"
                        disabled={parsing || confirming}
                        onClick={() => void onPreviewSplit()}
                    >
                        {parsing ? (
                            <LoadingOutlined spin aria-hidden="true" />
                        ) : (
                            <ApartmentOutlined aria-hidden="true" />
                        )}
                        {parsing ? (
                            <span className="series-script-upload__parse-loading">
                                {translate('components.create.series.script.import.6592398c')}
                            </span>
                        ) : (
                            <span>{translate('components.create.series.script.import.5be86bb2')}</span>
                        )}
                    </button>
                </div>
            ) : (
                <div className="series-script-upload__preview">
                    <div className="series-script-upload__preview-head">
                        <span className="series-script-upload__step">
                            {translate('components.create.series.script.import.0cbbc807')}
                        </span>
                        <h2 className="series-script-upload__preview-title">
                            {translate('components.create.series.script.import.caff6075')}
                        </h2>
                        <p className="series-script-upload__preview-meta">
                            {translate('components.create.series.script.import.567eb1a0', {
                                p0: previewData.totalEpisodes ?? ''
                            })}
                            {previewData.totalCharCount != null ? (
                                <>
                                    {' '}
                                    {translate('components.create.series.script.import.6c254638', {
                                        p0: previewData.totalCharCount ?? ''
                                    })}
                                </>
                            ) : null}
                            {previewData.episodeKeyword ? (
                                <>
                                    {' '}
                                    {translate('components.create.series.script.import.d4466b2a', {
                                        p0: previewData.episodeKeyword ?? ''
                                    })}
                                </>
                            ) : null}
                        </p>
                    </div>

                    <ul className="series-script-upload__preview-list">
                        {previewData.items.map((item) => (
                            <li key={item.episodeNo} className="series-script-upload__preview-item">
                                <div className="series-script-upload__preview-item-title">
                                    {translate('components.create.series.script.import.145b09e2', {
                                        p0: item.episodeNo ?? '',
                                        p1: item.title ?? ''
                                    })}
                                </div>
                                <div className="series-script-upload__preview-item-desc">
                                    {item.description || translate('components.create.series.script.import.d85f0c79')}
                                    {item.charCount != null ? (
                                        <span>
                                            {translate('components.create.series.script.import.22ee3481', {
                                                p0: item.charCount ?? ''
                                            })}
                                        </span>
                                    ) : null}
                                </div>
                            </li>
                        ))}
                    </ul>

                    <div className="series-script-upload__preview-actions">
                        <button
                            type="button"
                            className="series-script-upload__preview-back"
                            disabled={confirming}
                            onClick={backToFile}
                        >
                            {translate('components.create.series.script.import.d687b754')}
                        </button>
                        <button
                            type="button"
                            className="series-script-upload__parse"
                            disabled={confirming}
                            onClick={() => void onConfirmSplit()}
                        >
                            {confirming ? (
                                <span className="series-script-upload__parse-loading">
                                    {translate('components.create.series.script.import.9f0cff5f')}
                                </span>
                            ) : (
                                <span>{translate('components.create.series.script.import.542659bb')}</span>
                            )}
                        </button>
                    </div>
                </div>
            )}
        </div>
    )
}
