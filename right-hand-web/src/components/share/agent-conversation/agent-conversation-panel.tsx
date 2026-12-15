'use client'

import {useTranslation} from '@/locales'
import type {HTMLAttributes, ReactNode, Ref} from 'react'
import {Tooltip} from 'antd'
import foldIconRaw from '@/assets/img/icon/icon-fold.svg'
import {LiquidOrb, type LiquidOrbMode} from '@/components/share/liquid-orb/liquid-orb'
import AgentConversationViewport, {
    type AgentConversationViewportHandle
} from '@/components/share/agent-conversation/agent-conversation-viewport'
import {assetUrl} from '@/utils/asset-url'
import './agent-conversation-panel-styles'

const foldIconUrl = assetUrl(foldIconRaw)

export interface AgentConversationPanelProps {
    open?: boolean
    title?: string
    onClose?: () => void
    closeAriaLabel?: string
    className?: string
    surfaceClassName?: string
    headerClassName?: string
    headerProps?: Omit<HTMLAttributes<HTMLElement>, 'children' | 'className'>
    headerActions?: ReactNode
    closeIcon?: ReactNode
    brandClassName?: string
    messagesClassName?: string
    composerClassName?: string
    conversationRef?: Ref<AgentConversationViewportHandle>
    updateToken: string | number
    scopeKey?: string | number
    initialLoading?: boolean
    hasOlder?: boolean
    loadingOlder?: boolean
    onLoadOlder?: () => Promise<unknown> | void
    statusText?: string
    contextSlot?: ReactNode
    emptySlot?: ReactNode
    children: ReactNode
    composer: ReactNode
    orbMode?: LiquidOrbMode
    showBrandOrb?: boolean
    brandIcon?: ReactNode
    followContentResize?: boolean
}

export function AgentConversationPanel({
                                           open = true,
                                           title,
                                           onClose,
                                           closeAriaLabel,
                                           className = '',
                                           surfaceClassName = 'agent-conversation-panel__surface',
                                           headerClassName = 'agent-conversation-panel__header',
                                           headerProps,
                                           headerActions,
                                           closeIcon,
                                           brandClassName = 'agent-conversation-panel__brand',
                                           messagesClassName = 'agent-conversation-panel__messages',
                                           composerClassName = 'agent-conversation-panel__composer',
                                           conversationRef,
                                           updateToken,
                                           scopeKey,
                                           initialLoading,
                                           hasOlder,
                                           loadingOlder,
                                           onLoadOlder,
                                           statusText,
                                           contextSlot,
                                           emptySlot,
                                           children,
                                           composer,
                                           orbMode = 'listening',
                                           showBrandOrb = true,
                                           brandIcon,
                                           followContentResize = false
                                       }: AgentConversationPanelProps) {
    const translate = useTranslation()
    const resolvedTitle =
        title ?? translate('components.share.agent.conversation.agent.conversation.panel.15410133')
    const resolvedCloseAriaLabel =
        closeAriaLabel ??
        translate('components.share.agent.conversation.agent.conversation.panel.d066f206')
    return (
        <div className={`agent-conversation-panel ${className}`.trim()}>
            <div className={surfaceClassName}>
                <header className={headerClassName} {...headerProps}>
                    <div className={brandClassName}>
                        {brandIcon ?? (showBrandOrb ? (
                            <LiquidOrb
                                className="agent-conversation-panel__brand-icon"
                                size={28}
                                theme="dark"
                                mode={orbMode}
                                interactive={false}
                                webgl={false}
                                ariaHidden
                            />
                        ) : null)}
                        <strong>{resolvedTitle}</strong>
                    </div>
                    <div className="agent-conversation-panel__header-actions">
                        {headerActions}
                        {onClose ? (
                            <Tooltip title={resolvedCloseAriaLabel} placement="bottom">
                                <button type="button" aria-label={resolvedCloseAriaLabel} onClick={onClose}>
                                    {closeIcon ?? <img src={foldIconUrl} alt="" width={20} height={20}/>}
                                </button>
                            </Tooltip>
                        ) : null}
                    </div>
                </header>
                {statusText ? (
                    <span className="sr-only" aria-live="polite">{statusText}</span>
                ) : null}
                <AgentConversationViewport
                    ref={conversationRef}
                    open={open}
                    className={messagesClassName}
                    updateToken={updateToken}
                    scopeKey={scopeKey}
                    initialLoading={initialLoading}
                    hasOlder={hasOlder}
                    loadingOlder={loadingOlder}
                    onLoadOlder={onLoadOlder}
                    followContentResize={followContentResize}
                >
                    {emptySlot}
                    {children}
                </AgentConversationViewport>
                {contextSlot}
                <footer className={composerClassName}>{composer}</footer>
            </div>
        </div>
    )
}

export default AgentConversationPanel
