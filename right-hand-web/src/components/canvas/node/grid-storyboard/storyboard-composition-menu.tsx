'use client'

import { useMemo, useState } from 'react'
import { AppstoreOutlined } from '@ant-design/icons'
import { message } from 'antd'
import { useUiStore } from '@/stores/canvas/ui'
import type { CanvasNode } from '@/types'
import {
  buildStoryboardCompositionDerivedUpdate,
  getStoryboardComposition,
  listStoryboardCompositionHeaderItems
} from '@/utils/studio/storyboard-composition'
import { CanvasDropdownPopover } from '../../chrome/canvas-dropdown-menu'
import { CanvasToolbarButton } from '../../chrome/canvas-toolbar-button'

export function StoryboardCompositionMenu({ node }: { node: CanvasNode }) {
  const deriveImageNode = useUiStore((state) => state.deriveImageNode)
  const selectNodes = useUiStore((state) => state.selectNodes)
  const updateNodeData = useUiStore((state) => state.updateNodeData)
  const [open, setOpen] = useState(false)
  const disabled = !String(node.data.mediaUrl || '').trim()

  const items = useMemo(
    () => listStoryboardCompositionHeaderItems().map((item) => ({
      key: item.id,
      label: item.label,
      icon: <AppstoreOutlined />
    })),
    []
  )

  const onSelect = (id: string) => {
    const item = getStoryboardComposition(id)
    if (!item) return
    if (disabled) {
      message.warning('请先生成/上传图片')
      return
    }
    const derivedUpdate = buildStoryboardCompositionDerivedUpdate(item)
    const generationOptions = {
      ...(node.data.generationOptions ?? {}),
      ...(derivedUpdate.generationOptions ?? {})
    }
    const targetId = deriveImageNode(
      node.id,
      generationOptions,
      derivedUpdate.imagePurpose ?? 'generic',
      item.label,
      ''
    )
    if (!targetId) {
      message.warning('无法派生图片节点')
      return
    }
    updateNodeData(targetId, {
      ...derivedUpdate,
      generationOptions,
      composerHidden: false,
      model: undefined,
      modelName: undefined,
      modelCostCredits: undefined,
      modelIsFree: undefined,
      prompt: '',
      status: 'empty'
    })
    selectNodes([targetId])
    setOpen(false)
  }

  return (
    <CanvasDropdownPopover
      open={open}
      onOpenChange={setOpen}
      items={items}
      onSelect={onSelect}
      placement="bottom"
      ariaLabel="分镜构图"
      trigger={
        <CanvasToolbarButton
          showLabel
          caret
          expanded={open}
          label="分镜构图"
          icon={<AppstoreOutlined aria-hidden />}
          disabled={disabled}
        />
      }
    />
  )
}
