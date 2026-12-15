'use client'

import { StudioChromeSlot } from './studio-chrome-slot'

import { useCallback, useEffect, useRef, useState } from 'react'
import { Dropdown, Input, Modal, message } from 'antd'
import type { MenuProps } from 'antd'
import {
  DeleteOutlined,
  DownOutlined,
  HomeOutlined,
  UnorderedListOutlined
} from '@ant-design/icons'
import { useRouter } from 'next/navigation'
import { useUiStore as useStudioUiStore } from "@/stores/canvas/ui"
import { canvasProjectUpdate } from "@/utils/business/canvas"
import type { CanvasProjectWorkspaceRuntime } from "@/hooks/studio/use-canvas-project-workspace"
import RightHandMark from '@/components/atoms/right-hand-mark'
import { deleteCanvasProjectAfterCancellingQueuedTasks } from '@/utils/canvas/canvas-project-deletion'
import { apiErrorMessage } from "@/utils/api-error"
import { StudioCanvasPublishShare } from './studio-canvas-publish-share'
import { StudioCreditMenu } from './studio-user-menu'

const dropdownClassNames = { root: 'studio-canvas-menu-overlay studio-canvas-menu-overlay--canvas' }

export function StudioTopbar({
  canvasRuntime = null
}: {
  canvasRuntime?: CanvasProjectWorkspaceRuntime | null
}) {
  const router = useRouter()
  const title = useStudioUiStore((state) => state.title)
  const setTitle = useStudioUiStore((state) => state.setTitle)
  const titleMeasureRef = useRef<HTMLSpanElement | null>(null)
  const [titleInputWidthPx, setTitleInputWidthPx] = useState(160)
  const canvasTitleSaveBaselineRef = useRef('')
  const canvasProjectId = canvasRuntime?.project ? String(canvasRuntime.project.projectId) : ''
  const titleReadOnly = Boolean(canvasRuntime?.project && canvasRuntime.role !== 'OWNER')
  const trimmedTitle = title?.trim()
  const titleMeasureText = trimmedTitle && trimmedTitle.length > 0 ? trimmedTitle : '作品名称'

  const syncTitleInputWidth = useCallback(() => {
    window.setTimeout(() => {
      const el = titleMeasureRef.current
      if (!el) return
      setTitleInputWidthPx(Math.min(Math.max(el.offsetWidth + 28, 96), 560))
    }, 0)
  }, [])

  useEffect(() => {
    syncTitleInputWidth()
  }, [syncTitleInputWidth, title])

  useEffect(() => {
    const projectName = canvasRuntime?.project?.projectName?.trim()
    if (projectName) canvasTitleSaveBaselineRef.current = projectName
  }, [canvasRuntime?.project?.projectName])

  const deleteWork = () => {
    const runtime = canvasRuntime
    const project = runtime?.project
    if (!runtime || !project) {
      message.warning('当前预览作品无法删除')
      return
    }
    if (runtime.role !== 'OWNER') {
      message.warning('只有画布所有者可以删除项目')
      return
    }
    Modal.confirm({
      title: '删除自由画布',
      content: `确认删除《${project.projectName}》吗？可取消的排队任务会先停止，删除后无法恢复。`,
      okText: '删除',
      cancelText: '取消',
      okType: 'danger',
      className: 'create-flow-modal',
      async onOk() {
        try {
          const current = runtime.project
          if (!current) throw new Error('画布项目已切换，请重新删除')
          const result = await deleteCanvasProjectAfterCancellingQueuedTasks(
            String(current.projectId),
            String(current.workspace.workspaceId)
          )
          message.success(result.cancelledTaskCount > 0
            ? `已停止 ${result.cancelledTaskCount} 个排队任务并删除项目`
            : '删除成功')
          router.push('/works?tab=canvas&from=studio')
        } catch (error: unknown) {
          message.error(apiErrorMessage(error, '删除自由画布失败'))
        }
      }
    })
  }

  const projectMenu: MenuProps = {
    className: 'studio-toolbar-more-menu studio-toolbar-more-menu--canvas',
    selectable: false,
    items: [
      {
        key: 'home',
        label: '返回主页',
        icon: <HomeOutlined />,
        onClick: () => router.push('/')
      },
      {
        key: 'works',
        label: '我的作品',
        icon: <UnorderedListOutlined />,
        onClick: () => router.push('/works?tab=canvas&from=studio')
      },
      { type: 'divider' },
      {
        key: 'delete',
        label: '删除作品',
        icon: <DeleteOutlined />,
        danger: true,
        disabled: !canvasProjectId || canvasRuntime?.role !== 'OWNER',
        onClick: deleteWork
      }
    ]
  }

  const handleTitleChange = (value: string) => {
    if (titleReadOnly) return
    setTitle(value, !canvasRuntime?.project)
    syncTitleInputWidth()
  }

  const handleTitleBlur = async () => {
    if (titleReadOnly) return
    const trimmed = (useStudioUiStore.getState().title || '').trim() || '未命名画布'
    setTitle(trimmed, !canvasRuntime?.project)
    const runtime = canvasRuntime
    const project = runtime?.project
    if (!runtime || !project || runtime.role !== 'OWNER') return
    if (trimmed === canvasTitleSaveBaselineRef.current) return
    try {
      const updated = await canvasProjectUpdate({
        projectId: String(project.projectId),
        projectName: trimmed
      })
      canvasTitleSaveBaselineRef.current = updated.projectName
      await runtime.refreshProject()
    } catch (error: unknown) {
      message.error(apiErrorMessage(error, '保存画布名称失败'))
      setTitle(canvasTitleSaveBaselineRef.current || project.projectName, false)
    }
  }

  return (
    <header className="studio-topbar">
      <div className="studio-topbar__left">
        <div className="studio-topbar__project">
          <Dropdown menu={projectMenu} trigger={['click']} placement="bottomLeft" classNames={dropdownClassNames}>
            <button type="button" className="studio-topbar__brand-trigger" aria-label="Right-Hand 作品菜单">
              <RightHandMark className="studio-topbar__brand-logo" alt="Right-Hand" />
              <DownOutlined className="studio-topbar__project-chevron" aria-hidden />
            </button>
          </Dropdown>
          <span className="studio-topbar__project-divider" aria-hidden />
          <div className="studio-topbar__title-wrap" style={{ width: `${titleInputWidthPx}px` }}>
            <span ref={titleMeasureRef} className="studio-title-input-measure" aria-hidden="true">
              {titleMeasureText}
            </span>
            <Input
              className="studio-title-input"
              value={title}
              aria-label="Studio 作品名称"
              readOnly={titleReadOnly}
              maxLength={100}
              title={titleReadOnly ? '当前画布为只读' : '点击修改作品名称'}
              placeholder="作品名称"
              onChange={(event) => handleTitleChange(event.target.value)}
              onBlur={() => void handleTitleBlur()}
            />
          </div>
        </div>
      </div>
      <StudioChromeSlot />
      <div className="studio-topbar__right">
        <StudioCanvasPublishShare canvasRuntime={canvasRuntime} />
        <StudioCreditMenu />
      </div>
    </header>
  )
}
