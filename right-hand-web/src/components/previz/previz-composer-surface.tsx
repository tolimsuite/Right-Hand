'use client'

import {useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {StudioCanvasAssistantComposerSurface} from '@/components/studio/shell/studio-canvas-assistant-composer-surface'
import '@/components/studio/shell/studio-canvas-conversation-styles'
import '@/components/studio/shell/studio-canvas-assistant-styles'
import {PrevizModelingMark} from './previz-agent-visuals'

export function PrevizComposerSurface({children}: {children: ReactNode}) {
    useTranslation()
    return (
        <StudioCanvasAssistantComposerSurface awakening={false} animateResize={false}>
            {children}
        </StudioCanvasAssistantComposerSurface>
    )
}

export function PrevizModelingHint({onInsert}: {onInsert: () => void}) {
    const translate = useTranslation()
    return (
        <div className="pv-modeling-hint">
            <PrevizModelingMark animate />
            <span className="pv-modeling-hint__copy">
                <strong>{translate('components.previz.previz.composer.surface.5d453af2')}</strong>
                <small>{translate('components.previz.previz.composer.surface.e543c5b5')}</small>
            </span>
            <button type="button" onClick={onInsert}>
                {translate('components.previz.previz.composer.surface.af018816')}
            </button>
        </div>
    )
}
