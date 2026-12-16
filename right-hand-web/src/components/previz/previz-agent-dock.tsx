'use client'

import {useTranslation} from '@/locales'
import {type ReactNode, useId, useRef, useState} from 'react'
import {DownOutlined, LeftOutlined, RightOutlined} from '@ant-design/icons'
import {CanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {PrevizAssistantMark} from './previz-agent-visuals'
import './previz-agent-dock-styles'
import {usePrevizAgentResize} from '@/hooks/previz/use-previz-agent-resize'
import {usePanelPresence} from '@/hooks/studio/use-panel-presence'

export function PrevizAgentDock({
    expanded,
    mode,
    tools,
    onOpen,
    onCollapse,
    children
}: {
    expanded: boolean
    mode: 'build' | 'guidance'
    children: ReactNode
    tools: ReactNode
    onOpen: () => void
    onCollapse: () => void
}) {
    const translate = useTranslation()
    const toolsId = useId()
    const isModeling = mode === 'build'
    const launcherRow = useRef<HTMLDivElement>(null)
    const dock = useRef<HTMLElement>(null)
    const {rendered, exiting} = usePanelPresence(expanded)
    const resize = usePrevizAgentResize(dock, launcherRow, rendered)
    const [toolsCollapsed, setToolsCollapsed] = useState(false)
    const toolsLabel = toolsCollapsed
        ? translate('components.previz.previz.agent.dock.f2786c83')
        : translate('components.previz.previz.agent.dock.7eefa642')
    return (
        <section
            ref={dock}
            style={resize.style}
            className={`pv-agent-dock${rendered ? ' is-expanded' : ''}${exiting ? ' is-exiting' : ''}${resize.resizing ? ' is-resizing' : ''}`}
            aria-label={translate('components.previz.previz.agent.dock.6b948a98')}
        >
            <div
                id="pv-agent-content"
                className="pv-agent-dock__content"
                hidden={!rendered}
                inert={!expanded}
                aria-hidden={!expanded}
            >
                <CanvasTooltip title={translate('components.previz.previz.agent.dock.c4e6f7e1')}>
                    <button
                        type="button"
                        className="pv-agent-dock__collapse"
                        aria-label={translate('components.previz.previz.agent.dock.c4e6f7e1')}
                        onClick={() => {
                            onCollapse()
                            requestAnimationFrame(() =>
                                launcherRow.current?.querySelector<HTMLButtonElement>('.pv-guidance-launch')?.focus()
                            )
                        }}
                    >
                        <DownOutlined aria-hidden />
                    </button>
                </CanvasTooltip>
                {children}
                {expanded ? (
                    <>
                        <CanvasTooltip title={translate('components.previz.previz.agent.dock.5a27e79f')}>
                            <div
                                className="pv-agent-resize pv-agent-resize--top"
                                role="separator"
                                tabIndex={0}
                                aria-label={translate('components.previz.previz.agent.dock.5525506c')}
                                aria-orientation="horizontal"
                                aria-valuemin={Math.min(280, resize.bounds.height)}
                                aria-valuemax={resize.bounds.height}
                                aria-valuenow={resize.size.height}
                                {...resize.bind('top')}
                            />
                        </CanvasTooltip>
                        {(['left', 'right'] as const).map((edge) => (
                            <CanvasTooltip key={edge} title={translate('components.previz.previz.agent.dock.34273e0f')}>
                                <div
                                    className={`pv-agent-resize pv-agent-resize--${edge}`}
                                    role="separator"
                                    tabIndex={0}
                                    aria-label={translate('components.previz.previz.agent.dock.4ba62487', {
                                        p0:
                                            (edge === 'left'
                                                ? translate('components.previz.previz.agent.dock.1f353984')
                                                : translate('components.previz.previz.agent.dock.19f51d65')) ?? ''
                                    })}
                                    aria-orientation="vertical"
                                    aria-valuemin={Math.min(360, resize.bounds.width)}
                                    aria-valuemax={resize.bounds.width}
                                    aria-valuenow={resize.size.width}
                                    {...resize.bind(edge)}
                                />
                            </CanvasTooltip>
                        ))}
                        <CanvasTooltip title={translate('components.previz.previz.agent.dock.3572fbdc')}>
                            <div
                                className="pv-agent-resize pv-agent-resize--corner"
                                role="button"
                                tabIndex={0}
                                aria-label={translate('components.previz.previz.agent.dock.7aae8e61')}
                                {...resize.bind('corner')}
                            >
                                <svg width="12" height="12" viewBox="0 0 12 12" aria-hidden>
                                    <path d="M3 2h7v7M6 2h4v4" fill="none" stroke="currentColor" strokeWidth="1.5" />
                                </svg>
                            </div>
                        </CanvasTooltip>
                    </>
                ) : null}
            </div>
            <div ref={launcherRow} className="pv-agent-dock__launcher">
                <CanvasTooltip title={toolsLabel}>
                    <button
                        type="button"
                        className="pv-agent-dock__return"
                        aria-label={toolsLabel}
                        aria-expanded={!toolsCollapsed}
                        aria-controls={toolsId}
                        onClick={() => setToolsCollapsed((value) => !value)}
                    >
                        {toolsCollapsed ? <RightOutlined aria-hidden /> : <LeftOutlined aria-hidden />}
                    </button>
                </CanvasTooltip>
                <div id={toolsId} className="pv-agent-dock__tools" hidden={toolsCollapsed}>
                    {tools}
                </div>
                <div className="pv-agent-dock__launch-slot" hidden={expanded}>
                    <button
                        type="button"
                        className="pv-guidance-launch"
                        onClick={onOpen}
                        aria-label={translate('components.previz.previz.agent.dock.85f96d71')}
                        aria-expanded={expanded}
                        aria-controls="pv-agent-content"
                    >
                        <PrevizAssistantMark />
                        <span className="pv-guidance-launch-copy">
                            <strong>
                                {isModeling
                                    ? translate('components.previz.previz.agent.dock.bd37fa43')
                                    : translate('components.previz.previz.agent.dock.8c5a2dc5')}
                            </strong>
                        </span>
                        <RightOutlined className="pv-guidance-launch__chevron" aria-hidden />
                    </button>
                </div>
            </div>
        </section>
    )
}
