'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {FileImageOutlined, FileTextOutlined, PlusOutlined} from '@ant-design/icons'
import {CanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import type {AssistantContextRef} from '@/types/assistant-api'
import {createPrevizWorkspaceApi} from '@/utils/previz/remote-workspace'
import {preparePrevizReferenceImage} from '@/utils/previz/reference-image'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'

type ImageRef = Extract<AssistantContextRef, {kind: 'PREVIZ_IMAGE'}>

export function PrevizComposerAttachments({
    projectId,
    disabled,
    images,
    onChange,
    onBusyChange,
    openDocuments
}: {
    projectId: string
    disabled: boolean
    images: ImageRef[]
    onChange: (images: ImageRef[]) => void
    onBusyChange: (busy: boolean) => void
    openDocuments: () => void
}) {
    const translate = useTranslation()
    const input = useRef<HTMLInputElement>(null)
    const lock = useRef(false)
    const alive = useRef(true)
    useEffect(() => {
        alive.current = true
        return () => {
            alive.current = false
        }
    }, [])
    const [busy, setBusy] = useState(false)
    const [menuOpen, setMenuOpen] = useState(false)
    const [error, setError] = useState('')
    const upload = async (file?: File) => {
        if (!file || lock.current || disabled) return
        lock.current = true
        setBusy(true)
        onBusyChange(true)
        setError('')
        const api = createPrevizWorkspaceApi()
        try {
            if (images.length >= 4) throw new Error(translate('components.previz.previz.composer.attachments.f713134f'))
            const contentBase64 = await preparePrevizReferenceImage(file)
            if (!alive.current) return
            const saved = await api.saveReferenceImage(projectId, contentBase64)
            if (!alive.current) return
            if (!images.some((image) => image.objectId === saved.objectId))
                onChange([
                    ...images,
                    {
                        kind: 'PREVIZ_IMAGE',
                        previzProjectId: projectId,
                        objectId: saved.objectId,
                        contentHash: saved.contentHash,
                        label: file.name.slice(0, 100)
                    }
                ])
        } catch (failure) {
            if (alive.current) setError(assistantErrorMessage(failure))
        } finally {
            lock.current = false
            if (alive.current) {
                setBusy(false)
                onBusyChange(false)
                if (input.current) input.current.value = ''
            }
        }
    }
    return (
        <>
            <input
                ref={input}
                type="file"
                aria-label={translate('components.previz.previz.composer.attachments.16762d3c')}
                accept="image/png,image/jpeg,image/webp"
                hidden
                onChange={(event) => void upload(event.target.files?.[0])}
            />
            {images.length > 0 || busy || error ? (
                <div className="pv-composer-references">
                    {busy ? (
                        <span role="status">{translate('components.previz.previz.composer.attachments.d330efe2')}</span>
                    ) : null}
                    {images.map((image) => (
                        <button
                            key={image.objectId}
                            type="button"
                            disabled={disabled || busy}
                            aria-label={translate('components.previz.previz.composer.attachments.15228c80', {
                                p0: image.label ?? ''
                            })}
                            onClick={() => onChange(images.filter((item) => item.objectId !== image.objectId))}
                        >
                            <FileImageOutlined /> <span>{image.label}</span> ×
                        </button>
                    ))}
                    {error ? <p role="alert">{error}</p> : null}
                </div>
            ) : null}
            <div className="pv-composer-attachment-trigger">
                <CanvasDropdownPopover
                    open={menuOpen}
                    onOpenChange={setMenuOpen}
                    placement="topLeft"
                    ariaLabel={translate('components.previz.previz.composer.attachments.610a428a')}
                    items={[
                        {
                            key: 'image',
                            label: translate('components.previz.previz.composer.attachments.6def279f'),
                            icon: <FileImageOutlined />,
                            disabled: disabled || busy || images.length >= 4,
                            disabledHint:
                                images.length >= 4
                                    ? translate('components.previz.previz.composer.attachments.d5b0e892')
                                    : undefined
                        },
                        {
                            key: 'document',
                            label: translate('components.previz.previz.composer.attachments.3a05d313'),
                            icon: <FileTextOutlined />,
                            disabled: disabled || busy
                        }
                    ]}
                    onSelect={(key) => {
                        if (key === 'image') input.current?.click()
                        else openDocuments()
                    }}
                    trigger={
                        <CanvasTooltip title={translate('components.previz.previz.composer.attachments.4884f540')}>
                            <button
                                type="button"
                                className="pv-composer-add"
                                aria-label={translate('components.previz.previz.composer.attachments.610a428a')}
                                aria-haspopup="menu"
                                aria-expanded={menuOpen}
                                disabled={disabled || busy}
                            >
                                <PlusOutlined />
                            </button>
                        </CanvasTooltip>
                    }
                />
            </div>
        </>
    )
}
