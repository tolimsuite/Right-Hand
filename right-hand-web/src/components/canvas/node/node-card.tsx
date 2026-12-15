'use client'

import { EmotionFaceOverlay } from './emotion/emotion-face-overlay'

import {
  memo,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ChangeEvent,
  type CSSProperties,
  type PointerEvent as ReactPointerEvent
} from 'react'
import { Handle, NodeResizeControl, Position, useConnectionStore, useReactFlow, useUpdateNodeInternals, type NodeProps, type ResizeParams } from '@xyflow/react'
import { ExpandAltOutlined, PlayCircleOutlined, WarningOutlined } from '@ant-design/icons'
import { Tooltip, message } from 'antd'
import { STUDIO_NODE_META } from '@/utils/studio/catalog'
import { useUiStore } from '@/stores/canvas/ui'
import { AudioNodePreview } from './audio/audio-node-preview'
import { NodeLabelDecoration } from './node-labels'
import { useCreationStore } from '@/stores/canvas/creation'
import type { CanvasNode, MediaKind, NodeKind } from '@/types'
import { useQuoteReferenceMarkers } from '@/stores/canvas/quote-reference-issues'
import { connectionCandidateDisabledReason } from '@/utils/studio/library-link'
import { openFlowBoundEntity } from '@/utils/studio/flow-entity-editor'
import {
  dispatchFlowGenerateStoryboardImage,
  dispatchFlowGenerateVideo,
  isFlowStoryboardStillNode
} from '@/utils/studio/flow-storyboard-media'
import { resolveConnectionHandle } from '@/utils/studio/connection-handle'
import { ConnectionHandleGlyph } from '../edge/connection-handle-glyph'
import { isConnectionMotionTarget } from '@/utils/studio/connection-target-motion'
import { placeNodeWithoutOverlap, toNodeRect } from '@/utils/studio/node-placement'
import {
  rememberMediaAspectRatio,
  GRID_STORYBOARD_MAX_HEIGHT,
  GRID_STORYBOARD_MIN_HEIGHT,
  isEmptyAspectNode,
  nodeDimensions
} from '@/utils/studio/node-lod'
import { uploadAudioToOssWithToast, uploadImageToOssWithToast, uploadVideoToOssWithToast } from '@/utils/oss-upload'
import { referencePickDisabledReason } from '@/utils/studio/reference-picker'
import { captureCanvasVideoFrame } from '@/utils/studio/canvas-video-frame-capture'
import { beginOperationRun, createOperationInputHash, isOperationInputCurrent, isOperationRunCurrent } from '@/utils/studio/operation-run'
import {
  resolveNodeMediaKind,
  nodeMediaDownloadType
} from '@/utils/studio/node-media'
import { downloadMediaFileWithToast } from '@/utils/media-file-download'
import { openImagePreviewModal } from '@/utils/open-image-preview-modal'
import { openVideoPreviewModal } from '@/utils/open-video-preview-modal'
import { isImagePreviewUrl } from './media-preview'
import { NodeContentHeader } from './node-content-header'
import { NodeIcon } from './node-icon'
import { ScriptNodePreview } from './script/script-node-preview'
import { ScriptNodeWorkspaceModal } from './script/script-node-workspace-modal'
import {
  isImageHdConfigNode,
  isImageMattingPendingNode,
  isImagePendingNode,
  isMediaFillNode,
  isVideoContentNode,
  isVideoHdConfigNode,
  isVideoOperationResultNode,
  isMediaDerivationNode,
  isVideoClipDraftNode,
  isVideoPendingNode,
  isGridStoryboardNode,
  isEmptyPlaceholderNode,
  needsStoryboardImage
} from '@/utils/studio/image-node'
import { NodeEmptyPreview } from './node-empty-preview'
import { TextNodeEditor } from './text/text-node-editor'
import { isScriptContentNode, resolveScriptNodeText } from '@/utils/studio/script-node'
import { ImageNodePreview } from './image/image-node-preview'
import { ImageResultGallery } from './image/image-result-gallery'
import { StyleLibraryNodePreview } from './style-library-node-preview'
import { ImageCropOverlay } from './image/image-crop-overlay'
import { ImageExpandOverlay } from './image/image-expand-overlay'
import { GridStoryboardNodePreview } from './grid-storyboard/grid-storyboard-node-preview'
import { ImageMattingSparkle } from './image/image-matting-sparkle'
import { VideoNodePreview } from './video/video-node-preview'
import { NodeExternalTitle, ImagePendingPreview } from './node-external-title'
import { NodeGenerationSurface } from './node-generation-surface'
import { useTheme } from '@/styles/antd-style'
import { DirectorNodeEntry } from '@/components/studio/director/director-node-entry'
import { resolveDirectorNodePreviewUrl } from '@/utils/studio/director-scene'
import {
  parseCaptureVideoFrameEvent,
  CAPTURE_VIDEO_FRAME_EVENT
} from '@/utils/studio/node-media-events'
import { isMaterialNodeKind } from '@/utils/studio/node-kind'
import { VerticalResizeHandles } from './vertical-resize-handles'
import { useCanvasProjectRuntime } from '@/components/studio/free/canvas-project-runtime-context'
import { useCanvasImageGallery } from '@/hooks/studio/use-canvas-image-gallery'
import type { CanvasImageGalleryResult } from '@/utils/canvas/canvas-image-gallery'
import { apiErrorMessage } from '@/utils/api-error'
import { FrameBreakdownNode } from './frame-breakdown-node'
import { SmartEditNode } from './smart-edit/smart-edit-node'
import { useSmartEdit } from '@/stores/canvas/smart-edit'
import { AUDIO_OPERATION_LABELS } from '@/utils/studio/audio-edit'
import { ReadOnlyNodeCard } from './read-only-node-card'
function NodeCardComponent({ id, data, selected, isConnectable, positionAbsoluteX, positionAbsoluteY }: NodeProps<CanvasNode>) {
  const invalidReferences = useQuoteReferenceMarkers(state => state[id]?.count ?? 0)
  const canvasRuntime = useCanvasProjectRuntime()
  const { isDarkMode } = useTheme()
  const serverReadOnly = Boolean(canvasRuntime && !canvasRuntime.canEdit)
  const updateNodeInternals = useUpdateNodeInternals()
  const { getViewport, setViewport } = useReactFlow()
  const cardRef = useRef<HTMLElement>(null)
  const shellRef = useRef<HTMLDivElement>(null)
  const fileInputRef = useRef<HTMLInputElement>(null)
  const fileUploadInFlight = useRef(false)
  const videoRef = useRef<HTMLVideoElement>(null)
  const task = useUiStore((state) => state.tasks.find(
    (item) => (item.nodeId === id || item.targetNodeIds?.includes(id)) && (
      item.status === 'running' || item.status === 'queued' || item.status === 'waiting'
    )
  ))
  const referencePicker = useUiStore((state) => state.referencePicker)
  const referenceTarget = useUiStore((state) => referencePicker
    ? state.nodes.find((node) => node.id === referencePicker.targetNodeId)
    : undefined)
  const selectNodes = useUiStore((state) => state.selectNodes)
  const updateNodeData = useUiStore((state) => state.updateNodeData)
  const addNode = useUiStore((state) => state.addNode)
  const canvasMode = useUiStore((state) => state.canvasMode)
  const scopeKey = useUiStore((state) => state.scopeKey)
  const smartEditPreview = useSmartEdit((state) => state.scopeKey === scopeKey && state.nodeId === id && state.chrome === 'docked')
  const smartEditDockHeight = useSmartEdit((state) => state.scopeKey === scopeKey && state.nodeId === id && state.chrome === 'docked' ? state.dockHeight : 0)
  const reducedMotion = useUiStore((state) => state.reducedMotion)
  const emotionSession = useUiStore((state) => state.emotionSession?.nodeId === id && state.emotionSession.sourceUrl === data.mediaUrl ? state.emotionSession : null)
  const imageEditSession = useUiStore((state) => (
    state.imageEditSession?.nodeId === id ? state.imageEditSession : null
  ))
  const videoEditSession = useUiStore((state) => (
    state.videoEditSession?.nodeId === id ? state.videoEditSession : null
  ))
  const [uploadProgress, setUploadProgress] = useState<number | null>(null)
  const [captureBusy, setCaptureBusy] = useState(false)
  const captureInFlight = useRef(false)
  const [textWorkspace, setTextWorkspace] = useState<'closed' | 'open' | 'closing'>('closed')
  const [intrinsicMedia, setIntrinsicMedia] = useState<{ url: string; aspectRatio: number } | null>(null)
  const [resizePreview, setResizePreview] = useState<{ width: number; height: number } | null>(null)
  const [collapsedGalleryTaskId, setCollapsedGalleryTaskId] = useState<string | null>(null)
  const [selectingGalleryResultId, setSelectingGalleryResultId] = useState<string | null>(null)
  const meta = STUDIO_NODE_META[data.kind]
  const liveNode = useUiStore((state) => {
    if (data.kind !== 'storyboard_script' && data.kind !== 'director') return null
    return state.nodes.find((item) => item.id === id) ?? null
  })
  const liveDirectorPreview = useUiStore((state) => {
    if (data.kind !== 'director') return undefined
    const node = state.nodes.find((item) => item.id === id)
    return node ? resolveDirectorNodePreviewUrl(node.data, state.directorScenes) : undefined
  })
  const cardData = useMemo(() => {
    const base = liveNode?.data ?? data
    if (base.kind !== 'director' || !liveDirectorPreview) return base
    if (base.mediaUrl === liveDirectorPreview && base.mediaKind === 'image') return base
    return {
      ...base,
      mediaUrl: liveDirectorPreview,
      mediaKind: 'image' as const,
      status: base.status === 'empty' ? 'success' as const : base.status
    }
  }, [data, liveDirectorPreview, liveNode])
  const requestedImageCount = Number(cardData.generationOptions?.count) || 1
  const imageGallery = useCanvasImageGallery({
    runtime: canvasRuntime,
    nodeId: id,
    taskId: cardData.canvasCurrentTaskId,
    enabled: cardData.kind === 'image' && cardData.imagePurpose !== 'layer_separation' && cardData.status === 'success'
      && Boolean(cardData.mediaUrl) && requestedImageCount > 1
  })
  const imageEditing = Boolean(imageEditSession)
  const emotionEditing = Boolean(emotionSession)
  const showImageGallery = imageGallery.results.length > 1 && cardData.kind === 'image'
    && imageGallery.results.some((result) => result.resultId === cardData.canvasCurrentResultId)
    && !imageEditing && !emotionEditing
  const galleryCollapsed = Boolean(cardData.canvasCurrentTaskId && collapsedGalleryTaskId === cardData.canvasCurrentTaskId)
  const intrinsicMediaAspectRatio = intrinsicMedia && intrinsicMedia.url === cardData.mediaUrl ? intrinsicMedia.aspectRatio : null
  const storedDimensions = nodeDimensions({ data: cardData }, intrinsicMediaAspectRatio)
  const animateAspectSize = canvasMode === 'free' && selected && !resizePreview && isEmptyAspectNode(cardData)
  const [previewW, previewH] = (cardData.generationOptions?.aspectRatio || '16:9').split(/[:/]/).map(Number)
  const previewRatio = previewW > 0 && previewH > 0 ? previewW / previewH : 16 / 9
  const galleryColumns = Math.ceil(Math.sqrt(imageGallery.results.length))
  const galleryRows = Math.ceil(imageGallery.results.length / galleryColumns)
  const dimensions = smartEditPreview ? { width: Math.min(480, 480 * previewRatio), height: Math.min(480, 480 / previewRatio) }
    : resizePreview ?? (showImageGallery && !galleryCollapsed
      ? { width: storedDimensions.width * galleryColumns + (galleryColumns - 1) * 8,
          height: storedDimensions.height * galleryRows + (galleryRows - 1) * 8 }
      : storedDimensions)
  useEffect(() => {
    if (!smartEditPreview || !smartEditDockHeight) return
    const element = cardRef.current?.closest('.react-flow')
    if (!element) return
    const positionPreview = () => {
      const viewport = element.getBoundingClientRect()
      const availableHeight = Math.max(80, window.innerHeight - smartEditDockHeight - viewport.top)
      const zoom = Math.max(0.1, Math.min(1, getViewport().zoom, (availableHeight - 48) / dimensions.height, (viewport.width - 64) / dimensions.width))
      void setViewport({ x: viewport.width / 2 - (positionAbsoluteX + dimensions.width / 2) * zoom, y: availableHeight / 2 - (positionAbsoluteY + dimensions.height / 2) * zoom, zoom })
    }
    positionPreview()
    const observer = new ResizeObserver(positionPreview)
    observer.observe(element)
    return () => observer.disconnect()
  }, [dimensions.height, dimensions.width, getViewport, positionAbsoluteX, positionAbsoluteY, setViewport, smartEditDockHeight, smartEditPreview])
  const textContent = cardData.kind === 'text' || cardData.kind === 'storyboard_script'
    ? resolveScriptNodeText(cardData)
    : resolveScriptNodeText(cardData) || cardData.resultSummary || cardData.subtitle || (
      cardData.prompt !== meta.defaultPrompt ? cardData.prompt : ''
    )
  const scriptNode = isScriptContentNode(cardData)
  const plainTextNode = cardData.kind === 'text' && !cardData.flowBinding
  const canOpenTextWorkspace = cardData.kind !== 'storyboard_script' && (scriptNode || plainTextNode || Boolean(cardData.textEditingEnabled))
  const imagePendingNode = isImagePendingNode(cardData)
  const imageHdConfigNode = isImageHdConfigNode(cardData)
  const imageMattingPendingNode = isImageMattingPendingNode(cardData)
  const videoContentNode = isVideoContentNode(cardData)
  const videoPendingNode = isVideoPendingNode(cardData)
  const videoHdConfigNode = isVideoHdConfigNode(cardData)
  const videoOperationResultNode = isVideoOperationResultNode(cardData)
  const videoClipDraftNode = isVideoClipDraftNode(cardData)
  const mediaDerivationNode = isMediaDerivationNode(cardData)
    || (cardData.kind === 'voice' && !cardData.flowBinding && Boolean(cardData.mediaUrl || cardData.audioEdit))
  const mediaFillNode = isMediaFillNode(cardData)
  const materialNode = canvasMode === 'free' && isMaterialNodeKind(cardData.kind)
  const gridStoryboardNode = isGridStoryboardNode(cardData)
  const frameBreakdownNode = cardData.kind === 'frame_breakdown' || cardData.kind === 'smart_edit'
  const storyboardAwaitingImage = needsStoryboardImage(cardData)
  const hasContent = Boolean(
    cardData.mediaUrl
    || gridStoryboardNode
    || textContent.trim()
    || (cardData.kind === 'director' && cardData.directorSceneId)
  )
  const directorHasPreview = cardData.kind === 'director' && Boolean(cardData.mediaUrl)
  const effectiveMediaKind = resolveNodeMediaKind(cardData.kind, cardData.mediaKind)
  const generationMediaKind: MediaKind = cardData.kind === 'voice'
    ? 'audio'
    : cardData.kind === 'text' || cardData.kind === 'storyboard_script' || cardData.kind === 'note'
      ? 'text'
      : effectiveMediaKind ?? 'image'

  const commitNodeResize = useCallback((params: ResizeParams) => {
    const state = useUiStore.getState()
    const target = state.nodes.find((node) => node.id === id)
    if (!target) return
    const parentGroup = target.data.groupId
      ? state.groups.find((group) => group.id === target.data.groupId)
      : undefined
    state.resizeNodeFrame(id, {
      position: {
        x: params.x + (parentGroup?.position.x ?? 0),
        y: params.y + (parentGroup?.position.y ?? 0)
      },
      width: params.width,
      height: params.height
    })
  }, [id])

  const resizeGridStoryboardWithKeyboard = useCallback((
    direction: 'expand' | 'shrink' | 'widen' | 'narrow',
    step: number
  ) => {
    if (direction === 'widen' || direction === 'narrow') return
    const state = useUiStore.getState()
    const target = state.nodes.find((node) => node.id === id)
    if (!target || !isGridStoryboardNode(target.data)) return
    const current = nodeDimensions(target)
    const requestedHeight = current.height + (direction === 'expand' ? step : -step)
    const height = Math.max(
      GRID_STORYBOARD_MIN_HEIGHT,
      Math.min(GRID_STORYBOARD_MAX_HEIGHT, requestedHeight)
    )
    if (height === current.height) return
    state.resizeNodeFrame(id, {
      position: { x: target.position.x, y: target.position.y - (height - current.height) },
      width: current.width,
      height
    })
  }, [id])
  const generating = data.status === 'queued' || data.status === 'generating'
  const connectionDisabledReason = useConnectionStore(state => {
    const connection = state.connection
    if (canvasMode !== 'free' || !connection.inProgress) return undefined
    return connectionCandidateDisabledReason({ id: connection.fromNode.id,
      kind: connection.fromNode.data.kind as NodeKind, role: connection.fromHandle.type }, { id, kind: cardData.kind }, canvasMode)
  })
  const manualInputAllowed = canvasMode !== 'free' || (cardData.kind !== 'voice' && !materialNode)
  const connectionMotionTarget = canvasMode === 'free' && !serverReadOnly && !reducedMotion && !connectionDisabledReason && isConnectionMotionTarget(cardData)
  const uploading = uploadProgress !== null
  const emptyPlaceholderNode = !frameBreakdownNode && isEmptyPlaceholderNode({
    data: cardData,
    textContent,
    generating,
    uploading,
    scriptNode,
    mediaFillNode,
    gridStoryboardNode,
    imagePendingNode,
    videoPendingNode,
    imageHdConfigNode,
    imageMattingPendingNode,
    videoHdConfigNode
  })
  const nextStepsEnabled = canvasMode === 'free'
    && emptyPlaceholderNode
    && !cardData.emptyNextStepConsumed
  const showExternalTitle = scriptNode || frameBreakdownNode || mediaFillNode || gridStoryboardNode || imagePendingNode || imageHdConfigNode || imageMattingPendingNode || videoPendingNode || videoHdConfigNode || videoOperationResultNode || videoClipDraftNode || mediaDerivationNode || emptyPlaceholderNode
  const titleBusy = Boolean(canvasRuntime?.isNodeBusy(id)) || data.status === 'queued' || data.status === 'generating'
  const titleEditable = canvasMode === 'free' && !titleBusy && (!canvasRuntime || canvasRuntime.canEdit)
  const mediaPlaceholderShell = emptyPlaceholderNode
  const retryKind = cardData.kind === 'image' || cardData.kind === 'video' || cardData.kind === 'text'
    ? cardData.kind
    : undefined
  const retryConfig = useMemo(() => cardData.canvasGenerationRetry ?? (retryKind && cardData.prompt ? {
    kind: retryKind,
    prompt: cardData.prompt,
    model: cardData.model,
    negativePrompt: cardData.negativePrompt,
    generationOptions: cardData.generationOptions
  } : undefined), [cardData.canvasGenerationRetry, cardData.generationOptions, cardData.model,
    cardData.negativePrompt, cardData.prompt, retryKind])
  const resultSyncFailed = cardData.status === 'failed' && cardData.canvasLatestTaskStatus === 'SUCCEEDED'
  const retryable = Boolean(canvasRuntime && (retryConfig || resultSyncFailed) && !serverReadOnly && !cardData.canvasTransient && !cardData.mediaUrl
    && (cardData.status === 'failed'
      || (cardData.status === 'empty' && ['CANCELLED', 'CANCELED'].includes(String(cardData.canvasLatestTaskStatus || '').toUpperCase()))))
  const retryGeneration = useCallback(() => {
    if (!canvasRuntime || !retryable) return
    if (resultSyncFailed) {
      void canvasRuntime.refreshWorkspace().catch((error: unknown) => message.error(apiErrorMessage(error, '刷新结果失败')))
      return
    }
    if (!retryConfig) return
    useUiStore.getState().updateNodeData(id, {
      ...(retryConfig.model ? { model: retryConfig.model } : {}),
      ...(retryConfig.negativePrompt ? { negativePrompt: retryConfig.negativePrompt } : {})
    })
    selectNodes([id])
    void canvasRuntime.generateNode(retryConfig.kind, id, retryConfig.prompt, retryConfig.generationOptions as {
      sessionId?: string
      imageUpscale?: { sourceNodeId: string; modelCode: string; sourceWidth: number; sourceHeight: number; scale: 2 | 4 | 6 }
      imageEdit?: import('@/hooks/studio/use-canvas-project-workspace').CanvasImageEditInput
    }).catch((error: unknown) => message.error(apiErrorMessage(error, '重新生成失败')))
  }, [canvasRuntime, id, resultSyncFailed, retryConfig, retryable, selectNodes])
  const canvasOnlyInFlow = canvasMode === 'flow' && !data.flowBinding
  const uploadable = !serverReadOnly && !data.flowBinding && !data.mediaDerivation && !data.videoSubjectEdit && !data.audioEdit && data.videoPurpose !== 'depth_capture' && (
    data.kind === 'image'
    || data.kind === 'video'
    || data.kind === 'voice'
    || data.kind === 'text'
    || data.kind === 'storyboard_script'
  )
  const referenceCandidate = referencePicker && referenceTarget
    ? { id, data }
    : null
  const referenceDisabledReason = referenceCandidate && referenceTarget
    ? referencePickDisabledReason(referenceTarget, referenceCandidate)
    : null
  const referenceTooltip = referencePicker
    ? referenceDisabledReason
      ? referenceDisabledReason
      : <><strong>{data.title}</strong><span>{meta.description}</span></>
    : null

  useEffect(() => {
    if (canvasMode === 'free') return
    if (typeof window.requestAnimationFrame !== 'function') {
      updateNodeInternals(id)
      return
    }
    const frame = window.requestAnimationFrame(() => updateNodeInternals(id))
    return () => window.cancelAnimationFrame(frame)
  }, [dimensions.height, dimensions.width, id, canvasMode, updateNodeInternals])

  const rememberIntrinsicMediaSize = useCallback((width: number, height: number) => {
    const mediaUrl = cardData.mediaUrl
    if (!mediaUrl) return
    const aspectRatio = rememberMediaAspectRatio(mediaUrl, width, height)
    if (!aspectRatio) return
    setIntrinsicMedia((current) => current && current.url === mediaUrl && Math.abs(current.aspectRatio - aspectRatio) < .0001
      ? current
      : { url: mediaUrl, aspectRatio })
    if (canvasMode === 'free') return
    const persisted = useUiStore.getState().nodes.find((item) => item.id === id)?.data.mediaAspectRatio
    if (typeof persisted === 'number' && Math.abs(persisted - aspectRatio) < 0.0001) return
    useUiStore.getState().updateNodeData(id, { mediaAspectRatio: aspectRatio }, false)
  }, [cardData.mediaUrl, id, canvasMode])

  const updateConnectionHandle = useCallback((event: ReactPointerEvent<HTMLElement>) => {
    const shell = shellRef.current
    if (!shell || event.buttons) return
    const hit = resolveConnectionHandle({
      pointerX: event.clientX,
      pointerY: event.clientY,
      rect: shell.getBoundingClientRect()
    })
    if (hit?.side === 'left') {
      shell.style.setProperty('--connection-handle-left-x', `${hit.x}px`)
      shell.style.setProperty('--connection-handle-left-y', `${hit.y}px`)
    } else {
      shell.style.removeProperty('--connection-handle-left-x')
      shell.style.removeProperty('--connection-handle-left-y')
    }
    if (hit?.side === 'right') {
      shell.style.setProperty('--connection-handle-right-x', `${hit.x}px`)
      shell.style.setProperty('--connection-handle-right-y', `${hit.y}px`)
    } else {
      shell.style.removeProperty('--connection-handle-right-x')
      shell.style.removeProperty('--connection-handle-right-y')
    }
  }, [])

  const clearConnectionHandle = useCallback(() => {
    const shell = shellRef.current
    if (!shell) return
    shell.style.removeProperty('--connection-handle-left-x')
    shell.style.removeProperty('--connection-handle-left-y')
    shell.style.removeProperty('--connection-handle-right-x')
    shell.style.removeProperty('--connection-handle-right-y')
  }, [])

  const openConnectedNodeMenu = useCallback((
    side: 'source' | 'target',
    event: React.MouseEvent<HTMLElement>
  ) => {
    event.preventDefault()
    event.stopPropagation()
    window.dispatchEvent(new CustomEvent('canvas:open-connected-node-menu', {
      detail: { nodeId: id, side, clientX: event.clientX, clientY: event.clientY }
    }))
  }, [id])

  const selectFromHeader = useCallback(() => {
    if (!referencePicker) selectNodes([id])
  }, [id, referencePicker, selectNodes])

  const openImageToolsFromHeader = useCallback(() => {
    if (referencePicker) return
    selectNodes([id])
    runOnNextBrowserFrame(() => {
      window.dispatchEvent(new CustomEvent('canvas:open-image-tools', { detail: { nodeId: id } }))
    })
  }, [id, referencePicker, selectNodes])

  const openStoryboardEditor = useCallback(() => {
    if (referencePicker) return
    selectNodes([id])
    const binding = useUiStore.getState().nodes.find((item) => item.id === id)?.data.flowBinding
      ?? data.flowBinding
    if (binding) {
      const store = useCreationStore.getState()
      if (!openFlowBoundEntity(binding, store.formData.storyboardScript.panels, store.currentProjectId)) {
        message.warning('未找到对应分镜，请刷新后重试')
      }
      return
    }
    window.requestAnimationFrame(() => {
      window.dispatchEvent(new CustomEvent('canvas:open-storyboard-editor', { detail: { nodeId: id } }))
    })
  }, [data.flowBinding, id, referencePicker, selectNodes])

  const openPreview = useCallback(() => {
    const mediaUrl = cardData.mediaUrl
    if (!mediaUrl) return
    if (effectiveMediaKind === 'video' && !isImagePreviewUrl(mediaUrl)) {
      openVideoPreviewModal({ url: mediaUrl, title: cardData.title })
      return
    }
    if (effectiveMediaKind === 'image' || isImagePreviewUrl(mediaUrl)) {
      openImagePreviewModal({ url: mediaUrl, title: cardData.title })
    }
  }, [cardData.mediaUrl, cardData.title, effectiveMediaKind])

  const selectGalleryMain = useCallback(async (resultId: string) => {
    if (!canvasRuntime || selectingGalleryResultId) return
    setSelectingGalleryResultId(resultId)
    try {
      await canvasRuntime.selectNodeResult(id, resultId)
    } catch (error) {
      message.error(apiErrorMessage(error, '设置主图失败'))
    } finally {
      setSelectingGalleryResultId(null)
    }
  }, [canvasRuntime, id, selectingGalleryResultId])

  const downloadGalleryImage = useCallback((result: CanvasImageGalleryResult) => {
    void downloadMediaFileWithToast(result.resultUrl, `${cardData.title}-${result.resultIndex + 1}`, '图片')
  }, [cardData.title])

  const previewGalleryImage = useCallback((result: CanvasImageGalleryResult) => {
    openImagePreviewModal({ url: result.resultUrl, title: `${cardData.title} · 第${result.resultIndex + 1}张` })
  }, [cardData.title])

  const captureFrame = useCallback(async (frame: '首帧' | '当前帧' | '尾帧') => {
    if (!data.mediaUrl || captureInFlight.current || isImagePreviewUrl(data.mediaUrl)
      || canvasRuntime && !canvasRuntime.canMutate) return
    const duration = Number(videoRef.current?.duration)
    if (frame !== '首帧' && (!Number.isFinite(duration) || duration <= 0)) {
      message.warning('视频元数据尚未加载，请稍后再试')
      return
    }
    const targetSeconds = frame === '首帧' ? 0 : frame === '尾帧' ? duration : Number(videoRef.current?.currentTime) || 0
    const initial = useUiStore.getState()
    const source = initial.nodes.find(node => node.id === id)
    if (!source || source.data.mediaUrl !== data.mediaUrl) return
    const scopeKey = initial.scopeKey, sourceUrl = data.mediaUrl
    captureInFlight.current = true
    setCaptureBusy(true)
    const position = placeNodeWithoutOverlap(
      { x: source.position.x + 310, y: source.position.y },
      { width: 240, height: 180 }, initial.nodes.map(toNodeRect)
    )
    const targetId = addNode('image', position, {
      title: `${data.title} · ${frame}`, subtitle: `由 ${data.title} 截取`, zoneId: data.zoneId,
      status: 'generating', canvasTransient: true, mediaKind: 'image',
      imagePurpose: 'reference', prompt: `${data.title} ${frame}`, resultSummary: '正在截取并保存画面'
    }, { nodeId: id, role: 'source', kind: 'reference' })
    const runId = beginOperationRun(scopeKey, [targetId])
    if (!runId) { captureInFlight.current = false; setCaptureBusy(false); return }
    const targetHash = createOperationInputHash(scopeKey, [targetId])
    const targetExists = () => useUiStore.getState().scopeKey === scopeKey
      && useUiStore.getState().nodes.some(node => node.id === targetId)
    const sourceCurrent = () => useUiStore.getState().nodes.some(node => node.id === id && node.data.mediaUrl === sourceUrl)
    const targetCurrent = () => isOperationRunCurrent(scopeKey, runId, [targetId])
      && isOperationInputCurrent(scopeKey, targetHash, [targetId])
    let resultReady = false
    try {
      const file = await captureCanvasVideoFrame(sourceUrl, targetSeconds, `${data.title}-${frame}`, (phase, progress) => {
        if (!targetCurrent() || !sourceCurrent()) return
        const labels = { reading: '正在读取视频', seeking: '正在定位画面', encoding: '正在保存画面' }
        const percent = progress == null ? '' : ` ${Math.round(progress * 100)}%`
        useUiStore.getState().updateNodeData(targetId, { resultSummary: `${labels[phase]}${percent}` }, false)
      })
      if (!targetCurrent()) return
      if (!sourceCurrent()) throw new Error('原视频已变化，请重新截取')
      const { readMediaFileAspectRatio } = await import('@/utils/studio/media-file-aspect')
      const aspectRatio = await readMediaFileAspectRatio(file)
      if (!targetCurrent()) return
      if (!sourceCurrent()) throw new Error('原视频已变化，请重新截取')
      useUiStore.getState().updateNodeData(targetId, { resultSummary: '正在上传截取画面' }, false)
      const resource = canvasRuntime ? await canvasRuntime.uploadResource(file, 'IMAGE') : null
      const mediaUrl = canvasRuntime ? resource?.resourceUrl : await uploadImageToOssWithToast(file, () => undefined)
      if (!targetCurrent()) return
      if (!sourceCurrent()) throw new Error('原视频已变化，请重新截取')
      if (!mediaUrl) throw new Error('截取画面上传失败，请从原视频重试')
      useUiStore.getState().updateNodeData(targetId, {
        status: 'success', canvasTransient: false, mediaUrl, mediaAspectRatio: aspectRatio ?? undefined,
        errorMessage: undefined, resultSummary: `视频 ${formatFrameTime(targetSeconds)} 处画面`,
        operationRunId: undefined,
        ...(resource ? { canvasResourceIds: [String(resource.resourceId)], canvasPrimaryResourceId: String(resource.resourceId) } : {})
      })
      resultReady = true
      if (canvasRuntime) await canvasRuntime.saveNow()
      message.success(`${frame}已生成图片节点`)
    } catch (error: unknown) {
      if (!targetExists() || !resultReady && !targetCurrent()) return
      const detail = (error as Error)?.message || `${frame}截取失败`
      if (!resultReady) useUiStore.getState().updateNodeData(targetId, {
        status: 'failed', operationRunId: undefined, errorMessage: detail, resultSummary: detail
      })
      message.error(resultReady ? `画面已截取，但画布保存失败：${detail}` : detail)
    } finally {
      const store = useUiStore.getState()
      const target = store.scopeKey === scopeKey ? store.nodes.find(node => node.id === targetId) : undefined
      if (!resultReady && target?.data.operationRunId === runId) store.updateNodeData(targetId, {
        operationRunId: undefined,
        ...(target.data.status === 'generating' ? { status: 'failed', errorMessage: '结果节点已修改，请从原视频重新截帧' } : {})
      })
      captureInFlight.current = false
      setCaptureBusy(false)
    }
  }, [addNode, canvasRuntime, data.mediaUrl, data.title, data.zoneId, id])

  useEffect(() => {
    const handleCaptureRequest = (event: Event) => {
      const detail = parseCaptureVideoFrameEvent(event)
      if (detail.nodeId !== id || !detail.frame) return
      void captureFrame(detail.frame)
    }
    window.addEventListener(CAPTURE_VIDEO_FRAME_EVENT, handleCaptureRequest)
    return () => window.removeEventListener(CAPTURE_VIDEO_FRAME_EVENT, handleCaptureRequest)
  }, [captureFrame, id])

  const handleLocalFile = useCallback(async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file || data.flowBinding || fileUploadInFlight.current || uploadProgress !== null || (canvasRuntime && !canvasRuntime.canMutate)) return
    fileUploadInFlight.current = true
    setUploadProgress(0)
    const expectedScope = useUiStore.getState().scopeKey
    const expectedWorkspace = canvasRuntime?.project?.workspace.workspaceId
    let expectedUrl = data.mediaUrl
    const current = () => useUiStore.getState().scopeKey === expectedScope
      && canvasRuntime?.project?.workspace.workspaceId === expectedWorkspace
      && useUiStore.getState().nodes.some(node => node.id === id && node.data.kind === data.kind && node.data.mediaUrl === expectedUrl
        && (data.kind !== 'text' && data.kind !== 'storyboard_script' || node.data.documentContent === data.documentContent))
    try {
      if (canvasRuntime) {
        if (data.kind === 'text') {
          await canvasRuntime.importNodeText(id, file)
          return
        }
        if (data.kind === 'image' || data.kind === 'video' || data.kind === 'voice') {
          const { readMediaFileAspectRatio } = await import('@/utils/studio/media-file-aspect')
          const aspectRatio = data.kind === 'voice' ? null : await readMediaFileAspectRatio(file)
          if (!current()) return
          const resource = await canvasRuntime.uploadResource(file, data.kind === 'image' ? 'IMAGE' : data.kind === 'video' ? 'VIDEO' : 'AUDIO')
          if (!current()) return
          if (!resource.resourceUrl) throw new Error('素材上传未返回有效地址，请重试')
          updateNodeData(id, {
            mediaUrl: resource.resourceUrl, mediaKind: data.kind === 'voice' ? 'audio' : data.kind,
            mediaAspectRatio: aspectRatio ?? undefined, status: 'success', canvasTransient: false,
            errorMessage: undefined, resultSummary: file.name,
            ...(!data.mediaUrl && (data.kind === 'image' || data.kind === 'video') ? { composerHidden: true } : {}),
            canvasResourceIds: [String(resource.resourceId)], canvasPrimaryResourceId: String(resource.resourceId)
          }, true)
          try { await canvasRuntime.saveNow() }
          catch (error) { throw new Error(`素材已替换，但画布保存失败：${apiErrorMessage(error, '请重试保存')}`) }
          return
        }
      }
      if (data.kind === 'image' || data.kind === 'video') {
        const { createTrackedObjectUrl, revokeObjectUrl } = await import('@/utils/object-url')
        const { readMediaFileAspectRatio } = await import('@/utils/studio/media-file-aspect')
        const aspectRatio = await readMediaFileAspectRatio(file)
        if (!current()) return
        const localUrl = createTrackedObjectUrl(file)
        const previousUrl = data.mediaUrl
        expectedUrl = localUrl
        updateNodeData(id, {
          mediaUrl: localUrl,
          mediaKind: data.kind === 'video' ? 'video' : 'image',
          mediaAspectRatio: aspectRatio ?? undefined,
          status: 'success',
          resultSummary: file.name
        }, true)
        setUploadProgress(0)
        try {
          const resource = canvasRuntime
            ? await canvasRuntime.uploadResource(file, data.kind === 'image' ? 'IMAGE' : 'VIDEO')
            : null
          const mediaUrl = resource?.resourceUrl || (data.kind === 'image'
            ? await uploadImageToOssWithToast(file, setUploadProgress)
            : await uploadVideoToOssWithToast(file, setUploadProgress))
          if (!current()) { revokeObjectUrl(localUrl); return }
          if (mediaUrl) {
            updateNodeData(id, {
              mediaUrl,
              mediaKind: data.kind === 'video' ? 'video' : 'image',
              mediaAspectRatio: aspectRatio ?? undefined,
              status: 'success',
              canvasTransient: false,
              errorMessage: undefined,
              resultSummary: file.name,
              ...(!previousUrl ? { composerHidden: true } : {}),
              ...(resource ? { canvasResourceIds: [String(resource.resourceId)], canvasPrimaryResourceId: String(resource.resourceId) } : {})
            }, false)
            revokeObjectUrl(localUrl)
            if (previousUrl?.startsWith('blob:')) revokeObjectUrl(previousUrl)
          } else {
            updateNodeData(id, {
              mediaUrl: previousUrl,
              mediaAspectRatio: data.mediaAspectRatio,
              status: data.status
            }, false)
            revokeObjectUrl(localUrl)
          }
        } catch (error: unknown) {
          if (current()) updateNodeData(id, {
            mediaUrl: previousUrl,
            mediaAspectRatio: data.mediaAspectRatio,
            status: data.status,
            ...(data.canvasTransient ? { errorMessage: apiErrorMessage(error, '上传失败，请重新选择文件') } : {})
          }, false)
          revokeObjectUrl(localUrl)
          throw error
        }
        return
      }
      setUploadProgress(0)
      if (data.kind === 'voice') {
        const resource = canvasRuntime ? await canvasRuntime.uploadResource(file, 'AUDIO') : null
        const mediaUrl = resource?.resourceUrl || await uploadAudioToOssWithToast(file)
        if (mediaUrl && current()) {
          updateNodeData(id, {
            mediaUrl,
            mediaKind: 'audio',
            status: 'success',
            canvasTransient: false,
            errorMessage: undefined,
            resultSummary: file.name,
            ...(resource ? { canvasResourceIds: [String(resource.resourceId)], canvasPrimaryResourceId: String(resource.resourceId) } : {})
          }, true)
        }
        return
      }
      if (data.kind !== 'text' && data.kind !== 'storyboard_script') return
      if (file.size > 2 * 1024 * 1024) {
        message.warning('文本文件不能超过 2MB')
        return
      }
      const content = (await file.text()).trim()
      if (!current()) return
      if (!content) {
        message.warning('文本文件没有可导入的内容')
        return
      }
      updateNodeData(id, {
        documentContent: content,
        mediaKind: 'text',
        status: 'success',
        canvasTransient: false,
        errorMessage: undefined
      }, true)
    } catch (error: unknown) {
      const detail = error as { msg?: string; message?: string }
      if (useUiStore.getState().scopeKey === expectedScope) message.error(detail.msg || detail.message || '文件导入失败')
    } finally {
      fileUploadInFlight.current = false
      setUploadProgress(null)
    }
  }, [canvasRuntime, data.canvasTransient, data.documentContent, data.flowBinding, data.kind, data.mediaAspectRatio, data.mediaUrl, data.status, id, updateNodeData, uploadProgress])

  const card = (
    <div
      ref={shellRef}
      data-connection-tilt={connectionMotionTarget ? 'true' : undefined}
      data-connection-disabled={connectionDisabledReason ? 'true' : undefined}
      className={`node-shell${animateAspectSize ? ' node-shell--aspect-transition' : ''}${showExternalTitle ? ' node-shell--titled' : ''}${scriptNode ? ' node-shell--script' : ''}${frameBreakdownNode || mediaFillNode || materialNode || gridStoryboardNode || imagePendingNode || videoPendingNode || imageHdConfigNode || imageMattingPendingNode || videoHdConfigNode || videoOperationResultNode || videoClipDraftNode || mediaDerivationNode || mediaPlaceholderShell ? ' node-shell--image' : ''}${imageEditSession ? ' is-image-editing' : ''}${videoEditSession ? ' is-video-editing' : ''}${selected ? ' is-selected' : ''}`}
      style={{ width: dimensions.width, height: dimensions.height } as CSSProperties}
      onPointerMove={updateConnectionHandle}
      onPointerLeave={clearConnectionHandle}
    >
      <NodeLabelDecoration data={cardData} />
      {showExternalTitle ? (
        smartEditPreview ? (
          <NodeExternalTitle kind="video" title="剪辑" plain />
        ) : gridStoryboardNode ? (
          <NodeExternalTitle
            kind={cardData.kind}
            title={cardData.title}
            plain
            disabledReason={titleBusy ? '任务运行中，完成后可重命名' : undefined}
            editable={titleEditable}
            onTitleChange={(title) => updateNodeData(id, { title }, true)}
          />
        ) : (
          <NodeExternalTitle
            kind={cardData.kind}
            title={cardData.title}
            disabledReason={titleBusy ? '任务运行中，完成后可重命名' : undefined}
            editable={titleEditable}
            onTitleChange={(title) => updateNodeData(id, { title }, true)}
          />
        )
      ) : null}
      <article
        ref={cardRef}
        className={`node-card node-card--${data.status} node-card--media-${cardData.mediaKind ?? 'none'} node-card--lod-${data.renderLod ?? 'full'}${generating ? ' node-card--generating' : ''}${selected ? ' is-selected' : ''}${canvasOnlyInFlow ? ' is-canvas-only' : ''}${frameBreakdownNode || mediaFillNode || materialNode || gridStoryboardNode || imagePendingNode || videoPendingNode || imageHdConfigNode || imageMattingPendingNode || videoHdConfigNode || videoOperationResultNode || videoClipDraftNode || mediaDerivationNode || mediaPlaceholderShell ? ' node-card--image-only' : ''}${showImageGallery ? ' node-card--image-gallery' : ''}${showImageGallery && galleryCollapsed ? ' is-gallery-collapsed' : ''}${emptyPlaceholderNode ? ' node-card--placeholder' : ''}${frameBreakdownNode ? ' node-card--frame-breakdown' : ''}${scriptNode ? ' node-card--script' : ''}${directorHasPreview ? ' node-card--director-has-preview' : ''}${imageEditSession ? ' is-image-editing' : ''}${videoEditSession ? ' is-video-editing' : ''}${cardData.imagePurpose === 'matting' && cardData.mediaUrl ? ' is-matting-result' : ''}${serverReadOnly ? ' is-server-readonly' : ''}${referencePicker ? referenceDisabledReason ? ' is-reference-disabled' : ' is-reference-candidate' : ''}`}
        aria-label={`${meta.label}节点：${data.title}`}
        aria-busy={generating || uploading}
        style={animateAspectSize ? { width: '100%', height: '100%' } : { width: dimensions.width, height: dimensions.height }}
      >
        {canvasMode === 'free' ? <span className={`node-card__connection-mask${connectionDisabledReason ? ' is-visible' : ''}`} aria-hidden="true"><span>{connectionDisabledReason}</span></span> : null}
        {connectionMotionTarget ? <span className="node-card__connection-glow" aria-hidden="true" /> : null}
        {serverReadOnly ? <span className="node-card__readonly-shield" aria-hidden="true" /> : null}
      {canvasOnlyInFlow ? (
        <span className="node-card__canvas-only-badge">画布专属 · 本地预演</span>
      ) : null}
      {String(cardData.resultSummary || '').includes('背景已锁定') ? (
        <span className="absolute left-2 top-2 z-[2] rounded-md bg-[var(--ant-color-bg-spotlight)] px-2 py-0.5 text-[11px] text-[var(--ant-color-white)]">
          背景已锁定
        </span>
      ) : null}
      {canvasMode === 'free' && !generating && (hasContent || data.flowBinding) ? (
        !scriptNode && !mediaFillNode && !materialNode && !gridStoryboardNode && !imagePendingNode && !imageHdConfigNode && !imageMattingPendingNode && !videoPendingNode && !showExternalTitle ? (
          <NodeContentHeader
          title={data.title}
          status={data.status}
          mediaKind={effectiveMediaKind}
          videoPlayable={effectiveMediaKind === 'video' && Boolean(data.mediaUrl) && !isImagePreviewUrl(data.mediaUrl || '')}
          captureBusy={captureBusy}
          titleEditable={titleEditable}
          onSelect={selectFromHeader}
          onTitleChange={(title) => updateNodeData(id, { title }, true)}
          onOpenImageTools={!data.flowBinding && data.kind === 'image' ? openImageToolsFromHeader : undefined}
          onPreview={data.mediaUrl && (effectiveMediaKind === 'video' || effectiveMediaKind === 'image') ? openPreview : undefined}
          onDownload={data.mediaUrl ? () => { void downloadMediaFileWithToast(data.mediaUrl!, data.title, nodeMediaDownloadType(data.kind, data.mediaKind)) } : undefined}
          onCaptureFirst={data.kind === 'video' ? () => { void captureFrame('首帧') } : undefined}
          onCaptureCurrent={data.kind === 'video' ? () => { void captureFrame('当前帧') } : undefined}
          onCaptureLast={data.kind === 'video' ? () => { void captureFrame('尾帧') } : undefined}
        />
        ) : null
      ) : null}

      <NodeGenerationSurface
        key={`${scopeKey}:${id}`}
        enabled={canvasMode === 'free' && !frameBreakdownNode && !materialNode}
        active={generating && !uploading}
        successful={cardData.status === 'success'}
        resultKey={`${cardData.canvasCurrentTaskId ?? ''}:${cardData.canvasCurrentResultId ?? ''}:${cardData.mediaUrl ?? ''}`}
        mediaKind={generationMediaKind}
        queued={data.status === 'queued'}
        awaitingVerification={canvasMode === 'free' && task?.canvasAwaitingVerification}
        stage={cardData.canvasTransient ? cardData.resultSummary : task?.stage}
        progress={canvasRuntime ? task?.canvasProgress : task?.progress}
        startedAt={task?.createdAt}
        darkTheme={isDarkMode}
        reducedMotion={reducedMotion}
      >
        {showImageGallery ? (
          <ImageResultGallery
            results={imageGallery.results}
            mainResultId={cardData.canvasCurrentResultId}
            title={cardData.title}
            collapsed={galleryCollapsed}
            canEdit={Boolean(canvasRuntime?.canEdit)}
            selectingResultId={selectingGalleryResultId}
            onCollapse={() => setCollapsedGalleryTaskId(cardData.canvasCurrentTaskId ?? null)}
            onExpand={() => setCollapsedGalleryTaskId(null)}
            onSelect={() => selectNodes([id])}
            onSelectMain={(resultId) => { void selectGalleryMain(resultId) }}
            onDownload={downloadGalleryImage}
            onPreview={previewGalleryImage}
            onMainIntrinsicSize={rememberIntrinsicMediaSize}
          />
        ) : (
        <NodeBody
          nodeId={id}
          selected={selected}
          data={cardData}
          taskStage={task?.stage}
          progress={uploading ? uploadProgress : canvasRuntime ? task?.canvasProgress : task?.progress}
          generating={generating}
          uploading={uploading}
          freeCanvas={canvasMode === 'free'}
          uploadable={uploadable}
          textContent={textContent}
          scriptNode={scriptNode}
          mediaFillNode={mediaFillNode}
          materialNode={materialNode}
          canReplaceMaterial={isConnectable && (!canvasRuntime || canvasRuntime.canMutate)}
          gridStoryboardNode={gridStoryboardNode}
          imagePendingNode={imagePendingNode}
          imageHdConfigNode={imageHdConfigNode}
          imageMattingPendingNode={imageMattingPendingNode}
          videoContentNode={videoContentNode}
          videoPendingNode={videoPendingNode}
          videoHdConfigNode={videoHdConfigNode}
          videoOperationResultNode={videoOperationResultNode}
          videoClipDraftNode={videoClipDraftNode}
          emptyPlaceholderNode={emptyPlaceholderNode}
          nextStepsEnabled={nextStepsEnabled}
          storyboardAwaitingImage={storyboardAwaitingImage}
          captureBusy={captureBusy}
          onPreview={openPreview}
          onDownload={
            cardData.mediaUrl
              ? () => {
                  void downloadMediaFileWithToast(
                    cardData.mediaUrl!,
                    cardData.title,
                    nodeMediaDownloadType(cardData.kind, cardData.mediaKind)
                  )
                }
              : undefined
          }
          onCaptureFirst={data.kind === 'video' ? () => { void captureFrame('首帧') } : undefined}
          onCaptureCurrent={data.kind === 'video' ? () => { void captureFrame('当前帧') } : undefined}
          onCaptureLast={data.kind === 'video' ? () => { void captureFrame('尾帧') } : undefined}
          videoRef={videoRef}
          onMediaIntrinsicSize={rememberIntrinsicMediaSize}
          onUpload={() => fileInputRef.current?.click()}
          onViewText={() => setTextWorkspace('open')}
          onOpenStoryboardEditor={openStoryboardEditor}
          onGenerateVideo={
            data.kind === 'video' && data.flowBinding
              ? () => dispatchFlowGenerateVideo(id)
              : undefined
          }
          onGenerateStoryboardImage={
            isFlowStoryboardStillNode(data)
              ? () => {
                  selectNodes([id])
                  dispatchFlowGenerateStoryboardImage(id)
                }
              : undefined
          }
          retryable={retryable}
          onRetry={retryGeneration}
        />
        )}
        {imageGallery.error ? (
          <button type="button" className="image-gallery__retry nodrag" onClick={(event) => { event.stopPropagation(); imageGallery.retry() }}>多图加载失败，重试</button>
        ) : null}

        {emotionSession ? <EmotionFaceOverlay key={emotionSession.id} session={emotionSession} /> : null}
        {imageEditSession?.mode === 'crop' ? <ImageCropOverlay nodeId={id} /> : null}
        {imageEditSession?.mode === 'expand' ? <ImageExpandOverlay nodeId={id} /> : null}
      </NodeGenerationSurface>

      {cardData.kind === 'director' ? <DirectorNodeEntry nodeId={id} title={cardData.title} /> : null}

      {uploadable ? (
        <input
          ref={fileInputRef}
          hidden
          type="file"
          accept={data.kind === 'image'
            ? 'image/jpeg,image/png,image/webp'
            : data.kind === 'video'
              ? 'video/mp4,video/webm,video/quicktime'
              : data.kind === 'voice'
                ? 'audio/mpeg,audio/wav,audio/mp4,audio/ogg,audio/webm,audio/*'
                : '.txt,.md,.markdown,text/plain,text/markdown'}
          onChange={(event) => void handleLocalFile(event)}
        />
      ) : null}
      {canOpenTextWorkspace && textWorkspace !== 'closed' ? (
        <ScriptNodeWorkspaceModal
          open={textWorkspace === 'open'}
          nodeId={id}
          title={data.title}
          initialContent={textContent}
          flowBinding={cardData.flowBinding}
          plainText={plainTextNode && Boolean(cardData.textEditingEnabled)}
          readOnly={serverReadOnly}
          onClose={() => setTextWorkspace('closing')}
          onExited={() => setTextWorkspace((state) => state === 'closing' ? 'closed' : state)}
        />
      ) : null}
      </article>
      {selected && gridStoryboardNode ? (
        <VerticalResizeHandles
          label="调整分镜组高度"
          minHeight={GRID_STORYBOARD_MIN_HEIGHT}
          maxHeight={GRID_STORYBOARD_MAX_HEIGHT}
          onResizeStart={() => useUiStore.getState().beginGraphTransaction()}
          onResize={(_, params) => setResizePreview({ width: params.width, height: params.height })}
          onResizeEnd={(_, params) => {
            setResizePreview(null)
            commitNodeResize(params)
          }}
          onKeyboardResize={resizeGridStoryboardWithKeyboard}
        />
      ) : null}
      {selected && cardData.kind === 'text' && cardData.textEditingEnabled ? (
        <NodeResizeControl
          position="bottom-right"
          minWidth={240}
          minHeight={220}
          maxWidth={960}
          maxHeight={900}
          className="text-node-resize-control nodrag"
          onResizeStart={() => useUiStore.getState().beginGraphTransaction()}
          onResize={(_, params) => setResizePreview({ width: params.width, height: params.height })}
          onResizeEnd={(_, params) => {
            setResizePreview(null)
            commitNodeResize(params)
          }}
        >
          <span aria-hidden />
        </NodeResizeControl>
      ) : null}
      {!materialNode ? <Handle
        type="target"
        id="target-hit"
        position={Position.Left}
        isConnectableStart={false}
        isConnectableEnd={!manualInputAllowed || connectionDisabledReason ? false : undefined}
        className="node-handle node-handle--hitzone"
        aria-label="连接到此节点"
      /> : null}
      <Handle
        type="source"
        isConnectableStart={materialNode && cardData.canvasTransient ? false : undefined}
        isConnectableEnd={connectionDisabledReason ? false : undefined}
        position={Position.Right}
        className="node-handle node-handle--right"
        data-connection-anchor="source"
        aria-label="从右侧连接节点"
        onClick={(event) => {
          if (!materialNode || !cardData.canvasTransient) openConnectedNodeMenu('source', event)
        }}
      >
        <ConnectionHandleGlyph />
      </Handle>
      {!materialNode ? <Handle
        type="target"
        id="target-left"
        isConnectableStart={!manualInputAllowed ? false : undefined}
        isConnectableEnd={!manualInputAllowed || connectionDisabledReason ? false : undefined}
        aria-disabled={!manualInputAllowed || Boolean(connectionDisabledReason)}
        position={Position.Left}
        className="node-handle node-handle--left"
        data-connection-anchor="target"
        aria-label={manualInputAllowed ? '从左侧添加上游节点' : '音频节点不接收连线'}
        onClick={(event) => openConnectedNodeMenu('target', event)}
      >
        <ConnectionHandleGlyph />
      </Handle> : null}
      {invalidReferences > 0 && <span className="node-reference-error" role="img"
        aria-label={`${invalidReferences} 张连线参考图需要调整`}>!</span>}
    </div>
  )
  return referencePicker ? (
    <Tooltip title={referenceTooltip} mouseEnterDelay={0.12} classNames={{ root: 'reference-picker-tooltip' }}>
      {card}
    </Tooltip>
  ) : card
}

function NodeCardWithAccess(props: NodeProps<CanvasNode>) {
  const readOnly = useUiStore((state) => state.readOnly)
  const runtime = useCanvasProjectRuntime()
  return readOnly || Boolean(runtime && !runtime.canEdit)
    ? <ReadOnlyNodeCard {...props} /> : <NodeCardComponent {...props} />
}

export const NodeCard = memo(NodeCardWithAccess, (prev, next) => (
  prev.id === next.id
  && prev.selected === next.selected
  && prev.data === next.data
  && prev.dragging === next.dragging
  && prev.isConnectable === next.isConnectable
))

function NodeBody({
  nodeId,
  selected,
  data,
  taskStage,
  progress,
  generating,
  uploading,
  freeCanvas,
  uploadable,
  textContent,
  scriptNode,
  mediaFillNode,
  materialNode,
  canReplaceMaterial,
  gridStoryboardNode,
  imagePendingNode,
  imageHdConfigNode,
  imageMattingPendingNode,
  videoContentNode,
  videoPendingNode,
  videoHdConfigNode,
  videoOperationResultNode,
  videoClipDraftNode,
  emptyPlaceholderNode,
  nextStepsEnabled,
  storyboardAwaitingImage,
  captureBusy,
  onPreview,
  onDownload,
  onCaptureFirst,
  onCaptureCurrent,
  onCaptureLast,
  videoRef,
  onMediaIntrinsicSize,
  onUpload,
  onViewText,
  onOpenStoryboardEditor,
  onGenerateVideo,
  onGenerateStoryboardImage,
  retryable,
  onRetry
}: {
  nodeId: string
  selected: boolean
  data: CanvasNode['data']
  taskStage?: string
  progress?: number | null
  generating: boolean
  uploading: boolean
  freeCanvas: boolean
  uploadable: boolean
  textContent: string
  scriptNode: boolean
  mediaFillNode: boolean
  materialNode: boolean
  canReplaceMaterial: boolean
  gridStoryboardNode: boolean
  imagePendingNode: boolean
  imageHdConfigNode: boolean
  imageMattingPendingNode: boolean
  videoContentNode: boolean
  videoPendingNode: boolean
  videoHdConfigNode: boolean
  videoOperationResultNode: boolean
  videoClipDraftNode: boolean
  emptyPlaceholderNode: boolean
  nextStepsEnabled: boolean
  storyboardAwaitingImage: boolean
  captureBusy: boolean
  onPreview: () => void
  onDownload?: () => void
  onCaptureFirst?: () => void
  onCaptureCurrent?: () => void
  onCaptureLast?: () => void
  videoRef: React.RefObject<HTMLVideoElement | null>
  onMediaIntrinsicSize: (width: number, height: number) => void
  onUpload: () => void
  onViewText: () => void
  onOpenStoryboardEditor: () => void
  onGenerateVideo?: () => void
  onGenerateStoryboardImage?: () => void
  retryable: boolean
  onRetry: () => void
}) {
  if (data.kind === 'frame_breakdown') {
    return <FrameBreakdownNode nodeId={nodeId} data={data} />
  }
  if (data.kind === 'smart_edit') return <SmartEditNode nodeId={nodeId} data={data} />
  if (imageMattingPendingNode) {
    return <ImageMattingSparkle label="抠图中" />
  }
  if (generating || uploading) {
    return (
      <div className="node-card__generating">
        <i className="node-card__sheen" />
        <i className="node-card__loader" />
        <span>{uploading ? '上传中' : taskStage ?? '等待实时进度'}</span>
        <b
          role="progressbar"
          aria-label={uploading ? '上传进度' : '生成进度'}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={normalizeProgress(progress)}
        >
          <em style={{ width: `${normalizeProgress(progress)}%` }} />
        </b>
      </div>
    )
  }
  if (retryable) {
    return (
      <NodeEmptyPreview
        kind={data.kind}
        uploadable={false}
        onUpload={onUpload}
        recoveryAction={{ label: data.canvasLatestTaskStatus === 'SUCCEEDED' ? '刷新结果' : '重新生成', onClick: onRetry }}
        statusMessage={data.status === 'failed'
          ? data.errorMessage || '生成未完成，请检查参数后重试'
          : '已取消本次生成'}
      />
    )
  }
  if (freeCanvas && !data.mediaUrl && ['image', 'video', 'voice'].includes(data.kind)
    && (data.status === 'failed' || ['CANCELLED', 'CANCELED'].includes(String(data.canvasLatestTaskStatus || '').toUpperCase()))) {
    return <NodeEmptyPreview kind={data.kind} uploadable={uploadable} onUpload={onUpload}
      statusMessage={data.status === 'failed' ? data.errorMessage || '任务未完成，请调整参数后重试' : '已取消本次生成'} />
  }
  if (data.imagePurpose === 'matting' && data.status === 'failed' && !data.mediaUrl) {
    return <NodeEmptyPreview kind="image" uploadable={uploadable} onUpload={onUpload} statusMessage={data.errorMessage || '抠图未完成，请检查参数后重试'} />
  }
  if (data.canvasTransient && data.status === 'failed' && !data.mediaUrl) {
    return <NodeEmptyPreview kind={data.kind} uploadable={uploadable} onUpload={onUpload} statusMessage={data.errorMessage || '生成未完成，请检查参数后重试'} />
  }
  if (data.kind === 'text' && data.textEditingEnabled) {
    return (
      <TextNodeEditor
        nodeId={nodeId}
        text={textContent}
        background={data.textBackground}
        selected={selected}
        onExpand={onViewText}
      />
    )
  }
  if (data.kind === 'voice' && data.audioEdit && data.status === 'failed' && !data.mediaUrl) {
    return (
      <div className="audio-operation-error" role="alert">
        <WarningOutlined aria-hidden="true" />
        <strong>{AUDIO_OPERATION_LABELS[data.audioEdit.operation]}未完成</strong>
        <span>{data.errorMessage || '音频处理失败，请调整参数后重试'}</span>
      </div>
    )
  }
  if (materialNode) {
    return (
      <StyleLibraryNodePreview
        nodeId={nodeId}
        data={data}
        canReplace={canReplaceMaterial}
        onIntrinsicSize={onMediaIntrinsicSize}
      />
    )
  }
  if (emptyPlaceholderNode) {
    return (
      <NodeEmptyPreview
        kind={data.kind}
        showNextSteps={nextStepsEnabled}
        uploadable={uploadable}
        onUpload={onUpload}
      />
    )
  }
  if (gridStoryboardNode && data.gridStoryboard) {
    return (
      <GridStoryboardNodePreview
        nodeId={nodeId}
        storyboard={data.gridStoryboard}
      />
    )
  }
  if (videoContentNode && data.mediaUrl) {
    return (
      <VideoNodePreview
        nodeId={nodeId}
        mediaUrl={data.mediaUrl}
        directPlayback={freeCanvas}
        title={data.title}
        videoRef={videoRef}
        captureBusy={captureBusy}
        onIntrinsicSize={onMediaIntrinsicSize}
        onPreview={onPreview}
        onDownload={onDownload}
        onCaptureFirst={onCaptureFirst}
        onCaptureCurrent={onCaptureCurrent}
        onCaptureLast={onCaptureLast}
      />
    )
  }
  if (mediaFillNode && data.mediaUrl) {
    return (
      <ImageNodePreview
        mediaUrl={data.mediaUrl}
        title={data.title}
        deferOffscreen={freeCanvas}
        onIntrinsicSize={onMediaIntrinsicSize}
        onPreview={onPreview}
        onDownload={onDownload ?? onPreview}
      />
    )
  }
  if (imageHdConfigNode) {
    return (
      <div className="node-card__hd-placeholder" aria-label="高清配置占位">
        配置参数生成高清图像
      </div>
    )
  }
  if (data.mediaDerivation && data.status === 'failed' && !data.mediaUrl) {
    return <NodeEmptyPreview kind={data.kind} uploadable={false} onUpload={onUpload} />
  }
  if (videoHdConfigNode) {
    return (
      <div className="node-card__hd-placeholder" aria-label="视频高清配置占位">
        配置补帧或慢放参数生成高清视频
      </div>
    )
  }
  if (videoOperationResultNode) {
    if (data.videoPurpose === 'depth_capture') {
      return (
        <div className="node-card__hd-placeholder" aria-label="深度动作捕捉待提取">
          <PlayCircleOutlined aria-hidden style={{ fontSize: 42 }} />
        </div>
      )
    }
    if (data.status === 'failed') {
      return <NodeEmptyPreview kind="video" uploadable={false} onUpload={onUpload} />
    }
    return (
      <div className="node-card__hd-placeholder" aria-label="视频处理结果占位">
        视频处理中
      </div>
    )
  }
  if (videoClipDraftNode) {
    return (
      <div className="node-card__hd-placeholder" aria-label="智能续写待生成">
        <PlayCircleOutlined />
        <span>填写续写内容后生成视频</span>
      </div>
    )
  }
  if (videoPendingNode) {
    if (uploadable) {
      return (
        <NodeEmptyPreview
          kind="video"
          uploadable={uploadable}
          onUpload={onUpload}
        />
      )
    }
    return (
      <ImagePendingPreview
        kind="video"
        title="尚未生成视频"
        actionLabel={onGenerateVideo ? '生成视频' : undefined}
        onAction={onGenerateVideo}
      />
    )
  }
  if (imagePendingNode) {
    return (
      <ImagePendingPreview
        kind="image"
        title={onGenerateStoryboardImage ? '尚未生成分镜图' : undefined}
        actionLabel={onGenerateStoryboardImage ? '生成分镜图' : undefined}
        onAction={onGenerateStoryboardImage}
      />
    )
  }
  if (
    data.flowBinding?.entityType === 'rps_asset' &&
    data.flowBinding.role === 'item' &&
    data.flowAssetForms?.length
  ) {
    return <ImagePendingPreview kind="image" />
  }
  if (scriptNode) {
    const isStoryboard = data.kind === 'storyboard_script'
    return (
      <ScriptNodePreview
        content={textContent}
        badge={storyboardAwaitingImage ? '待出图' : undefined}
        viewLabel={isStoryboard ? '编辑 →' : '查看 →'}
        onView={isStoryboard ? onOpenStoryboardEditor : onViewText}
      />
    )
  }
  if (data.kind === 'storyboard_script') {
    return (
      <ImagePendingPreview
        kind="storyboard_script"
        title="尚未生成分镜脚本"
        actionLabel="编辑脚本"
        onAction={onOpenStoryboardEditor}
      />
    )
  }
  if (data.flowBinding) {
    return (
      <div className="node-card__flow-content">
        <NodeIcon kind={data.kind} variant="watermark" />
        {textContent ? <p>{textContent}</p> : <span>选中节点查看多功能对话框</span>}
        {textContent.length > 140 ? <button type="button" className="nodrag" onClick={onViewText}>查看全部</button> : null}
      </div>
    )
  }
  if ((data.kind === 'text' || data.kind === 'voice' && data.documentContent) && textContent.trim()) {
    return (
      <div className="node-card__text-preview">
        <p>{textContent}</p>
        <button type="button" className="nodrag" onClick={(event) => { event.stopPropagation(); onViewText() }}>
          <ExpandAltOutlined /> 查看
        </button>
      </div>
    )
  }
  if (data.mediaKind === 'audio' && data.mediaUrl) {
    return <AudioNodePreview key={data.mediaUrl} nodeId={nodeId} url={data.mediaUrl} />
  }
  return (
    <NodeEmptyPreview
      kind={data.kind}
      uploadable={uploadable}
      onUpload={onUpload}
    />
  )
}

function normalizeProgress(progress: number | null | undefined): number {
  const value = Number(progress)
  if (!Number.isFinite(value)) return 0
  return Math.max(0, Math.min(100, value))
}

function formatFrameTime(seconds: number): string {
  const safe = Number.isFinite(seconds) ? Math.max(0, seconds) : 0
  const minutes = Math.floor(safe / 60)
  const remainder = safe - minutes * 60
  return `${String(minutes).padStart(2, '0')}:${remainder.toFixed(2).padStart(5, '0')}`
}

function runOnNextBrowserFrame(callback: () => void): void {
  if (typeof window.requestAnimationFrame === 'function') window.requestAnimationFrame(callback)
  else window.setTimeout(callback, 0)
}
