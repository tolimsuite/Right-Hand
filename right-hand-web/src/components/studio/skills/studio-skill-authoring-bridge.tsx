'use client'

import {useTranslation} from '@/locales'
import {useEffect, useLayoutEffect, useRef, useState} from 'react'
import type {AssistantModule} from '@/types/assistant-api'
import {SKILL_CREATOR_CODE, skillAuthoringPrompt} from '@/utils/studio/canvas-skill-authoring'
import {useStudioSkillWorkspace} from './studio-skill-workspace-provider'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioIconGlyph} from '@/components/studio/theme/studio-icon-glyph'
import './studio-skill-authoring-styles'

export function StudioSkillAuthoringBridge({
    moduleCode,
    ready,
    locked,
    sessionId,
    checkAvailability,
    prepareSwitch,
    onUniversal,
    onSelect,
    insertPrompt,
    currentText
}: {
    moduleCode: AssistantModule
    ready: boolean
    locked: boolean
    sessionId: string
    checkAvailability: () => Promise<boolean>
    prepareSwitch: () => Promise<boolean>
    onUniversal: () => void
    onSelect: (code: string) => void
    insertPrompt: (text: string) => void
    currentText: string
}) {
    const translate = useTranslation()
    const workspace = useStudioSkillWorkspace()
    const request = workspace?.request
    const [result, setResult] = useState<{
        request: typeof request
        status: 'checking' | 'unavailable' | 'failed'
        error?: string
    } | null>(null)
    const epoch = useRef(0)
    const [retry, setRetry] = useState(0)
    const latest = useRef({
        workspace,
        prepareSwitch,
        checkAvailability,
        onUniversal,
        onSelect,
        insertPrompt,
        currentText,
        ready,
        locked,
        sessionId,
        moduleCode
    })
    useLayoutEffect(() => {
        latest.current = {
            workspace,
            prepareSwitch,
            checkAvailability,
            onUniversal,
            onSelect,
            insertPrompt,
            currentText,
            ready,
            locked,
            sessionId,
            moduleCode
        }
    })
    useEffect(() => {
        if (!request || !ready || locked) return
        const token = ++epoch.current
        const active = () =>
            token === epoch.current &&
            latest.current.workspace?.request === request &&
            latest.current.sessionId === sessionId &&
            latest.current.moduleCode === moduleCode &&
            latest.current.ready &&
            !latest.current.locked
        setResult({request, status: 'checking'})
        void (async () => {
            if (!(await latest.current.prepareSwitch())) {
                if (active())
                    setResult({
                        request,
                        status: 'failed',
                        error: translate('components.studio.skills.studio.skill.authoring.bridge.b8b5683e')
                    })
                return
            }
            if (!active()) return
            if (moduleCode !== 'UNIVERSAL') {
                latest.current.onUniversal()
                return
            }
            const available = await latest.current.checkAvailability()
            if (!active()) return
            if (!available) {
                setResult({request, status: 'unavailable'})
                return
            }
            const prompt = skillAuthoringPrompt(request.material)
            if (latest.current.currentText.length + prompt.length + 2 > 100000) {
                setResult({
                    request,
                    status: 'failed',
                    error: translate('components.studio.skills.studio.skill.authoring.bridge.2b52e73e')
                })
                return
            }
            latest.current.onSelect(SKILL_CREATOR_CODE)
            latest.current.insertPrompt(prompt)
            latest.current.workspace?.consume(request.id)
            setResult(null)
        })().catch((cause) => {
            if (active())
                setResult({
                    request,
                    status: 'failed',
                    error:
                        cause instanceof Error
                            ? cause.message
                            : translate('components.studio.skills.studio.skill.authoring.bridge.6d6cb5f5')
                })
        })
        return () => {
            if (epoch.current === token) epoch.current = token + 1
        }
    }, [request, ready, locked, moduleCode, retry, sessionId])
    if (!request) return null
    const state = result?.request === request ? result : null
    const blocked = !locked && ready && (state?.status === 'unavailable' || state?.status === 'failed')
    const title = locked
        ? translate('components.studio.skills.studio.skill.authoring.bridge.b00a7733')
        : state?.status === 'unavailable'
          ? translate('components.studio.skills.studio.skill.authoring.bridge.24d397ef')
          : state?.status === 'failed'
            ? translate('components.studio.skills.studio.skill.authoring.bridge.58a1e96f')
            : translate('components.studio.skills.studio.skill.authoring.bridge.5bcc7168')
    const description = locked
        ? translate('components.studio.skills.studio.skill.authoring.bridge.721a77c7')
        : state?.status === 'unavailable'
          ? translate('components.studio.skills.studio.skill.authoring.bridge.ea15b138')
          : state?.error || translate('components.studio.skills.studio.skill.authoring.bridge.3e158905')
    return (
        <section
            className="canvas-skill-authoring"
            aria-label={translate('components.studio.skills.studio.skill.authoring.bridge.8590431b')}
        >
            <span className="canvas-skill-authoring__icon" aria-hidden="true">
                <StudioIconGlyph name="skill" />
            </span>
            <div className="canvas-skill-authoring__copy" role="status" aria-live="polite" aria-atomic="true">
                <p className={!locked && !blocked ? 'canvas-assistant-status-shimmer' : undefined}>{title}</p>
                <small>{description}</small>
            </div>
            <div className="canvas-skill-authoring__actions">
                {blocked ? (
                    <StudioCanvasTooltip
                        title={
                            state?.status === 'unavailable'
                                ? translate('components.studio.skills.studio.skill.authoring.bridge.bddd511b')
                                : translate('components.studio.skills.studio.skill.authoring.bridge.823fe372')
                        }
                    >
                        <button
                            type="button"
                            className="canvas-skill-authoring__retry"
                            onClick={() => setRetry((value) => value + 1)}
                        >
                            <StudioIconGlyph name="reconnect" />
                            {translate('components.studio.skills.studio.skill.authoring.bridge.14ed9367')}
                        </button>
                    </StudioCanvasTooltip>
                ) : null}
                <StudioCanvasTooltip
                    title={translate('components.studio.skills.studio.skill.authoring.bridge.7bb90a70')}
                >
                    <button
                        type="button"
                        className="canvas-skill-authoring__cancel"
                        aria-label={translate('components.studio.skills.studio.skill.authoring.bridge.0312d99c')}
                        onClick={() => workspace?.consume(request.id)}
                    >
                        <StudioIconGlyph name="close" />
                    </button>
                </StudioCanvasTooltip>
            </div>
        </section>
    )
}
