'use client'
import {useTranslation} from '@/locales'
import {digestSha256Hex} from '@/utils/sha256'
import {useEffect, useMemo, useState} from 'react'
import {Modal} from 'antd'
import {createPrevizWorkspaceApi} from '@/utils/previz/remote-workspace'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'

export function PrevizPreviewResult({projectId, stepId}: {projectId: string; stepId: string}) {
    const translate = useTranslation()
    const api = useMemo(createPrevizWorkspaceApi, [projectId])
    const [open, setOpen] = useState(false),
        [image, setImage] = useState(''),
        [error, setError] = useState('')
    const [description, setDescription] = useState('')
    const [zoom, setZoom] = useState(false)
    useEffect(() => {
        if (!open) return
        let active = true,
            url = ''
        setError('')
        void (async () => {
            const result = await api.previewResult(projectId, stepId)
            if (result.projectId !== projectId)
                throw new Error(translate('components.previz.previz.preview.result.1d5a95a5'))
            const media = await api.referenceImage(projectId, result.imageId)
            const maxPreviewBytes = 16 * 1024 * 1024
            if (
                media.contentBase64.length > Math.ceil(maxPreviewBytes / 3) * 4 ||
                !['image/png', 'image/jpeg'].includes(media.mimeType)
            )
                throw new Error(translate('components.previz.previz.preview.result.a07e4d72'))
            const bytes = Uint8Array.from(atob(media.contentBase64), (char) => char.charCodeAt(0))
            if (bytes.length > maxPreviewBytes)
                throw new Error(translate('components.previz.previz.preview.result.255b2cc5'))
            const digest = await digestSha256Hex(bytes)
            if (digest !== result.sha256 || digest !== media.sha256)
                throw new Error(translate('components.previz.previz.preview.result.4235dd7e'))
            if (!active) return
            url = URL.createObjectURL(new Blob([bytes], {type: media.mimeType}))
            setImage(url)
            setDescription(
                translate('components.previz.previz.preview.result.f99d2043', {
                    p0: result.width ?? '',
                    p1: result.height ?? '',
                    p2: result.actualTime.toFixed(2) ?? '',
                    p3: result.cameraId ? ` · ${result.cameraId}` : '',
                    p4:
                        (result.addedPreviewLight
                            ? translate('components.previz.previz.preview.result.90765094')
                            : '') ?? ''
                })
            )
        })().catch((failure) => {
            if (active) setError(assistantErrorMessage(failure))
        })
        return () => {
            active = false
            if (url) URL.revokeObjectURL(url)
            setImage('')
        }
    }, [api, projectId, stepId, open])
    return (
        <details
            open={open}
            onToggle={(event) => {
                setOpen(event.currentTarget.open)
                if (!event.currentTarget.open) setZoom(false)
            }}
        >
            <summary>{translate('components.previz.previz.preview.result.d357ffdd')}</summary>
            {image ? (
                <>
                    <button
                        type="button"
                        aria-label={translate('components.previz.previz.preview.result.d79efde5')}
                        onClick={() => setZoom(true)}
                        style={{
                            display: 'block',
                            padding: 0,
                            border: 0,
                            background: 'transparent',
                            cursor: 'zoom-in',
                            maxWidth: '100%'
                        }}
                    >
                        <img
                            src={image}
                            alt={translate('components.previz.previz.preview.result.0489a8f0')}
                            style={{display: 'block', maxWidth: '100%', width: 320, height: 'auto'}}
                        />
                    </button>
                    <p>{description}</p>
                    <Modal
                        title={translate('components.previz.previz.preview.result.d357ffdd')}
                        open={zoom}
                        onCancel={() => setZoom(false)}
                        footer={null}
                        width="min(960px, 94vw)"
                        rootClassName="pv-modal"
                    >
                        <img
                            src={image}
                            alt={translate('components.previz.previz.preview.result.90a6121d')}
                            style={{
                                display: 'block',
                                margin: 'auto',
                                maxWidth: '100%',
                                maxHeight: '75vh',
                                width: 'auto',
                                height: 'auto'
                            }}
                        />
                        <p>{description}</p>
                    </Modal>
                </>
            ) : !error ? (
                <p role="status">{translate('components.previz.previz.preview.result.1fe6ae68')}</p>
            ) : null}
            {error ? <p role="alert">{error}</p> : null}
            <p>{translate('components.previz.previz.preview.result.a3d6d218')}</p>
        </details>
    )
}
