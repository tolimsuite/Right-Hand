'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {useEffect} from 'react'
import {Button, message} from 'antd'
import type {AssistantErrorPresentation} from '@/utils/assistant/assistant-request-coordinator'
import {assistantContextChangeText} from '@/utils/assistant/assistant-context-change'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

export function canvasAssistantCreationNotice(title: string): string {
    const head = title.trim().replace(/[。.!！?？]+$/u, '')
    return head
        ? translateGlobal('components.studio.shell.studio.canvas.assistant.session.status.7a197504', {p0: head ?? ''})
        : translateGlobal('components.studio.shell.studio.canvas.assistant.session.status.0c2a7210')
}

export function canvasAssistantSessionFeedback(input: {
    initializationError?: string
    requestError?: string | null
    requestPresentation?: AssistantErrorPresentation | null
    disabledReason?: string
    catalogPresentation?: AssistantErrorPresentation | null
    identityFailed: boolean
    workspaceReady: boolean
}): {error?: string; presentation?: AssistantErrorPresentation; toast: string | null} {
    const error = assistantContextChangeText(input.requestError)
        ? input.initializationError || input.disabledReason
        : input.initializationError || input.requestError || input.disabledReason
    let presentation: AssistantErrorPresentation | undefined
    if (input.initializationError)
        presentation =
            input.identityFailed || !input.workspaceReady ? undefined : input.catalogPresentation || undefined
    else if (input.requestError) presentation = input.requestPresentation || undefined
    else if (input.disabledReason) presentation = {kind: 'CREATION'}
    const persistentSelectionError = presentation?.code === 'ASSISTANT_SELECTED_MODEL_UNAVAILABLE'
    const toast =
        error && error !== input.disabledReason && presentation?.kind === 'CREATION' && !persistentSelectionError
            ? canvasAssistantCreationNotice(error)
            : null
    return toast ? {toast} : {error, presentation, toast: null}
}

export function StudioCanvasAssistantSessionStatus({
    pending,
    error,
    errorPresentation,
    toast,
    onRetry,
    retryLabel,
    retryHint
}: {
    pending: boolean
    error?: string | null
    errorPresentation?: AssistantErrorPresentation | null
    toast?: string | null
    onRetry?: () => void
    retryLabel?: string
    retryHint?: string
}) {
    const translate = useTranslation()
    const resolvedRetryLabel =
        retryLabel ?? translate('components.studio.shell.studio.canvas.assistant.session.status.dcb9d1c2')
    const resolvedRetryHint =
        retryHint ?? translate('components.studio.shell.studio.canvas.assistant.session.status.a6951414')
    useEffect(() => {
        if (!toast) return
        void message.error(toast)
    }, [toast])
    if (toast || (!pending && !error)) return null
    if (!error)
        return (
            <div className="canvas-assistant-session-status" role="status">
                <span className="canvas-assistant-session-status__dot" aria-hidden="true" />
                <span className="canvas-assistant-status-shimmer">
                    {translate('components.studio.shell.studio.canvas.assistant.session.status.5facb0e0')}
                </span>
            </div>
        )
    const kind = errorPresentation?.kind || 'UNKNOWN'
    const connection = kind === 'CONNECTION'
    const actionLabel = connection
        ? resolvedRetryLabel
        : kind === 'ACCESS'
          ? translate('components.studio.shell.studio.canvas.assistant.session.status.efe50bb0')
          : translate('components.studio.shell.studio.canvas.assistant.session.status.1c6f76cc')
    const actionHint = connection
        ? resolvedRetryHint
        : translate('components.studio.shell.studio.canvas.assistant.session.status.2e77c7eb')
    const visibleLabel = connection
        ? (retryLabel ?? translate('components.studio.shell.studio.canvas.assistant.session.status.29a37e32'))
        : kind === 'ACCESS'
          ? translate('components.studio.shell.studio.canvas.assistant.session.status.41bd6dba')
          : translate('components.studio.shell.studio.canvas.assistant.session.status.e770b51f')
    const description =
        kind === 'CREATION'
            ? translate('components.studio.shell.studio.canvas.assistant.session.status.0c2a7210')
            : kind === 'ACCESS'
              ? translate('components.studio.shell.studio.canvas.assistant.session.status.28c6ba42')
              : ''
    return (
        <div className="assistant-inline-error canvas-assistant-session-status is-recovery" role="alert">
            <span>
                {description
                    ? translate('components.studio.shell.studio.canvas.assistant.session.status.576b6f2b', {
                          p0: error,
                          p1: description
                      })
                    : error}
            </span>
            {onRetry && kind !== 'CREATION' ? (
                <StudioCanvasTooltip title={actionHint}>
                    <Button type="link" size="small" aria-label={actionLabel} onClick={onRetry}>
                        {visibleLabel}
                    </Button>
                </StudioCanvasTooltip>
            ) : null}
        </div>
    )
}
