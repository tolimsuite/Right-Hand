'use client'

import {useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {useEffect, useRef, useState, useSyncExternalStore} from 'react'
import './assistant-styles'
import '@/components/studio/shell/studio-canvas-assistant-styles'
import '@/components/studio/shell/studio-canvas-assistant-interaction-styles'
import './assistant-entry-canvas-styles'
import {Button, Drawer, Select, Tooltip} from 'antd'
import {CloseOutlined, HistoryOutlined} from '@ant-design/icons'
import {ComposerSendGlyph} from '@/components/share/composer-send/composer-send-button'
import {CanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {ASSISTANT_HISTORY_MORE_KEY, assistantHistoryItems} from '@/components/canvas/chrome/assistant-history-menu'
import {useUserStore} from '@/stores/canvas/user'
import type {AssistantCapabilities, AssistantMode, AssistantModule} from '@/types/assistant-api'
import {createAssistantApi, mainAssistantTransport} from '@/utils/business/assistant'
import {
    AssistantSessionPanel,
    type AssistantSessionPanelProps,
    type AssistantSessionPickerProps
} from './assistant-session-panel'

const mobileQuery = '(max-width: 767px)'

function subscribeMobile(listener: () => void) {
    const query = window.matchMedia(mobileQuery)
    query.addEventListener('change', listener)
    return () => query.removeEventListener('change', listener)
}

const mobileSnapshot = () => window.matchMedia(mobileQuery).matches
const desktopServerSnapshot = () => false

function AssistantHistoryPicker({picker}: {picker: AssistantSessionPickerProps}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const selected = picker.options.find((option) => option.value === picker.value)
    return (
        <CanvasDropdownPopover
            items={assistantHistoryItems(picker, <HistoryOutlined />)}
            activeKey={picker.value}
            open={open}
            onOpenChange={setOpen}
            placement="bottomLeft"
            ariaLabel={translate('components.assistant.assistant.entry.panel.a85df328')}
            onSelect={(key) => {
                if (key === ASSISTANT_HISTORY_MORE_KEY) picker.onLoadMore?.()
                else picker.onChange(key)
            }}
            trigger={
                <CanvasTooltip title={translate('components.assistant.assistant.entry.panel.a85df328')}>
                    <button
                        type="button"
                        className="assistant-entry-history"
                        aria-label={translate('components.assistant.assistant.entry.panel.a85df328')}
                        aria-haspopup="menu"
                        aria-expanded={open}
                        disabled={picker.disabled || (!picker.options.length && !picker.hasMore)}
                    >
                        <HistoryOutlined aria-hidden />
                        <span>
                            {selected?.label || translate('components.assistant.assistant.entry.panel.a85df328')}
                        </span>
                    </button>
                </CanvasTooltip>
            }
        />
    )
}

export function AssistantEntryPanel({
    open,
    onClose,
    legacyPanel,
    embedded,
    ...props
}: Omit<AssistantSessionPanelProps, 'actorId'> & {
    open: boolean
    onClose: () => void
    legacyPanel?: ReactNode
    embedded?: boolean
}) {
    const translate = useTranslation()
    const mobile = useSyncExternalStore(subscribeMobile, mobileSnapshot, desktopServerSnapshot)
    const trigger = useRef<{element: HTMLElement; id: string; label: string} | null>(null)
    useEffect(() => {
        if (open) return
        const remember = (event?: Event) => {
            const target = event?.target || document.activeElement
            if (!(target instanceof HTMLElement)) return
            const element = target.closest<HTMLElement>('button, a, input, [tabindex]')
            if (element) trigger.current = {element, id: element.id, label: element.getAttribute('aria-label') || ''}
        }
        remember()
        document.addEventListener('focusin', remember)
        document.addEventListener('pointerdown', remember, true)
        return () => {
            document.removeEventListener('focusin', remember)
            document.removeEventListener('pointerdown', remember, true)
        }
    }, [open])
    const close = () => {
        const saved = trigger.current
        onClose()
        requestAnimationFrame(() => {
            const element = saved?.element.isConnected
                ? saved.element
                : saved?.id
                  ? document.getElementById(saved.id)
                  : saved?.label
                    ? [...document.querySelectorAll<HTMLElement>('[aria-label]')].find(
                          (item) => item.getAttribute('aria-label') === saved.label && item.getClientRects().length
                      )
                    : null
            element?.focus()
        })
    }
    const actorId = useUserStore((state) => state.user?.id || '')
    const token = useUserStore((state) => state.token)
    const [legacy, setLegacy] = useState(false)
    const [projectScope, setProjectScope] = useState(false)
    const [moduleCode, setModule] = useState<AssistantModule>(props.scope.moduleCode)
    const [mode, setMode] = useState<AssistantMode>(props.scope.mode || 'CRAFT')
    const [capabilities, setCapabilities] = useState<AssistantCapabilities | null>(null)
    const transport = props.transport || mainAssistantTransport
    useEffect(() => {
        if (!open || !actorId || !token) return
        let active = true
        const api = createAssistantApi(transport)
        void api
            .capabilities()
            .then((value) => {
                if (active) setCapabilities(value)
            })
            .catch(() => {
                if (active) setCapabilities(null)
            })
        return () => {
            active = false
            setCapabilities(null)
        }
    }, [actorId, token, open, transport])
    if (!open) return null
    const entireProject =
        projectScope && moduleCode === 'SCREENWRITER' && !!props.seriesAdapter && transport.kind === 'MAIN'
    const scope = {
        ...props.scope,
        moduleCode,
        mode: moduleCode === 'SCREENWRITER' ? mode : undefined,
        episodeId: entireProject ? '0' : props.scope.episodeId
    }
    const panel = (
        <aside
            className={
                embedded || mobile
                    ? 'assistant-entry canvas-assistant-panel flex h-full min-h-0 w-full min-w-0 flex-col'
                    : 'assistant-entry canvas-assistant-panel assistant-entry-floating flex h-full min-h-0 min-w-0 shrink-0 flex-col'
            }
            aria-label={translate('components.assistant.assistant.entry.panel.fa7fb9a7')}
        >
            <header className="assistant-entry-header flex shrink-0 flex-wrap items-center gap-2 border-b border-[var(--ant-color-border-secondary)] p-3">
                <Button
                    type={!legacy ? 'primary' : 'default'}
                    size="small"
                    aria-pressed={!legacy}
                    onClick={() => setLegacy(false)}
                >
                    {translate('components.assistant.assistant.entry.panel.f9726564')}
                </Button>
                {legacyPanel ? (
                    <Button
                        type={legacy ? 'primary' : 'default'}
                        size="small"
                        aria-pressed={legacy}
                        onClick={() => setLegacy(true)}
                    >
                        {translate('components.assistant.assistant.entry.panel.f4537683')}
                    </Button>
                ) : null}
                <Tooltip title={translate('components.assistant.assistant.entry.panel.0ec59100')}>
                    <Button
                        type="text"
                        size="small"
                        className="assistant-close"
                        onClick={close}
                        aria-label={translate('components.assistant.assistant.entry.panel.0ec59100')}
                        icon={<CloseOutlined />}
                    />
                </Tooltip>
                {!legacy ? (
                    <div className="assistant-entry-settings flex w-full gap-2">
                        <Select
                            aria-label={translate('components.assistant.assistant.entry.panel.e8255d9c')}
                            className="min-w-0 flex-1"
                            value={moduleCode}
                            disabled={!capabilities}
                            options={(capabilities?.modules || [moduleCode])
                                .filter((value) => value !== 'SPATIAL_PREVIS' && value !== 'PREVIZ_3DBOX')
                                .map((value) => ({
                                    value,
                                    label:
                                        value === 'UNIVERSAL'
                                            ? translate('components.assistant.assistant.entry.panel.b146c368')
                                            : translate('components.assistant.assistant.entry.panel.487d4736')
                                }))}
                            onChange={setModule}
                        />
                        {moduleCode === 'SCREENWRITER' ? (
                            <Select
                                aria-label={translate('components.assistant.assistant.entry.panel.4b272055')}
                                value={mode}
                                className="w-28"
                                disabled={!capabilities}
                                options={(capabilities?.screenwriterModes || [mode]).map((value) => ({
                                    value,
                                    label:
                                        value === 'CRAFT'
                                            ? translate('components.assistant.assistant.entry.panel.ff15927e')
                                            : translate('components.assistant.assistant.entry.panel.6314686f')
                                }))}
                                onChange={setMode}
                            />
                        ) : null}
                    </div>
                ) : null}
                {!legacy && moduleCode === 'SCREENWRITER' && props.seriesAdapter && transport.kind === 'MAIN' ? (
                    <label className="flex min-h-11 w-full items-center gap-2 text-xs">
                        {translate('components.assistant.assistant.entry.panel.a2b7f013')}
                        <Select
                            aria-label={translate('components.assistant.assistant.entry.panel.99f7bedf')}
                            className="min-w-0 flex-1"
                            value={entireProject ? 'PROJECT' : 'EPISODE'}
                            onChange={(value) => setProjectScope(value === 'PROJECT')}
                            options={[
                                {
                                    value: 'EPISODE',
                                    label: translate('components.assistant.assistant.entry.panel.7d1bbb7e')
                                },
                                {
                                    value: 'PROJECT',
                                    label: translate('components.assistant.assistant.entry.panel.95ef1899')
                                }
                            ]}
                        />
                    </label>
                ) : null}
                {entireProject && !legacy ? (
                    <p className="w-full text-xs">{translate('components.assistant.assistant.entry.panel.78751066')}</p>
                ) : null}
            </header>
            <div className="min-h-0 flex-1 overflow-hidden">
                {legacy ? (
                    legacyPanel
                ) : (
                    <AssistantSessionPanel
                        key={
                            moduleCode +
                            ':' +
                            mode +
                            ':' +
                            props.scope.projectId +
                            ':' +
                            scope.episodeId +
                            ':' +
                            actorId +
                            ':' +
                            transport.identityKey()
                        }
                        {...props}
                        canvasLayout
                        composerSendIcon={(hasContent) => <ComposerSendGlyph empty={!hasContent} />}
                        renderSessionPicker={(picker) => <AssistantHistoryPicker picker={picker} />}
                        adoptionAdapter={entireProject ? undefined : props.adoptionAdapter}
                        seriesAdapter={entireProject ? props.seriesAdapter : undefined}
                        scope={scope}
                        actorId={token ? String(actorId) : ''}
                    />
                )}
            </div>
        </aside>
    )
    return mobile && !embedded ? (
        <Drawer
            open={open}
            onClose={close}
            aria-label={translate('components.assistant.assistant.entry.panel.fa7fb9a7')}
            placement="right"
            size="100%"
            closeIcon={false}
            keyboard
            focusable={{trap: true, focusTriggerAfterClose: true}}
            destroyOnHidden
            rootClassName="assistant-mobile-drawer"
            zIndex={1100}
            styles={{
                wrapper: {width: '100%', maxWidth: '100%'},
                body: {padding: 0, overflow: 'hidden'},
                section: {background: 'var(--ant-color-bg-container)'}
            }}
        >
            {panel}
        </Drawer>
    ) : (
        panel
    )
}
