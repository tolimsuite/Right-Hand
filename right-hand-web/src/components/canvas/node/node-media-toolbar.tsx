'use client'

import {useTranslation} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

import {revealCanvasChrome} from '../chrome/canvas-chrome-motion'

import {CanvasPopover} from '../chrome/canvas-popover'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {deleteReason} from '@/utils/studio/delete-policy'

import {forwardRef, memo, useCallback, useImperativeHandle, useLayoutEffect, useMemo, useRef, useState} from 'react'
import {
    AppstoreOutlined,
    CameraOutlined,
    CloseOutlined,
    CopyOutlined,
    DeleteOutlined,
    DownloadOutlined,
    EllipsisOutlined,
    ExpandAltOutlined,
    FolderOutlined,
    ScanOutlined,
    SelectOutlined,
    SmileOutlined
} from '@ant-design/icons'
import {Dropdown, type MenuProps, message, Modal} from 'antd'
import {useUiStore} from '@/stores/canvas/ui'
import {downloadMediaFileWithToast} from '@/utils/media-file-download'
import {openImagePreviewModal} from '@/utils/open-image-preview-modal'
import {openVideoPreviewModal} from '@/utils/open-video-preview-modal'
import {isImagePreviewUrl} from './media-preview'
import {
    type MediaToolbarRect,
    placeNodeMediaToolbar,
    shouldShowNodeMediaToolbar
} from '@/utils/studio/node-media-toolbar'
import {nodeMediaDownloadType, resolveNodeMediaKind} from '@/utils/studio/node-media'
import {
    dispatchCaptureVideoFrame,
    VIDEO_CAPTURE_FRAME_CURRENT,
    VIDEO_CAPTURE_FRAME_FIRST,
    VIDEO_CAPTURE_FRAME_LAST,
    type VideoCaptureFrame
} from '@/utils/studio/node-media-events'
import {isStoryboardImageNode} from '@/utils/studio/image-node'
import {fullCropRect} from '@/utils/studio/image-ai-tools'
import {CanvasToolbarButton} from '../chrome/canvas-toolbar-button'
import {CanvasTooltip} from '../chrome/canvas-tooltip'
import {GridSplitMenu} from './grid-storyboard/grid-split-menu'
import {NodeMediaImageTools} from './image/node-media-image-tools'
import {NodeMediaVideoTools} from './video/node-media-video-tools'
import {NodeMediaAudioTools} from './audio/node-media-audio-tools'
import {useAudioEditor} from '@/stores/canvas/audio-editor'
import {NodeLabelPicker} from './node-labels'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {apiErrorMessage} from '@/utils/api-error'

const dropdownClassNames = {root: 'canvas-menu-overlay canvas-menu-overlay--canvas'}

export interface NodeMediaToolbarHandle {
    reposition: (nodeId: string, selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => void
}

interface NodeMediaToolbarProps {
    nodeId: string
    exiting: boolean
    onBoundsChange?: (nodeId: string, rect: MediaToolbarRect | null) => void
}

export const NodeMediaToolbar = memo(
    forwardRef<NodeMediaToolbarHandle, NodeMediaToolbarProps>(function NodeMediaToolbar(
        {nodeId, exiting, onBoundsChange},
        ref
    ) {
        const translate = useTranslation()
        const canvasRuntime = useCanvasProjectRuntime()
        const elementRef = useRef<HTMLDivElement>(null)
        const lastRectsRef = useRef<{
            nodeId: string
            selection: MediaToolbarRect
            viewport: MediaToolbarRect
        } | null>(null)
        const canvasMode = useUiStore((state) => state.canvasMode)
        const emotionSession = useUiStore((state) => state.emotionSession)
        const patchEmotionSession = useUiStore((state) => state.patchEmotionSession)
        const closeEmotionSession = useUiStore((state) => state.closeEmotionSession)
        const openEmotionSession = useUiStore((state) => state.openEmotionSession)
        const referencePicker = useUiStore((state) => state.referencePicker)
        const videoEditSession = useUiStore((state) => state.videoEditSession)
        const videoClipSession = useUiStore((state) => state.videoClipSession)
        const audioSession = useAudioEditor((state) => state.session)
        const scopeKey = useUiStore((state) => state.scopeKey)
        const node = useUiStore((state) => state.nodes.find((item) => item.id === nodeId))
        const selectedNodeIdRef = useRef(node?.id ?? null)
        selectedNodeIdRef.current = node?.id ?? null
        const selectNodes = useUiStore((state) => state.selectNodes)
        const beginReferencePick = useUiStore((state) => state.beginReferencePick)
        const cancelReferencePick = useUiStore((state) => state.cancelReferencePick)
        const duplicateNodes = useUiStore((state) => state.duplicateNodes)
        const deleteNodes = useUiStore((state) => state.deleteNodes)
        const saveNodesToAssets = useUiStore((state) => state.saveNodesToAssets)
        const openImageEditSession = useUiStore((state) => state.openImageEditSession)
        const [openMenu, setOpenMenu] = useState<'grid' | 'capture' | 'more' | null>(null)
        const changeOpenMenu = (menu: NonNullable<typeof openMenu>, open: boolean) => {
            setOpenMenu((current) => (open && !exiting ? menu : current === menu ? null : current))
        }

        useLayoutEffect(() => {
            if (exiting) setOpenMenu(null)
        }, [exiting])

        const visible =
            shouldShowNodeMediaToolbar(node, canvasMode, 1) &&
            !(emotionSession?.nodeId === node?.id && emotionSession?.phase === 'editing') &&
            videoEditSession?.nodeId !== node?.id &&
            videoClipSession?.nodeId !== node?.id &&
            !(
                audioSession &&
                audioSession.sourceNodeId === node?.id &&
                audioSession.scopeKey === scopeKey &&
                audioSession.sourceAudioUrl === node?.data.mediaUrl
            )

        const applyPosition = useCallback(
            (nodeId: string, selectionRect: MediaToolbarRect, viewportRect: MediaToolbarRect) => {
                if (exiting || selectedNodeIdRef.current !== nodeId) return
                lastRectsRef.current = {nodeId, selection: selectionRect, viewport: viewportRect}
                const element = elementRef.current
                if (!element) return
                const size = {
                    width: Math.max(element.offsetWidth, element.scrollWidth, 120),
                    height: Math.max(element.offsetHeight, 36)
                }
                const position = placeNodeMediaToolbar(selectionRect, viewportRect, size)
                const entering = element.dataset.anchorNodeId !== nodeId
                element.style.left = `${position.left}px`
                element.style.top = `${position.top}px`
                element.dataset.anchorNodeId = nodeId
                element.dataset.placement = position.placement
                element.style.visibility = 'visible'
                element.style.pointerEvents = 'auto'
                if (entering && canvasMode === 'free') revealCanvasChrome(element, position.placement)
                onBoundsChange?.(nodeId, {
                    ...position,
                    width: size.width,
                    height: size.height,
                    right: position.left + size.width,
                    bottom: position.top + size.height
                })
            },
            [exiting, onBoundsChange, canvasMode]
        )

        useImperativeHandle(
            ref,
            () => ({
                reposition(nodeId, selectionRect, viewportRect) {
                    applyPosition(nodeId, selectionRect, viewportRect)
                }
            }),
            [applyPosition]
        )

        useLayoutEffect(() => {
            const element = elementRef.current
            if (!element) return
            if (element.dataset.anchorNodeId === node?.id) return
            lastRectsRef.current = null
            element.style.visibility = 'hidden'
            element.style.pointerEvents = 'none'
            delete element.dataset.anchorNodeId
        }, [node?.id])

        useLayoutEffect(() => {
            const element = elementRef.current
            if (!element || typeof ResizeObserver === 'undefined') return
            const observer = new ResizeObserver(() => {
                const last = lastRectsRef.current
                if (!last || element.dataset.anchorNodeId !== last.nodeId) return
                applyPosition(last.nodeId, last.selection, last.viewport)
            })
            observer.observe(element)
            return () => observer.disconnect()
        }, [applyPosition, node?.id, visible])

        useLayoutEffect(() => {
            const nodeId = node?.id
            if (!nodeId || visible) return
            onBoundsChange?.(nodeId, null)
        }, [node?.id, onBoundsChange, visible])

        const mediaKind = node ? resolveNodeMediaKind(node.data.kind, node.data.mediaKind) : undefined
        const isImageToolbar = Boolean(node && (node.data.kind === 'image' || isStoryboardImageNode(node.data)))
        const pickingRef = referencePicker?.targetNodeId === node?.id
        const videoPlayable = Boolean(
            node?.data.mediaUrl && mediaKind === 'video' && !isImagePreviewUrl(node.data.mediaUrl)
        )

        const toggleReferencePick = useCallback(() => {
            if (!node) return
            if (pickingRef) cancelReferencePick()
            else beginReferencePick(node.id)
        }, [beginReferencePick, cancelReferencePick, node, pickingRef])

        const openPreview = useCallback(() => {
            if (!node?.data.mediaUrl) return
            if (mediaKind === 'video' && !isImagePreviewUrl(node.data.mediaUrl)) {
                openVideoPreviewModal({url: node.data.mediaUrl, title: node.data.title})
                return
            }
            if (mediaKind === 'image' || isImagePreviewUrl(node.data.mediaUrl)) {
                openImagePreviewModal({url: node.data.mediaUrl, title: node.data.title})
            }
        }, [mediaKind, node])

        const downloadMedia = useCallback(() => {
            if (!node?.data.mediaUrl) return
            void downloadMediaFileWithToast(
                node.data.mediaUrl,
                node.data.title,
                nodeMediaDownloadType(node.data.kind, node.data.mediaKind)
            )
        }, [node])

        const saveToAssets = useCallback(() => {
            if (!node) return
            const count = saveNodesToAssets([node.id])
            if (count)
                message.success(translate('components.canvas.node.node.media.toolbar.4e811092', {p0: count ?? ''}))
            else message.info(translate('components.canvas.node.node.media.toolbar.daa12979'))
        }, [node, saveNodesToAssets, translate])

        const duplicateNode = useCallback(() => {
            if (!node) return
            duplicateNodes([node.id])
        }, [duplicateNodes, node])

        const removeNode = useCallback(() => {
            if (!node) return
            const state = useUiStore.getState()
            const currentNode = state.nodes.find((item) => item.id === node.id)
            if (!currentNode || currentNode.data.flowBinding) return
            const reason = deleteReason([currentNode], state.tasks)
            const remove = async () => {
                try {
                    if (canvasRuntime) await canvasRuntime.deleteNodes([node.id])
                    else deleteNodes([node.id])
                } catch (error: unknown) {
                    message.error(
                        apiErrorMessage(error, translate('components.canvas.node.node.media.toolbar.bf68deef'))
                    )
                    throw error
                }
            }
            if (state.canvasMode === 'free' && !reason) {
                void remove().catch(() => undefined)
                return
            }
            Modal.confirm({
                title: translate('components.canvas.node.node.media.toolbar.fbd3d3fb', {p0: node.data.title ?? ''}),
                content: translate('components.canvas.node.node.media.toolbar.553478af', {p0: reason ?? ''}),
                okText: translate('components.canvas.node.node.media.toolbar.274c0925'),
                cancelText: translate('components.canvas.node.node.media.toolbar.000894d0'),
                okButtonProps: {danger: true},
                className: 'create-flow-modal',
                onOk: remove
            })
        }, [canvasRuntime, deleteNodes, node, translate])

        const captureFrame = useCallback(
            (frame: VideoCaptureFrame) => {
                if (!node || !videoPlayable) return
                dispatchCaptureVideoFrame(node.id, frame)
            },
            [node, videoPlayable]
        )

        const captureMenu: MenuProps = useMemo(
            () => ({
                className: 'toolbar-more-menu toolbar-more-menu--canvas',
                selectable: false,
                items: [
                    {
                        key: 'first',
                        label: translate('components.canvas.node.node.media.toolbar.cb541a84'),
                        disabled: !videoPlayable
                    },
                    {
                        key: 'current',
                        label: translate('components.canvas.node.node.media.toolbar.83474218'),
                        disabled: !videoPlayable
                    },
                    {
                        key: 'last',
                        label: translate('components.canvas.node.node.media.toolbar.6bf0fda3'),
                        disabled: !videoPlayable
                    }
                ],
                onClick: ({key}) => {
                    if (exiting) return
                    setOpenMenu(null)
                    if (key === 'first') captureFrame(VIDEO_CAPTURE_FRAME_FIRST)
                    if (key === 'current') captureFrame(VIDEO_CAPTURE_FRAME_CURRENT)
                    if (key === 'last') captureFrame(VIDEO_CAPTURE_FRAME_LAST)
                }
            }),
            [captureFrame, exiting, videoPlayable, translate]
        )

        const moreMenu: MenuProps = useMemo(
            () => ({
                className: 'toolbar-more-menu toolbar-more-menu--canvas',
                selectable: false,
                items: [
                    {
                        key: 'duplicate',
                        label: translate('components.canvas.node.node.media.toolbar.eb62bb5a'),
                        icon: <CopyOutlined />
                    },
                    {
                        key: 'assets',
                        label: translate('components.canvas.node.node.media.toolbar.97bbfe2d'),
                        icon: <FolderOutlined />
                    },
                    {type: 'divider'},
                    {
                        key: 'delete',
                        label: translate('components.canvas.node.node.media.toolbar.656ebbd0'),
                        icon: <DeleteOutlined />,
                        danger: true
                    }
                ],
                onClick: ({key}) => {
                    if (exiting) return
                    setOpenMenu(null)
                    if (key === 'duplicate') duplicateNode()
                    if (key === 'assets') saveToAssets()
                    if (key === 'delete') removeNode()
                }
            }),
            [duplicateNode, exiting, removeNode, saveToAssets, translate]
        )

        const startGridSplit = useCallback(
            (rows: number, columns: number, region = false) => {
                if (exiting) return
                if (!node?.data.mediaUrl) {
                    message.warning(translate('components.canvas.node.node.media.toolbar.9657b90a'))
                    return
                }
                setOpenMenu(null)
                selectNodes([node.id])
                openImageEditSession({
                    mode: 'grid',
                    nodeId: node.id,
                    aspectRatio: node.data.generationOptions?.aspectRatio || 'original',
                    rect: fullCropRect(),
                    splitMode: region ? 'REGIONS' : 'GRID',
                    regionSelected: false,
                    gridRows: rows,
                    gridColumns: columns,
                    selectedCells: [],
                    hdScale: 2
                })
                requestNodeToolFocus(node.id)
            },
            [exiting, node, openImageEditSession, selectNodes, translate]
        )

        if (!visible || !node) return null
        if (emotionSession?.nodeId === node.id && emotionSession.phase === 'picking') {
            const status = emotionSession.detectionStatus
            const label = emotionSession.manualMode
                ? status === 'empty'
                    ? translate('components.canvas.node.node.media.toolbar.0a03b796')
                    : status === 'failed'
                      ? translate('components.canvas.node.node.media.toolbar.2b889422')
                      : translate('components.canvas.node.node.media.toolbar.82c81a30')
                : status === 'pending' && !emotionSession.faces.length
                  ? translate('components.canvas.node.node.media.toolbar.074c9c16')
                  : translate('components.canvas.node.node.media.toolbar.27a649fd')
            return (
                <div
                    ref={elementRef}
                    className="node-media-toolbar canvas-glass-toolbar nodrag nowheel"
                    role="toolbar"
                    aria-label={translate('components.canvas.node.node.media.toolbar.63248dff')}
                    aria-hidden={exiting || undefined}
                    inert={exiting}
                    data-canvas-exiting={exiting ? '' : undefined}
                    onPointerDown={(event) => event.stopPropagation()}
                >
                    <CanvasToolbarButton
                        label={translate('components.canvas.node.node.media.toolbar.f2dd82f6')}
                        icon={<CloseOutlined />}
                        onClick={() => closeEmotionSession(emotionSession.id)}
                    />
                    <span className="canvas-glass-toolbar__divider" aria-hidden />
                    <span className="canvas-glass-toolbar__label" role="status">
                        {label}
                    </span>
                    <CanvasToolbarButton
                        showLabel
                        label={translate('components.canvas.node.node.media.toolbar.299d6e5f')}
                        icon={<ScanOutlined />}
                        active={emotionSession.manualMode}
                        onClick={() =>
                            patchEmotionSession(emotionSession.id, {
                                manualMode: !emotionSession.manualMode || !emotionSession.faces.length
                            })
                        }
                    />
                </div>
            )
        }

        return (
            <div
                ref={elementRef}
                className="node-media-toolbar canvas-glass-toolbar nodrag nowheel"
                role="toolbar"
                aria-label={translate('components.canvas.node.node.media.toolbar.82bbaa8e', {
                    p0: node.data.title ?? ''
                })}
                aria-hidden={exiting || undefined}
                inert={exiting}
                data-canvas-exiting={exiting ? '' : undefined}
                onPointerDown={(event) => event.stopPropagation()}
            >
                <NodeLabelPicker key={node.id} node={node} />
                {mediaKind === 'audio' ? (
                    <NodeMediaAudioTools node={node} />
                ) : isImageToolbar ? (
                    <NodeMediaImageTools node={node} />
                ) : mediaKind === 'video' || node.data.kind === 'video' ? (
                    <NodeMediaVideoTools node={node} />
                ) : null}
                {isImageToolbar && (
                    <CanvasToolbarButton
                        showLabel
                        label={
                            canvasMode === 'free' && node.data.kind === 'image'
                                ? translate('components.canvas.node.node.media.toolbar.2010ca6f')
                                : pickingRef
                                  ? translate('components.canvas.node.node.media.toolbar.8ca29f54')
                                  : translate('components.canvas.node.node.media.toolbar.6fd12a75')
                        }
                        icon={
                            canvasMode === 'free' && node.data.kind === 'image' ? (
                                <SmileOutlined aria-hidden />
                            ) : (
                                <SelectOutlined aria-hidden />
                            )
                        }
                        iconName={canvasMode === 'free' && node.data.kind === 'image' ? undefined : 'reference'}
                        active={pickingRef}
                        onClick={
                            canvasMode === 'free' && node.data.kind === 'image'
                                ? () => openEmotionSession(node.id)
                                : toggleReferencePick
                        }
                    />
                )}
                <span className="canvas-glass-toolbar__divider" aria-hidden />
                {isImageToolbar ? (
                    <CanvasPopover
                        open={!exiting && openMenu === 'grid'}
                        onOpenChange={(open) => changeOpenMenu('grid', open)}
                        trigger="click"
                        placement="bottom"
                        arrow={false}
                        classNames={{root: 'composer-popover composer-popover--canvas canvas-dropdown-popover'}}
                        getPopupContainer={(trigger) => trigger.closest('.canvas') ?? document.body}
                        content={
                            <GridSplitMenu
                                onSelect={(rows, columns) => startGridSplit(rows, columns)}
                                onSelectRegion={() => startGridSplit(1, 1, true)}
                            />
                        }
                    >
                        <span className="node-media-toolbar__popover-anchor">
                            <CanvasToolbarButton
                                showLabel
                                label={translate('components.canvas.node.node.media.toolbar.6ab9a5ef')}
                                icon={<StudioChromeIcon name="gridSplit" fallback={<AppstoreOutlined aria-hidden />} />}
                                disabled={!node.data.mediaUrl || node.data.imagePurpose === 'grid_storyboard'}
                                onClick={() => setOpenMenu('grid')}
                            />
                        </span>
                    </CanvasPopover>
                ) : null}
                {mediaKind === 'video' && node.data.mediaUrl ? (
                    <Dropdown
                        menu={captureMenu}
                        trigger={['click']}
                        placement="bottom"
                        classNames={dropdownClassNames}
                        open={!exiting && openMenu === 'capture'}
                        onOpenChange={(open) => changeOpenMenu('capture', open)}
                    >
                        <button
                            type="button"
                            className="canvas-glass-toolbar__btn canvas-glass-toolbar__btn--labeled"
                            aria-label={translate('components.canvas.node.node.media.toolbar.95247f85')}
                            disabled={!videoPlayable}
                        >
                            <CameraOutlined aria-hidden />
                            <span className="canvas-glass-toolbar__label">
                                {translate('components.canvas.node.node.media.toolbar.5d6ad6d2')}
                            </span>
                        </button>
                    </Dropdown>
                ) : null}
                {node.data.mediaUrl ? (
                    <CanvasToolbarButton
                        label={translate('components.canvas.node.node.media.toolbar.8bc55578')}
                        icon={<DownloadOutlined aria-hidden />}
                        iconName="download"
                        onClick={downloadMedia}
                    />
                ) : null}
                {node.data.mediaUrl && mediaKind !== 'audio' ? (
                    <CanvasToolbarButton
                        label={translate('components.canvas.node.node.media.toolbar.ca25f1d1')}
                        icon={<ExpandAltOutlined aria-hidden />}
                        iconName="expand"
                        onClick={openPreview}
                    />
                ) : null}
                <CanvasTooltip title={translate('components.canvas.node.node.media.toolbar.98a1dacf')}>
                    <span className="canvas-glass-toolbar__tooltip-trigger">
                        <Dropdown
                            menu={moreMenu}
                            trigger={['click']}
                            placement="bottom"
                            classNames={dropdownClassNames}
                            open={!exiting && openMenu === 'more'}
                            onOpenChange={(open) => changeOpenMenu('more', open)}
                        >
                            <button
                                type="button"
                                className="canvas-glass-toolbar__btn"
                                aria-label={translate('components.canvas.node.node.media.toolbar.98a1dacf')}
                            >
                                <EllipsisOutlined aria-hidden />
                            </button>
                        </Dropdown>
                    </span>
                </CanvasTooltip>
            </div>
        )
    })
)

export default NodeMediaToolbar
