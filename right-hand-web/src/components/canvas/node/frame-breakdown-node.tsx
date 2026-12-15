'use client'

import {
  AppstoreOutlined,
  CloudUploadOutlined,
  SelectOutlined,
  LoadingOutlined,
  PlayCircleOutlined,
  SoundOutlined,
  SwapOutlined,
  ThunderboltOutlined,
  VideoCameraAddOutlined
} from '@ant-design/icons'
import { message } from 'antd'
import { useMemo, useRef, useState, type ChangeEvent, type ReactNode } from 'react'
import { useCanvasProjectRuntime } from '@/components/studio/free/canvas-project-runtime-context'
import { useUiStore } from '@/stores/canvas/ui'
import type { NodeData } from '@/types'
import { resolveMediaPlaybackUrl } from '@/utils/media-fetch'
import { createTrackedObjectUrl, revokeObjectUrl } from '@/utils/object-url'
import { uploadVideoToOssWithToast } from '@/utils/oss-upload'
import {
  isFrameBreakdownVideoCandidate,
  normalizeFrameBreakdownDimensions,
  FRAME_BREAKDOWN_DIMENSIONS,
  toggleFrameBreakdownDimension
} from '@/utils/studio/frame-breakdown'
import { CanvasDropdownPopover, type CanvasDropdownItem } from '../chrome/canvas-dropdown-menu'
import { CanvasTooltip } from '../chrome/canvas-tooltip'
import { StudioChromeIcon } from '@/components/studio/theme/studio-chrome-icon'

const DIMENSION_ICONS: Record<string, ReactNode> = {
  storyboard: <AppstoreOutlined />,
  motion: <ThunderboltOutlined />,
  music: <SoundOutlined />
}

export function FrameBreakdownNode({
  nodeId,
  data
}: {
  nodeId: string
  data: NodeData
}) {
  const canvasRuntime = useCanvasProjectRuntime()
  const inputRef = useRef<HTMLInputElement>(null)
  const videoRef = useRef<HTMLVideoElement>(null)
  const [menuOpen, setMenuOpen] = useState(false)
  const [uploadProgress, setUploadProgress] = useState<number | null>(null)
  const [pendingPreviewUrl, setPendingPreviewUrl] = useState<string | null>(null)
  const nodeData = useUiStore((state) => state.nodes.find((node) => node.id === nodeId)?.data) ?? data
  const sourceNode = useUiStore((state) => {
    const sourceNodeId = state.nodes.find((node) => node.id === nodeId)?.data.frameBreakdown?.sourceNodeId
    return sourceNodeId ? state.nodes.find((node) => node.id === sourceNodeId) : undefined
  })
  const hasCanvasVideos = useUiStore((state) => state.nodes.some(
    (candidate) => isFrameBreakdownVideoCandidate(nodeId, candidate)
  ))
  const beginReferencePick = useUiStore((state) => state.beginReferencePick)
  const setFrameBreakdownSource = useUiStore((state) => state.setFrameBreakdownSource)
  const updateNodeData = useUiStore((state) => state.updateNodeData)
  const readOnly = Boolean(canvasRuntime && !canvasRuntime.canEdit)
  const dimensions = normalizeFrameBreakdownDimensions(nodeData.frameBreakdown?.dimensions)
  const mediaUrl = pendingPreviewUrl || sourceNode?.data.mediaUrl || nodeData.mediaUrl || ''
  const sourceTitle = sourceNode?.data.title || nodeData.frameBreakdown?.sourceTitle || '本地视频'
  const uploading = uploadProgress !== null

  const menuItems = useMemo<CanvasDropdownItem[]>(() => [
    {
      key: 'upload',
      label: '上传视频',
      icon: <CloudUploadOutlined />,
      disabled: readOnly || uploading,
      disabledHint: readOnly ? '当前为只读画布' : undefined
    },
    {
      key: 'canvas',
      label: '从画布选择',
      icon: <StudioChromeIcon name="reference" fallback={<SelectOutlined />} />,
      disabled: readOnly || !hasCanvasVideos || uploading,
      disabledHint: readOnly
        ? '当前为只读画布'
        : !hasCanvasVideos
          ? '画布中暂无可用的视频节点'
          : undefined
    }
  ], [hasCanvasVideos, readOnly, uploading])

  const selectSourceAction = (key: string) => {
    if (key === 'upload') {
      inputRef.current?.click()
      return
    }
    if (key === 'canvas') beginReferencePick(nodeId)
  }

  const sourceMenu = (trigger: ReactNode) => (
    <CanvasDropdownPopover
      items={menuItems}
      onSelect={selectSourceAction}
      trigger={trigger}
      placement="bottom"
      open={menuOpen}
      onOpenChange={setMenuOpen}
      ariaLabel="选择逐帧拉片视频来源"
    />
  )

  const uploadVideo = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file || uploading || readOnly) return
    if (!file.type.startsWith('video/')) {
      message.error('请选择视频文件')
      return
    }

    const previewUrl = createTrackedObjectUrl(file)
    setPendingPreviewUrl(previewUrl)
    setUploadProgress(0)
    try {
      const resource = canvasRuntime
        ? await canvasRuntime.uploadResource(file, 'VIDEO')
        : null
      const remoteUrl = resource?.resourceUrl || (
        canvasRuntime ? null : await uploadVideoToOssWithToast(file, setUploadProgress)
      )
      if (!remoteUrl) throw new Error('视频上传未返回有效地址')
      const resourceId = resource?.resourceId ? String(resource.resourceId) : undefined
      setFrameBreakdownSource(nodeId, {
        title: file.name,
        mediaUrl: remoteUrl,
        resourceIds: resourceId ? [resourceId] : [],
        primaryResourceId: resourceId
      })
      message.success('视频已添加，可以选择拆解维度')
    } catch (error: unknown) {
      const detail = error as { msg?: string; message?: string }
      message.error(detail.msg || detail.message || '视频上传失败')
    } finally {
      revokeObjectUrl(previewUrl)
      setPendingPreviewUrl(null)
      setUploadProgress(null)
    }
  }

  const toggleDimension = (dimension: (typeof FRAME_BREAKDOWN_DIMENSIONS)[number]['id']) => {
    const nextDimensions = toggleFrameBreakdownDimension(dimensions, dimension)
    if (nextDimensions.length === dimensions.length && nextDimensions.every((item, index) => item === dimensions[index])) return
    updateNodeData(nodeId, {
      frameBreakdown: {
        ...nodeData.frameBreakdown,
        dimensions: nextDimensions
      }
    }, true)
  }

  const playPreview = () => {
    if (!videoRef.current || uploading) return
    void videoRef.current.play().catch(() => undefined)
  }

  const stopPreview = () => {
    const video = videoRef.current
    if (!video) return
    video.pause()
    try {
      video.currentTime = 0
    } catch {
    }
  }

  return (
    <section className="frame-breakdown nowheel" aria-label="逐帧拉片配置">
      <header className="frame-breakdown__header">
        <span className="frame-breakdown__mark"><VideoCameraAddOutlined /></span>
        <div>
          <strong>逐帧拉片</strong>
          <small>反向解析成片结构</small>
        </div>
        <span className="frame-breakdown__badge">分析工作台</span>
      </header>

      <div className="frame-breakdown__section-label">
        <span>视频素材</span>
        {mediaUrl ? <CanvasTooltip title={sourceTitle}><small>{sourceTitle}</small></CanvasTooltip> : null}
      </div>

      {mediaUrl ? (
        <div
          className={`frame-breakdown__media${uploading ? ' is-uploading' : ''}`}
          onMouseEnter={playPreview}
          onMouseLeave={stopPreview}
        >
          <video
            ref={videoRef}
            src={resolveMediaPlaybackUrl(mediaUrl)}
            muted
            loop
            playsInline
            preload="metadata"
            aria-label={`${sourceTitle}预览`}
          />
          <span className="frame-breakdown__play-hint"><PlayCircleOutlined /> 悬停预览</span>
          {sourceMenu(
            <button
              type="button"
              className="frame-breakdown__replace nodrag"
              aria-label="替换拉片视频"
              disabled={readOnly || uploading}
            >
              {uploading ? <LoadingOutlined spin /> : <SwapOutlined />}
            </button>
          )}
          {uploading ? (
            <span className="frame-breakdown__upload-progress" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={uploadProgress ?? 0}>
              <i style={{ width: `${Math.max(3, uploadProgress ?? 0)}%` }} />
            </span>
          ) : null}
        </div>
      ) : sourceMenu(
        <button type="button" className="frame-breakdown__empty nodrag" disabled={readOnly}>
          <VideoCameraAddOutlined />
          <strong>添加视频素材</strong>
          <span>上传视频或从当前画布选择</span>
        </button>
      )}

      <div className="frame-breakdown__section-label frame-breakdown__section-label--dimensions">
        <span>拆解维度</span>
        <small>至少保留一项</small>
      </div>
      <div className="frame-breakdown__dimensions" role="group" aria-label="拆解维度">
        {FRAME_BREAKDOWN_DIMENSIONS.map((item) => {
          const active = dimensions.includes(item.id)
          return (
            <CanvasTooltip key={item.id} title={item.description}>
            <button
              type="button"
              className={`nodrag${active ? ' is-active' : ''}`}
              aria-pressed={active}
              disabled={readOnly}
              onClick={() => toggleDimension(item.id)}
            >
              {DIMENSION_ICONS[item.id]}
              <span>{item.label}</span>
            </button>
            </CanvasTooltip>
          )
        })}
      </div>

      <button
        type="button"
        className="frame-breakdown__start nodrag"
        disabled={!mediaUrl || uploading || readOnly}
        onClick={() => message.info('拉片配置已保存，分析服务接入后即可开始拆解')}
      >
        <PlayCircleOutlined />
        <span>{mediaUrl ? '开始拉片' : '添加视频后开始'}</span>
      </button>

      <input
        ref={inputRef}
        type="file"
        accept="video/mp4,video/webm,video/quicktime,video/*"
        hidden
        onChange={(event) => { void uploadVideo(event) }}
      />
    </section>
  )
}
