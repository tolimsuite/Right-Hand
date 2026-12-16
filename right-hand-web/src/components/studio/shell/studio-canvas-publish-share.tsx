'use client'

import {useTranslation} from '@/locales'
import {GlobalOutlined, LinkOutlined, ShareAltOutlined} from '@ant-design/icons'
import {message} from 'antd'
import {lazy, Suspense, useState} from 'react'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import {apiErrorMessage} from '@/utils/api-error'
import {withAppBasePath} from '@/utils/app-base-path'
import {canvasShareCreate, canvasShareList} from '@/utils/business/canvas'
import {canvasAccessUncertaintyStore, createCanvasAccessLinkSafely} from '@/utils/canvas/canvas-access-creation'
import {copyPlainText} from '@/utils/clipboard'
import './studio-publish-share-styles'

const StudioCanvasPublicationModal = lazy(() => import('./studio-canvas-publication-modal'))

const CANVAS_SHARE_VALID_DAYS = 7

export function StudioCanvasPublishShare({canvasRuntime}: {canvasRuntime?: CanvasProjectWorkspaceRuntime | null}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const [publishOpen, setPublishOpen] = useState(false)
    const [sharing, setSharing] = useState(false)
    const canvasProjectId = canvasRuntime?.project ? String(canvasRuntime.project.projectId) : ''

    const publish = () => {
        setOpen(false)
        if (!canvasProjectId) {
            message.warning(translate('components.studio.shell.studio.canvas.publish.share.8825d7fe'))
            return
        }
        if (canvasRuntime?.role !== 'OWNER') {
            message.warning(translate('components.studio.shell.studio.canvas.publish.share.74ee9f1d'))
            return
        }
        setPublishOpen(true)
    }

    const share = async () => {
        if (sharing) return
        if (!canvasProjectId) {
            message.warning(translate('components.studio.shell.studio.canvas.publish.share.5923364f'))
            return
        }
        if (canvasRuntime?.role !== 'OWNER') {
            message.warning(translate('components.studio.shell.studio.canvas.publish.share.075a1a2e'))
            return
        }
        if (canvasAccessUncertaintyStore.read(canvasProjectId, 'share')) {
            message.warning(translate('components.studio.shell.studio.canvas.publish.share.dde6db4e'))
            return
        }
        setSharing(true)
        try {
            const result = await createCanvasAccessLinkSafely(
                async () => (await canvasShareList(canvasProjectId)).items || [],
                () => canvasShareCreate({projectId: canvasProjectId, validDays: CANVAS_SHARE_VALID_DAYS})
            )
            if (result.status === 'created') {
                const token = result.value.shareToken || ''
                if (!token) {
                    message.error(translate('components.studio.shell.studio.canvas.publish.share.07278560'))
                    return
                }
                const link = `${window.location.origin}${withAppBasePath('/canvas/share')}#token=${encodeURIComponent(token)}`
                const copied = await copyPlainText(link)
                if (!copied) {
                    message.error(translate('components.studio.shell.studio.canvas.publish.share.06df1b9c'))
                    return
                }
                setOpen(false)
                message.success(translate('components.studio.shell.studio.canvas.publish.share.69bd5911'))
                return
            }
            if (result.status === 'uncertain') {
                canvasAccessUncertaintyStore.write(canvasProjectId, 'share', {
                    beforeIds: result.beforeIds,
                    newActiveIds: result.newActiveIds
                })
                message.warning(translate('components.studio.shell.studio.canvas.publish.share.de37c6fc'))
                return
            }
            message.error(
                apiErrorMessage(result.error, translate('components.studio.shell.studio.canvas.publish.share.0996b991'))
            )
        } finally {
            setSharing(false)
        }
    }

    const panel = (
        <section
            className="studio-publish-share"
            aria-label={translate('components.studio.shell.studio.canvas.publish.share.c36c9357')}
        >
            <h2>{translate('components.studio.shell.studio.canvas.publish.share.c36c9357')}</h2>
            <button type="button" className="studio-publish-share__action" onClick={publish}>
                <span className="studio-publish-share__icon" aria-hidden>
                    <GlobalOutlined />
                </span>
                <span>
                    <strong>{translate('components.studio.shell.studio.canvas.publish.share.f0dda5cc')}</strong>
                    <small>{translate('components.studio.shell.studio.canvas.publish.share.2d2fa262')}</small>
                </span>
            </button>
            <button
                type="button"
                className="studio-publish-share__action"
                disabled={sharing}
                onClick={() => void share()}
            >
                <span className="studio-publish-share__icon" aria-hidden>
                    <LinkOutlined />
                </span>
                <span>
                    <strong>{translate('components.studio.shell.studio.canvas.publish.share.e84d25de')}</strong>
                    <small>{translate('components.studio.shell.studio.canvas.publish.share.b7dc0b5e')}</small>
                </span>
            </button>
        </section>
    )

    return (
        <>
            <StudioCanvasTooltip
                title={translate('components.studio.shell.studio.canvas.publish.share.c36c9357')}
                open={open ? false : undefined}
            >
                <StudioCanvasPopover
                    open={open}
                    onOpenChange={setOpen}
                    trigger="click"
                    placement="bottomRight"
                    arrow={false}
                    content={panel}
                    classNames={{root: 'studio-publish-share-popover'}}
                >
                    <button
                        type="button"
                        className="studio-topbar__icon-trigger"
                        aria-label={translate('components.studio.shell.studio.canvas.publish.share.c36c9357')}
                        aria-haspopup="dialog"
                        aria-expanded={open}
                    >
                        <ShareAltOutlined />
                    </button>
                </StudioCanvasPopover>
            </StudioCanvasTooltip>
            <Suspense fallback={null}>
                {canvasRuntime && (
                    <StudioCanvasPublicationModal
                        open={publishOpen}
                        runtime={canvasRuntime}
                        onOpenChange={setPublishOpen}
                        onSuccess={() => {
                            void canvasRuntime?.refreshProject()
                        }}
                    />
                )}
            </Suspense>
        </>
    )
}
