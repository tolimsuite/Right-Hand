'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect, useRef, useState} from 'react'
import {CheckOutlined, CloseOutlined, ColumnWidthOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useUiStore} from '@/stores/canvas/ui'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {
    applyCropHandleDelta,
    centeredCropRect,
    CROP_ASPECT_RATIOS,
    type CropHandle,
    cropImageUrlToFile,
    moveCropRect,
    normalizedImageRectAspect,
    parseAspectRatio
} from '@/utils/studio/image-ai-tools'
import {CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import '@/components/studio/composer/studio-image-ai-tools-styles'
import {readMediaFileAspectRatio} from '@/utils/studio/media-file-aspect'

const HANDLES: CropHandle[] = ['nw', 'n', 'ne', 'w', 'e', 'sw', 's', 'se']

export function ImageCropOverlay({nodeId}: {nodeId: string}) {
    const translate = useTranslation()
    const session = useUiStore((state) => state.imageEditSession)
    const patchImageEditSession = useUiStore((state) => state.patchImageEditSession)
    const dragRef = useRef<{
        mode: 'move' | 'resize'
        handle?: CropHandle
        startX: number
        startY: number
        rect: NonNullable<typeof session>['rect']
        hostWidth: number
        hostHeight: number
        aspect: number | null
    } | null>(null)
    const nextRectRef = useRef<NonNullable<typeof session>['rect'] | null>(null)
    const frameRef = useRef<number | null>(null)

    const active = session?.mode === 'crop' && session.nodeId === nodeId
    const rect = session?.rect

    useEffect(() => {
        if (!active) return
        const onMove = (event: PointerEvent) => {
            const drag = dragRef.current
            if (!drag) return
            const dx = (event.clientX - drag.startX) / drag.hostWidth
            const dy = (event.clientY - drag.startY) / drag.hostHeight
            nextRectRef.current =
                drag.mode === 'move'
                    ? moveCropRect(drag.rect, dx, dy)
                    : applyCropHandleDelta(drag.rect, drag.handle!, dx, dy, drag.aspect)
            if (frameRef.current !== null) return
            frameRef.current = window.requestAnimationFrame(() => {
                frameRef.current = null
                if (nextRectRef.current) patchImageEditSession({rect: nextRectRef.current})
            })
        }
        const onUp = () => {
            if (frameRef.current !== null) window.cancelAnimationFrame(frameRef.current)
            frameRef.current = null
            if (nextRectRef.current) patchImageEditSession({rect: nextRectRef.current})
            nextRectRef.current = null
            dragRef.current = null
        }
        window.addEventListener('pointermove', onMove)
        window.addEventListener('pointerup', onUp)
        return () => {
            window.removeEventListener('pointermove', onMove)
            window.removeEventListener('pointerup', onUp)
            if (frameRef.current !== null) window.cancelAnimationFrame(frameRef.current)
        }
    }, [active, patchImageEditSession])

    const beginDragSession = useCallback(
        (mode: 'move' | 'resize', event: React.PointerEvent, handle?: CropHandle) => {
            if (!session) return
            const host = event.currentTarget.closest('.image-crop-overlay') as HTMLElement | null
            if (!host) return
            const box = host.getBoundingClientRect()
            event.preventDefault()
            event.stopPropagation()
            dragRef.current = {
                mode,
                handle,
                startX: event.clientX,
                startY: event.clientY,
                rect: {...session.rect},
                hostWidth: Math.max(1, box.width),
                hostHeight: Math.max(1, box.height),
                aspect: normalizedImageRectAspect(parseAspectRatio(session.aspectRatio), box.width / box.height)
            }
        },
        [session]
    )

    const beginDrag = useCallback(
        (handle: CropHandle, event: React.PointerEvent) => {
            beginDragSession('resize', event, handle)
        },
        [beginDragSession]
    )

    if (!active || !rect) return null

    return (
        <div
            className="image-crop-overlay nodrag nopan"
            aria-label={translate('components.canvas.node.image.image.crop.overlay.6570d571')}
        >
            <div
                className="image-crop-overlay__frame"
                style={{
                    left: `${rect.x * 100}%`,
                    top: `${rect.y * 100}%`,
                    width: `${rect.w * 100}%`,
                    height: `${rect.h * 100}%`
                }}
                onPointerDown={(event) => beginDragSession('move', event)}
            >
                <i className="image-crop-overlay__grid" aria-hidden />
                {HANDLES.map((handle) => (
                    <button
                        key={handle}
                        type="button"
                        className={`image-crop-overlay__handle is-${handle}`}
                        aria-label={translate('components.canvas.node.image.image.crop.overlay.d6b4f39b', {
                            p0: handle ?? ''
                        })}
                        onPointerDown={(event) => beginDrag(handle, event)}
                    />
                ))}
            </div>
        </div>
    )
}

export function ImageCropToolbar({nodeId}: {nodeId: string}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const session = useUiStore((state) => state.imageEditSession)
    const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
    const patchImageEditSession = useUiStore((state) => state.patchImageEditSession)
    const closeImageEditSession = useUiStore((state) => state.closeImageEditSession)
    const addNode = useUiStore((state) => state.addNode)
    const selectNodes = useUiStore((state) => state.selectNodes)
    const [busy, setBusy] = useState(false)
    const busyRef = useRef(false)
    const [ratioOpen, setRatioOpen] = useState(false)

    if (!session || session.mode !== 'crop' || session.nodeId !== nodeId) return null

    const setAspect = (value: string) => {
        patchImageEditSession({
            aspectRatio: value,
            rect: centeredCropRect(
                parseAspectRatio(value),
                node?.data.mediaAspectRatio || parseAspectRatio(node?.data.generationOptions?.aspectRatio || '') || 1
            )
        })
        setRatioOpen(false)
    }

    const confirm = async () => {
        if (!node?.data.mediaUrl || busyRef.current) return
        if (canvasRuntime && !canvasRuntime.canMutate) {
            message.error(translate('components.canvas.node.image.image.crop.overlay.2e051877'))
            return
        }
        busyRef.current = true
        setBusy(true)
        const scopeKey = useUiStore.getState().scopeKey
        const sourceUrl = node.data.mediaUrl
        const occupied = useUiStore.getState().nodes.map(toNodeRect)
        const position = placeNodeWithoutOverlap(
            {x: node.position.x + 310, y: node.position.y},
            {width: 240, height: 180},
            occupied
        )
        const targetId = addNode(
            'image',
            position,
            {
                title: translate('components.canvas.node.image.image.crop.overlay.06344bb8', {
                    p0: node.data.title ?? ''
                }),
                subtitle: translate('components.canvas.node.image.image.crop.overlay.b24d07f5', {
                    p0: node.data.title ?? ''
                }),
                zoneId: node.data.zoneId,
                status: 'generating',
                mediaKind: 'image',
                imagePurpose: 'crop',
                prompt: node.data.prompt,
                composerHidden: true,
                canvasTransient: true,
                resultSummary: translate('components.canvas.node.image.image.crop.overlay.ff2c1ed8')
            },
            {nodeId: node.id, role: 'source', kind: 'reference'}
        )
        closeImageEditSession()
        selectNodes([targetId])
        let resultReady = false
        try {
            const file = await cropImageUrlToFile(sourceUrl, session.rect, `${node.data.title}-crop`)
            const aspectRatio = await readMediaFileAspectRatio(file)
            const beforeUpload = useUiStore.getState()
            if (beforeUpload.scopeKey !== scopeKey || !beforeUpload.nodes.some((item) => item.id === targetId)) return
            if (beforeUpload.nodes.find((item) => item.id === node.id)?.data.mediaUrl !== sourceUrl) {
                throw new Error(translate('components.canvas.node.image.image.crop.overlay.8497a8c9'))
            }
            const resource = canvasRuntime ? await canvasRuntime.uploadResource(file, 'IMAGE') : null
            const mediaUrl = canvasRuntime
                ? resource?.resourceUrl
                : await uploadImageToOssWithToast(file, () => undefined)
            if (!mediaUrl) throw new Error(translate('components.canvas.node.image.image.crop.overlay.7f21920e'))
            const store = useUiStore.getState()
            if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === targetId)) return
            const source = store.nodes.find((item) => item.id === node.id)
            if (!source) throw new Error(translate('components.canvas.node.image.image.crop.overlay.d09c141f'))
            if (source.data.mediaUrl !== sourceUrl)
                throw new Error(translate('components.canvas.node.image.image.crop.overlay.8497a8c9'))
            store.updateNodeData(targetId, {
                status: 'success',
                mediaUrl,
                mediaAspectRatio: aspectRatio ?? undefined,
                canvasTransient: false,
                errorMessage: undefined,
                ...(resource
                    ? {
                          canvasResourceIds: [String(resource.resourceId)],
                          canvasPrimaryResourceId: String(resource.resourceId)
                      }
                    : {}),
                resultSummary: translate('components.canvas.node.image.image.crop.overlay.648e83da')
            })
            resultReady = true
            if (canvasRuntime) await canvasRuntime.saveNow()
            message.success(translate('components.canvas.node.image.image.crop.overlay.93ecca59'))
        } catch (error: unknown) {
            const errorMessage =
                (error as Error)?.message || translate('components.canvas.node.image.image.crop.overlay.a0c29199')
            const store = useUiStore.getState()
            if (store.scopeKey !== scopeKey) return
            if (!resultReady && store.nodes.some((item) => item.id === targetId)) {
                store.updateNodeData(targetId, {
                    status: 'failed',
                    errorMessage,
                    resultSummary: errorMessage
                })
            }
            message.error(
                resultReady
                    ? translate('components.canvas.node.image.image.crop.overlay.84aa2474', {p0: errorMessage ?? ''})
                    : errorMessage
            )
        } finally {
            busyRef.current = false
            setBusy(false)
        }
    }

    return (
        <div className="image-tool-bar image-tool-bar--crop image-tool-bar--chrome">
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.image.crop.overlay.6e895727')}
                disabled={busy}
                onClick={() => closeImageEditSession()}
            >
                <CloseOutlined />
            </button>
            <span className="image-tool-bar__divider" />
            <CanvasDropdownPopover
                open={ratioOpen}
                onOpenChange={setRatioOpen}
                placement="top"
                ariaLabel={translate('components.canvas.node.image.image.crop.overlay.30a94b5d')}
                activeKey={session.aspectRatio}
                items={CROP_ASPECT_RATIOS.filter((item) => item.value !== 'custom').map((item) => ({
                    key: item.value,
                    label: item.label
                }))}
                onSelect={setAspect}
                trigger={
                    <button
                        type="button"
                        disabled={busy}
                        className={`image-tool-bar__chip${ratioOpen ? ' is-active' : ''}`}
                    >
                        <ColumnWidthOutlined />
                        <span>{translate('components.canvas.node.image.image.crop.overlay.1f5ddb3c')}</span>
                    </button>
                }
            />
            <button
                type="button"
                className="image-tool-bar__chip is-primary"
                disabled={busy}
                onClick={() => {
                    void confirm()
                }}
            >
                <CheckOutlined />
                <span>{translate('components.canvas.node.image.image.crop.overlay.55ada323')}</span>
            </button>
        </div>
    )
}
