'use client'

import {useTranslation} from '@/locales'
import {
    type CSSProperties,
    type KeyboardEventHandler,
    type ReactNode,
    useEffect,
    useLayoutEffect,
    useRef,
    useState
} from 'react'
import {Button, ConfigProvider} from 'antd'
import {
    ArrowsAltOutlined,
    CloseOutlined,
    CompressOutlined,
    ScissorOutlined,
    VerticalAlignMiddleOutlined
} from '@ant-design/icons'
import {closeSmartEditEditor, requestCloseSmartEditEditor, useSmartEdit} from '@/stores/canvas/smart-edit'
import {useUiStore} from '@/stores/canvas/ui'
import {PANEL_MOTION_MS} from '@/hooks/studio/use-panel-presence'

export function smartEditDockBounds(viewportHeight: number) {
    const max = Math.max(160, viewportHeight - 120)
    return {min: Math.min(260, max), max}
}

export function SmartEditShell({
    title,
    preview,
    children,
    onKeyDown
}: {
    title: string
    preview: ReactNode
    children: ReactNode
    onKeyDown?: KeyboardEventHandler<HTMLElement>
}) {
    const translate = useTranslation()
    const dialogRef = useRef<HTMLDialogElement>(null)
    const drag = useRef<{pointerId: number; y: number; height: number} | null>(null)
    const chrome = useSmartEdit((state) => state.chrome)
    const closing = useSmartEdit((state) => state.closing)
    const session = useSmartEdit((state) => state.session)
    const notice = useSmartEdit((state) => state.notice)
    const [height, setHeight] = useState(() => Math.round(window.innerHeight / 2))
    const [viewportHeight, setViewportHeight] = useState(() => window.innerHeight)
    const bounds = smartEditDockBounds(viewportHeight)
    const dockHeight = Math.max(bounds.min, Math.min(bounds.max, height))
    const resize = (value: number) => setHeight(Math.max(bounds.min, Math.min(bounds.max, value)))

    useLayoutEffect(() => {
        useSmartEdit.setState({dockHeight: chrome === 'docked' ? dockHeight : 0})
    }, [chrome, dockHeight])

    useEffect(() => {
        const update = () => setViewportHeight(window.innerHeight)
        window.addEventListener('resize', update)
        return () => window.removeEventListener('resize', update)
    }, [])
    useEffect(() => {
        const {nodeId, scopeKey} = useSmartEdit.getState()
        return () =>
            queueMicrotask(() => {
                if (nodeId && useUiStore.getState().scopeKey === scopeKey && !useSmartEdit.getState().nodeId) {
                    document
                        .querySelector<HTMLButtonElement>(`[data-smart-edit-open="${CSS.escape(nodeId)}"]`)
                        ?.focus({preventScroll: true})
                }
            })
    }, [])
    useLayoutEffect(() => {
        const dialog = dialogRef.current!
        dialog.close()
        if (chrome === 'expanded') dialog.showModal()
        else dialog.show()
        return () => dialog.close()
    }, [chrome])
    useEffect(() => {
        if (!closing) return
        const timer = setTimeout(
            () => {
                if (useSmartEdit.getState().session === session && useSmartEdit.getState().closing)
                    closeSmartEditEditor()
            },
            window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : PANEL_MOTION_MS
        )
        return () => clearTimeout(timer)
    }, [closing, session])
    return (
        <dialog
            ref={dialogRef}
            aria-label={translate('components.canvas.node.smart.edit.smart.edit.shell.b28411a5')}
            aria-modal={chrome === 'expanded'}
            className={`smart-edit-editor is-${chrome}${closing ? ' is-closing' : ''}`}
            style={{'--smart-edit-dock-height': `${dockHeight}px`} as CSSProperties}
            onCancel={(event) => {
                event.preventDefault()
                requestCloseSmartEditEditor()
            }}
            onPointerDown={(event) => event.stopPropagation()}
            onKeyDown={(event) => {
                event.stopPropagation()
                if (event.key === 'Escape') {
                    event.preventDefault()
                    requestCloseSmartEditEditor()
                } else onKeyDown?.(event)
            }}
        >
            <ConfigProvider getPopupContainer={() => dialogRef.current!}>
                <header
                    className="smart-edit-editor__header"
                    onPointerDown={(event) => {
                        if (
                            chrome !== 'docked' ||
                            event.button !== 0 ||
                            (event.target as HTMLElement).closest('button,input')
                        )
                            return
                        event.preventDefault()
                        event.currentTarget.setPointerCapture(event.pointerId)
                        drag.current = {pointerId: event.pointerId, y: event.clientY, height: dockHeight}
                    }}
                    onPointerMove={(event) => {
                        if (drag.current?.pointerId === event.pointerId)
                            resize(drag.current.height + drag.current.y - event.clientY)
                    }}
                    onPointerUp={(event) => {
                        drag.current = null
                        if (event.currentTarget.hasPointerCapture(event.pointerId))
                            event.currentTarget.releasePointerCapture(event.pointerId)
                    }}
                    onPointerCancel={() => {
                        drag.current = null
                    }}
                    onLostPointerCapture={() => {
                        drag.current = null
                    }}
                >
                    <div className="smart-edit-editor__identity">
                        <ScissorOutlined />
                        <strong>{translate('components.canvas.node.smart.edit.smart.edit.shell.61bbce2a')}</strong>
                        <span>{title}</span>
                    </div>
                    {chrome === 'docked' ? (
                        <div className="smart-edit-editor__resize">
                            <span
                                role="separator"
                                aria-label={translate('components.canvas.node.smart.edit.smart.edit.shell.d21c7b7d')}
                                aria-orientation="horizontal"
                                aria-valuemin={bounds.min}
                                aria-valuemax={bounds.max}
                                aria-valuenow={dockHeight}
                                tabIndex={0}
                                onKeyDown={(event) => {
                                    const next =
                                        event.key === 'ArrowUp'
                                            ? dockHeight + 24
                                            : event.key === 'ArrowDown'
                                              ? dockHeight - 24
                                              : event.key === 'Home'
                                                ? bounds.min
                                                : event.key === 'End'
                                                  ? bounds.max
                                                  : null
                                    if (next !== null) {
                                        event.preventDefault()
                                        resize(next)
                                    }
                                }}
                            >
                                <VerticalAlignMiddleOutlined />
                                <span>{translate('components.canvas.node.smart.edit.smart.edit.shell.ab905f5a')}</span>
                            </span>
                            <Button
                                size="small"
                                aria-label={translate('components.canvas.node.smart.edit.smart.edit.shell.f553338f')}
                                disabled={dockHeight <= bounds.min}
                                onClick={() => resize(dockHeight - 48)}
                            >
                                −
                            </Button>
                            <Button
                                size="small"
                                aria-label={translate('components.canvas.node.smart.edit.smart.edit.shell.394a5982')}
                                disabled={dockHeight >= bounds.max}
                                onClick={() => resize(dockHeight + 48)}
                            >
                                ＋
                            </Button>
                        </div>
                    ) : null}
                    <div className="smart-edit-editor__group">
                        <Button
                            size="small"
                            aria-label={
                                chrome === 'expanded'
                                    ? translate('components.canvas.node.smart.edit.smart.edit.shell.f2724843')
                                    : translate('components.canvas.node.smart.edit.smart.edit.shell.a38590e4')
                            }
                            icon={chrome === 'expanded' ? <CompressOutlined /> : <ArrowsAltOutlined />}
                            onClick={() =>
                                useSmartEdit.setState({
                                    chrome: chrome === 'expanded' ? 'docked' : 'expanded',
                                    buffering: true
                                })
                            }
                        >
                            {chrome === 'expanded'
                                ? translate('components.canvas.node.smart.edit.smart.edit.shell.e808632c')
                                : translate('components.canvas.node.smart.edit.smart.edit.shell.91d72f36')}
                        </Button>
                        <Button
                            size="small"
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.shell.c5adb9f1')}
                            icon={<CloseOutlined />}
                            onClick={requestCloseSmartEditEditor}
                        />
                    </div>
                </header>
                {notice ? (
                    <div
                        className="smart-edit-editor__feedback"
                        role={notice.type === 'error' || notice.type === 'warning' ? 'alert' : 'status'}
                    >
                        <span>{notice.text}</span>
                        <Button
                            size="small"
                            aria-label={translate('components.canvas.node.smart.edit.smart.edit.shell.254f687e')}
                            icon={<CloseOutlined />}
                            onClick={() => useSmartEdit.setState({notice: null})}
                        />
                    </div>
                ) : null}
                {chrome === 'expanded' ? <div className="smart-edit-editor__screen">{preview}</div> : null}
                {children}
            </ConfigProvider>
        </dialog>
    )
}
