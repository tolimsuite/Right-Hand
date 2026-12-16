'use client'

import {useTranslation} from '@/locales'
import type {ChangeEvent} from 'react'
import {forwardRef, useEffect, useImperativeHandle, useMemo, useRef, useState} from 'react'
import {Button, Form, Input, message, Modal, Select} from 'antd'
import {CheckCircleOutlined, PictureOutlined, ScanOutlined} from '@ant-design/icons'
import {ShimmerImage} from '@/components/share/media/shimmer-image'
import {userAssetCustomCreate} from '@/utils/business-api'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {
    type ActiveStyleAnalysis,
    getActiveStyleAnalysis,
    getStyleAnalysisStatus,
    type StyleAnalysisResult,
    submitStyleAnalysis
} from '@/utils/business/style-analysis'
import './style-analysis-wait-styles'

const ANALYSIS_FIELDS = ['assetName', 'personalityDesc', 'promptText', 'remark'] as const
type ActiveLookup = 'idle' | 'checking' | 'error' | ActiveStyleAnalysis
type LocalCoverPreview = {src: string; uploadedUrl?: string}

export interface GlobalSettingStyleFormModalHandle {
    openCreateStyleModal: () => void
    isCreatingStyle: () => boolean
}

export interface GlobalSettingStyleFormModalProps {
    styleLocked: boolean
    styleLockActionMessage: string
    onCreated: (createdId: number) => Promise<void>
}

export const GlobalSettingStyleFormModal = forwardRef<
    GlobalSettingStyleFormModalHandle,
    GlobalSettingStyleFormModalProps
>(function GlobalSettingStyleFormModal({styleLocked, styleLockActionMessage, onCreated}, ref) {
    const translate = useTranslation()
    const styleLockedRef = useRef(styleLocked)
    styleLockedRef.current = styleLocked
    const styleLockActionMessageRef = useRef(styleLockActionMessage)
    styleLockActionMessageRef.current = styleLockActionMessage

    const [styleFormOpen, setStyleFormOpen] = useState(false)
    const [creatingStyle, setCreatingStyle] = useState(false)
    const creatingStyleRef = useRef(false)
    const [styleCoverUploading, setStyleCoverUploading] = useState(false)
    const styleCoverUploadingRef = useRef(false)
    const session = useRef(0)
    const activeAnalysis = useRef(false)
    const analysisRequestId = useRef('')
    const [analyzing, setAnalyzing] = useState(false)
    const [analysisError, setAnalysisError] = useState('')
    const [analysisComplete, setAnalysisComplete] = useState(false)
    const [manualMode, setManualMode] = useState(false)
    const [activeLookup, setActiveLookup] = useState<ActiveLookup>('idle')
    const activeLookupRef = useRef<ActiveLookup>('idle')
    const editedFields = useRef(new Set<keyof StyleAnalysisResult>())
    const waitingForAnalysis = typeof activeLookup === 'object'
    const coverDisabled = styleCoverUploading || analyzing || activeLookup === 'checking' || creatingStyle
    const [localCoverPreview, setLocalCoverPreview] = useState<LocalCoverPreview | null>(null)
    const localCoverPreviewRef = useRef<LocalCoverPreview | null>(null)
    useEffect(
        () => () => {
            session.current++
            const preview = localCoverPreviewRef.current
            if (preview) URL.revokeObjectURL(preview.src)
        },
        []
    )

    const styleCoverInputRef = useRef<HTMLInputElement | null>(null)
    const [styleForm, setStyleForm] = useState({
        assetType: 'style',
        assetName: '',
        personalityDesc: '',
        promptText: '',
        imageUrl: '',
        remark: ''
    })
    const styleFormRef = useRef(styleForm)
    styleFormRef.current = styleForm

    const styleTypeSelectOptions = useMemo(
        () => [
            {
                value: 'style',
                label: translate('components.steps.global.setting.global.setting.style.form.modal.f9bcf74a')
            }
        ],
        [translate]
    )

    function patchStyleForm(patch: Partial<typeof styleForm>) {
        const next = {...styleFormRef.current, ...patch}
        styleFormRef.current = next
        setStyleForm(next)
    }

    function replaceLocalCoverPreview(preview: LocalCoverPreview | null) {
        const previous = localCoverPreviewRef.current
        if (previous && previous.src !== preview?.src) URL.revokeObjectURL(previous.src)
        localCoverPreviewRef.current = preview
        setLocalCoverPreview(preview)
    }

    function resetAnalysis() {
        session.current++
        activeAnalysis.current = false
        analysisRequestId.current = ''
        setAnalyzing(false)
        setAnalysisError('')
        setAnalysisComplete(false)
        updateActiveLookup('idle')
    }

    function isCoverBusy() {
        return (
            styleCoverUploadingRef.current ||
            activeAnalysis.current ||
            activeLookupRef.current === 'checking' ||
            creatingStyleRef.current
        )
    }

    function updateActiveLookup(lookup: ActiveLookup) {
        activeLookupRef.current = lookup
        setActiveLookup(lookup)
    }

    async function checkActiveStyleAnalysis(conflictMessage?: string) {
        if (isCoverBusy()) return
        const generation = session.current
        updateActiveLookup('checking')
        try {
            const task = await getActiveStyleAnalysis()
            if (generation !== session.current) return
            updateActiveLookup('idle')
            if (task?.taskId) {
                const imageUrl = task.imageUrl ?? ''
                patchStyleForm({imageUrl})
                void analyzeStyle(imageUrl, task.taskId)
            } else if (conflictMessage) setAnalysisError(conflictMessage)
        } catch {
            if (generation === session.current) updateActiveLookup('error')
        }
    }

    function resumeStyleAnalysis() {
        const task = activeLookupRef.current
        if (typeof task !== 'object' || activeAnalysis.current || creatingStyleRef.current) return
        const imageUrl = task.imageUrl ?? ''
        patchStyleForm({imageUrl})
        updateActiveLookup('idle')
        void analyzeStyle(imageUrl, task.taskId)
    }

    function editStyleField(key: keyof StyleAnalysisResult, value: string) {
        if (creatingStyleRef.current) return
        editedFields.current.add(key)
        patchStyleForm({[key]: value})
    }

    async function analyzeStyle(imageUrl: string, existingTaskId?: string) {
        if (activeAnalysis.current || creatingStyleRef.current || (!imageUrl && !existingTaskId)) return
        const generation = session.current
        const current = () => generation === session.current
        activeAnalysis.current = true
        setAnalyzing(true)
        setAnalysisError('')
        setAnalysisComplete(false)
        let taskId = existingTaskId
        let conflict = false
        try {
            if (!taskId) {
                analysisRequestId.current ||=
                    globalThis.crypto?.randomUUID?.() ?? Date.now() + '-' + Math.random().toString(36).slice(2)
            }
            let analysis = taskId
                ? await getStyleAnalysisStatus(taskId)
                : await submitStyleAnalysis(imageUrl, analysisRequestId.current)
            if (!current()) return
            taskId = analysis.taskId || taskId
            const deadline = Date.now() + 90_000
            while (analysis.status === 'PENDING' && taskId && current() && Date.now() < deadline) {
                await new Promise((resolve) => window.setTimeout(resolve, 1800))
                if (!current()) return
                analysis = await getStyleAnalysisStatus(taskId)
            }
            if (!current()) return
            if (analysis.status === 'PENDING' && taskId) {
                updateActiveLookup({taskId, imageUrl})
                return
            }
            analysisRequestId.current = ''
            if (analysis.status !== 'SUCCEEDED' || !analysis.result) {
                setAnalysisError(
                    analysis.message ||
                        translate('components.steps.global.setting.global.setting.style.form.modal.f06b43b5')
                )
                return
            }
            const patch: Partial<StyleAnalysisResult> = {}
            for (const key of ANALYSIS_FIELDS) {
                if (!editedFields.current.has(key)) patch[key] = analysis.result[key]
            }
            patchStyleForm(patch)
            setAnalysisComplete(true)
        } catch (error) {
            if (current()) {
                const detail = error as {
                    code?: number
                    msg?: string
                    message?: string
                    response?: {status?: number}
                }
                const status = Number(detail?.code ?? detail?.response?.status)
                if (taskId && (status === 404 || status === 410)) {
                    analysisRequestId.current = ''
                    setAnalysisError(
                        translate('components.steps.global.setting.global.setting.style.form.modal.3a500198')
                    )
                } else if (taskId) {
                    updateActiveLookup({taskId, imageUrl})
                    setAnalysisError(
                        translate('components.steps.global.setting.global.setting.style.form.modal.e73eae94')
                    )
                } else if (status === 409) {
                    analysisRequestId.current = ''
                    conflict = true
                } else {
                    setAnalysisError(
                        detail?.msg ||
                            detail?.message ||
                            translate('components.steps.global.setting.global.setting.style.form.modal.f06b43b5')
                    )
                }
            }
        } finally {
            if (current()) {
                activeAnalysis.current = false
                setAnalyzing(false)
                if (conflict)
                    void checkActiveStyleAnalysis(
                        translate('components.steps.global.setting.global.setting.style.form.modal.ea754913')
                    )
            }
        }
    }

    function openCreateStyleModal() {
        resetAnalysis()
        replaceLocalCoverPreview(null)
        setManualMode(false)
        editedFields.current.clear()
        styleCoverUploadingRef.current = false
        setStyleCoverUploading(false)
        const next = {
            assetType: 'style',
            assetName: '',
            personalityDesc: '',
            promptText: '',
            imageUrl: '',
            remark: ''
        }
        styleFormRef.current = next
        setStyleForm(next)
        setStyleFormOpen(true)
        void checkActiveStyleAnalysis()
    }

    useImperativeHandle(ref, () => ({
        openCreateStyleModal,
        isCreatingStyle: () => creatingStyleRef.current
    }))

    function closeStyleFormModal() {
        resetAnalysis()
        replaceLocalCoverPreview(null)
        setStyleFormOpen(false)
        styleCoverUploadingRef.current = false
        setStyleCoverUploading(false)
        if (styleCoverInputRef.current) styleCoverInputRef.current.value = ''
    }

    function triggerStyleCoverUpload() {
        if (isCoverBusy()) return
        styleCoverInputRef.current?.click()
    }

    function clearStyleCover() {
        if (isCoverBusy()) return
        resetAnalysis()
        replaceLocalCoverPreview(null)
        const patch: Partial<typeof styleForm> = {imageUrl: ''}
        for (const key of ANALYSIS_FIELDS) {
            if (!editedFields.current.has(key)) patch[key] = ''
        }
        patchStyleForm(patch)
        if (styleCoverInputRef.current) styleCoverInputRef.current.value = ''
    }

    async function onStyleCoverFileChange(event: ChangeEvent<HTMLInputElement>) {
        const input = event.target
        const file = input.files?.[0]
        input.value = ''
        if (!file || isCoverBusy()) return

        if (!['image/jpeg', 'image/png'].includes(file.type)) {
            message.warning(translate('components.steps.global.setting.global.setting.style.form.modal.45d11549'))
            return
        }
        if (file.size > 10 * 1024 * 1024) {
            message.warning(translate('components.steps.global.setting.global.setting.style.form.modal.07298e13'))
            return
        }

        resetAnalysis()
        const generation = session.current
        styleCoverUploadingRef.current = true
        setStyleCoverUploading(true)
        const previewSrc = URL.createObjectURL(file)
        replaceLocalCoverPreview({src: previewSrc})
        let uploadedUrl: string | null = null
        try {
            uploadedUrl = await uploadImageToOssWithToast(file, undefined, {showLoading: false})
            if (uploadedUrl && generation === session.current) {
                if (localCoverPreviewRef.current?.src === previewSrc) {
                    replaceLocalCoverPreview({src: previewSrc, uploadedUrl})
                }
                const patch: Partial<typeof styleForm> = {imageUrl: uploadedUrl}
                for (const key of ANALYSIS_FIELDS) {
                    if (!editedFields.current.has(key)) patch[key] = ''
                }
                patchStyleForm(patch)
                if (!manualMode) void analyzeStyle(uploadedUrl)
            }
        } finally {
            if (generation === session.current) {
                if (!uploadedUrl) replaceLocalCoverPreview(null)
                styleCoverUploadingRef.current = false
                setStyleCoverUploading(false)
            }
        }
    }

    function validateStyleForm(): string | null {
        if (!styleFormRef.current.assetName.trim())
            return translate('components.steps.global.setting.global.setting.style.form.modal.652c3fc9')
        if (!styleFormRef.current.promptText.trim())
            return translate('components.steps.global.setting.global.setting.style.form.modal.4fcec09b')
        return null
    }

    async function submitStyleForm() {
        if (creatingStyleRef.current || styleCoverUploadingRef.current) return
        if (styleLockedRef.current) {
            message.warning(styleLockActionMessageRef.current)
            closeStyleFormModal()
            return
        }
        const errText = validateStyleForm()
        if (errText) {
            message.warning(errText)
            return
        }
        creatingStyleRef.current = true
        setCreatingStyle(true)
        try {
            const payload = {
                assetType: 'style',
                assetName: styleFormRef.current.assetName.trim(),
                personalityDesc: styleFormRef.current.personalityDesc.trim() || undefined,
                promptText: styleFormRef.current.promptText.trim() || undefined,
                imageUrl: styleFormRef.current.imageUrl.trim() || undefined,
                remark: styleFormRef.current.remark.trim() || undefined
            }
            const created = await userAssetCustomCreate(payload)
            closeStyleFormModal()
            message.success(translate('components.steps.global.setting.global.setting.style.form.modal.48c637aa'))

            await onCreated(created.id)
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.global.setting.global.setting.style.form.modal.9f707f8a')
            )
        } finally {
            creatingStyleRef.current = false
            setCreatingStyle(false)
        }
    }

    const localPreviewSrc =
        localCoverPreview && (!localCoverPreview.uploadedUrl || localCoverPreview.uploadedUrl === styleForm.imageUrl)
            ? localCoverPreview.src
            : ''
    const coverSrc = localPreviewSrc || styleForm.imageUrl
    const busyLabel = styleCoverUploading
        ? translate('components.steps.global.setting.global.setting.style.form.modal.246f68d8')
        : analyzing
          ? translate('components.steps.global.setting.global.setting.style.form.modal.c81c6c56')
          : activeLookup === 'checking'
            ? translate('components.steps.global.setting.global.setting.style.form.modal.d4a66ea5')
            : ''
    const referenceState =
        busyLabel || waitingForAnalysis
            ? 'busy'
            : analysisError || activeLookup === 'error'
              ? 'error'
              : analysisComplete
                ? 'ready'
                : 'idle'
    const statusTitle =
        busyLabel ||
        (waitingForAnalysis
            ? analysisError
                ? translate('components.steps.global.setting.global.setting.style.form.modal.958253ad')
                : translate('components.steps.global.setting.global.setting.style.form.modal.8cd6dbb8')
            : activeLookup === 'error'
              ? translate('components.steps.global.setting.global.setting.style.form.modal.d64e5745')
              : analysisError
                ? translate('components.steps.global.setting.global.setting.style.form.modal.1ff1a5bb')
                : analysisComplete
                  ? translate('components.steps.global.setting.global.setting.style.form.modal.30df17dd')
                  : manualMode
                    ? translate('components.steps.global.setting.global.setting.style.form.modal.87220885')
                    : translate('components.steps.global.setting.global.setting.style.form.modal.89298ea3'))
    const statusDescription = busyLabel
        ? translate('components.steps.global.setting.global.setting.style.form.modal.ca3ece10')
        : waitingForAnalysis || activeLookup === 'error'
          ? translate('components.steps.global.setting.global.setting.style.form.modal.af757181')
          : analysisComplete
            ? translate('components.steps.global.setting.global.setting.style.form.modal.0efc8590')
            : manualMode
              ? translate('components.steps.global.setting.global.setting.style.form.modal.f8edb606')
              : translate('components.steps.global.setting.global.setting.style.form.modal.4e39959a')

    return (
        <Modal
            open={styleFormOpen}
            footer={null}
            centered
            width={760}
            className="style-analysis-modal"
            wrapClassName="create-flow-modal style-analysis-modal-wrap"
            onCancel={() => {
                if (!creatingStyleRef.current) closeStyleFormModal()
            }}
            title={
                <div className="style-analysis-heading">
                    <strong>
                        {translate('components.steps.global.setting.global.setting.style.form.modal.885ef35c')}
                    </strong>
                    <small>
                        {translate('components.steps.global.setting.global.setting.style.form.modal.9fdd3708')}
                    </small>
                </div>
            }
        >
            <div className="asset-form-modal">
                <Form layout="vertical" disabled={creatingStyle} className="asset-form-modal__grid">
                    <Form.Item className="asset-form-item asset-form-item--full asset-form-item--upload">
                        <div className="style-reference" data-state={referenceState}>
                            <input
                                ref={styleCoverInputRef}
                                type="file"
                                accept="image/jpeg,image/png"
                                hidden
                                disabled={coverDisabled}
                                onChange={onStyleCoverFileChange}
                            />
                            <button
                                type="button"
                                className="style-reference__cover"
                                aria-label={
                                    coverSrc
                                        ? translate(
                                              'components.steps.global.setting.global.setting.style.form.modal.c8715be9'
                                          )
                                        : translate(
                                              'components.steps.global.setting.global.setting.style.form.modal.3150718f'
                                          )
                                }
                                disabled={coverDisabled}
                                onClick={triggerStyleCoverUpload}
                            >
                                {localPreviewSrc ? (
                                    <img
                                        className="style-reference__preview style-reference__image"
                                        src={localPreviewSrc}
                                        alt={translate(
                                            'components.steps.global.setting.global.setting.style.form.modal.8ac5faa2'
                                        )}
                                        onError={() => {
                                            if (localCoverPreviewRef.current?.src === localPreviewSrc)
                                                replaceLocalCoverPreview(null)
                                        }}
                                    />
                                ) : coverSrc ? (
                                    <ShimmerImage
                                        src={coverSrc}
                                        alt={translate(
                                            'components.steps.global.setting.global.setting.style.form.modal.8ac5faa2'
                                        )}
                                        wrapperClass="style-reference__preview"
                                        imgClass="style-reference__image"
                                        objectFit="cover"
                                        revealDirection="fade"
                                        loadTimeoutMs={8000}
                                        errorSlot={
                                            <span className="style-reference__placeholder">
                                                {translate(
                                                    'components.steps.global.setting.global.setting.style.form.modal.63f649fc'
                                                )}
                                            </span>
                                        }
                                    />
                                ) : (
                                    <span className="style-reference__placeholder">
                                        <PictureOutlined aria-hidden />
                                        <span>
                                            {styleCoverUploading
                                                ? translate(
                                                      'components.steps.global.setting.global.setting.style.form.modal.76759768'
                                                  )
                                                : translate(
                                                      'components.steps.global.setting.global.setting.style.form.modal.8b3b7315'
                                                  )}
                                        </span>
                                    </span>
                                )}
                                {analyzing && coverSrc ? <span className="style-reference__scan" aria-hidden /> : null}
                            </button>
                            <div className="style-reference__meta">
                                <div role="status" className="style-reference__status">
                                    <span className="style-reference__label">
                                        {analysisComplete ? (
                                            <CheckCircleOutlined aria-hidden />
                                        ) : (
                                            <ScanOutlined aria-hidden />
                                        )}
                                        {translate(
                                            'components.steps.global.setting.global.setting.style.form.modal.5df1dcd7'
                                        )}
                                    </span>
                                    <strong>{statusTitle}</strong>
                                    <p>{statusDescription}</p>
                                    {busyLabel ? (
                                        <div className="style-reference__activity" aria-hidden>
                                            <span />
                                        </div>
                                    ) : null}
                                </div>
                                <div className="style-reference__actions">
                                    {waitingForAnalysis && (
                                        <button
                                            type="button"
                                            className="style-reference__action is-primary"
                                            onClick={resumeStyleAnalysis}
                                        >
                                            {translate(
                                                'components.steps.global.setting.global.setting.style.form.modal.f2434a97'
                                            )}
                                        </button>
                                    )}
                                    {activeLookup === 'error' && (
                                        <button
                                            type="button"
                                            className="style-reference__action is-primary"
                                            onClick={() => void checkActiveStyleAnalysis()}
                                        >
                                            {translate(
                                                'components.steps.global.setting.global.setting.style.form.modal.6eff9199'
                                            )}
                                        </button>
                                    )}
                                    {analysisError && activeLookup === 'idle' && styleForm.imageUrl && (
                                        <button
                                            type="button"
                                            className="style-reference__action is-primary"
                                            disabled={creatingStyle}
                                            onClick={() => void analyzeStyle(styleForm.imageUrl)}
                                        >
                                            {translate(
                                                'components.steps.global.setting.global.setting.style.form.modal.29567b60'
                                            )}
                                        </button>
                                    )}
                                    {!manualMode &&
                                        !styleCoverUploading &&
                                        (analyzing || activeLookup !== 'idle' || analysisError) && (
                                            <button
                                                type="button"
                                                className="style-reference__action"
                                                disabled={creatingStyle}
                                                onClick={() => {
                                                    resetAnalysis()
                                                    setManualMode(true)
                                                }}
                                            >
                                                {translate(
                                                    'components.steps.global.setting.global.setting.style.form.modal.cea0b103'
                                                )}
                                            </button>
                                        )}
                                    {styleForm.imageUrl && !coverDisabled && (
                                        <button
                                            type="button"
                                            className="style-reference__action"
                                            onClick={clearStyleCover}
                                        >
                                            {translate(
                                                'components.steps.global.setting.global.setting.style.form.modal.26ed4c0d'
                                            )}
                                        </button>
                                    )}
                                </div>
                            </div>
                        </div>
                    </Form.Item>
                    <Form.Item
                        label={translate('components.steps.global.setting.global.setting.style.form.modal.114f6e66')}
                        required
                        className="asset-form-item asset-form-item--half"
                    >
                        <Select
                            value={styleForm.assetType}
                            disabled
                            placeholder={translate(
                                'components.steps.global.setting.global.setting.style.form.modal.0d04f48e'
                            )}
                            options={styleTypeSelectOptions}
                        />
                    </Form.Item>
                    <Form.Item
                        label={translate('components.steps.global.setting.global.setting.style.form.modal.b0ea4552')}
                        required
                        className="asset-form-item asset-form-item--half"
                    >
                        <Input
                            value={styleForm.assetName}
                            maxLength={100}
                            placeholder={translate(
                                'components.steps.global.setting.global.setting.style.form.modal.d3410db8'
                            )}
                            onChange={(e) => editStyleField('assetName', e.target.value)}
                        />
                    </Form.Item>
                    <Form.Item
                        label={translate('components.steps.global.setting.global.setting.style.form.modal.177e4593')}
                        className="asset-form-item asset-form-item--full"
                    >
                        <Input.TextArea
                            value={styleForm.personalityDesc}
                            rows={3}
                            maxLength={500}
                            placeholder={translate(
                                'components.steps.global.setting.global.setting.style.form.modal.d3410db8'
                            )}
                            onChange={(e) => editStyleField('personalityDesc', e.target.value)}
                        />
                    </Form.Item>
                    <Form.Item
                        label={translate('components.steps.global.setting.global.setting.style.form.modal.cf98209c')}
                        required
                        className="asset-form-item asset-form-item--full"
                    >
                        <Input.TextArea
                            value={styleForm.promptText}
                            maxLength={4000}
                            rows={3}
                            placeholder={translate(
                                'components.steps.global.setting.global.setting.style.form.modal.90643d6a'
                            )}
                            onChange={(e) => editStyleField('promptText', e.target.value)}
                        />
                    </Form.Item>
                    <Form.Item
                        label={translate('components.steps.global.setting.global.setting.style.form.modal.593cfdc4')}
                        className="asset-form-item asset-form-item--full"
                    >
                        <Input
                            value={styleForm.remark}
                            maxLength={500}
                            placeholder={translate(
                                'components.steps.global.setting.global.setting.style.form.modal.d3410db8'
                            )}
                            onChange={(e) => editStyleField('remark', e.target.value)}
                        />
                    </Form.Item>
                </Form>

                <div className="asset-form-modal__footer">
                    <Button disabled={creatingStyle} onClick={closeStyleFormModal}>
                        <div className="text-gradient">
                            {translate('components.steps.global.setting.global.setting.style.form.modal.000894d0')}
                        </div>
                    </Button>
                    <Button
                        type="primary"
                        disabled={styleCoverUploading}
                        loading={creatingStyle}
                        onClick={submitStyleForm}
                    >
                        {translate('components.steps.global.setting.global.setting.style.form.modal.de33169d')}
                    </Button>
                </div>
            </div>
        </Modal>
    )
})

export default GlobalSettingStyleFormModal
