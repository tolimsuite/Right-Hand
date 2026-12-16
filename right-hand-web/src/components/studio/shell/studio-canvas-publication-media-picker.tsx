'use client'

import {useTranslation} from '@/locales'
import {type ChangeEvent, useEffect, useRef, useState} from 'react'
import {Button, InputNumber, Modal} from 'antd'
import {captureCanvasVideoFrame as captureStudioCanvasVideoFrame} from '@/utils/studio/canvas-video-frame-capture'
import {fetchCanvasPublicationFile} from '@/utils/canvas/canvas-publication-files'
import {UploadOutlined} from '@ant-design/icons'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import type {CanvasResource} from '@/types/canvas-api'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {apiErrorMessage} from '@/utils/api-error'
import {nodeToComposerRef as studioNodeToComposerRef} from '@/utils/studio/reference-picker'
import {
    canvasPublicationMediaNodes,
    type CanvasPublicationMediaType,
    canvasPublicationSourceKey
} from '@/utils/canvas/canvas-publication-media'
import {checkFileAgainstUploadLimits} from '@/utils/upload-limit-check'
import {loadPublicConfig} from '@/hooks/use-auth-public-config'
import {canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

export interface CanvasPublicationMediaSelection {
    resource: CanvasResource
    nodeId?: string
    sourceKey?: string
}

export function StudioCanvasPublicationMediaPicker({
    type,
    runtime,
    onClose,
    onSelect,
    video
}: {
    type: CanvasPublicationMediaType
    runtime: CanvasProjectWorkspaceRuntime
    onClose: () => void
    onSelect: (selection: CanvasPublicationMediaSelection) => void
    video?: CanvasResource | null
}) {
    const translate = useTranslation()
    const nodes = useStudioUiStore((state) => state.nodes)
    const [tab, setTab] = useState<'canvas' | 'upload' | 'frame'>('canvas')
    const [seconds, setSeconds] = useState(0)
    const tabs = type === 'IMAGE' && video ? (['canvas', 'upload', 'frame'] as const) : (['canvas', 'upload'] as const)
    const [working, setWorking] = useState(false)
    const [error, setError] = useState('')
    const inputRef = useRef<HTMLInputElement>(null)
    const activeRef = useRef(true)
    const workingRef = useRef(false)
    const scope = useRef(useStudioUiStore.getState().scopeKey).current
    const identity = useRef(canvasQuoteIdentity()).current
    const label =
        type === 'VIDEO'
            ? translate('components.studio.shell.studio.canvas.publication.media.picker.f0387568')
            : translate('components.studio.shell.studio.canvas.publication.media.picker.f164239b')
    const candidates = canvasPublicationMediaNodes(nodes, type)
    const current = () =>
        activeRef.current && useStudioUiStore.getState().scopeKey === scope && canvasQuoteIdentity() === identity
    useEffect(() => {
        activeRef.current = true
        return () => {
            activeRef.current = false
        }
    }, [])

    async function run(resolve: () => Promise<CanvasPublicationMediaSelection>) {
        if (workingRef.current || !current()) return
        workingRef.current = true
        setWorking(true)
        setError('')
        try {
            const selection = await resolve()
            if (!current()) return
            if (
                selection.resource.mediaType !== type ||
                !selection.resource.resourceId ||
                !selection.resource.resourceUrl
            ) {
                throw new Error(
                    translate('components.studio.shell.studio.canvas.publication.media.picker.2a333f5a', {
                        p0: label ?? ''
                    })
                )
            }
            onSelect(selection)
        } catch (error) {
            if (current())
                setError(
                    apiErrorMessage(
                        error,
                        translate('components.studio.shell.studio.canvas.publication.media.picker.1fb3883b', {
                            p0: label ?? ''
                        })
                    )
                )
        } finally {
            workingRef.current = false
            if (current()) setWorking(false)
        }
    }

    async function upload(event: ChangeEvent<HTMLInputElement>) {
        const file = event.target.files?.[0]
        event.target.value = ''
        if (!file || workingRef.current) return
        if (!file.type.startsWith(type === 'VIDEO' ? 'video/' : 'image/')) {
            setError(
                translate('components.studio.shell.studio.canvas.publication.media.picker.febb3137', {
                    p0:
                        (type === 'VIDEO'
                            ? translate('components.studio.shell.studio.canvas.publication.media.picker.f0387568')
                            : translate('components.studio.shell.studio.canvas.publication.media.picker.1f7ddfb7')) ??
                        ''
                })
            )
            return
        }
        await run(async () => {
            const config = await loadPublicConfig()
            const check = checkFileAgainstUploadLimits(file, config?.upload ?? null)
            if (!check.ok) throw new Error(check.message)
            if (!current())
                throw new Error(translate('components.studio.shell.studio.canvas.publication.media.picker.2e2843f5'))
            return {resource: await runtime.uploadResource(file, type)}
        })
    }

    return (
        <Modal
            open
            title={translate('components.studio.shell.studio.canvas.publication.media.picker.71f46ec6', {
                p0: label ?? ''
            })}
            width={620}
            centered
            destroyOnHidden
            className="studio-publication-picker"
            wrapClassName="studio-publication-modal-wrap"
            footer={null}
            mask={{closable: !working}}
            closable={!working}
            keyboard={!working}
            onCancel={onClose}
        >
            <div
                className="studio-publication-picker__tabs"
                role="tablist"
                aria-label={translate('components.studio.shell.studio.canvas.publication.media.picker.14af07ec', {
                    p0: label ?? ''
                })}
            >
                {tabs.map((value) => (
                    <button
                        key={value}
                        type="button"
                        role="tab"
                        id={`publication-${type}-${value}`}
                        aria-controls={`publication-${type}-panel`}
                        aria-selected={tab === value}
                        tabIndex={tab === value ? 0 : -1}
                        onKeyDown={(event) => {
                            if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key) || working) return
                            event.preventDefault()
                            const index = tabs.findIndex((item) => item === tab)
                            const next =
                                event.key === 'Home'
                                    ? tabs[0]
                                    : event.key === 'End'
                                      ? tabs[tabs.length - 1]
                                      : tabs[
                                            (index + (event.key === 'ArrowRight' ? 1 : -1) + tabs.length) % tabs.length
                                        ]
                            setTab(next)
                            setError('')
                            const buttons = event.currentTarget.parentElement?.querySelectorAll('button')
                            buttons?.[tabs.findIndex((item) => item === next)]?.focus()
                        }}
                        disabled={working}
                        onClick={() => {
                            setTab(value)
                            setError('')
                        }}
                    >
                        {value === 'canvas'
                            ? translate('components.studio.shell.studio.canvas.publication.media.picker.9ee3843f')
                            : value === 'upload'
                              ? translate('components.studio.shell.studio.canvas.publication.media.picker.8bf3f6b3')
                              : translate('components.studio.shell.studio.canvas.publication.media.picker.0608087d')}
                    </button>
                ))}
            </div>
            <div
                role="tabpanel"
                id={`publication-${type}-panel`}
                aria-labelledby={`publication-${type}-${tab}`}
                aria-busy={working}
            >
                {tab === 'canvas' ? (
                    <>
                        <p className="studio-publication__hint">
                            {translate('components.studio.shell.studio.canvas.publication.media.picker.9575d577', {
                                p0:
                                    (type === 'VIDEO'
                                        ? translate(
                                              'components.studio.shell.studio.canvas.publication.media.picker.f0387568'
                                          )
                                        : translate(
                                              'components.studio.shell.studio.canvas.publication.media.picker.1f7ddfb7'
                                          )) ?? ''
                            })}
                        </p>
                        {candidates.length ? (
                            <div className="studio-publication-picker__grid">
                                {candidates.map((node) => (
                                    <StudioCanvasTooltip key={node.id} title={node.data.title}>
                                        <button
                                            type="button"
                                            className="studio-publication-picker__item"
                                            disabled={working}
                                            aria-label={translate(
                                                'components.studio.shell.studio.canvas.publication.media.picker.b6fbaa47',
                                                {
                                                    p0: label ?? '',
                                                    p1: node.data.title ?? ''
                                                }
                                            )}
                                            onClick={() =>
                                                void run(async () => {
                                                    const sourceKey = canvasPublicationSourceKey(node)
                                                    const isCurrent = () => {
                                                        const latest = useStudioUiStore
                                                            .getState()
                                                            .nodes.find((item) => item.id === node.id)
                                                        return (
                                                            current() &&
                                                            !!latest &&
                                                            canvasPublicationSourceKey(latest) === sourceKey
                                                        )
                                                    }
                                                    const resource = await runtime.resolveResourceReference(
                                                        {
                                                            ...studioNodeToComposerRef(node),
                                                            mediaKind: type === 'VIDEO' ? 'video' : 'image'
                                                        },
                                                        {isCurrent}
                                                    )
                                                    if (!isCurrent())
                                                        throw new Error(
                                                            translate(
                                                                'components.studio.shell.studio.canvas.publication.media.picker.ed0ffa60'
                                                            )
                                                        )
                                                    return {resource, nodeId: node.id, sourceKey}
                                                })
                                            }
                                        >
                                            {type === 'VIDEO' ? (
                                                <video src={node.data.mediaUrl} preload="metadata" muted playsInline />
                                            ) : (
                                                <img src={node.data.mediaUrl} alt="" loading="lazy" />
                                            )}
                                            <span>
                                                {node.data.title ||
                                                    translate(
                                                        'components.studio.shell.studio.canvas.publication.media.picker.2c8382e5',
                                                        {p0: label ?? ''}
                                                    )}
                                            </span>
                                        </button>
                                    </StudioCanvasTooltip>
                                ))}
                            </div>
                        ) : (
                            <div className="studio-publication-picker__empty">
                                {translate('components.studio.shell.studio.canvas.publication.media.picker.6a6aab06', {
                                    p0:
                                        (type === 'VIDEO'
                                            ? translate(
                                                  'components.studio.shell.studio.canvas.publication.media.picker.f0387568'
                                              )
                                            : translate(
                                                  'components.studio.shell.studio.canvas.publication.media.picker.1f7ddfb7'
                                              )) ?? ''
                                })}
                            </div>
                        )}
                    </>
                ) : tab === 'frame' && video ? (
                    <div className="studio-publication-picker__upload">
                        <p>{translate('components.studio.shell.studio.canvas.publication.media.picker.d7972ef1')}</p>
                        <label>
                            {translate('components.studio.shell.studio.canvas.publication.media.picker.79afc341')}
                            <InputNumber
                                min={0}
                                step={0.1}
                                value={seconds}
                                disabled={working}
                                onChange={(v) => setSeconds(v || 0)}
                            />
                        </label>
                        <Button
                            disabled={working}
                            loading={working}
                            onClick={() =>
                                void run(async () => {
                                    const blob = await fetchCanvasPublicationFile(video.resourceUrl)
                                    if (!current())
                                        throw new Error(
                                            translate(
                                                'components.studio.shell.studio.canvas.publication.media.picker.922b1598'
                                            )
                                        )
                                    const source = URL.createObjectURL(blob)
                                    try {
                                        const file = await captureStudioCanvasVideoFrame(
                                            source,
                                            seconds,
                                            'publication-cover.png'
                                        )
                                        if (!current())
                                            throw new Error(
                                                translate(
                                                    'components.studio.shell.studio.canvas.publication.media.picker.922b1598'
                                                )
                                            )
                                        return {
                                            resource: await runtime.uploadResource(file, 'IMAGE')
                                        }
                                    } finally {
                                        URL.revokeObjectURL(source)
                                    }
                                })
                            }
                        >
                            {translate('components.studio.shell.studio.canvas.publication.media.picker.948f5faf')}
                        </Button>
                    </div>
                ) : (
                    <div className="studio-publication-picker__upload">
                        <UploadOutlined aria-hidden />
                        <p>
                            {translate('components.studio.shell.studio.canvas.publication.media.picker.3a66b4cb', {
                                p0:
                                    (type === 'VIDEO'
                                        ? translate(
                                              'components.studio.shell.studio.canvas.publication.media.picker.f0387568'
                                          )
                                        : translate(
                                              'components.studio.shell.studio.canvas.publication.media.picker.1f7ddfb7'
                                          )) ?? '',
                                p1: label ?? ''
                            })}
                        </p>
                        <Button disabled={working} loading={working} onClick={() => inputRef.current?.click()}>
                            {translate('components.studio.shell.studio.canvas.publication.media.picker.574ee5a1', {
                                p0:
                                    (type === 'VIDEO'
                                        ? translate(
                                              'components.studio.shell.studio.canvas.publication.media.picker.f0387568'
                                          )
                                        : translate(
                                              'components.studio.shell.studio.canvas.publication.media.picker.1f7ddfb7'
                                          )) ?? ''
                            })}
                        </Button>
                        <input
                            ref={inputRef}
                            type="file"
                            accept={type === 'VIDEO' ? 'video/*' : 'image/*'}
                            hidden
                            onChange={(event) => void upload(event)}
                        />
                    </div>
                )}
            </div>
            {working && (
                <p role="status" className="studio-publication__hint">
                    {translate('components.studio.shell.studio.canvas.publication.media.picker.a1a2f0a0', {
                        p0: label ?? ''
                    })}
                </p>
            )}
            {error && (
                <p role="alert" className="studio-publication__error">
                    {error}
                </p>
            )}
        </Modal>
    )
}
