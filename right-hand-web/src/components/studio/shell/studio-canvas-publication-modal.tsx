'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, Input, message, Modal, Switch} from 'antd'
import {DeleteOutlined, EditOutlined, PlusOutlined} from '@ant-design/icons'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import type {CanvasPublicationState} from '@/types/canvas-api'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {ApiBusinessError, apiErrorMessage} from '@/utils/api-error'
import {
    canvasProjectUpdate,
    canvasPublicationPrepare,
    canvasPublicationScenesRead,
    canvasPublicationSubmit
} from '@/utils/business/canvas'
import {
    canvasPublicationChange,
    canvasPublicationStatus,
    canvasPublicationVersions
} from '@/utils/canvas/canvas-publication-api'
import {canvasPublicationDraft} from '@/utils/canvas/canvas-publication-draft'
import {canvasResourceDisplayUrl, createCanvasResourceAccess} from '@/utils/canvas/canvas-publication-files'
import {canvasOperationId} from '@/utils/canvas/canvas-id'
import {canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {canvasPublicationMediaNodes, canvasPublicationSourceKey} from '@/utils/canvas/canvas-publication-media'
import {
    type CanvasPublicationPendingSubmission,
    canvasPublicationSubmission
} from '@/utils/canvas/canvas-publication-submission'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioWorkspaceModalProvider} from './studio-workspace-modal-provider'
import {
    type CanvasPublicationMediaSelection,
    StudioCanvasPublicationMediaPicker
} from './studio-canvas-publication-media-picker'
import {StudioPublicationHistory} from './studio-publication-history'
import {PublicationSummary} from './studio-publication-status'
import {PublicationFormFeedback} from '@/components/share/publication/publication-form-feedback'
import './studio-canvas-publication-styles'

type Props = {
    open: boolean
    runtime: CanvasProjectWorkspaceRuntime
    onOpenChange: (open: boolean) => void
    onSuccess?: () => void
}

export default function StudioCanvasPublicationModal(props: Props) {
    useTranslation()
    const scope = useStudioUiStore((state) => state.scopeKey)
    return (
        <StudioWorkspaceModalProvider>
            {props.open && props.runtime.project && (
                <PublicationForm key={`${props.runtime.project.projectId}:${scope}`} {...props} />
            )}
        </StudioWorkspaceModalProvider>
    )
}

function PublicationForm({runtime, onOpenChange, onSuccess}: Props) {
    const translate = useTranslation()
    const project = runtime.project!
    const [restored] = useState(() => canvasPublicationSubmission.read(project.ownerUserId, project.projectId))
    const [draft] = useState(() => canvasPublicationDraft.read(project.ownerUserId, project.projectId))
    const [video, setVideo] = useState<CanvasPublicationMediaSelection | null>(
        restored ? {resource: restored.video} : draft?.video || null
    )
    const [cover, setCover] = useState<CanvasPublicationMediaSelection | null>(
        restored ? {resource: restored.cover} : draft?.cover || null
    )
    const [description, setDescription] = useState(
        restored?.request.projectDesc ?? draft?.description ?? (project.projectDesc || '').slice(0, 500)
    )
    const [projectName, setProjectName] = useState(
        restored?.request.projectName ?? draft?.projectName ?? project.projectName
    )
    const [publicCanvas, setPublicCanvas] = useState(restored ? true : (draft?.publicCanvas ?? false))
    const [allowCopy, setAllowCopy] = useState(restored?.request.allowCopy ?? draft?.allowCopy ?? false)
    const [confirmation, confirmationContext] = Modal.useModal()
    const [feedback, feedbackContext] = message.useMessage()
    const [state, setState] = useState<CanvasPublicationState | null>(null)
    const [loading, setLoading] = useState(true)
    const [submitting, setSubmitting] = useState(false)
    const [picker, setPicker] = useState<'VIDEO' | 'IMAGE' | null>(null)
    const [error, setError] = useState('')
    const [pending, setPending] = useState<CanvasPublicationPendingSubmission | null>(restored)
    const [versions, setVersions] = useState<Awaited<ReturnType<typeof canvasPublicationVersions>> | null>(null)
    const [versionsLoading, setVersionsLoading] = useState(false)
    const [historyOpen, setHistoryOpen] = useState(false)
    const [historyError, setHistoryError] = useState('')
    const versionsLock = useRef(false)
    const lock = useRef(false)
    const sequence = useRef(0)
    const active = useRef(true)
    const identity = useRef(canvasQuoteIdentity()).current
    const scope = useRef(useStudioUiStore.getState().scopeKey).current
    const current = () =>
        active.current && canvasQuoteIdentity() === identity && useStudioUiStore.getState().scopeKey === scope

    function reportError(text: string) {
        setError(text)
        void feedback.error({key: 'canvas-publication-error', content: text, duration: 6})
    }

    async function load() {
        const seq = ++sequence.current
        try {
            const prepared = await canvasPublicationStatus(project.projectId)
            if (!current() || seq !== sequence.current) return
            setState(prepared)
        } catch (error) {
            if (current() && seq === sequence.current) {
                setState(null)
                setError(
                    apiErrorMessage(
                        error,
                        translate('components.studio.shell.studio.canvas.publication.modal.a734c37b')
                    )
                )
            }
        } finally {
            if (current() && seq === sequence.current) setLoading(false)
        }
    }

    useEffect(() => {
        active.current = true
        void load()
        return () => {
            active.current = false
        }
    }, [])

    useEffect(() => {
        const access = createCanvasResourceAccess()
        let cancelled = false
        void access
            .prepare([video?.resource, cover?.resource].filter((resource) => !!resource))
            .then((resources) => {
                if (cancelled || !current()) return
                const byId = new Map(resources.map((resource) => [resource.resourceId, resource]))
                setVideo((previous) =>
                    previous && byId.has(previous.resource.resourceId)
                        ? {...previous, resource: byId.get(previous.resource.resourceId)!}
                        : previous
                )
                setCover((previous) =>
                    previous && byId.has(previous.resource.resourceId)
                        ? {...previous, resource: byId.get(previous.resource.resourceId)!}
                        : previous
                )
            })
            .catch((error) => {
                if (!cancelled && current())
                    setError(
                        apiErrorMessage(
                            error,
                            translate('components.studio.shell.studio.canvas.publication.modal.ffcf6ee3')
                        )
                    )
            })
        return () => {
            cancelled = true
            access.dispose()
        }
    }, [
        video?.resource.resourceId,
        video?.resource.resourceUrl,
        cover?.resource.resourceId,
        cover?.resource.resourceUrl
    ])

    function validateSource(selection: CanvasPublicationMediaSelection, type: 'VIDEO' | 'IMAGE') {
        if (!selection.nodeId) return
        const node = canvasPublicationMediaNodes(useStudioUiStore.getState().nodes, type).find(
            (node) => node.id === selection.nodeId
        )
        if (!node || canvasPublicationSourceKey(node) !== selection.sourceKey)
            throw new Error(
                translate('components.studio.shell.studio.canvas.publication.modal.6ef2ce88', {
                    p0:
                        (type === 'VIDEO'
                            ? translate('components.studio.shell.studio.canvas.publication.modal.f0387568')
                            : translate('components.studio.shell.studio.canvas.publication.modal.f164239b')) ?? ''
                })
            )
    }

    async function submit() {
        if (lock.current || loading || picker) return
        if (!current()) {
            reportError(translate('components.studio.shell.studio.canvas.publication.modal.7713feb7'))
            return
        }
        if (runtime.role !== 'OWNER') {
            reportError(translate('components.studio.shell.studio.canvas.publication.modal.74ee9f1d'))
            return
        }
        if (projectName.trim().length > 100 || description.trim().length > 500) {
            reportError(translate('components.studio.shell.studio.canvas.publication.modal.03442495'))
            return
        }
        if (!pending && publicCanvas && (!video || !cover || !description.trim())) {
            reportError(
                !video
                    ? translate('components.studio.shell.studio.canvas.publication.modal.522e45f8')
                    : !cover
                      ? translate('components.studio.shell.studio.canvas.publication.modal.837f3c38')
                      : translate('components.studio.shell.studio.canvas.publication.modal.c4f7a8ca')
            )
            return
        }
        lock.current = true
        setSubmitting(true)
        setError('')
        let sending: CanvasPublicationPendingSubmission | null = pending
        try {
            if (!sending && !publicCanvas) {
                if (video) validateSource(video, 'VIDEO')
                if (cover) validateSource(cover, 'IMAGE')
                await runtime.saveNow()
                if (!current()) return
                await canvasProjectUpdate({
                    projectId: project.projectId,
                    projectDesc: description.trim(),
                    ...(cover ? {coverUrl: cover.resource.resourceUrl} : {})
                })
                if (!current()) return
                if (video) validateSource(video, 'VIDEO')
                if (cover) validateSource(cover, 'IMAGE')
                canvasPublicationDraft.write(project.ownerUserId, project.projectId, {
                    projectName,
                    description,
                    publicCanvas: false,
                    allowCopy,
                    video,
                    cover
                })
                message.success(translate('components.studio.shell.studio.canvas.publication.modal.66f538dd'))
                onOpenChange(false)
                onSuccess?.()
                return
            }
            if (!sending) {
                validateSource(video!, 'VIDEO')
                validateSource(cover!, 'IMAGE')
                await runtime.saveNow()
                if (!current()) return
                const {nodes, directorScenes} = useStudioUiStore.getState()
                if (
                    nodes.some(
                        ({data}) =>
                            !data.canvasTransient &&
                            data.kind === 'director' &&
                            (!data.directorSceneId || !Object.hasOwn(directorScenes, data.directorSceneId))
                    )
                ) {
                    throw new Error(translate('components.studio.shell.studio.canvas.publication.modal.c608dc3f'))
                }
                const prepared = await canvasPublicationPrepare(project.projectId)
                if (!current()) return
                setState(prepared)
                if (!prepared.storageReady)
                    throw new Error(translate('components.studio.shell.studio.canvas.publication.modal.aca0243a'))
                if (prepared.pendingId)
                    throw new Error(translate('components.studio.shell.studio.canvas.publication.modal.dba99865'))
                const scenes = await canvasPublicationScenesRead(project.projectId)
                if (!current()) return
                validateSource(video!, 'VIDEO')
                validateSource(cover!, 'IMAGE')
                sending = {
                    request: {
                        projectId: project.projectId,
                        operationId: canvasOperationId('publication'),
                        expectedRevision: prepared.draftRevision,
                        expectedSceneVersion: scenes.sceneVersion,
                        projectName: projectName.trim(),
                        projectDesc: description.trim(),
                        videoResourceId: video!.resource.resourceId,
                        coverResourceId: cover!.resource.resourceId,
                        publicCanvas: true,
                        allowCopy
                    },
                    video: video!.resource,
                    cover: cover!.resource
                }
                canvasPublicationSubmission.write(project.ownerUserId, sending)
                setPending(sending)
            }
            if (pending) {
                const latest = await canvasPublicationStatus(project.projectId)
                if (!current()) return
                setState(latest)
            }
            const result = await canvasPublicationSubmit(sending.request)
            if (!current()) return
            if (!result.publicationId)
                throw new Error(translate('components.studio.shell.studio.canvas.publication.modal.64d83913'))
            canvasPublicationSubmission.clear(project.ownerUserId, project.projectId)
            try {
                canvasPublicationDraft.write(project.ownerUserId, project.projectId, {
                    projectName: sending.request.projectName ?? project.projectName,
                    description: sending.request.projectDesc,
                    publicCanvas: true,
                    allowCopy: sending.request.allowCopy,
                    video: {resource: sending.video},
                    cover: {resource: sending.cover}
                })
            } catch {}
            setPending(null)
            message.success(translate('components.studio.shell.studio.canvas.publication.modal.017522e7'))
            onOpenChange(false)
            onSuccess?.()
        } catch (error) {
            if (!current()) return
            if (sending && error instanceof ApiBusinessError) {
                canvasPublicationSubmission.clear(project.ownerUserId, project.projectId)
                setPending(null)
                void load()
            }
            reportError(
                apiErrorMessage(
                    error,
                    sending
                        ? translate('components.studio.shell.studio.canvas.publication.modal.f1fe169e')
                        : translate('components.studio.shell.studio.canvas.publication.modal.29ef14fc')
                )
            )
        } finally {
            lock.current = false
            if (current()) setSubmitting(false)
        }
    }

    async function change(action: 'WITHDRAW' | 'DISABLE_COPY' | 'CANCEL_REVIEW') {
        if (!state || lock.current || !current() || runtime.role !== 'OWNER') return
        lock.current = true
        setSubmitting(true)
        setError('')
        try {
            const next = await canvasPublicationChange(project.projectId, state.stateVersion, action)
            if (current()) {
                setState(next)
                onSuccess?.()
                message.success(
                    action === 'WITHDRAW'
                        ? translate('components.studio.shell.studio.canvas.publication.modal.1c956b3c')
                        : action === 'DISABLE_COPY'
                          ? translate('components.studio.shell.studio.canvas.publication.modal.84c3b38d')
                          : translate('components.studio.shell.studio.canvas.publication.modal.1829e4d2')
                )
            }
        } catch (e) {
            if (current()) {
                setError(
                    apiErrorMessage(e, translate('components.studio.shell.studio.canvas.publication.modal.663db457'))
                )
                try {
                    const latest = await canvasPublicationStatus(project.projectId)
                    if (current()) setState(latest)
                } catch {}
            }
        } finally {
            lock.current = false
            if (current()) setSubmitting(false)
        }
    }

    const confirmChange = (action: 'WITHDRAW' | 'DISABLE_COPY' | 'CANCEL_REVIEW') =>
        confirmation.confirm({
            title:
                action === 'WITHDRAW'
                    ? translate('components.studio.shell.studio.canvas.publication.modal.ae08c1ba')
                    : action === 'DISABLE_COPY'
                      ? translate('components.studio.shell.studio.canvas.publication.modal.13a3f47f')
                      : translate('components.studio.shell.studio.canvas.publication.modal.982f6d95'),
            content:
                action === 'WITHDRAW'
                    ? translate('components.studio.shell.studio.canvas.publication.modal.1f08ab50')
                    : translate('components.studio.shell.studio.canvas.publication.modal.35f39626'),
            onOk: () => change(action)
        })

    async function loadVersions() {
        if (versionsLock.current || !current()) return
        versionsLock.current = true
        setVersions(null)
        setHistoryError('')
        setVersionsLoading(true)
        try {
            const items = await canvasPublicationVersions(project.projectId)
            if (current()) setVersions(items)
        } catch (error) {
            if (current())
                setHistoryError(
                    apiErrorMessage(
                        error,
                        translate('components.studio.shell.studio.canvas.publication.modal.e6b0e0cb')
                    )
                )
        } finally {
            versionsLock.current = false
            if (current()) setVersionsLoading(false)
        }
    }

    const blocked = !pending && ((publicCanvas && !!state?.pendingId) || !state)
    const disabled = loading || submitting || !!pending
    const mediaField = (type: 'VIDEO' | 'IMAGE', selection: CanvasPublicationMediaSelection | null) => {
        const label =
            type === 'VIDEO'
                ? translate('components.studio.shell.studio.canvas.publication.modal.f0387568')
                : translate('components.studio.shell.studio.canvas.publication.modal.f164239b')
        return (
            <div className="studio-publication__field">
                <span className="studio-publication__label">
                    {translate('components.studio.shell.studio.canvas.publication.modal.6b645821', {p0: label ?? ''})}
                    {publicCanvas && <span aria-hidden> *</span>}
                </span>
                {selection ? (
                    <div className="studio-publication__preview">
                        {type === 'VIDEO' ? (
                            <video
                                src={canvasResourceDisplayUrl(selection.resource)}
                                controls
                                preload="metadata"
                                playsInline
                                aria-label={translate(
                                    'components.studio.shell.studio.canvas.publication.modal.7ca52582'
                                )}
                            />
                        ) : (
                            <img
                                src={canvasResourceDisplayUrl(selection.resource)}
                                alt={translate('components.studio.shell.studio.canvas.publication.modal.686f9893')}
                            />
                        )}
                        <div className="studio-publication__media-actions">
                            <StudioCanvasTooltip
                                title={translate('components.studio.shell.studio.canvas.publication.modal.54b5c849', {
                                    p0: label ?? ''
                                })}
                            >
                                <Button
                                    type="text"
                                    className="studio-publication__media-action"
                                    aria-label={translate(
                                        'components.studio.shell.studio.canvas.publication.modal.54b5c849',
                                        {p0: label ?? ''}
                                    )}
                                    icon={<EditOutlined />}
                                    disabled={disabled}
                                    onClick={() => setPicker(type)}
                                />
                            </StudioCanvasTooltip>
                            <StudioCanvasTooltip
                                title={translate('components.studio.shell.studio.canvas.publication.modal.307d4e59', {
                                    p0: label ?? ''
                                })}
                            >
                                <Button
                                    type="text"
                                    className="studio-publication__media-action"
                                    aria-label={translate(
                                        'components.studio.shell.studio.canvas.publication.modal.307d4e59',
                                        {p0: label ?? ''}
                                    )}
                                    icon={<DeleteOutlined />}
                                    disabled={disabled}
                                    onClick={() => (type === 'VIDEO' ? setVideo(null) : setCover(null))}
                                />
                            </StudioCanvasTooltip>
                        </div>
                    </div>
                ) : (
                    <button
                        type="button"
                        className="studio-publication__add"
                        disabled={disabled}
                        onClick={() => setPicker(type)}
                    >
                        <PlusOutlined aria-hidden />
                        <span>
                            {translate('components.studio.shell.studio.canvas.publication.modal.078d22e3', {
                                p0: label ?? ''
                            })}
                        </span>
                    </button>
                )}
            </div>
        )
    }

    return (
        <>
            {confirmationContext}
            {feedbackContext}
            <Modal
                open
                title={
                    historyOpen ? (
                        translate('components.studio.shell.studio.canvas.publication.modal.307eab65')
                    ) : (
                        <div className="studio-publication__title">
                            <span>{translate('components.studio.shell.studio.canvas.publication.modal.9808817b')}</span>
                            <Button
                                type="text"
                                size="small"
                                disabled={submitting}
                                onClick={() => {
                                    setHistoryOpen(true)
                                    void loadVersions()
                                }}
                            >
                                {translate('components.studio.shell.studio.canvas.publication.modal.307eab65')}
                            </Button>
                        </div>
                    )
                }
                width={680}
                centered
                className="studio-publication-modal"
                wrapClassName="studio-publication-modal-wrap"
                mask={{closable: !submitting && !picker}}
                closable={!submitting && !picker}
                keyboard={!submitting && !picker}
                onCancel={() => onOpenChange(false)}
                footer={
                    <>
                        {!historyOpen && <PublicationFormFeedback error={error} pending={!!pending && !submitting} />}
                        <div className="studio-publication__footer">
                            {historyOpen ? (
                                <Button
                                    onClick={() => {
                                        setHistoryOpen(false)
                                        void load()
                                    }}
                                >
                                    {translate('components.studio.shell.studio.canvas.publication.modal.ec9a353f')}
                                </Button>
                            ) : (
                                <>
                                    <Button disabled={submitting || !!picker} onClick={() => onOpenChange(false)}>
                                        {translate('components.studio.shell.studio.canvas.publication.modal.000894d0')}
                                    </Button>
                                    <StudioCanvasTooltip
                                        title={
                                            blocked
                                                ? state?.pendingId
                                                    ? translate(
                                                          'components.studio.shell.studio.canvas.publication.modal.f2086810'
                                                      )
                                                    : translate(
                                                          'components.studio.shell.studio.canvas.publication.modal.5aed9ea3'
                                                      )
                                                : undefined
                                        }
                                    >
                                        <Button
                                            type="primary"
                                            aria-label={
                                                pending
                                                    ? translate(
                                                          'components.studio.shell.studio.canvas.publication.modal.bebfa3f7'
                                                      )
                                                    : publicCanvas
                                                      ? translate(
                                                            'components.studio.shell.studio.canvas.publication.modal.50b697e3'
                                                        )
                                                      : translate(
                                                            'components.studio.shell.studio.canvas.publication.modal.682064f0'
                                                        )
                                            }
                                            aria-busy={submitting}
                                            loading={submitting}
                                            disabled={loading || blocked || !!picker}
                                            onClick={() => void submit()}
                                        >
                                            {pending
                                                ? translate(
                                                      'components.studio.shell.studio.canvas.publication.modal.bebfa3f7'
                                                  )
                                                : publicCanvas
                                                  ? translate(
                                                        'components.studio.shell.studio.canvas.publication.modal.50b697e3'
                                                    )
                                                  : translate(
                                                        'components.studio.shell.studio.canvas.publication.modal.682064f0'
                                                    )}
                                        </Button>
                                    </StudioCanvasTooltip>
                                </>
                            )}
                        </div>
                    </>
                }
            >
                {historyOpen ? (
                    <StudioPublicationHistory
                        versions={versions}
                        loading={versionsLoading}
                        error={historyError}
                        onRetry={() => void loadVersions()}
                    />
                ) : null}
                <div className="studio-publication" hidden={historyOpen} aria-busy={loading || submitting}>
                    <p className="studio-publication__hint">
                        {translate('components.studio.shell.studio.canvas.publication.modal.0cb19e01')}
                    </p>
                    {loading ? (
                        <p role="status">
                            {translate('components.studio.shell.studio.canvas.publication.modal.41ad2332')}
                        </p>
                    ) : (
                        <>
                            {state && (
                                <div className="studio-publication__notice">
                                    <PublicationSummary state={state} />
                                    {state.isPublic || state.pendingId ? (
                                        <div style={{display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 8}}>
                                            {state.isPublic && (
                                                <Button disabled={disabled} onClick={() => confirmChange('WITHDRAW')}>
                                                    {translate(
                                                        'components.studio.shell.studio.canvas.publication.modal.201456f7'
                                                    )}
                                                </Button>
                                            )}
                                            {state.isPublic && state.allowCopy && (
                                                <Button
                                                    disabled={disabled}
                                                    onClick={() => confirmChange('DISABLE_COPY')}
                                                >
                                                    {translate(
                                                        'components.studio.shell.studio.canvas.publication.modal.ca1bc4d4'
                                                    )}
                                                </Button>
                                            )}
                                            {state.pendingId && (
                                                <Button
                                                    disabled={disabled}
                                                    onClick={() => confirmChange('CANCEL_REVIEW')}
                                                >
                                                    {translate(
                                                        'components.studio.shell.studio.canvas.publication.modal.b0596811'
                                                    )}
                                                </Button>
                                            )}
                                        </div>
                                    ) : null}
                                </div>
                            )}
                            <div className="studio-publication__field">
                                <label htmlFor="studio-publication-name" className="studio-publication__label">
                                    {translate('components.studio.shell.studio.canvas.publication.modal.f2edadc7')}
                                </label>
                                <Input
                                    id="studio-publication-name"
                                    value={projectName}
                                    maxLength={100}
                                    disabled={disabled}
                                    onChange={(e) => setProjectName(e.target.value)}
                                    placeholder={project.projectName}
                                />
                            </div>
                            {state?.pendingId && !pending && (
                                <p role="status" className="studio-publication__notice">
                                    {translate('components.studio.shell.studio.canvas.publication.modal.e7fda878')}
                                </p>
                            )}
                            <div className="studio-publication__media-grid">
                                {mediaField('VIDEO', video)}
                                {mediaField('IMAGE', cover)}
                            </div>
                            <div className="studio-publication__field">
                                <label className="studio-publication__label" htmlFor="studio-publication-desc">
                                    {translate('components.studio.shell.studio.canvas.publication.modal.67e74afc')}
                                    {publicCanvas && <span aria-hidden> *</span>}
                                </label>
                                <Input.TextArea
                                    id="studio-publication-desc"
                                    value={description}
                                    onChange={(event) => setDescription(event.target.value)}
                                    classNames={{root: 'studio-publication__description'}}
                                    styles={{
                                        root: {
                                            background: 'var(--studio-ui-field)',
                                            color: 'var(--studio-ui-text)'
                                        },
                                        textarea: {
                                            color: 'var(--studio-ui-text)',
                                            background: 'transparent'
                                        },
                                        count: {color: 'var(--studio-ui-muted)'}
                                    }}
                                    disabled={disabled}
                                    maxLength={500}
                                    rows={4}
                                    showCount
                                    placeholder={translate(
                                        'components.studio.shell.studio.canvas.publication.modal.5f1dea86'
                                    )}
                                />
                            </div>
                            <div className="studio-publication__permission">
                                <div>
                                    <strong>
                                        {translate('components.studio.shell.studio.canvas.publication.modal.5a525328')}
                                    </strong>
                                    <p className="studio-publication__hint">
                                        {translate('components.studio.shell.studio.canvas.publication.modal.04793c15')}
                                    </p>
                                </div>
                                <Switch
                                    checked={publicCanvas}
                                    disabled={disabled}
                                    onChange={setPublicCanvas}
                                    aria-label={translate(
                                        'components.studio.shell.studio.canvas.publication.modal.5a525328'
                                    )}
                                />
                            </div>
                            <div className="studio-publication__permission">
                                <div>
                                    <strong>
                                        {translate('components.studio.shell.studio.canvas.publication.modal.6da38357')}
                                    </strong>
                                    <p className="studio-publication__hint">
                                        {translate('components.studio.shell.studio.canvas.publication.modal.66805cfc')}
                                    </p>
                                </div>
                                <Switch
                                    checked={allowCopy}
                                    disabled={disabled}
                                    onChange={setAllowCopy}
                                    aria-label={translate(
                                        'components.studio.shell.studio.canvas.publication.modal.6da38357'
                                    )}
                                />
                            </div>
                        </>
                    )}
                    {!loading && !state && (
                        <Button
                            onClick={() => {
                                setLoading(true)
                                setError('')
                                void load()
                            }}
                        >
                            {translate('components.studio.shell.studio.canvas.publication.modal.ca03b1cf')}
                        </Button>
                    )}
                </div>
            </Modal>
            {picker && (
                <StudioCanvasPublicationMediaPicker
                    key={picker}
                    type={picker}
                    runtime={runtime}
                    video={video?.resource}
                    onClose={() => setPicker(null)}
                    onSelect={(selection) => {
                        if (picker === 'VIDEO') setVideo(selection)
                        else setCover(selection)
                        setError('')
                        setPicker(null)
                    }}
                />
            )}
        </>
    )
}
