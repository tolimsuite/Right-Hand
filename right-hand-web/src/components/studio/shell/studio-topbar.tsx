'use client'

import {useTranslation} from '@/locales'
import {StudioChromeSlot} from './studio-chrome-slot'

import {useCallback, useEffect, useRef, useState} from 'react'
import type {MenuProps} from 'antd'
import {Dropdown, Input, message, Modal} from 'antd'
import {DeleteOutlined, DownOutlined, HomeOutlined, UnorderedListOutlined} from '@ant-design/icons'
import {useRouter} from 'next/navigation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {canvasProjectUpdate} from '@/utils/business/canvas'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import RightHandMark from '@/components/atoms/right-hand-mark'
import {deleteCanvasProjectAfterCancellingQueuedTasks} from '@/utils/canvas/canvas-project-deletion'
import {apiErrorMessage} from '@/utils/api-error'
import {StudioCanvasPublishShare} from './studio-canvas-publish-share'
import {StudioCreditMenu} from './studio-user-menu'

const dropdownClassNames = {root: 'studio-canvas-menu-overlay studio-canvas-menu-overlay--canvas'}

export function StudioTopbar({canvasRuntime = null}: {canvasRuntime?: CanvasProjectWorkspaceRuntime | null}) {
    const translate = useTranslation()
    const router = useRouter()
    const title = useStudioUiStore((state) => state.title)
    const setTitle = useStudioUiStore((state) => state.setTitle)
    const titleMeasureRef = useRef<HTMLSpanElement | null>(null)
    const [titleInputWidthPx, setTitleInputWidthPx] = useState(160)
    const canvasTitleSaveBaselineRef = useRef('')
    const canvasProjectId = canvasRuntime?.project ? String(canvasRuntime.project.projectId) : ''
    const titleReadOnly = Boolean(canvasRuntime?.project && canvasRuntime.role !== 'OWNER')
    const trimmedTitle = title?.trim()
    const titleMeasureText =
        trimmedTitle && trimmedTitle.length > 0
            ? trimmedTitle
            : translate('components.studio.shell.studio.topbar.4335111b')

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
            message.warning(translate('components.studio.shell.studio.topbar.cf4b567d'))
            return
        }
        if (runtime.role !== 'OWNER') {
            message.warning(translate('components.studio.shell.studio.topbar.d007ebc6'))
            return
        }
        Modal.confirm({
            title: translate('components.studio.shell.studio.topbar.0f1b2235'),
            content: translate('components.studio.shell.studio.topbar.5c49a2dc', {p0: project.projectName ?? ''}),
            okText: translate('components.studio.shell.studio.topbar.274c0925'),
            cancelText: translate('components.studio.shell.studio.topbar.000894d0'),
            okType: 'danger',
            className: 'create-flow-modal',
            async onOk() {
                try {
                    const current = runtime.project
                    if (!current) throw new Error(translate('components.studio.shell.studio.topbar.4129f26a'))
                    const result = await deleteCanvasProjectAfterCancellingQueuedTasks(
                        String(current.projectId),
                        String(current.workspace.workspaceId)
                    )
                    message.success(
                        result.cancelledTaskCount > 0
                            ? translate('components.studio.shell.studio.topbar.d41cd170', {
                                  p0: result.cancelledTaskCount ?? ''
                              })
                            : translate('components.studio.shell.studio.topbar.0f3020fb')
                    )
                    router.push('/works?tab=canvas&from=studio')
                } catch (error: unknown) {
                    message.error(apiErrorMessage(error, translate('components.studio.shell.studio.topbar.703d9ddc')))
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
                label: translate('components.studio.shell.studio.topbar.4222b66c'),
                icon: <HomeOutlined />,
                onClick: () => router.push('/')
            },
            {
                key: 'works',
                label: translate('components.studio.shell.studio.topbar.8b38c7fb'),
                icon: <UnorderedListOutlined />,
                onClick: () => router.push('/works?tab=canvas&from=studio')
            },
            {type: 'divider'},
            {
                key: 'delete',
                label: translate('components.studio.shell.studio.topbar.e3d7770a'),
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
        const trimmed =
            (useStudioUiStore.getState().title || '').trim() ||
            translate('components.studio.shell.studio.topbar.f54f751b')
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
            message.error(apiErrorMessage(error, translate('components.studio.shell.studio.topbar.38682e9d')))
            setTitle(canvasTitleSaveBaselineRef.current || project.projectName, false)
        }
    }

    return (
        <header className="studio-topbar">
            <div className="studio-topbar__left">
                <div className="studio-topbar__project">
                    <Dropdown
                        menu={projectMenu}
                        trigger={['click']}
                        placement="bottomLeft"
                        classNames={dropdownClassNames}
                    >
                        <button
                            type="button"
                            className="studio-topbar__brand-trigger"
                            aria-label={translate('components.studio.shell.studio.topbar.595c9340')}
                        >
                            <RightHandMark className="studio-topbar__brand-logo" alt={translate('app.title')} />
                            <DownOutlined className="studio-topbar__project-chevron" aria-hidden />
                        </button>
                    </Dropdown>
                    <span className="studio-topbar__project-divider" aria-hidden />
                    <div className="studio-topbar__title-wrap" style={{width: `${titleInputWidthPx}px`}}>
                        <span ref={titleMeasureRef} className="studio-title-input-measure" aria-hidden="true">
                            {titleMeasureText}
                        </span>
                        <Input
                            className="studio-title-input"
                            value={title}
                            aria-label={translate('components.studio.shell.studio.topbar.c873de32')}
                            readOnly={titleReadOnly}
                            maxLength={100}
                            title={
                                titleReadOnly
                                    ? translate('components.studio.shell.studio.topbar.33023d36')
                                    : translate('components.studio.shell.studio.topbar.943ece3d')
                            }
                            placeholder={translate('components.studio.shell.studio.topbar.4335111b')}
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
