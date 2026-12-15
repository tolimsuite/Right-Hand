'use client'

import { LockOutlined } from '@ant-design/icons'
import { Button, Result, Spin } from 'antd'
import { useEffect, useMemo, useState } from 'react'
import { useUserStore } from '@/stores/user'
import { canvasShareDetail } from '@/utils/business/canvas'
import type { CanvasShareDetail } from '@/types/canvas-api'
import { StudioFreeThemeProvider } from '@/components/studio/theme/studio-free-theme-provider'
import { CanvasReadonlySnapshot } from './components/canvas-readonly-snapshot'
import {
  CanvasAccessShell,
  SHARE_TOKEN_KEY,
  errorText,
  readFragmentToken
} from '../components/canvas-access-shell'

export default function CanvasSharePage() {
  return <StudioFreeThemeProvider enabled syncWithSiteTheme><CanvasShareAccessContent /></StudioFreeThemeProvider>
}

function CanvasShareAccessContent() {
  const token = useUserStore((state) => state.token)
  const [shareToken, setShareToken] = useState('')
  const [loading, setLoading] = useState(false)
  const [detail, setDetail] = useState<CanvasShareDetail | null>(null)
  const [error, setError] = useState('')
  const [retryRevision, setRetryRevision] = useState(0)

  useEffect(() => setShareToken(readFragmentToken(SHARE_TOKEN_KEY)), [])

  useEffect(() => {
    if (!shareToken || !token) return
    let active = true
    setLoading(true)
    setError('')
    void canvasShareDetail(shareToken)
      .then((result) => {
        if (!active) return
        setDetail(result)
        sessionStorage.removeItem(SHARE_TOKEN_KEY)
      })
      .catch((requestError: unknown) => {
        if (active) setError(errorText(requestError, '分享链接已失效或不可访问'))
      })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [retryRevision, shareToken, token])

  const content = useMemo(() => {
    if (!shareToken) return <Result status="warning" title="分享链接不可用" subTitle="链接缺少分享凭证，或凭证已被当前浏览器清除。" />
    if (!token) return <div className="canvas-access-card"><span className="canvas-access-card__icon"><LockOutlined /></span><h1>无法查看云端分享</h1><p>当前为匿名本地工作区，云端分享快照不可用。</p></div>
    if (loading) return <div className="canvas-access-loading"><Spin size="large" /><span>正在载入画布快照…</span></div>
    if (error) return <Result status="warning" title="分享链接不可用" subTitle={error} extra={<Button onClick={() => setRetryRevision((value) => value + 1)}>重新加载</Button>} />
    if (detail) return <CanvasReadonlySnapshot detail={detail} />
    return null
  }, [detail, error, loading, shareToken, token])

  return detail ? content : <CanvasAccessShell>{content}</CanvasAccessShell>
}
