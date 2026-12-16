'use client'

import {useTranslation} from '@/locales'
import {
    type ChangeEvent,
    forwardRef,
    Fragment,
    memo,
    type PointerEvent as ReactPointerEvent,
    useCallback,
    useImperativeHandle,
    useRef,
    useState
} from 'react'
import {LoadingOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {studioNodeEmptyNextSteps} from '@/utils/studio/node-empty-next-steps'
import {useUiStore} from '@/stores/canvas/ui'
import type {NodeKind} from '@/types'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {runNodeEmptyNextStep} from '@/utils/studio/run-node-empty-next-step'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {type MediaToolbarRect, placeNodeEmptyNextSteps} from '@/utils/studio/node-media-toolbar'

export interface NodeEmptyNextStepsHandle {
    reposition: (selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => void
    containsPoint: (clientX: number, clientY: number) => boolean
}

export const NodeEmptyNextSteps = memo(
    forwardRef<
        NodeEmptyNextStepsHandle,
        {
            nodeId: string
            kind: NodeKind
            exiting: boolean
            onPointerEnter?: (event: ReactPointerEvent<HTMLDivElement>) => void
            onPointerLeave?: (event: ReactPointerEvent<HTMLDivElement>) => void
        }
    >(function NodeEmptyNextSteps({nodeId, kind, exiting, onPointerEnter, onPointerLeave}, ref) {
        const translate = useTranslation()
        const canvasRuntime = useCanvasProjectRuntime()
        const elementRef = useRef<HTMLDivElement>(null)
        const inputRef = useRef<HTMLInputElement>(null)
        const [uploading, setUploading] = useState(false)
        const steps = studioNodeEmptyNextSteps(kind)

        const reposition = useCallback((selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => {
            const element = elementRef.current
            if (!element) return
            const rail = element.querySelector('.node-empty-next-steps__rail')
            const measured = (rail instanceof HTMLElement ? rail : element).getBoundingClientRect()
            const position = placeNodeEmptyNextSteps(selectionRect, viewportRect, {
                width: Math.max(measured.width, 120),
                height: Math.max(measured.height, 38)
            })
            element.style.left = `${position.left}px`
            element.style.top = `${position.top}px`
            element.style.width = `${position.width}px`
            element.style.minWidth = `${position.width}px`
            element.style.paddingBottom = ''
            const bridge = element.querySelector('.node-empty-next-steps__bridge')
            if (bridge instanceof HTMLElement) {
                bridge.style.height = `${position.bridgeHeight}px`
            }
        }, [])

        useImperativeHandle(
            ref,
            () => ({
                reposition,
                containsPoint: (clientX, clientY) => {
                    const bounds = elementRef.current?.getBoundingClientRect()
                    return (
                        !!bounds &&
                        clientX >= bounds.left &&
                        clientX <= bounds.right &&
                        clientY >= bounds.top &&
                        clientY <= bounds.bottom
                    )
                }
            }),
            [reposition]
        )

        if (!steps.length) return null

        const uploadAndApplyImg2Img = async (event: ChangeEvent<HTMLInputElement>) => {
            const file = event.target.files?.[0]
            event.target.value = ''
            if (!file || uploading) return
            setUploading(true)
            try {
                const [{readMediaFileAspectRatio}, resource] = await Promise.all([
                    import('@/utils/studio/media-file-aspect'),
                    canvasRuntime ? canvasRuntime.uploadResource(file, 'IMAGE') : Promise.resolve(null)
                ])
                const mediaUrl = resource?.resourceUrl || (await uploadImageToOssWithToast(file, () => undefined))
                if (!mediaUrl) return
                const mediaAspectRatio = await readMediaFileAspectRatio(file)
                const targetId = useUiStore.getState().applyEmptyPreset(nodeId, 'image-to-image', {
                    source: {
                        mediaUrl,
                        mediaKind: 'image',
                        mediaAspectRatio: mediaAspectRatio ?? undefined,
                        resultSummary: file.name,
                        status: 'success',
                        ...(resource
                            ? {
                                  canvasResourceIds: [String(resource.resourceId)],
                                  canvasPrimaryResourceId: String(resource.resourceId)
                              }
                            : {})
                    }
                })
                if (!targetId) {
                    message.warning(translate('components.canvas.node.node.empty.next.steps.6805220f'))
                    return
                }
            } catch (error: unknown) {
                const detail = error as {msg?: string; message?: string}
                message.error(
                    detail.msg || detail.message || translate('components.canvas.node.node.empty.next.steps.ef0a9a40')
                )
            } finally {
                setUploading(false)
            }
        }

        return (
            <div
                ref={elementRef}
                className="node-empty-next-steps"
                aria-label={translate('components.canvas.node.node.empty.next.steps.47f4f00a')}
                aria-hidden={exiting || undefined}
                inert={exiting}
                data-canvas-exiting={exiting ? '' : undefined}
                style={{left: -9999, top: 0}}
                onPointerEnter={exiting ? undefined : onPointerEnter}
                onPointerLeave={exiting ? undefined : onPointerLeave}
                onPointerDown={(event) => event.stopPropagation()}
            >
                <span className="sr-only">{translate('components.canvas.node.node.empty.next.steps.47f4f00a')}</span>
                <div className="node-empty-next-steps__rail canvas-glass-toolbar nodrag nowheel">
                    {steps.map((step, index) => (
                        <Fragment key={step.id}>
                            {index > 0 ? <span className="canvas-toolbar__divider" aria-hidden /> : null}
                            <StudioComposerChip
                                arrow={false}
                                disabled={uploading}
                                className="node-empty-next-steps__chip nodrag"
                                icon={
                                    uploading && step.action.type === 'upload-then-link-img2img' ? (
                                        <LoadingOutlined className="node-empty-next-steps__spin" />
                                    ) : undefined
                                }
                                label={step.label}
                                onClick={(event) => {
                                    event.stopPropagation()
                                    runNodeEmptyNextStep({
                                        nodeId,
                                        step,
                                        requestImageUpload: () => inputRef.current?.click()
                                    })
                                }}
                            />
                        </Fragment>
                    ))}
                </div>
                <div className="node-empty-next-steps__bridge" aria-hidden />
                <input
                    ref={inputRef}
                    hidden
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    onChange={(event) => {
                        void uploadAndApplyImg2Img(event)
                    }}
                />
            </div>
        )
    })
)

NodeEmptyNextSteps.displayName = 'NodeEmptyNextSteps'
