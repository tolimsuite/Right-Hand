'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import type {CanvasCollaborationConnectionStatus} from '@/hooks/studio/use-canvas-project-workspace'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import './studio-canvas-assistant-connection-styles'

export function canvasAssistantConnectionReason(status: CanvasCollaborationConnectionStatus, error?: string | null) {
    return status === 'paused'
        ? translateGlobal('components.studio.shell.studio.canvas.assistant.connection.status.8bf0064f', {
              p0:
                  (error ||
                      translateGlobal('components.studio.shell.studio.canvas.assistant.connection.status.c5499997')) ??
                  ''
          })
        : translateGlobal('components.studio.shell.studio.canvas.assistant.connection.status.b307e801')
}

export function StudioCanvasAssistantConnectionStatus({
    status,
    error,
    recovering = true
}: {
    status: CanvasCollaborationConnectionStatus
    error?: string | null
    recovering?: boolean
}) {
    const translate = useTranslation()
    const held = status === 'paused' && !recovering
    const title = held
        ? error || translate('components.studio.shell.studio.canvas.assistant.connection.status.c5499997')
        : status === 'reconnecting' || status === 'paused'
          ? translate('components.studio.shell.studio.canvas.assistant.connection.status.369433de')
          : status === 'connected'
            ? translate('components.studio.shell.studio.canvas.assistant.connection.status.75a3f933')
            : translate('components.studio.shell.studio.canvas.assistant.connection.status.53d22584')
    return (
        <section
            className={`canvas-assistant-connection${held ? ' is-held' : ' is-connecting'}`}
            aria-label={translate('components.studio.shell.studio.canvas.assistant.connection.status.749fb014')}
        >
            {held ? (
                <StudioCanvasTooltip
                    trigger={['hover', 'focus', 'click']}
                    title={
                        <span className="canvas-assistant-connection__reason" tabIndex={0}>
                            {error ||
                                translate('components.studio.shell.studio.canvas.assistant.connection.status.c5499997')}
                        </span>
                    }
                >
                    <button
                        type="button"
                        className="canvas-assistant-connection__details"
                        aria-label={translate(
                            'components.studio.shell.studio.canvas.assistant.connection.status.3966c703',
                            {
                                p0:
                                    (error ||
                                        translate(
                                            'components.studio.shell.studio.canvas.assistant.connection.status.c5499997'
                                        )) ??
                                    ''
                            }
                        )}
                    >
                        <StudioIconGlyph name="connection" />
                    </button>
                </StudioCanvasTooltip>
            ) : (
                <span className="canvas-assistant-connection__indicator" aria-hidden="true">
                    <StudioIconGlyph name="reconnect" />
                </span>
            )}
            <div className="canvas-assistant-connection__copy" role="status" aria-live="polite" aria-atomic="true">
                <p className={held ? undefined : 'canvas-assistant-status-shimmer'}>{title}</p>
                <small>
                    {held
                        ? translate('components.studio.shell.studio.canvas.assistant.connection.status.b5b5e0d3')
                        : translate('components.studio.shell.studio.canvas.assistant.connection.status.d5e6a5f7')}
                </small>
            </div>
        </section>
    )
}
