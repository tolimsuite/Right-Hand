'use client'

import { CanvasPopover } from '../../chrome/canvas-popover'
import { useRef, useState, type ReactNode } from 'react'
import { DEPTH_DEMO } from '@/utils/studio/video-depth'
import { inspectMediaUrl } from '@/utils/media-url-policy'
import '@/components/studio/composer/studio-video-depth-styles'

function DepthDemo({ sourceUrl }: { sourceUrl: string }) {
  const afterRef = useRef<HTMLVideoElement>(null)
  const [beforeReady, setBeforeReady] = useState(false)
  const [afterReady, setAfterReady] = useState(false)
  const [failed, setFailed] = useState(false)
  const hasPair = Boolean(DEPTH_DEMO.before && DEPTH_DEMO.after)
  const beforeUrl = hasPair ? DEPTH_DEMO.before : sourceUrl
  const afterUrl = DEPTH_DEMO.after
  const comparing = hasPair && beforeReady && afterReady && !failed
  return (
    <div className={`video-depth-demo${comparing ? ' is-comparing' : ''}`} aria-label="深度动作捕捉视频演示">
      <video
        src={inspectMediaUrl(beforeUrl).allowed ? beforeUrl : ''}
        autoPlay muted loop playsInline preload="auto"
        onCanPlay={() => setBeforeReady(true)}
        onError={() => setFailed(true)}
        onTimeUpdate={(event) => {
          const after = afterRef.current
          if (after && afterReady && Math.abs(after.currentTime - event.currentTarget.currentTime) > 0.25) {
            after.currentTime = event.currentTarget.currentTime
          }
        }}
      />
      <span className="video-depth-demo__label">{hasPair ? '原视频' : '当前源视频'}</span>
      {hasPair && !failed ? (
        <div className="video-depth-demo__after">
          <video ref={afterRef} src={inspectMediaUrl(afterUrl).allowed ? afterUrl : ''}
            autoPlay muted loop playsInline preload="auto"
            onCanPlay={() => setAfterReady(true)} onError={() => setFailed(true)} />
          <span>深度动作捕捉</span>
        </div>
      ) : null}
      {failed ? <p role="status">演示视频暂时无法播放</p> : !hasPair ? <p>前后对比演示素材待配置</p> : null}
    </div>
  )
}

export function VideoDepthIntro({ open, sourceUrl, onClose, onConfirm, children }: {
  open: boolean
  sourceUrl: string
  onClose: () => void
  onConfirm: () => void
  children: ReactNode
}) {
  const confirming = useRef(false)
  return (
    <CanvasPopover open={open} trigger={[]} placement="rightTop" arrow={false} destroyOnHidden
      getPopupContainer={(element) => element.closest('.canvas') ?? document.body}
      classNames={{ root: 'composer-popover composer-popover--canvas video-depth-popover' }}
      content={open ? (
        <section className="video-depth-intro nodrag nowheel" role="dialog" aria-label="深度动作捕捉介绍"
          onPointerDown={(event) => event.stopPropagation()}
          onKeyDown={(event) => { event.stopPropagation(); if (event.key === 'Escape') onClose() }}>
          <DepthDemo sourceUrl={sourceUrl} />
          <div className="video-depth-intro__body">
            <strong>深度动作捕捉</strong>
            <p>提取视频深度信息，为镜头运动、人物动作和空间关系提供参考，减少原视频细节对生成结果的干扰。</p>
            <button type="button" autoFocus className="video-depth__confirm" onClick={() => {
              if (confirming.current) return
              confirming.current = true
              onConfirm()
            }}>知道了</button>
          </div>
        </section>
      ) : null}>
      <span className="video-depth-intro__trigger">{children}</span>
    </CanvasPopover>
  )
}
