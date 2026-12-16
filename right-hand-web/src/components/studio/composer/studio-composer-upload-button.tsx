'use client'

import {useTranslation} from '@/locales'
import {type ChangeEvent, useEffect, useRef, useState} from 'react'
import {LoadingOutlined, UploadOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {apiErrorMessage} from '@/utils/api-error'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode, ComposerRef as StudioComposerRef} from '@/types'
import {uploadImageToOssWithToast, uploadVideoToOssWithToast} from '@/utils/oss-upload'
import {
    appendComposerRefInstance,
    replaceVideoReference as replaceStudioVideoReference
} from '@/utils/studio/composer-refs'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'

export function StudioComposerUploadButton({
    node,
    replaceRef
}: {
    node: StudioCanvasNode
    replaceRef?: Pick<StudioComposerRef, 'id' | 'assetId' | 'previewUrl'>
}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const disabledReason = canvasRuntime?.attachmentUploadDisabledReason ?? ''
    const inputRef = useRef<HTMLInputElement>(null)
    const inFlight = useRef(false)
    const mounted = useRef(true)
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const [progress, setProgress] = useState<number | null>(null)
    useEffect(() => {
        mounted.current = true
        return () => {
            mounted.current = false
        }
    }, [])
    const accept = replaceRef
        ? 'image/jpeg,image/png,image/webp'
        : node.data.kind === 'video'
          ? 'image/jpeg,image/png,image/webp,video/mp4,video/webm,video/quicktime'
          : node.data.kind === 'image'
            ? 'image/jpeg,image/png,image/webp'
            : '.txt,.md,.markdown,text/plain,text/markdown'

    const handleFile = async (event: ChangeEvent<HTMLInputElement>) => {
        const file = event.target.files?.[0]
        event.target.value = ''
        if (!file || inFlight.current || disabledReason) return
        const scopeKey = useStudioUiStore.getState().scopeKey
        const targetId = node.id,
            targetKind = node.data.kind
        const currentTarget = () => {
            const store = useStudioUiStore.getState()
            return store.scopeKey === scopeKey
                ? store.nodes.find((item) => item.id === targetId && item.data.kind === targetKind)
                : undefined
        }
        inFlight.current = true
        setProgress(0)
        try {
            if (targetKind !== 'image' && targetKind !== 'video') {
                if (canvasRuntime && targetKind === 'text') {
                    await canvasRuntime.importNodeText(targetId, file)
                } else {
                    if (file.size > 2 * 1024 * 1024)
                        throw new Error(translate('components.studio.composer.studio.composer.upload.button.07c6f74b'))
                    const content = (await file.text()).trim()
                    if (!content)
                        throw new Error(translate('components.studio.composer.studio.composer.upload.button.e17e12ef'))
                    const target = currentTarget()
                    if (!target) return
                    if (
                        target.data.prompt !== node.data.prompt ||
                        target.data.documentContent !== node.data.documentContent
                    ) {
                        throw new Error(translate('components.studio.composer.studio.composer.upload.button.145b930e'))
                    }
                    if (canvasRuntime)
                        updateNodeData(targetId, {
                            documentContent: content,
                            mediaKind: 'text',
                            status: 'success'
                        })
                    else {
                        const existing = target.data.status === 'empty' ? '' : target.data.prompt
                        const prompt = `${existing}\n${content}`.trim()
                        updateNodeData(targetId, {prompt, resultSummary: prompt, mediaKind: 'text', status: 'success'})
                    }
                }
                return
            }
            const mediaKind = file.type.startsWith('video/') ? 'video' : 'image'
            const resource = canvasRuntime
                ? await canvasRuntime.uploadResource(file, mediaKind === 'video' ? 'VIDEO' : 'IMAGE')
                : null
            const reportProgress = (value: number) => {
                if (mounted.current && currentTarget()) setProgress(value)
            }
            const previewUrl = canvasRuntime
                ? resource?.resourceUrl
                : mediaKind === 'video'
                  ? await uploadVideoToOssWithToast(file, reportProgress)
                  : await uploadImageToOssWithToast(file, reportProgress)
            if (!previewUrl)
                throw new Error(translate('components.studio.composer.studio.composer.upload.button.89fe8885'))
            const target = currentTarget()
            if (!target) return
            const base: Omit<StudioComposerRef, 'id'> = {
                kind: 'upload',
                ...(resource ? {assetId: String(resource.resourceId)} : {}),
                title: file.name,
                mediaKind,
                previewUrl,
                sourceKey: `upload:${file.name}:${file.lastModified}`,
                channel: 'attachment'
            }
            if (replaceRef) {
                const refs = target.data.composerRefs ?? []
                const previous = refs.find((ref) => ref.id === replaceRef.id)
                if (
                    !previous ||
                    previous.nodeId ||
                    previous.assetId !== replaceRef.assetId ||
                    previous.previewUrl !== replaceRef.previewUrl
                ) {
                    throw new Error(translate('components.studio.composer.studio.composer.upload.button.fb9a469b'))
                }
                updateNodeData(target.id, {
                    composerRefs: refs.map((ref) => (ref === previous ? {...ref, ...base} : ref)),
                    ...(resource
                        ? {
                              canvasResourceIds: [
                                  ...new Set([
                                      ...(target.data.canvasResourceIds ?? []).map(String),
                                      String(resource.resourceId)
                                  ])
                              ]
                          }
                        : {})
                })
            } else {
                const appended = appendComposerRefInstance(target.data.composerRefs, base)
                const attachment =
                    targetKind === 'video'
                        ? replaceStudioVideoReference(appended.refs, target.data.generationOptions ?? {}, appended.ref)
                        : {composerRefs: appended.refs}
                updateNodeData(targetId, {
                    ...attachment,
                    ...(resource
                        ? {
                              canvasResourceIds: [
                                  ...new Set([
                                      ...(target.data.canvasResourceIds ?? []).map(String),
                                      String(resource.resourceId)
                                  ])
                              ]
                          }
                        : {})
                })
            }
            if (canvasRuntime) {
                try {
                    await canvasRuntime.saveNow()
                } catch (error) {
                    throw new Error(
                        translate('components.studio.composer.studio.composer.upload.button.ad0c2fe6', {
                            p0:
                                apiErrorMessage(
                                    error,
                                    translate('components.studio.composer.studio.composer.upload.button.d92b4e90')
                                ) ?? ''
                        })
                    )
                }
            }
        } catch (error: unknown) {
            if (currentTarget())
                message.error(
                    (error as Error)?.message ||
                        translate('components.studio.composer.studio.composer.upload.button.34e94dbe')
                )
        } finally {
            inFlight.current = false
            if (mounted.current) setProgress(null)
        }
    }

    return (
        <>
            {replaceRef ? (
                <button
                    type="button"
                    disabled={progress !== null || Boolean(disabledReason)}
                    onClick={() => inputRef.current?.click()}
                >
                    {progress == null
                        ? translate('components.studio.composer.studio.composer.upload.button.e7328092')
                        : translate('components.studio.composer.studio.composer.upload.button.76759768')}
                </button>
            ) : (
                <StudioCanvasTooltip
                    title={
                        disabledReason ||
                        (progress == null
                            ? translate('components.studio.composer.studio.composer.upload.button.58b189f4')
                            : translate('components.studio.composer.studio.composer.upload.button.bdc9a579', {
                                  p0: Math.round(progress) ?? ''
                              }))
                    }
                >
                    <button
                        type="button"
                        className="studio-composer__upload"
                        disabled={progress !== null || Boolean(disabledReason)}
                        onClick={() => inputRef.current?.click()}
                        aria-label={translate('components.studio.composer.studio.composer.upload.button.58b189f4')}
                    >
                        {progress == null ? (
                            <StudioChromeIcon name="upload" fallback={<UploadOutlined />} />
                        ) : (
                            <LoadingOutlined spin />
                        )}
                    </button>
                </StudioCanvasTooltip>
            )}
            <input
                ref={inputRef}
                hidden
                type="file"
                accept={accept}
                onChange={(event) => {
                    void handleFile(event)
                }}
            />
        </>
    )
}
