'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover} from '../../chrome/canvas-popover'
import {type ReactNode, useRef, useState} from 'react'
import {DEPTH_DEMO} from '@/utils/studio/video-depth'
import {inspectMediaUrl} from '@/utils/media-url-policy'
import '@/components/studio/composer/studio-video-depth-styles'

function DepthDemo({sourceUrl}: {sourceUrl: string}) {
    const translate = useTranslation()
    const afterRef = useRef<HTMLVideoElement>(null)
    const [beforeReady, setBeforeReady] = useState(false)
    const [afterReady, setAfterReady] = useState(false)
    const [failed, setFailed] = useState(false)
    const hasPair = Boolean(DEPTH_DEMO.before && DEPTH_DEMO.after)
    const beforeUrl = hasPair ? DEPTH_DEMO.before : sourceUrl
    const afterUrl = DEPTH_DEMO.after
    const comparing = hasPair && beforeReady && afterReady && !failed
    return (
        <div
            className={`video-depth-demo${comparing ? ' is-comparing' : ''}`}
            aria-label={translate('components.canvas.node.video.video.depth.intro.32e7d2b2')}
        >
            <video
                src={inspectMediaUrl(beforeUrl).allowed ? beforeUrl : ''}
                autoPlay
                muted
                loop
                playsInline
                preload="auto"
                onCanPlay={() => setBeforeReady(true)}
                onError={() => setFailed(true)}
                onTimeUpdate={(event) => {
                    const after = afterRef.current
                    if (after && afterReady && Math.abs(after.currentTime - event.currentTarget.currentTime) > 0.25) {
                        after.currentTime = event.currentTarget.currentTime
                    }
                }}
            />
            <span className="video-depth-demo__label">
                {hasPair
                    ? translate('components.canvas.node.video.video.depth.intro.675e9440')
                    : translate('components.canvas.node.video.video.depth.intro.1104622b')}
            </span>
            {hasPair && !failed ? (
                <div className="video-depth-demo__after">
                    <video
                        ref={afterRef}
                        src={inspectMediaUrl(afterUrl).allowed ? afterUrl : ''}
                        autoPlay
                        muted
                        loop
                        playsInline
                        preload="auto"
                        onCanPlay={() => setAfterReady(true)}
                        onError={() => setFailed(true)}
                    />
                    <span>{translate('components.canvas.node.video.video.depth.intro.ec43c3ef')}</span>
                </div>
            ) : null}
            {failed ? (
                <p role="status">{translate('components.canvas.node.video.video.depth.intro.23eb9418')}</p>
            ) : !hasPair ? (
                <p>{translate('components.canvas.node.video.video.depth.intro.32bfe86c')}</p>
            ) : null}
        </div>
    )
}

export function VideoDepthIntro({
    open,
    sourceUrl,
    onClose,
    onConfirm,
    children
}: {
    open: boolean
    sourceUrl: string
    onClose: () => void
    onConfirm: () => void
    children: ReactNode
}) {
    const translate = useTranslation()
    const confirming = useRef(false)
    return (
        <CanvasPopover
            open={open}
            trigger={[]}
            placement="rightTop"
            arrow={false}
            destroyOnHidden
            getPopupContainer={(element) => element.closest('.canvas') ?? document.body}
            classNames={{root: 'composer-popover composer-popover--canvas video-depth-popover'}}
            content={
                open ? (
                    <section
                        className="video-depth-intro nodrag nowheel"
                        role="dialog"
                        aria-label={translate('components.canvas.node.video.video.depth.intro.04ef926e')}
                        onPointerDown={(event) => event.stopPropagation()}
                        onKeyDown={(event) => {
                            event.stopPropagation()
                            if (event.key === 'Escape') onClose()
                        }}
                    >
                        <DepthDemo sourceUrl={sourceUrl} />
                        <div className="video-depth-intro__body">
                            <strong>{translate('components.canvas.node.video.video.depth.intro.ec43c3ef')}</strong>
                            <p>{translate('components.canvas.node.video.video.depth.intro.df770b62')}</p>
                            <button
                                type="button"
                                autoFocus
                                className="video-depth__confirm"
                                onClick={() => {
                                    if (confirming.current) return
                                    confirming.current = true
                                    onConfirm()
                                }}
                            >
                                {translate('components.canvas.node.video.video.depth.intro.2dd92c70')}
                            </button>
                        </div>
                    </section>
                ) : null
            }
        >
            <span className="video-depth-intro__trigger">{children}</span>
        </CanvasPopover>
    )
}
