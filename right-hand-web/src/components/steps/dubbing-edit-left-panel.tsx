'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {forwardRef, useEffect, useId, useImperativeHandle, useRef, useState} from 'react'
import type {UploadFile, UploadProps} from 'antd'
import {Button, message, Upload} from 'antd'
import {
    CaretRightOutlined,
    DeleteOutlined,
    DownOutlined,
    InboxOutlined,
    RightOutlined,
    UpOutlined,
    UserOutlined
} from '@ant-design/icons'
import RichTextEditor from '@/components/share/editor/rich-text-editor'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import type {BillingQuoteRequest} from '@/types/business-api'
import {htmlPlainTextLength, isHtmlContentEmpty} from '@/utils/html-plain'
import {userReferenceAudioUploadFile} from '@/utils/business/voice'
import {isLegacyNoVoiceName} from '@/utils/steps/legacy-zh'
import './dubbing-edit-left-panel-styles'

export interface DubbingEditLeftPanelProps {
    dialogue: string
    emotion: string
    emotionOptions?: string[]
    lipSync: boolean
    voiceName: string
    voiceAvatarUrl?: string
    ttsPreviewLoading?: boolean
    ttsPreviewPlaying?: boolean
    ttsPreviewDurationSec?: number | null
    billingRequest?: BillingQuoteRequest | null
    storyboardId?: number
    projectId: number
    episodeId: number
    onDialogueChange: (v: string) => void
    onEmotionChange: (v: string) => void
    onLipSyncChange: (v: boolean) => void
    onVoiceNameChange: (v: string) => void
    onPreviewListen: () => void
    onPickVoice: () => void
    onStartDubbing: (payload: {mode: 'tts' | 'upload'; localFile: File | null; referenceAudioId?: number}) => void
}

export interface DubbingEditLeftPanelHandle {
    readonly leftTab: 'tts' | 'upload'
    getLocalAudioFile: () => File | null
}

const EMOTION_GRID_COLS = 3
const EMOTION_COLLAPSED_ROWS = 4
const EMOTION_COLLAPSED_COUNT = EMOTION_GRID_COLS * EMOTION_COLLAPSED_ROWS

function clamp(value: number, min: number, max: number) {
    return Math.min(Math.max(value, min), max)
}

function formatPreviewDuration(sec: number) {
    if (!Number.isFinite(sec) || sec <= 0) return '—'
    return translateGlobal('components.steps.dubbing.edit.left.panel.276bfdc0', {p0: sec.toFixed(1) ?? ''})
}

export const DubbingEditLeftPanel = forwardRef<DubbingEditLeftPanelHandle, DubbingEditLeftPanelProps>(
    function DubbingEditLeftPanel(
        {
            dialogue,
            emotion,
            emotionOptions = [],
            lipSync,
            voiceName,
            voiceAvatarUrl,
            ttsPreviewLoading = false,
            ttsPreviewPlaying = false,
            ttsPreviewDurationSec = null,
            billingRequest = null,
            storyboardId,
            projectId,
            episodeId,
            onDialogueChange,
            onEmotionChange,
            onLipSyncChange,
            onPreviewListen,
            onPickVoice,
            onStartDubbing
        },
        ref
    ) {
        const translate = useTranslation()
        const lipSyncLabelId = useId()
        const EMOTIONS = emotionOptions?.length
            ? emotionOptions
            : [
                  translate('components.steps.dubbing.edit.left.panel.a18f2e95'),
                  translate('components.steps.dubbing.edit.left.panel.f4bb1657'),
                  translate('components.steps.dubbing.edit.left.panel.13fbd660'),
                  translate('components.steps.dubbing.edit.left.panel.99843890'),
                  translate('components.steps.dubbing.edit.left.panel.98131397')
              ]

        const [emotionExpanded, setEmotionExpanded] = useState(false)
        const defaultEmotion = translate('components.steps.dubbing.edit.left.panel.a18f2e95')
        const [emotionModel, setEmotionModel] = useState(emotion || defaultEmotion)

        const emotionOverflowCount = Math.max(0, EMOTIONS.length - EMOTION_COLLAPSED_COUNT)

        const visibleEmotions = (() => {
            const all = EMOTIONS
            if (emotionExpanded || all.length <= EMOTION_COLLAPSED_COUNT) return all
            const head = all.slice(0, EMOTION_COLLAPSED_COUNT)
            const selected = String(emotionModel || '').trim()
            if (!selected || head.includes(selected)) return head
            const next = head.slice(0, EMOTION_COLLAPSED_COUNT - 1)
            next.push(selected)
            return next
        })()

        const [leftTab, setLeftTab] = useState<'tts' | 'upload'>('tts')
        const leftTabRef = useRef(leftTab)
        leftTabRef.current = leftTab
        const [uploadFileList, setUploadFileList] = useState<UploadFile[]>([])
        const localAudioFileRef = useRef<File | null>(null)
        const [localFile, setLocalFile] = useState<File | null>(null)
        const [localAudioUrl, setLocalAudioUrl] = useState('')
        const [referenceAudioId, setReferenceAudioId] = useState<number>()
        const [uploading, setUploading] = useState(false)
        const [uploadError, setUploadError] = useState('')
        const uploadFlight = useRef<Promise<void> | null>(null)
        const mounted = useRef(false)
        useEffect(() => {
            mounted.current = true
            return () => {
                mounted.current = false
            }
        }, [])
        useEffect(() => {
            if (!localFile) {
                setLocalAudioUrl('')
                return
            }
            const url = URL.createObjectURL(localFile)
            setLocalAudioUrl(url)
            return () => URL.revokeObjectURL(url)
        }, [localFile])

        const [dialogueModel, setDialogueModel] = useState(dialogue)
        const dialoguePlainLen = htmlPlainTextLength(dialogueModel)
        const [lipSyncModel, setLipSyncModel] = useState(lipSync)
        const [voiceNameModel, setVoiceNameModel] = useState(voiceName)
        const voiceNameModelRef = useRef(voiceNameModel)
        voiceNameModelRef.current = voiceNameModel
        const dialogueModelRef = useRef(dialogueModel)
        dialogueModelRef.current = dialogueModel
        const [viewportHeight, setViewportHeight] = useState(1080)
        const usingRecording = leftTab === 'upload'
        const needsRecordingQuote = usingRecording && lipSyncModel
        const request: BillingQuoteRequest | null = usingRecording
            ? needsRecordingQuote && storyboardId && referenceAudioId
                ? {quoteType: 'STORYBOARD_LIP_SYNC', payload: {storyboardId, referenceAudioId}}
                : null
            : billingRequest
        const dubbingQuote = useBillingQuote(request)
        const billingError = usingRecording ? uploadError || dubbingQuote.error : dubbingQuote.error
        const estimatePending = uploading || dubbingQuote.loading
        const quoteRequired = !usingRecording || lipSyncModel
        const quoteReady = Boolean(request && dubbingQuote.quote && !estimatePending && !billingError)

        const dubbingEditorHeight = (() => {
            const vp = clamp(viewportHeight, 768, 1400)
            const ratio = (vp - 768) / (1400 - 768)
            const height = Math.round(96 + ratio * (190 - 96))
            return `${height}px`
        })()

        useEffect(() => {
            if (typeof window === 'undefined') return
            const updateViewportHeight = () => {
                setViewportHeight(window.innerHeight)
            }
            updateViewportHeight()
            window.addEventListener('resize', updateViewportHeight)
            return () => {
                window.removeEventListener('resize', updateViewportHeight)
            }
        }, [])

        useEffect(() => {
            setDialogueModel(dialogue)
        }, [dialogue])
        useEffect(() => {
            setEmotionModel(emotion || defaultEmotion)
        }, [defaultEmotion, emotion])
        useEffect(() => {
            setLipSyncModel(!!lipSync)
        }, [lipSync])
        useEffect(() => {
            setVoiceNameModel(voiceName || '')
        }, [voiceName])

        function updateDialogueModel(v: string) {
            setDialogueModel(v)
            onDialogueChange(v)
        }

        function updateEmotionModel(v: string) {
            setEmotionModel(v)
            onEmotionChange(v)
        }

        function updateLipSyncModel(v: boolean) {
            setLipSyncModel(v)
            onLipSyncChange(v)
        }

        function selectRecording(file: File | null) {
            localAudioFileRef.current = file
            uploadFlight.current = null
            setLocalFile(file)
            setReferenceAudioId(undefined)
            setUploadError('')
            setUploading(false)
        }

        const beforeUploadAudio: UploadProps['beforeUpload'] = (file) => {
            selectRecording(file)
            return false
        }

        useEffect(() => {
            if (!needsRecordingQuote || !localFile || referenceAudioId || uploadError || uploadFlight.current) return
            const file = localFile
            const isCurrent = () => mounted.current && localAudioFileRef.current === file
            const register = async () => {
                setUploading(true)
                try {
                    const recording = await userReferenceAudioUploadFile(file, projectId, episodeId)
                    if (isCurrent()) setReferenceAudioId(recording.id)
                } catch (e) {
                    const error = e as {msg?: string; message?: string}
                    if (isCurrent())
                        setUploadError(
                            error.msg || error.message || translate('components.steps.dubbing.edit.left.panel.be018739')
                        )
                } finally {
                    if (isCurrent()) {
                        uploadFlight.current = null
                        setUploading(false)
                    }
                }
            }
            uploadFlight.current = register()
        }, [episodeId, localFile, needsRecordingQuote, projectId, referenceAudioId, translate, uploadError])

        function onRemoveUpload() {
            selectRecording(null)
        }

        function onStartDubbingClick() {
            if (leftTabRef.current === 'upload') {
                if (!localAudioFileRef.current) {
                    message.warning(translate('components.steps.dubbing.edit.left.panel.762b3296'))
                    return
                }
                onStartDubbing({
                    mode: 'upload',
                    localFile: localAudioFileRef.current,
                    ...(lipSyncModel ? {referenceAudioId} : {})
                })
                return
            }
            if (isHtmlContentEmpty(dialogueModelRef.current)) {
                message.warning(translate('components.steps.dubbing.edit.left.panel.081e9a04'))
                return
            }
            const vn = (voiceNameModelRef.current || '').trim()
            if (!vn || isLegacyNoVoiceName(vn)) {
                message.warning(translate('components.steps.dubbing.edit.left.panel.d93f87fd'))
                return
            }
            onStartDubbing({mode: 'tts', localFile: null})
        }

        useImperativeHandle(ref, () => ({
            get leftTab() {
                return leftTabRef.current
            },
            getLocalAudioFile: () => localAudioFileRef.current
        }))

        return (
            <div className="dubbing-edit-left">
                <div className="config-tabs config-tabs--two">
                    <button
                        type="button"
                        className={`config-tab${leftTab === 'tts' ? ' active' : ''}`}
                        onClick={() => setLeftTab('tts')}
                    >
                        {translate('components.steps.dubbing.edit.left.panel.633a6b37')}
                    </button>
                    <button
                        type="button"
                        className={`config-tab${leftTab === 'upload' ? ' active' : ''}`}
                        onClick={() => setLeftTab('upload')}
                    >
                        {translate('components.steps.dubbing.edit.left.panel.69c6bbb7')}
                    </button>
                </div>

                <div className="dubbing-edit-scroll">
                    {leftTab === 'tts' ? (
                        <div className="dubbing-left-tts">
                            <RichTextEditor
                                value={dialogueModel}
                                onChange={updateDialogueModel}
                                minHeight={dubbingEditorHeight}
                                maxHeight={dubbingEditorHeight}
                                maxLength={50}
                                placeholder={translate('components.steps.dubbing.edit.left.panel.de227ff2')}
                                className="dubbing-dialogue-input"
                            />
                            <div className="dubbing-tts-actions">
                                <Button
                                    type="link"
                                    className={`dubbing-preview-btn${ttsPreviewPlaying ? ' is-playing' : ''}`}
                                    loading={ttsPreviewLoading}
                                    disabled={ttsPreviewLoading}
                                    onClick={() => onPreviewListen()}
                                >
                                    <span className="dubbing-preview-btn__inner">
                                        {ttsPreviewPlaying && !ttsPreviewLoading ? (
                                            <span className="voice-preview-eq" aria-hidden="true">
                                                <span className="voice-preview-eq-bar voice-preview-eq-bar-1" />
                                                <span className="voice-preview-eq-bar voice-preview-eq-bar-2" />
                                                <span className="voice-preview-eq-bar voice-preview-eq-bar-3" />
                                            </span>
                                        ) : !ttsPreviewLoading ? (
                                            <CaretRightOutlined />
                                        ) : null}
                                        <span>
                                            {ttsPreviewLoading
                                                ? translate('components.steps.dubbing.edit.left.panel.fc82352f')
                                                : ttsPreviewPlaying
                                                  ? translate('components.steps.dubbing.edit.left.panel.21b63f05')
                                                  : translate('components.steps.dubbing.edit.left.panel.247eebf1')}
                                        </span>
                                    </span>
                                </Button>
                                <span className="dubbing-tts-hint">
                                    {translate('components.steps.dubbing.edit.left.panel.f851c4ff')}
                                </span>
                                {ttsPreviewDurationSec != null && !ttsPreviewLoading ? (
                                    <span className="dubbing-tts-duration">
                                        {translate('components.steps.dubbing.edit.left.panel.e1ac09a0', {
                                            p0: formatPreviewDuration(ttsPreviewDurationSec) ?? ''
                                        })}
                                    </span>
                                ) : null}
                            </div>
                            <div className="dubbing-dialogue-footer">
                                <span className="dubbing-char-count">{dialoguePlainLen}/50</span>
                                <button
                                    type="button"
                                    className="dubbing-clear-btn"
                                    aria-label={translate('components.steps.dubbing.edit.left.panel.289268fd')}
                                    onClick={() => updateDialogueModel('')}
                                >
                                    <DeleteOutlined />
                                </button>
                            </div>

                            <div className="dubbing-field dubbing-voice-field">
                                <div className="dubbing-field-label">
                                    {translate('components.steps.dubbing.edit.left.panel.043dc2e1')}
                                </div>
                                <button type="button" className="dubbing-voice-picker" onClick={() => onPickVoice()}>
                                    <div className="dubbing-voice-avatar">
                                        {!voiceAvatarUrl ? <UserOutlined /> : <img src={voiceAvatarUrl} alt="" />}
                                    </div>
                                    <span className="dubbing-voice-name">
                                        {voiceNameModel ||
                                            translate('components.steps.dubbing.edit.left.panel.65abf5eb')}
                                    </span>
                                    <RightOutlined className="dubbing-voice-arrow" />
                                </button>
                            </div>

                            <div className="dubbing-field dubbing-emotion-field">
                                <div className="dubbing-emotion-header">
                                    <div className="dubbing-field-label">
                                        {translate('components.steps.dubbing.edit.left.panel.f41dc175')}
                                    </div>
                                    {emotionOverflowCount > 0 ? (
                                        <span className="dubbing-emotion-count">
                                            {translate('components.steps.dubbing.edit.left.panel.05980fc8', {
                                                p0: EMOTIONS.length ?? ''
                                            })}
                                        </span>
                                    ) : null}
                                </div>
                                <div
                                    className={`dubbing-emotion-shell${
                                        !emotionExpanded && emotionOverflowCount > 0 ? ' is-collapsed' : ''
                                    }`}
                                >
                                    <div className="dubbing-emotion-grid">
                                        {visibleEmotions.map((emo) => (
                                            <button
                                                key={emo}
                                                type="button"
                                                className={`dubbing-emotion-btn${emotionModel === emo ? ' active' : ''}`}
                                                onClick={() => updateEmotionModel(emo)}
                                            >
                                                {emo}
                                            </button>
                                        ))}
                                    </div>
                                    {!emotionExpanded && emotionOverflowCount > 0 ? (
                                        <div className="dubbing-emotion-fade" aria-hidden="true" />
                                    ) : null}
                                </div>
                                {emotionOverflowCount > 0 ? (
                                    <button
                                        type="button"
                                        className="dubbing-emotion-toggle"
                                        aria-expanded={emotionExpanded}
                                        onClick={() => setEmotionExpanded((v) => !v)}
                                    >
                                        <span>
                                            {emotionExpanded
                                                ? translate('components.steps.dubbing.edit.left.panel.ca6af83f')
                                                : translate('components.steps.dubbing.edit.left.panel.87364f08', {
                                                      p0: emotionOverflowCount ?? ''
                                                  })}
                                        </span>
                                        {emotionExpanded ? (
                                            <UpOutlined className="dubbing-emotion-toggle-icon" />
                                        ) : (
                                            <DownOutlined className="dubbing-emotion-toggle-icon" />
                                        )}
                                    </button>
                                ) : null}
                            </div>
                        </div>
                    ) : (
                        <div className="dubbing-left-upload">
                            <Upload.Dragger
                                fileList={uploadFileList}
                                onChange={({fileList}) => setUploadFileList(fileList)}
                                name="file"
                                maxCount={1}
                                accept="audio/*,.mp3,.wav,.m4a,.aac"
                                beforeUpload={beforeUploadAudio}
                                onRemove={onRemoveUpload}
                            >
                                <p className="ant-upload-drag-icon">
                                    <InboxOutlined />
                                </p>
                                <p className="ant-upload-text">
                                    {translate('components.steps.dubbing.edit.left.panel.077f80f5')}
                                </p>
                                <p className="ant-upload-hint">
                                    {translate('components.steps.dubbing.edit.left.panel.162b1b4c')}
                                </p>
                            </Upload.Dragger>
                            {localAudioUrl ? (
                                <audio
                                    className="dubbing-recording-player"
                                    controls
                                    preload="metadata"
                                    src={localAudioUrl}
                                    aria-label={translate('components.steps.dubbing.edit.left.panel.131ef058')}
                                />
                            ) : null}
                        </div>
                    )}
                </div>

                <div className="dubbing-bottom-actions">
                    <div className="dubbing-lip-row">
                        <span className="dubbing-lip-label" id={lipSyncLabelId}>
                            {translate('components.steps.dubbing.edit.left.panel.5067c7fa')}
                        </span>
                        <button
                            type="button"
                            className="dubbing-lip-switch"
                            role="switch"
                            aria-labelledby={lipSyncLabelId}
                            aria-checked={lipSyncModel}
                            onClick={() => updateLipSyncModel(!lipSyncModel)}
                        >
                            <span className="dubbing-lip-switch__track" aria-hidden="true" />
                        </button>
                    </div>
                    {billingError ? (
                        <div className="workflow-quote-error" role="status">
                            {billingError}{' '}
                            <button
                                type="button"
                                onClick={() => (uploadError ? setUploadError('') : dubbingQuote.refresh())}
                            >
                                {uploadError
                                    ? translate('components.steps.dubbing.edit.left.panel.ae7b6489')
                                    : translate('components.steps.dubbing.edit.left.panel.c36f5b04')}
                            </button>
                        </div>
                    ) : (
                        <BillingQuoteHint
                            quote={dubbingQuote.quote}
                            loading={dubbingQuote.loading}
                            active={Boolean(request) || needsRecordingQuote}
                            idleText={
                                needsRecordingQuote
                                    ? uploading
                                        ? translate('components.steps.dubbing.edit.left.panel.e484f43f')
                                        : translate('components.steps.dubbing.edit.left.panel.944d87d0')
                                    : ''
                            }
                            className="billing-quote-hint--submit"
                        />
                    )}
                    <Button
                        type="primary"
                        size="large"
                        className="dubbing-start-btn"
                        disabled={(usingRecording && !localFile) || (quoteRequired && !quoteReady)}
                        onClick={onStartDubbingClick}
                    >
                        {needsRecordingQuote
                            ? translate('components.steps.dubbing.edit.left.panel.d6d1f2e3')
                            : usingRecording
                              ? translate('components.steps.dubbing.edit.left.panel.ec9630ed')
                              : translate('components.steps.dubbing.edit.left.panel.a8311f4e')}
                    </Button>
                </div>
            </div>
        )
    }
)

export default DubbingEditLeftPanel
