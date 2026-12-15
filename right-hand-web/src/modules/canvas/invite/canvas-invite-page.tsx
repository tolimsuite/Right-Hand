'use client'

import { ArrowRightOutlined, LockOutlined } from '@ant-design/icons'
import { Button, Input, Result, message } from 'antd'
import { useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import { useUserStore } from '@/stores/user'
import { canvasApplicationApply } from '@/utils/business/canvas'
import type { CanvasApplication } from '@/types/canvas-api'
import { StudioFreeThemeProvider } from '@/components/studio/theme/studio-free-theme-provider'
import {
  CANVAS_PROJECT_PAGE_REL,
  CANVAS_PROJECT_PAGE_TARGET,
  canvasProjectHref
} from '@/utils/canvas/canvas-project-navigation'
import {
  CanvasAccessShell,
  INVITE_TOKEN_KEY,
  errorText,
  readFragmentToken
} from '../components/canvas-access-shell'

export default function CanvasInvitePage() {
  return <StudioFreeThemeProvider enabled syncWithSiteTheme><CanvasInviteAccessContent /></StudioFreeThemeProvider>
}

function CanvasInviteAccessContent() {
  const router = useRouter()
  const token = useUserStore((state) => state.token)
  const [inviteToken, setInviteToken] = useState('')
  const [messageText, setMessageText] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [application, setApplication] = useState<CanvasApplication | null>(null)

  useEffect(() => setInviteToken(readFragmentToken(INVITE_TOKEN_KEY)), [])

  async function apply() {
    if (!token) {
      message.warning('当前本地体验暂不支持云端邀请')
      return
    }
    if (!inviteToken || submitting) return
    setSubmitting(true)
    try {
      const result = await canvasApplicationApply({ inviteToken, message: messageText.trim() || undefined })
      setApplication(result)
      sessionStorage.removeItem(INVITE_TOKEN_KEY)
      message.success(result.status === 'APPROVED' ? '你已加入该画布' : '申请已提交')
    } catch (error: unknown) {
      message.error(errorText(error, '提交加入申请失败'))
    } finally {
      setSubmitting(false)
    }
  }

  if (!inviteToken && !application) {
    return <CanvasAccessShell><Result status="warning" title="邀请链接不可用" subTitle="链接缺少邀请凭证，或凭证已被当前浏览器清除。" extra={<Button onClick={() => router.push('/')}>返回首页</Button>} /></CanvasAccessShell>
  }
  if (application) {
    const approved = application.status === 'APPROVED'
    return (
      <CanvasAccessShell>
        <Result
          status={approved ? 'success' : 'info'}
          title={approved ? '已加入自由画布' : '加入申请已提交'}
          subTitle={approved ? '你现在可以进入项目继续协作。' : '项目所有者审批后，画布会出现在“我的作品 > 画布”中。'}
          extra={approved ? <Button type="primary" href={canvasProjectHref(String(application.projectId))} target={CANVAS_PROJECT_PAGE_TARGET} rel={CANVAS_PROJECT_PAGE_REL}>进入画布</Button> : <Button onClick={() => router.push('/works?tab=canvas')}>查看我的画布</Button>}
        />
      </CanvasAccessShell>
    )
  }
  return (
    <CanvasAccessShell>
      <div className="canvas-access-card">
        <span className="canvas-access-card__icon"><LockOutlined /></span>
        <h1>加入自由画布</h1>
        <p>邀请不会直接授予权限。提交申请后，需要项目所有者审批。</p>
        <Input.TextArea value={messageText} maxLength={500} showCount autoSize={{ minRows: 3, maxRows: 6 }} placeholder="给项目所有者留言（可选）" onChange={(event) => setMessageText(event.target.value)} />
        <Button type="primary" size="large" block loading={submitting} disabled={!token} onClick={() => void apply()}>{token ? '提交加入申请' : '本地体验暂不支持云端邀请'} <ArrowRightOutlined /></Button>
      </div>
    </CanvasAccessShell>
  )
}
