'use client'

import {useTranslation} from '@/locales'
import {type ChangeEvent, useEffect, useRef, useState} from 'react'
import {Button, Input, message, Modal, Switch} from 'antd'
import {PlusOutlined} from '@ant-design/icons'
import deleteWhiteIconRaw from '@/assets/img/home/delete-white.svg'
import {assetUrl} from '@/utils/asset-url'
import {PreviewableImageThumb} from '@/components/share/media/previewable-image-thumb'
import {userProjectUpdate} from '@/utils/business-api'
import {canvasProjectDetail, canvasProjectUpdate} from '@/utils/business/canvas'
import {isProjectPublicLockError, projectPublicLockUserHint} from '@/utils/project-audit'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {fetchUserProjectDetailOnce, invalidateUserProjectDetailCache} from '@/utils/user-project-detail-once'
import './publish-case-plaza-modal-styles'

const deleteWhiteIcon = assetUrl(deleteWhiteIconRaw)

const DESC_MAX = 500
const MODAL_WIDTH = 680

export interface PublishCasePlazaModalProps {
    open: boolean
    projectId: number | null
    canvasProjectId?: string | null
    initialCoverUrl?: string | null
    initialProjectDesc?: string | null
    okText?: string
    onOpenChange: (value: boolean) => void
    onSuccess?: (payload: {projectId: number; coverUrl: string; projectDesc: string; publicCanvas?: boolean}) => void
}

export function PublishCasePlazaModal({
    open,
    projectId,
    canvasProjectId = '',
    initialCoverUrl = '',
    initialProjectDesc = '',
    okText,
    onOpenChange,
    onSuccess
}: PublishCasePlazaModalProps) {
    const translate = useTranslation()
    const resolvedOkText = okText ?? translate('components.share.publication.publish.case.plaza.modal.3938bb14')
    const fileInputRef = useRef<HTMLInputElement | null>(null)
    const hydrateSeqRef = useRef(0)
    const [coverUrl, setCoverUrl] = useState('')
    const [projectDesc, setProjectDesc] = useState('')
    const [allowPreview, setAllowPreview] = useState(false)
    const [allowCopy, setAllowCopy] = useState(false)
    const [publicCanvas, setPublicCanvas] = useState(false)
    const [isMovieProject, setIsMovieProject] = useState(false)
    const [hydrating, setHydrating] = useState(false)
    const [uploading, setUploading] = useState(false)
    const [submitting, setSubmitting] = useState(false)

    const busy = hydrating || uploading || submitting
    const busyRef = useRef(busy)
    busyRef.current = busy

    const coverUrlRef = useRef(coverUrl)
    coverUrlRef.current = coverUrl
    const projectDescRef = useRef(projectDesc)
    projectDescRef.current = projectDesc

    function resetForm() {
        hydrateSeqRef.current += 1
        setCoverUrl('')
        setProjectDesc('')
        setAllowPreview(false)
        setAllowCopy(false)
        setPublicCanvas(false)
        setIsMovieProject(false)
        setHydrating(false)
        setUploading(false)
        setSubmitting(false)
        if (fileInputRef.current) fileInputRef.current.value = ''
    }

    async function hydrateForm() {
        const hydrateSeq = hydrateSeqRef.current + 1
        hydrateSeqRef.current = hydrateSeq
        const canvasId = String(canvasProjectId || '').trim()
        const pid = Number(projectId)
        if (!canvasId && (!Number.isFinite(pid) || pid <= 0)) {
            message.error(translate('components.share.publication.publish.case.plaza.modal.404f67c8'))
            onOpenChange(false)
            return
        }

        setCoverUrl('')
        setProjectDesc('')
        setAllowPreview(false)
        setAllowCopy(false)
        setPublicCanvas(false)
        setIsMovieProject(false)

        const initialCover = String(initialCoverUrl || '').trim()
        const initialDesc = String(initialProjectDesc || '').trim()

        if (initialCover) {
            setCoverUrl(initialCover)
        }
        if (initialDesc) {
            setProjectDesc(initialDesc.slice(0, DESC_MAX))
        }

        setHydrating(true)
        try {
            if (canvasId) {
                const detail = await canvasProjectDetail(canvasId)
                if (hydrateSeq !== hydrateSeqRef.current) return
                const detailCover = String(detail.coverUrl || '').trim()
                const detailDesc = String(detail.projectDesc || '')
                    .trim()
                    .slice(0, DESC_MAX)
                if (detailCover) setCoverUrl(detailCover)
                setProjectDesc(detailDesc)
                setPublicCanvas(String(detail.isPublic || '') === '1')
                return
            }
            const detail = await fetchUserProjectDetailOnce(pid)
            if (hydrateSeq !== hydrateSeqRef.current) return
            const detailCover = String(detail.coverUrl || '').trim()
            const detailDesc = String(detail.projectDesc || '')
                .trim()
                .slice(0, DESC_MAX)
            if (detailCover) {
                setCoverUrl(detailCover)
            }
            setProjectDesc(detailDesc)
            const detailAllowPreview = detail.allowPreview === true
            const detailIsMovie = detail.projectType === 'movie'
            setIsMovieProject(detailIsMovie)
            setAllowPreview(detailAllowPreview)
            setAllowCopy(detailIsMovie && detailAllowPreview && detail.allowCopy === true)
        } catch (e: unknown) {
            if (hydrateSeq !== hydrateSeqRef.current) return
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg || err?.message || translate('components.share.publication.publish.case.plaza.modal.91dbc313')
            )
            onOpenChange(false)
        } finally {
            if (hydrateSeq === hydrateSeqRef.current) setHydrating(false)
        }
    }

    useEffect(() => {
        if (!open) {
            resetForm()
            return
        }
        void hydrateForm()
    }, [open, projectId, canvasProjectId])

    function triggerPickCover() {
        if (busyRef.current) return
        fileInputRef.current?.click()
    }

    function clearCover() {
        if (busyRef.current) return
        setCoverUrl('')
        if (fileInputRef.current) fileInputRef.current.value = ''
    }

    async function onFilePicked(e: ChangeEvent<HTMLInputElement>) {
        const input = e.target
        const file = input.files?.[0]
        input.value = ''
        if (!file || busyRef.current) return

        if (!file.type.startsWith('image/')) {
            message.error(translate('components.share.publication.publish.case.plaza.modal.6d143080'))
            return
        }

        setUploading(true)
        try {
            const url = await uploadImageToOssWithToast(file)
            if (!url) return
            setCoverUrl(url)
        } finally {
            setUploading(false)
        }
    }

    function handleCancel() {
        if (busyRef.current) return
        onOpenChange(false)
    }

    async function handleConfirm(e?: {preventDefault?: () => void}) {
        e?.preventDefault?.()
        if (busyRef.current) return

        const canvasId = String(canvasProjectId || '').trim()
        const pid = Number(projectId)
        if (!canvasId && (!Number.isFinite(pid) || pid <= 0)) {
            message.error(translate('components.share.publication.publish.case.plaza.modal.404f67c8'))
            return
        }

        const nextCover = coverUrlRef.current.trim()
        const nextDesc = projectDescRef.current.trim()
        if (!nextCover) {
            message.warning(translate('components.share.publication.publish.case.plaza.modal.e2328e23'))
            return
        }
        if (!nextDesc) {
            message.warning(translate('components.share.publication.publish.case.plaza.modal.c4f7a8ca'))
            return
        }
        if (nextDesc.length > DESC_MAX) {
            message.warning(
                translate('components.share.publication.publish.case.plaza.modal.eb794881', {p0: DESC_MAX ?? ''})
            )
            return
        }

        busyRef.current = true
        setSubmitting(true)
        try {
            if (canvasId) {
                await canvasProjectUpdate({
                    projectId: canvasId,
                    coverUrl: nextCover,
                    projectDesc: nextDesc,
                    publicCanvas
                })
                onOpenChange(false)
                message.success(
                    publicCanvas
                        ? translate('components.share.publication.publish.case.plaza.modal.799dbd1f')
                        : translate('components.share.publication.publish.case.plaza.modal.922df82d')
                )
                onSuccess?.({
                    projectId: Number(canvasId) || 0,
                    coverUrl: nextCover,
                    projectDesc: nextDesc,
                    publicCanvas
                })
                return
            }
            await userProjectUpdate({
                id: pid,
                coverUrl: nextCover,
                projectDesc: nextDesc,
                allowPreview,
                allowCopy: isMovieProject && allowPreview && allowCopy
            })
            invalidateUserProjectDetailCache(pid)
            onOpenChange(false)
            onSuccess?.({projectId: pid, coverUrl: nextCover, projectDesc: nextDesc})
        } catch (err: unknown) {
            if (isProjectPublicLockError(err)) {
                message.error(projectPublicLockUserHint())
                return
            }
            const e2 = err as {msg?: string; message?: string}
            message.error(
                e2?.msg || e2?.message || translate('components.share.publication.publish.case.plaza.modal.635f24a0')
            )
        } finally {
            busyRef.current = false
            setSubmitting(false)
        }
    }

    return (
        <Modal
            open={open}
            title={translate('components.share.publication.publish.case.plaza.modal.9808817b')}
            width={MODAL_WIDTH}
            centered
            destroyOnHidden
            mask={{closable: !busy}}
            closable={!busy}
            wrapClassName="create-flow-modal publish-case-plaza-modal-wrap"
            className="publish-case-plaza-modal"
            onCancel={handleCancel}
            footer={
                <div className="publish-case-plaza__footer">
                    <Button className="publish-case-plaza__btn-cancel" disabled={busy} onClick={handleCancel}>
                        <span className="text-gradient">
                            {translate('components.share.publication.publish.case.plaza.modal.000894d0')}
                        </span>
                    </Button>
                    <Button
                        type="primary"
                        className="publish-case-plaza__btn-ok"
                        loading={submitting}
                        disabled={busy && !submitting}
                        onClick={(e) => void handleConfirm(e)}
                    >
                        {resolvedOkText}
                    </Button>
                </div>
            }
        >
            {hydrating ? (
                <div className="publish-case-plaza__loading">
                    {translate('components.share.publication.publish.case.plaza.modal.f54539fd')}
                </div>
            ) : (
                <div className="publish-case-plaza">
                    <p className="publish-case-plaza__tip">
                        {translate('components.share.publication.publish.case.plaza.modal.910871ac')}
                    </p>

                    <div className="publish-case-plaza__field">
                        <label className="publish-case-plaza__label">
                            {translate('components.share.publication.publish.case.plaza.modal.686f9893')}
                            <span className="publish-case-plaza__required">*</span>
                        </label>
                        <div className="publish-case-plaza__cover">
                            {coverUrl ? (
                                <div className="publish-case-plaza__cover-preview">
                                    <PreviewableImageThumb
                                        src={coverUrl}
                                        alt={translate(
                                            'components.share.publication.publish.case.plaza.modal.686f9893'
                                        )}
                                        title={translate(
                                            'components.share.publication.publish.case.plaza.modal.686f9893'
                                        )}
                                        objectFit="cover"
                                    />
                                    <button
                                        type="button"
                                        className="publish-case-plaza__cover-delete"
                                        disabled={busy}
                                        aria-label={translate(
                                            'components.share.publication.publish.case.plaza.modal.2a089837'
                                        )}
                                        title={translate(
                                            'components.share.publication.publish.case.plaza.modal.2a089837'
                                        )}
                                        onClick={(e) => {
                                            e.stopPropagation()
                                            clearCover()
                                        }}
                                    >
                                        <img src={deleteWhiteIcon} alt="" width={14} height={14} />
                                    </button>
                                </div>
                            ) : (
                                <button
                                    type="button"
                                    className="publish-case-plaza__cover-btn"
                                    disabled={busy}
                                    aria-label={translate(
                                        'components.share.publication.publish.case.plaza.modal.34bfd127'
                                    )}
                                    onClick={triggerPickCover}
                                >
                                    <span className="publish-case-plaza__cover-empty">
                                        <PlusOutlined />
                                        <span>
                                            {uploading
                                                ? translate(
                                                      'components.share.publication.publish.case.plaza.modal.76759768'
                                                  )
                                                : translate(
                                                      'components.share.publication.publish.case.plaza.modal.34bfd127'
                                                  )}
                                        </span>
                                    </span>
                                </button>
                            )}
                        </div>
                        <input
                            ref={fileInputRef}
                            type="file"
                            accept="image/*"
                            tabIndex={-1}
                            aria-hidden="true"
                            className="publish-case-plaza__file"
                            onChange={(e) => void onFilePicked(e)}
                        />
                    </div>

                    <div className="publish-case-plaza__field">
                        <label className="publish-case-plaza__label" htmlFor="publish-case-plaza-desc">
                            {translate('components.share.publication.publish.case.plaza.modal.67e74afc')}
                            <span className="publish-case-plaza__required">*</span>
                        </label>
                        <Input.TextArea
                            id="publish-case-plaza-desc"
                            value={projectDesc}
                            onChange={(e) => setProjectDesc(e.target.value)}
                            rows={6}
                            maxLength={500}
                            showCount
                            disabled={busy}
                            placeholder={translate('components.share.publication.publish.case.plaza.modal.f674ea0d')}
                        />
                    </div>

                    <div className="publish-case-plaza__permission-panel">
                        {canvasProjectId ? (
                            <div className="publish-case-plaza__permission-row">
                                <div>
                                    <div className="publish-case-plaza__permission-title">
                                        {translate('components.share.publication.publish.case.plaza.modal.66205332')}
                                    </div>
                                    <div className="publish-case-plaza__permission-desc">
                                        {translate('components.share.publication.publish.case.plaza.modal.bb89ff0e')}
                                    </div>
                                </div>
                                <Switch
                                    checked={publicCanvas}
                                    disabled={busy}
                                    aria-label={translate(
                                        'components.share.publication.publish.case.plaza.modal.66205332'
                                    )}
                                    onChange={setPublicCanvas}
                                />
                            </div>
                        ) : (
                            <>
                                <div className="publish-case-plaza__permission-row">
                                    <div>
                                        <div className="publish-case-plaza__permission-title">
                                            {translate(
                                                'components.share.publication.publish.case.plaza.modal.d9f3476c'
                                            )}
                                        </div>
                                        <div className="publish-case-plaza__permission-desc">
                                            {translate(
                                                'components.share.publication.publish.case.plaza.modal.5105a322'
                                            )}
                                        </div>
                                    </div>
                                    <Switch
                                        checked={allowPreview}
                                        disabled={busy}
                                        onChange={(checked) => {
                                            setAllowPreview(checked)
                                            if (!checked) setAllowCopy(false)
                                        }}
                                    />
                                </div>
                                <div className="publish-case-plaza__permission-row">
                                    <div>
                                        <div className="publish-case-plaza__permission-title">
                                            {translate(
                                                'components.share.publication.publish.case.plaza.modal.2b60a838'
                                            )}
                                        </div>
                                        <div className="publish-case-plaza__permission-desc">
                                            {isMovieProject
                                                ? translate(
                                                      'components.share.publication.publish.case.plaza.modal.8f0951b6'
                                                  )
                                                : translate(
                                                      'components.share.publication.publish.case.plaza.modal.1a3439bd'
                                                  )}
                                        </div>
                                    </div>
                                    <Switch
                                        checked={allowCopy}
                                        disabled={busy || !allowPreview || !isMovieProject}
                                        onChange={setAllowCopy}
                                    />
                                </div>
                            </>
                        )}
                    </div>
                </div>
            )}
        </Modal>
    )
}

export default PublishCasePlazaModal
