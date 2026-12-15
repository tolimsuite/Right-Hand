'use client'

import { Button, Space, message } from 'antd'
import Link from 'next/link'
import { CanvasPublicationGalleryContent } from '@/components/canvas/canvas-publication-gallery-content'
import { useCanvasPublicationChannel } from '@/hooks/use-canvas-publication-channel'
import { useCreateDefaultCanvasProject } from '@/hooks/use-create-default-canvas-project'
import { useUserStore } from '@/stores/user'

export default function CanvasGalleryPage() {
  const enabled = useCanvasPublicationChannel()
  const signedIn = useUserStore((state) => Boolean(state.token))
  const { createAndEnter, creating } = useCreateDefaultCanvasProject()

  return <CanvasPublicationGalleryContent enabled={enabled} actions={
    <Space wrap>
      <Link href="/works/?tab=canvas">我的画布</Link>
      <Button type="primary" loading={creating} onClick={() => {
        if (signedIn) void createAndEnter()
        else message.warning('当前本地体验暂不支持新建云端画布')
      }}>新建画布</Button>
    </Space>
  } />
}
