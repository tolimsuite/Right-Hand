'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useRef, useState} from 'react'
import {Button, InputNumber, message, Modal, Slider} from 'antd'
import {CameraOutlined, CloseOutlined, ReloadOutlined, UploadOutlined} from '@ant-design/icons'
import {BillingQuoteHint} from '@/components/share/billing/billing-quote-hint'
import {useBillingQuote} from '@/hooks/use-billing-quote'
import {ossRemoteUploadSingle} from '@/utils/business-api'
import {type ModelOption, ModelSelectDropdown} from './model-select-dropdown'
import {
    type CameraPose,
    MultiAngleCameraPreview,
    normalizeCameraYaw
} from './multi-angle-camera/multi-angle-camera-preview'
import {buildMultiAnglePromptParts, type MultiAngleGeneratePayload} from '@/utils/multi-angle-camera-prompt'
import {createDefaultNineGridAngles} from '@/utils/nine-grid-camera-angles'
import {createTrackedObjectUrl, revokeObjectUrl} from '@/utils/object-url'
import './multi-angle-camera-modal-styles'

interface Props {
    open: boolean
    imageUrl?: string
    fixedNineGrid?: boolean
    modelValue?: ModelOption
    modelOptions?: ModelOption[]
    modelExpanded?: boolean
    onOpenChange: (value: boolean) => void
    onModelExpandedChange?: (value: boolean) => void
    onSelectModel?: (model: ModelOption) => void
    onGenerate?: (payload: MultiAngleGeneratePayload) => void
    billingTarget?:
        | {kind: 'storyboard'; storyboardId: number; aspectRatio?: string}
        | {kind: 'form'; formId: number; aspectRatio?: string}
}

const DEFAULT_MODEL_VALUE: ModelOption = {id: '', name: '', iconBg: 'var(--ant-blue-5)', prices: []}

export function MultiAngleCameraModal(props: Props) {
    return (
        <Modal
            open={props.open}
            width={1000}
            footer={null}
            title={null}
            closable={false}
            destroyOnHidden
            wrapClassName="create-flow-modal ma-camera-modal-wrap"
            className="ma-camera-modal"
            onCancel={() => props.onOpenChange(false)}
        >
            <MultiAngleCameraContent key={`${props.imageUrl || ''}:${Boolean(props.fixedNineGrid)}`} {...props} />
        </Modal>
    )
}

function MultiAngleCameraContent({
    open,
    imageUrl = '',
    fixedNineGrid = false,
    modelValue = DEFAULT_MODEL_VALUE,
    modelOptions = [],
    modelExpanded = false,
    onOpenChange,
    onModelExpandedChange,
    onSelectModel,
    onGenerate,
    billingTarget
}: Props) {
    const translate = useTranslation()
    const displayModelValue = modelValue.id
        ? modelValue
        : {...modelValue, name: translate('components.steps.multi.angle.camera.modal.5fbcbf3f')}
    const [pose, setPose] = useState<CameraPose>({yaw: 0, pitch: 0})
    const [focalLength, setFocalLength] = useState(0)
    const [sourceUrl, setSourceUrl] = useState(imageUrl)
    const [previewUrl, setPreviewUrl] = useState('')
    const [failedUrl, setFailedUrl] = useState('')
    const [uploading, setUploading] = useState(false)
    const input = useRef<HTMLInputElement>(null)
    const uploadVersion = useRef(0)
    useEffect(() => {
        if (!open) uploadVersion.current += 1
        return () => {
            uploadVersion.current += 1
        }
    }, [open])
    useEffect(
        () => () => {
            if (previewUrl) revokeObjectUrl(previewUrl)
        },
        [previewUrl]
    )
    const displayUrl = previewUrl || sourceUrl
    const imageFailed = Boolean(displayUrl && failedUrl === displayUrl)
    const promptParts = buildMultiAnglePromptParts(pose.yaw, pose.pitch, focalLength)
    const defaultNineGridAngles = createDefaultNineGridAngles()
    const defaultNineGridAnglesKey = defaultNineGridAngles.join('|')
    const quoteRequest = useMemo(() => {
        if (!open || uploading || imageFailed || !billingTarget || !sourceUrl || !modelValue.id) return null
        const common = {
            imageUrl: sourceUrl,
            modelCode: modelValue.id,
            ...(billingTarget.aspectRatio ? {aspectRatio: billingTarget.aspectRatio} : {})
        }
        return billingTarget.kind === 'storyboard'
            ? {
                  quoteType: fixedNineGrid ? 'STORYBOARD_MULTI_GRID_IMAGE' : 'STORYBOARD_MULTI_VIEW_IMAGE',
                  payload: {
                      ...common,
                      storyboardId: billingTarget.storyboardId,
                      aspectRatio: billingTarget.aspectRatio || '1:1',
                      angles: fixedNineGrid ? defaultNineGridAngles : [promptParts.concat]
                  }
              }
            : {
                  quoteType: 'FORM_MULTI_VIEW_IMAGE',
                  payload: {...common, formId: billingTarget.formId, anglePrompt: promptParts.concat}
              }
    }, [
        open,
        uploading,
        imageFailed,
        billingTarget,
        sourceUrl,
        modelValue.id,
        fixedNineGrid,
        promptParts.concat,
        defaultNineGridAnglesKey
    ])
    const generationQuote = useBillingQuote(quoteRequest)

    async function upload(file: File) {
        if (!file.type.startsWith('image/')) {
            message.warning(translate('components.steps.multi.angle.camera.modal.410fb997'))
            return
        }
        const version = ++uploadVersion.current
        setPreviewUrl(createTrackedObjectUrl(file))
        setUploading(true)
        try {
            const result = await ossRemoteUploadSingle(file, 'images')
            if (uploadVersion.current !== version) return
            if (!result.url) throw new Error(translate('components.steps.multi.angle.camera.modal.990bf1d5'))
            setSourceUrl(result.url)
        } catch (error) {
            if (uploadVersion.current !== version) return
            setPreviewUrl('')
            message.error(
                error instanceof Error ? error.message : translate('components.steps.multi.angle.camera.modal.7ae14c64')
            )
        } finally {
            if (uploadVersion.current === version) setUploading(false)
        }
    }

    function generate() {
        if (!sourceUrl || !modelValue.id || uploading || imageFailed) return
        const nineGridAngles = fixedNineGrid ? defaultNineGridAngles : undefined
        const parts = nineGridAngles
            ? {
                  yawTags: '',
                  pitchTags: '',
                  focalTags: '',
                  concat: nineGridAngles.join(' | ')
              }
            : promptParts
        onGenerate?.({
            mode: fixedNineGrid ? 'nineGridFixed' : 'single',
            horizontalRotation: pose.yaw,
            verticalAngle: pose.pitch,
            focalLength,
            imageUrl: sourceUrl,
            angles: nineGridAngles
                ? nineGridAngles.map((_, index) => ({
                      angle: translate('components.steps.multi.angle.camera.modal.dab1e518', {p0: index + 1}),
                      url: sourceUrl
                  }))
                : [
                      {
                          angle: translate('components.steps.multi.angle.camera.modal.b02b70f5', {
                              p0: pose.yaw ?? '',
                              p1: pose.pitch ?? ''
                          }),
                          url: sourceUrl
                      }
                  ],
            multiAnglePromptConcat: parts.concat,
            multiAnglePromptParts: parts,
            ...(nineGridAngles ? {nineGridAngles} : {})
        })
        onOpenChange(false)
    }

    return (
        <div className="ma-dialog">
            <header className="ma-header">
                <div>
                    <h2 className="ma-title">{translate('components.steps.multi.angle.camera.modal.681dbb1a')}</h2>
                    <p>{translate('components.steps.multi.angle.camera.modal.5f882ad0')}</p>
                </div>
                <button
                    type="button"
                    className="ma-close"
                    aria-label={translate('components.steps.multi.angle.camera.modal.d91f91c3')}
                    onClick={() => onOpenChange(false)}
                >
                    <CloseOutlined />
                </button>
            </header>
            <div className="ma-layout">
                <section className="ma-viewport">
                    <div className="ma-preview-heading">
                        <span>
                            {fixedNineGrid
                                ? translate('components.steps.multi.angle.camera.modal.c7a27fb7')
                                : translate('components.steps.multi.angle.camera.modal.3dd0befa')}
                        </span>
                        <small>
                            {fixedNineGrid
                                ? translate('components.steps.multi.angle.camera.modal.0920dbe8')
                                : translate('components.steps.multi.angle.camera.modal.96580de8')}
                        </small>
                    </div>
                    <MultiAngleCameraPreview
                        imageUrl={displayUrl}
                        pose={pose}
                        fixed={fixedNineGrid}
                        onChange={setPose}
                        onImageError={() => setFailedUrl(displayUrl)}
                    />
                    <p
                        className={imageFailed ? 'ma-preview-note is-error' : 'ma-preview-note'}
                        role={imageFailed ? 'alert' : undefined}
                    >
                        {uploading
                            ? translate('components.steps.multi.angle.camera.modal.c9114d8c')
                            : imageFailed
                              ? translate('components.steps.multi.angle.camera.modal.9e152e03')
                              : translate('components.steps.multi.angle.camera.modal.9d3a34e6')}
                    </p>
                </section>
                <aside className="ma-controls">
                    <div className="ma-controls-heading">
                        <h3>{translate('components.steps.multi.angle.camera.modal.6e369b81')}</h3>
                        <button
                            type="button"
                            disabled={fixedNineGrid}
                            onClick={() => {
                                setPose({yaw: 0, pitch: 0})
                                setFocalLength(0)
                            }}
                        >
                            <ReloadOutlined /> {translate('components.steps.multi.angle.camera.modal.206c6a7d')}
                        </button>
                    </div>
                    <fieldset disabled={fixedNineGrid}>
                        <legend className="sr-only">
                            {translate('components.steps.multi.angle.camera.modal.d8634fd3')}
                        </legend>
                        <div
                            className="ma-angle-presets"
                            aria-label={translate('components.steps.multi.angle.camera.modal.f979ce38')}
                        >
                            {[
                                [translate('components.steps.multi.angle.camera.modal.c523f72d'), 0],
                                [translate('components.steps.multi.angle.camera.modal.f452095f'), 90],
                                [translate('components.steps.multi.angle.camera.modal.f95734bb'), 180],
                                [translate('components.steps.multi.angle.camera.modal.4670f86c'), 270]
                            ].map(([label, yaw]) => (
                                <button
                                    type="button"
                                    key={label}
                                    aria-pressed={pose.yaw === yaw}
                                    onClick={() => setPose({...pose, yaw: Number(yaw)})}
                                >
                                    {label}
                                </button>
                            ))}
                        </div>
                        <div className="ma-control">
                            <label htmlFor="ma-yaw">
                                {translate('components.steps.multi.angle.camera.modal.8fa46a46')}
                            </label>
                            <InputNumber
                                id="ma-yaw"
                                aria-label={translate('components.steps.multi.angle.camera.modal.8fa46a46')}
                                value={pose.yaw}
                                min={0}
                                max={359}
                                controls={false}
                                suffix="°"
                                onChange={(value) => setPose({...pose, yaw: normalizeCameraYaw(Number(value ?? 0))})}
                            />
                            <Slider
                                aria-label={translate('components.steps.multi.angle.camera.modal.8fa46a46')}
                                value={pose.yaw}
                                min={0}
                                max={359}
                                disabled={fixedNineGrid}
                                onChange={(yaw) => setPose({...pose, yaw})}
                            />
                        </div>
                        <div className="ma-control">
                            <label htmlFor="ma-pitch">
                                {translate('components.steps.multi.angle.camera.modal.d7c32d48')}
                            </label>
                            <InputNumber
                                id="ma-pitch"
                                aria-label={translate('components.steps.multi.angle.camera.modal.d7c32d48')}
                                value={pose.pitch}
                                min={-30}
                                max={60}
                                controls={false}
                                suffix="°"
                                onChange={(value) =>
                                    setPose({...pose, pitch: Math.max(-30, Math.min(60, Number(value ?? 0)))})
                                }
                            />
                            <Slider
                                aria-label={translate('components.steps.multi.angle.camera.modal.d7c32d48')}
                                value={pose.pitch}
                                min={-30}
                                max={60}
                                disabled={fixedNineGrid}
                                onChange={(pitch) => setPose({...pose, pitch})}
                            />
                        </div>
                        <div className="ma-control">
                            <span>{translate('components.steps.multi.angle.camera.modal.2ac9c2ee')}</span>
                            <b>
                                {focalLength < 3
                                    ? translate('components.steps.multi.angle.camera.modal.087a1f2a')
                                    : focalLength < 6
                                      ? translate('components.steps.multi.angle.camera.modal.0a4bddec')
                                      : focalLength < 9
                                        ? translate('components.steps.multi.angle.camera.modal.5ba2f854')
                                        : translate('components.steps.multi.angle.camera.modal.8f048c95')}
                            </b>
                            <Slider
                                aria-label={translate('components.steps.multi.angle.camera.modal.2ac9c2ee')}
                                value={focalLength}
                                min={0}
                                max={10}
                                disabled={fixedNineGrid}
                                onChange={setFocalLength}
                            />
                            <div className="ma-focal-presets">
                                {[
                                    [translate('components.steps.multi.angle.camera.modal.087a1f2a'), 0],
                                    [translate('components.steps.multi.angle.camera.modal.0a4bddec'), 5],
                                    [translate('components.steps.multi.angle.camera.modal.8f048c95'), 10]
                                ].map(([label, value]) => (
                                    <button
                                        type="button"
                                        key={label}
                                        aria-pressed={focalLength === value}
                                        onClick={() => setFocalLength(Number(value))}
                                    >
                                        {label}
                                    </button>
                                ))}
                            </div>
                        </div>
                    </fieldset>
                    <div className="ma-selection-summary">
                        <CameraOutlined />
                        <span>
                            {fixedNineGrid
                                ? translate('components.steps.multi.angle.camera.modal.681e1ca3')
                                : translate('components.steps.multi.angle.camera.modal.057a0b28', {
                                      p0: pose.yaw ?? '',
                                      p1: pose.pitch ?? ''
                                  })}
                        </span>
                    </div>
                </aside>
            </div>
            <footer className="ma-footer">
                <div className="ma-footer-source">
                    {!fixedNineGrid ? (
                        <>
                            <input
                                ref={input}
                                type="file"
                                hidden
                                accept="image/*"
                                onChange={(event) => {
                                    const file = event.target.files?.[0]
                                    event.target.value = ''
                                    if (file) void upload(file)
                                }}
                            />
                            <Button
                                icon={<UploadOutlined />}
                                loading={uploading}
                                onClick={() => input.current?.click()}
                            >
                                {translate('components.steps.multi.angle.camera.modal.e7328092')}
                            </Button>
                        </>
                    ) : null}
                    <div className="ma-model-select">
                        <ModelSelectDropdown
                            value={displayModelValue}
                            options={modelOptions}
                            expanded={modelExpanded}
                            onToggle={() => onModelExpandedChange?.(!modelExpanded)}
                            onClose={() => onModelExpandedChange?.(false)}
                            onSelect={onSelectModel}
                        />
                    </div>
                </div>
                <div className="ma-footer-actions">
                    <BillingQuoteHint
                        quote={generationQuote.quote}
                        loading={generationQuote.loading}
                        error={generationQuote.error}
                        active={Boolean(quoteRequest)}
                    />
                    <Button onClick={() => onOpenChange(false)}>
                        {translate('components.steps.multi.angle.camera.modal.000894d0')}
                    </Button>
                    <Button
                        type="primary"
                        disabled={!sourceUrl || !modelValue.id || uploading || imageFailed}
                        onClick={generate}
                    >
                        {translate('components.steps.multi.angle.camera.modal.e32e0c2c')}
                    </Button>
                </div>
            </footer>
        </div>
    )
}

export default MultiAngleCameraModal
