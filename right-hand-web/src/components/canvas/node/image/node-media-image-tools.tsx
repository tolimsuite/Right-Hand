'use client'

import {useTranslation} from '@/locales'
import {requestNodeToolFocus} from '@/utils/studio/canvas-focus'

import {CanvasPopover} from '../../chrome/canvas-popover'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {type ReactNode, useCallback, useEffect, useState} from 'react'
import {
    AimOutlined,
    BgColorsOutlined,
    BlockOutlined,
    BorderOuterOutlined,
    ClearOutlined,
    EditOutlined,
    FileTextOutlined,
    HighlightOutlined,
    RotateRightOutlined,
    ScissorOutlined,
    ThunderboltOutlined
} from '@ant-design/icons'
import {message} from 'antd'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode, ImageAiToolKind} from '@/types'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {fullCropRect, IMAGE_AI_TOOLS, initialExpandRect, MASK_BRUSH_DEFAULT} from '@/utils/studio/image-ai-tools'
import {removeImageBackgroundToFile} from '@/utils/studio/image-matting'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {CanvasDropdownMenu} from '../../chrome/canvas-dropdown-menu'
import {CanvasToolbarButton} from '../../chrome/canvas-toolbar-button'
import {StoryboardCompositionMenu} from '../grid-storyboard/storyboard-composition-menu'
import '@/components/studio/composer/studio-image-ai-tools-styles'

type ToolsAnchor = 'crop' | 'ai'

const IMAGE_TOOLS_POPOVER_CLASS = 'composer-popover composer-popover--canvas image-tools-popover'

const AI_TOOL_ICONS: Record<ImageAiToolKind, ReactNode> = {
    hd: <StudioChromeIcon name="imageUpscale" fallback={<ThunderboltOutlined />} />,
    expand: <StudioChromeIcon name="imageExpand" fallback={<BorderOuterOutlined />} />,
    repaint: <StudioChromeIcon name="repaint" fallback={<EditOutlined />} />,
    erase: <StudioChromeIcon name="eraseRegion" fallback={<ClearOutlined />} />,
    matting: <StudioChromeIcon name="matting" fallback={<ScissorOutlined />} />,
    crop: <StudioChromeIcon name="crop" fallback={<ScissorOutlined />} />
}

export function NodeMediaImageTools({node}: {node: CanvasNode}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const openImageLighting = useUiStore((state) => state.openImageLighting)
    const openImageMultiAngle = useUiStore((state) => state.openImageMultiAngle)
    const openImageEditSession = useUiStore((state) => state.openImageEditSession)
    const openTouchEditSession = useUiStore((state) => state.openTouchEditSession)
    const openLayerSplitSession = useUiStore((state) => state.openLayerSplitSession)
    const addNode = useUiStore((state) => state.addNode)
    const addConnection = useUiStore((state) => state.addConnection)
    const selectNodes = useUiStore((state) => state.selectNodes)
    const [panelOpen, setPanelOpen] = useState(false)
    const [toolsAnchor, setToolsAnchor] = useState<ToolsAnchor>('ai')

    const openToolsPanel = useCallback((anchor: ToolsAnchor) => {
        setToolsAnchor(anchor)
        setPanelOpen(true)
    }, [])

    useEffect(() => {
        const handleOpenTools = (event: Event) => {
            const detail = (event as CustomEvent<{nodeId?: string; anchor?: ToolsAnchor}>).detail
            if (detail?.nodeId !== node.id) return
            openToolsPanel(detail.anchor === 'crop' ? 'crop' : 'ai')
        }
        const handleOpenLighting = (event: Event) => {
            const detail = (event as CustomEvent<{nodeId?: string}>).detail
            if (detail?.nodeId !== node.id) return
            setPanelOpen(false)
            openImageLighting(node.id)
            requestNodeToolFocus(node.id)
        }
        const handleOpenMultiAngle = (event: Event) => {
            const detail = (event as CustomEvent<{nodeId?: string}>).detail
            if (detail?.nodeId !== node.id) return
            setPanelOpen(false)
            openImageMultiAngle(node.id)
            requestNodeToolFocus(node.id)
        }
        window.addEventListener('canvas:open-image-tools', handleOpenTools)
        window.addEventListener('canvas:open-image-lighting', handleOpenLighting)
        window.addEventListener('canvas:open-image-multi-angle', handleOpenMultiAngle)
        return () => {
            window.removeEventListener('canvas:open-image-tools', handleOpenTools)
            window.removeEventListener('canvas:open-image-lighting', handleOpenLighting)
            window.removeEventListener('canvas:open-image-multi-angle', handleOpenMultiAngle)
        }
    }, [node.id, openImageLighting, openImageMultiAngle, openToolsPanel])

    const startHd = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.image.node.media.image.tools.9657b90a'))
            return
        }
        setPanelOpen(false)
        const occupied = useUiStore.getState().nodes.map((item) => toNodeRect(item))
        const desired = {x: node.position.x + 310, y: node.position.y}
        const position = placeNodeWithoutOverlap(desired, {width: 240, height: 180}, occupied)
        const targetId = addNode('image', position, {
            title: translate('components.canvas.node.image.node.media.image.tools.f5e34021'),
            subtitle: translate('components.canvas.node.image.node.media.image.tools.9ff1ba15', {
                p0: node.data.title ?? ''
            }),
            zoneId: node.data.zoneId,
            status: 'empty',
            mediaKind: 'image',
            imagePurpose: 'hd',
            prompt: '',
            composerHidden: true,
            storyboardId: node.data.storyboardId,
            composerRefs: [nodeToComposerRef(node)],
            imageToolOptions: {
                scale: 2,
                sourceNodeId: node.id
            },
            resultSummary: translate('components.canvas.node.image.node.media.image.tools.aaa57ca2')
        })
        addConnection({source: node.id, target: targetId, sourceHandle: null, targetHandle: null}, 'reference')
        selectNodes([targetId])
        window.requestAnimationFrame(() => requestNodeToolFocus(targetId))
    }, [addConnection, addNode, node, selectNodes, translate])

    const startCrop = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.image.node.media.image.tools.9657b90a'))
            return
        }
        setPanelOpen(false)
        selectNodes([node.id])
        openImageEditSession({
            mode: 'crop',
            nodeId: node.id,
            aspectRatio: 'original',
            rect: fullCropRect()
        })
        window.requestAnimationFrame(() => requestNodeToolFocus(node.id))
    }, [node, openImageEditSession, selectNodes, translate])

    const describeImage = () => {
        const store = useUiStore.getState()
        const source = store.nodes.find((item) => item.id === node.id)
        if (!canvasRuntime?.canMutate || !canvasRuntime.canUseFeature('canvas.generate') || !source?.data.mediaUrl)
            return
        const position = placeNodeWithoutOverlap(
            {x: source.position.x + 340, y: source.position.y},
            {width: 320, height: 228},
            store.nodes.map(toNodeRect)
        )
        const targetId = addNode(
            'text',
            position,
            {
                title: translate('components.canvas.node.image.node.media.image.tools.5b023850', {
                    p0: source.data.title ?? ''
                }),
                mediaKind: 'text',
                zoneId: source.data.zoneId,
                status: 'empty',
                imageDescribe: {sourceNodeId: source.id},
                prompt: translate('components.canvas.node.image.node.media.image.tools.c3e6b21b'),
                composerRefs: [nodeToComposerRef(source)]
            },
            {nodeId: source.id, role: 'source', kind: 'reference'}
        )
        setPanelOpen(false)
        selectNodes([targetId])
        window.requestAnimationFrame(() => requestNodeToolFocus(targetId))
    }

    const startTouchEdit = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.image.node.media.image.tools.9657b90a'))
            return
        }
        setPanelOpen(false)
        selectNodes([node.id])
        openTouchEditSession({nodeId: node.id})
        window.requestAnimationFrame(() => requestNodeToolFocus(node.id))
    }, [node, openTouchEditSession, selectNodes, translate])

    const startLayerSplit = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.image.node.media.image.tools.9657b90a'))
            return
        }
        if (canvasRuntime && (!canvasRuntime.canEdit || !canvasRuntime.canUseFeature('canvas.generate'))) {
            message.warning(translate('components.canvas.node.image.node.media.image.tools.d872bf82'))
            return
        }
        setPanelOpen(false)
        selectNodes([node.id])
        openLayerSplitSession({nodeId: node.id})
        window.requestAnimationFrame(() => requestNodeToolFocus(node.id))
    }, [canvasRuntime, node, openLayerSplitSession, selectNodes, translate])

    const startExpand = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.image.node.media.image.tools.9657b90a'))
            return
        }
        setPanelOpen(false)
        selectNodes([node.id])
        openImageEditSession({
            mode: 'expand',
            nodeId: node.id,
            aspectRatio: 'original',
            rect: initialExpandRect(),
            showGrid: false
        })
        window.requestAnimationFrame(() => requestNodeToolFocus(node.id))
    }, [node, openImageEditSession, selectNodes, translate])

    const startMaskSession = useCallback(
        (mode: 'erase' | 'repaint') => {
            if (!node.data.mediaUrl) {
                message.warning(translate('components.canvas.node.image.node.media.image.tools.9657b90a'))
                return
            }
            setPanelOpen(false)
            selectNodes([node.id])
            openImageEditSession({
                mode,
                nodeId: node.id,
                aspectRatio: node.data.generationOptions?.aspectRatio || '1:1',
                rect: fullCropRect(),
                maskTool: 'brush',
                brushSize: MASK_BRUSH_DEFAULT,
                repaintPrompt: mode === 'repaint' ? '' : undefined
            })
            requestNodeToolFocus(node.id)
        },
        [node, openImageEditSession, selectNodes, translate]
    )

    const startMatting = useCallback(() => {
        if (!node.data.mediaUrl) {
            message.warning(translate('components.canvas.node.image.node.media.image.tools.9657b90a'))
            return
        }
        if (canvasRuntime && !canvasRuntime.canMutate) {
            message.error(translate('components.canvas.node.image.node.media.image.tools.66017b87'))
            return
        }
        const scopeKey = useUiStore.getState().scopeKey
        void runRequestSingleFlight(`${scopeKey}:${node.id}:image-matting`, async () => {
            setPanelOpen(false)
            const occupied = useUiStore.getState().nodes.map((item) => toNodeRect(item))
            const desired = {x: node.position.x + 310, y: node.position.y}
            const position = placeNodeWithoutOverlap(desired, {width: 240, height: 180}, occupied)
            const targetId = addNode('image', position, {
                title: translate('components.canvas.node.image.node.media.image.tools.11dace8f'),
                subtitle: translate('components.canvas.node.image.node.media.image.tools.5c9013f4', {
                    p0: node.data.title ?? ''
                }),
                zoneId: node.data.zoneId,
                status: 'generating',
                mediaKind: 'image',
                imagePurpose: 'matting',
                prompt: node.data.prompt,
                storyboardId: node.data.storyboardId,
                composerHidden: true,
                canvasTransient: true,
                imageToolOptions: {sourceNodeId: node.id},
                resultSummary: translate('components.canvas.node.image.node.media.image.tools.a3f24ba6')
            })
            addConnection({source: node.id, target: targetId, sourceHandle: null, targetHandle: null}, 'reference')
            selectNodes([targetId])
            window.requestAnimationFrame(() => requestNodeToolFocus(targetId))
            try {
                const file = await removeImageBackgroundToFile(node.data.mediaUrl!, `${node.data.title}-matting`)
                const beforeUpload = useUiStore.getState()
                if (beforeUpload.scopeKey !== scopeKey || !beforeUpload.nodes.some((item) => item.id === targetId))
                    return
                const resource = canvasRuntime ? await canvasRuntime.uploadResource(file, 'IMAGE') : null
                const mediaUrl = resource?.resourceUrl || (await uploadImageToOssWithToast(file, () => undefined))
                const store = useUiStore.getState()
                if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === targetId)) return
                if (!mediaUrl)
                    throw new Error(translate('components.canvas.node.image.node.media.image.tools.6408ad0a'))
                store.updateNodeData(targetId, {
                    status: 'success',
                    mediaUrl,
                    mediaKind: 'image',
                    ...(resource
                        ? {
                              canvasResourceIds: [String(resource.resourceId)],
                              canvasPrimaryResourceId: String(resource.resourceId)
                          }
                        : {}),
                    canvasTransient: false,
                    errorMessage: undefined,
                    resultSummary: translate('components.canvas.node.image.node.media.image.tools.a2a96d02')
                })
                if (canvasRuntime) await canvasRuntime.saveNow()
                message.success(translate('components.canvas.node.image.node.media.image.tools.89cc63c0'))
            } catch (error: unknown) {
                const store = useUiStore.getState()
                if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === targetId)) return
                const errorMessage =
                    (error as Error)?.message ||
                    translate('components.canvas.node.image.node.media.image.tools.c3e9d5fd')
                store.deleteNodes([targetId])
                message.error(errorMessage)
            }
        }).catch(() => undefined)
    }, [addConnection, addNode, canvasRuntime, node, selectNodes, translate])

    const runAiTool = useCallback(
        (key: ImageAiToolKind) => {
            if (key === 'hd') return startHd()
            if (key === 'crop') return startCrop()
            if (key === 'expand') return startExpand()
            if (key === 'matting') return startMatting()
            if (key === 'erase') return startMaskSession('erase')
            if (key === 'repaint') return startMaskSession('repaint')
            message.info(translate('components.canvas.node.image.node.media.image.tools.650a09c8'))
        },
        [startCrop, startExpand, startHd, startMaskSession, startMatting, translate]
    )

    const lightingDisabled = !node.data.mediaUrl
    const multiAngleDisabled = !node.data.mediaUrl

    const aiMenuContent = (
        <CanvasDropdownMenu
            ariaLabel={translate('components.canvas.node.image.node.media.image.tools.da14304f')}
            items={IMAGE_AI_TOOLS.map((tool) => ({
                key: tool.key,
                label: tool.label,
                icon: AI_TOOL_ICONS[tool.key],
                disabled: !tool.ready
            }))}
            onSelect={(key) => runAiTool(key as ImageAiToolKind)}
        />
    )

    return (
        <>
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.image.node.media.image.tools.97e8368f')}
                iconName="crop"
                icon={<ScissorOutlined aria-hidden />}
                disabled={!node.data.mediaUrl}
                onClick={startCrop}
            />
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.image.node.media.image.tools.629e5cac')}
                iconName="touchEdit"
                icon={<AimOutlined aria-hidden />}
                disabled={!node.data.mediaUrl}
                onClick={startTouchEdit}
            />
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.image.node.media.image.tools.b24494e8')}
                iconName="layers"
                icon={<BlockOutlined aria-hidden />}
                disabled={!node.data.mediaUrl}
                onClick={startLayerSplit}
            />
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.image.node.media.image.tools.79337849')}
                iconName="sun"
                icon={<BgColorsOutlined aria-hidden />}
                disabled={lightingDisabled}
                onClick={() => {
                    setPanelOpen(false)
                    openImageLighting(node.id)
                    requestNodeToolFocus(node.id)
                }}
            />
            <CanvasToolbarButton
                showLabel
                label={translate('components.canvas.node.image.node.media.image.tools.bbca33fa')}
                iconName="angle"
                icon={<RotateRightOutlined aria-hidden />}
                disabled={multiAngleDisabled}
                onClick={() => {
                    setPanelOpen(false)
                    openImageMultiAngle(node.id)
                    requestNodeToolFocus(node.id)
                }}
            />
            <StoryboardCompositionMenu node={node} />
            {canvasRuntime ? (
                <CanvasToolbarButton
                    showLabel
                    label={translate('components.canvas.node.image.node.media.image.tools.960adb55')}
                    icon={<FileTextOutlined aria-hidden />}
                    disabled={
                        !node.data.mediaUrl ||
                        !canvasRuntime.canMutate ||
                        !canvasRuntime.canUseFeature('canvas.generate')
                    }
                    onClick={describeImage}
                />
            ) : null}
            <ImageToolsPopover
                open={panelOpen && toolsAnchor === 'ai'}
                onOpenChange={(open) => {
                    if (open) openToolsPanel('ai')
                    else setPanelOpen(false)
                }}
                content={aiMenuContent}
            >
                <CanvasToolbarButton
                    showLabel
                    label={translate('components.canvas.node.image.node.media.image.tools.da14304f')}
                    iconName="sparkle"
                    icon={<HighlightOutlined aria-hidden />}
                    onClick={() => openToolsPanel('ai')}
                />
            </ImageToolsPopover>
        </>
    )
}

function ImageToolsPopover({
    open,
    onOpenChange,
    content,
    children
}: {
    open: boolean
    onOpenChange: (open: boolean) => void
    content: ReactNode
    children: ReactNode
}) {
    useTranslation()
    return (
        <CanvasPopover
            open={open}
            onOpenChange={onOpenChange}
            trigger="click"
            placement="bottom"
            arrow={false}
            destroyOnHidden={false}
            getPopupContainer={(trigger) => trigger.closest('.canvas') ?? document.body}
            classNames={{root: IMAGE_TOOLS_POPOVER_CLASS}}
            content={content}
        >
            <span className="node-media-toolbar__popover-anchor">{children}</span>
        </CanvasPopover>
    )
}

export default NodeMediaImageTools
